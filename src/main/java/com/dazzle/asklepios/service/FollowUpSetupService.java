package com.dazzle.asklepios.service;

import com.dazzle.asklepios.domain.Department;
import com.dazzle.asklepios.domain.FollowUpSetup;
import com.dazzle.asklepios.domain.Payor;
import com.dazzle.asklepios.domain.ServiceSetup;
import com.dazzle.asklepios.domain.enumeration.DepartmentType;
import com.dazzle.asklepios.domain.enumeration.DiscountType;
import com.dazzle.asklepios.domain.enumeration.biling.BillingType;
import com.dazzle.asklepios.repository.DepartmentsRepository;
import com.dazzle.asklepios.repository.FollowUpSetupRepository;
import com.dazzle.asklepios.repository.FollowUpSetupSpecifications;
import com.dazzle.asklepios.repository.PayorRepository;
import com.dazzle.asklepios.repository.ServiceRepository;
import com.dazzle.asklepios.web.rest.errors.BadRequestAlertException;
import com.dazzle.asklepios.web.rest.errors.NotFoundAlertException;
import com.dazzle.asklepios.web.rest.vm.followup.FollowUpSetupResponseVM;
import com.dazzle.asklepios.web.rest.vm.followup.FollowUpSetupSaveVM;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@Transactional
public class FollowUpSetupService {

    private static final String ENTITY_NAME = "followUpSetup";
    private static final Logger LOG = LoggerFactory.getLogger(FollowUpSetupService.class);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** Follow-up rules are not allowed for these department types (the UI hides them too). */
    public static final Set<DepartmentType> EXCLUDED_DEPARTMENT_TYPES =
            EnumSet.of(DepartmentType.LABORATORY, DepartmentType.RADIOLOGY);

    private final FollowUpSetupRepository repository;
    private final PayorRepository payorRepository;
    private final DepartmentsRepository departmentsRepository;
    private final ServiceRepository serviceRepository;

    public FollowUpSetupService(
            FollowUpSetupRepository repository,
            PayorRepository payorRepository,
            DepartmentsRepository departmentsRepository,
            ServiceRepository serviceRepository
    ) {
        this.repository = repository;
        this.payorRepository = payorRepository;
        this.departmentsRepository = departmentsRepository;
        this.serviceRepository = serviceRepository;
    }

    @Transactional(readOnly = true)
    public Page<FollowUpSetupResponseVM> search(
            BillingType billingType,
            Long payorId,
            Long departmentId,
            Long serviceId,
            Integer periodDays,
            Boolean isActive,
            Pageable pageable
    ) {
        Page<FollowUpSetup> page = repository.findAll(
                FollowUpSetupSpecifications.search(billingType, payorId, departmentId, serviceId, periodDays, isActive),
                pageable);
        return new PageImpl<>(toResponses(page.getContent()), pageable, page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public FollowUpSetupResponseVM findOne(Long id) {
        return toResponse(getOrThrow(id));
    }

    public FollowUpSetupResponseVM create(FollowUpSetupSaveVM vm) {
        LOG.info("[CREATE] FollowUpSetup payload={}", vm);
        FollowUpSetup entity = new FollowUpSetup();
        apply(entity, vm);
        entity.setIsActive(vm.isActive() == null || vm.isActive());
        return toResponse(repository.save(entity));
    }

    public FollowUpSetupResponseVM update(Long id, FollowUpSetupSaveVM vm) {
        LOG.info("[UPDATE] FollowUpSetup id={} payload={}", id, vm);
        FollowUpSetup entity = getOrThrow(id);
        apply(entity, vm);
        if (vm.isActive() != null) {
            entity.setIsActive(vm.isActive());
        }
        return toResponse(repository.save(entity));
    }

    public FollowUpSetupResponseVM toggleActive(Long id) {
        FollowUpSetup entity = getOrThrow(id);
        entity.setIsActive(!Boolean.TRUE.equals(entity.getIsActive()));
        LOG.info("[TOGGLE] FollowUpSetup id={} isActive={}", id, entity.getIsActive());
        return toResponse(repository.save(entity));
    }

    // ---------------------------------------------------------------- validation

    private void apply(FollowUpSetup entity, FollowUpSetupSaveVM vm) {
        // Payor: required for insurance, never stored for cash
        Long payorId = null;
        if (vm.billingType() == BillingType.INSURANCE) {
            if (vm.payorId() == null) {
                throw new BadRequestAlertException("Payor is required for insurance", ENTITY_NAME, "payor.required");
            }
            if (!payorRepository.existsById(vm.payorId())) {
                throw new BadRequestAlertException("Payor not found: " + vm.payorId(), ENTITY_NAME, "payor.notfound");
            }
            payorId = vm.payorId();
        }

        // Department: optional (null = all departments); Laboratory and Radiology are not allowed
        if (vm.departmentId() != null) {
            Department department = departmentsRepository.findById(vm.departmentId())
                    .orElseThrow(() -> new BadRequestAlertException(
                            "Department not found: " + vm.departmentId(), ENTITY_NAME, "department.notfound"));
            if (EXCLUDED_DEPARTMENT_TYPES.contains(department.getType())) {
                throw new BadRequestAlertException(
                        "Follow up is not allowed for Laboratory or Radiology departments",
                        ENTITY_NAME, "department.notAllowed");
            }
        }

        // Service: optional; the discount belongs to the service, so without a service it is cleared
        DiscountType discountType = null;
        BigDecimal discountValue = null;
        if (vm.serviceId() != null) {
            if (!serviceRepository.existsById(vm.serviceId())) {
                throw new BadRequestAlertException("Service not found: " + vm.serviceId(), ENTITY_NAME, "service.notfound");
            }
            discountType = vm.discountType();
            discountValue = vm.discountValue();
            if ((discountType == null) != (discountValue == null)) {
                throw new BadRequestAlertException(
                        "Discount type and discount value must be entered together", ENTITY_NAME, "discount.incomplete");
            }
            if (discountType == DiscountType.PERCENTAGE && discountValue.compareTo(HUNDRED) > 0) {
                throw new BadRequestAlertException(
                        "Discount percentage cannot be more than 100", ENTITY_NAME, "discount.percentage");
            }
        }

        // One rule per (type, payor, department, service)
        Long finalPayorId = payorId;
        boolean duplicate = repository.findAll(
                        FollowUpSetupSpecifications.search(vm.billingType(), null, null, null, null, null)).stream()
                .filter(other -> entity.getId() == null || !entity.getId().equals(other.getId()))
                .anyMatch(other -> Objects.equals(other.getPayorId(), finalPayorId)
                        && Objects.equals(other.getDepartmentId(), vm.departmentId())
                        && Objects.equals(other.getServiceId(), vm.serviceId()));
        if (duplicate) {
            throw new BadRequestAlertException(
                    "A follow up rule already exists for the same type, payor, department and service",
                    ENTITY_NAME, "duplicate");
        }

        entity.setBillingType(vm.billingType());
        entity.setPayorId(payorId);
        entity.setPeriodDays(vm.periodDays());
        entity.setDepartmentId(vm.departmentId());
        entity.setServiceId(vm.serviceId());
        entity.setDiscountType(discountType);
        entity.setDiscountValue(discountValue);
        entity.setMaxFollowUps(vm.maxFollowUps());
    }

    private FollowUpSetup getOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundAlertException("Follow up setup not found: " + id, ENTITY_NAME, "notfound"));
    }

    // ---------------------------------------------------------------- response mapping

    private FollowUpSetupResponseVM toResponse(FollowUpSetup row) {
        return toResponses(List.of(row)).get(0);
    }

    private List<FollowUpSetupResponseVM> toResponses(List<FollowUpSetup> rows) {
        Map<Long, String> payors = names(rows.stream().map(FollowUpSetup::getPayorId),
                payorRepository::findAllById, Payor::getId, Payor::getName);
        Map<Long, String> departments = names(rows.stream().map(FollowUpSetup::getDepartmentId),
                departmentsRepository::findAllById, Department::getId, Department::getName);
        Map<Long, String> services = names(rows.stream().map(FollowUpSetup::getServiceId),
                serviceRepository::findAllById, ServiceSetup::getId, ServiceSetup::getName);
        return rows.stream()
                .map(row -> FollowUpSetupResponseVM.of(
                        row,
                        payors.get(row.getPayorId()),
                        departments.get(row.getDepartmentId()),
                        services.get(row.getServiceId())))
                .toList();
    }

    private static <E> Map<Long, String> names(
            Stream<Long> ids,
            Function<Collection<Long>, List<E>> loader,
            Function<E, Long> idOf,
            Function<E, String> nameOf
    ) {
        Set<Long> wanted = ids.filter(Objects::nonNull).collect(Collectors.toSet());
        if (wanted.isEmpty()) {
            return Map.of();
        }
        return loader.apply(wanted).stream()
                .collect(Collectors.toMap(idOf, e -> Objects.toString(nameOf.apply(e), ""), (a, b) -> a));
    }
}
