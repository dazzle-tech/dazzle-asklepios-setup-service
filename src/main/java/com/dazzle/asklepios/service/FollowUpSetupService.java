package com.dazzle.asklepios.service;

import com.dazzle.asklepios.domain.Department;
import com.dazzle.asklepios.domain.FollowUpRule;
import com.dazzle.asklepios.domain.FollowUpSetup;
import com.dazzle.asklepios.domain.FollowUpVisitTier;
import com.dazzle.asklepios.domain.Payor;
import com.dazzle.asklepios.domain.ServiceSetup;
import com.dazzle.asklepios.domain.enumeration.DepartmentType;
import com.dazzle.asklepios.domain.enumeration.DiscountType;
import com.dazzle.asklepios.domain.enumeration.FollowUpFeeMode;
import com.dazzle.asklepios.domain.enumeration.FollowUpRuleType;
import com.dazzle.asklepios.domain.enumeration.biling.BillingType;
import com.dazzle.asklepios.repository.DepartmentsRepository;
import com.dazzle.asklepios.repository.FollowUpRuleRepository;
import com.dazzle.asklepios.repository.FollowUpSetupRepository;
import com.dazzle.asklepios.repository.FollowUpSetupSpecifications;
import com.dazzle.asklepios.repository.FollowUpVisitTierRepository;
import com.dazzle.asklepios.repository.PayorRepository;
import com.dazzle.asklepios.repository.ServiceRepository;
import com.dazzle.asklepios.web.rest.errors.BadRequestAlertException;
import com.dazzle.asklepios.web.rest.errors.NotFoundAlertException;
import com.dazzle.asklepios.web.rest.vm.followup.FollowUpRuleVM;
import com.dazzle.asklepios.web.rest.vm.followup.FollowUpSetupResponseVM;
import com.dazzle.asklepios.web.rest.vm.followup.FollowUpSetupSaveVM;
import com.dazzle.asklepios.web.rest.vm.followup.FollowUpVisitTierVM;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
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
    private final FollowUpRuleRepository ruleRepository;
    private final FollowUpVisitTierRepository tierRepository;
    private final PayorRepository payorRepository;
    private final DepartmentsRepository departmentsRepository;
    private final ServiceRepository serviceRepository;

    public FollowUpSetupService(
            FollowUpSetupRepository repository,
            FollowUpRuleRepository ruleRepository,
            FollowUpVisitTierRepository tierRepository,
            PayorRepository payorRepository,
            DepartmentsRepository departmentsRepository,
            ServiceRepository serviceRepository
    ) {
        this.repository = repository;
        this.ruleRepository = ruleRepository;
        this.tierRepository = tierRepository;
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

    /**
     * The active setup that applies, most specific first: exact department before "all departments".
     * For insurance only the setups of the visit payor apply. Without serviceId only visit-level setups (no service)
     * are considered; with serviceId only the setups of that service (its follow up discount).
     */
    @Transactional(readOnly = true)
    public java.util.Optional<FollowUpSetupResponseVM> resolve(
            BillingType billingType, Long payorId, Long departmentId, Long serviceId) {
        if (billingType == BillingType.INSURANCE && payorId == null) {
            return java.util.Optional.empty();
        }
        return repository.findAll(FollowUpSetupSpecifications.search(billingType, null, null, null, null, true))
                .stream()
                .filter(s -> Objects.equals(s.getServiceId(), serviceId))
                .filter(s -> billingType != BillingType.INSURANCE || Objects.equals(s.getPayorId(), payorId))
                .filter(s -> s.getDepartmentId() == null || Objects.equals(s.getDepartmentId(), departmentId))
                .max(Comparator.comparing((FollowUpSetup s) -> s.getDepartmentId() != null))
                .map(this::toResponse);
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
        FollowUpSetup saved = repository.save(entity);
        replaceRulesAndTiers(saved, vm);
        return toResponse(saved);
    }

    public FollowUpSetupResponseVM update(Long id, FollowUpSetupSaveVM vm) {
        LOG.info("[UPDATE] FollowUpSetup id={} payload={}", id, vm);
        FollowUpSetup entity = getOrThrow(id);
        apply(entity, vm);
        if (vm.isActive() != null) {
            entity.setIsActive(vm.isActive());
        }
        FollowUpSetup saved = repository.save(entity);
        replaceRulesAndTiers(saved, vm);
        return toResponse(saved);
    }

    public FollowUpSetupResponseVM toggleActive(Long id) {
        FollowUpSetup entity = getOrThrow(id);
        entity.setIsActive(!Boolean.TRUE.equals(entity.getIsActive()));
        LOG.info("[TOGGLE] FollowUpSetup id={} isActive={}", id, entity.getIsActive());
        return toResponse(repository.save(entity));
    }

    // ---------------------------------------------------------------- validation (header)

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

        // Service: optional; the service discount belongs to the service, so without a service it is cleared
        DiscountType discountType = null;
        BigDecimal discountValue = null;
        if (vm.serviceId() != null) {
            if (!serviceRepository.existsById(vm.serviceId())) {
                throw new BadRequestAlertException("Service not found: " + vm.serviceId(), ENTITY_NAME, "service.notfound");
            }
            discountType = vm.discountType();
            discountValue = vm.discountValue();
            validateDiscount(discountType, discountValue, "discount");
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
                    "A follow up setup already exists for the same type, payor, department and service",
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

    private void validateDiscount(DiscountType type, BigDecimal value, String key) {
        if ((type == null) != (value == null)) {
            throw new BadRequestAlertException(
                    "Discount type and discount value must be entered together", ENTITY_NAME, key + ".incomplete");
        }
        if (value != null && value.signum() < 0) {
            throw new BadRequestAlertException("Discount cannot be negative", ENTITY_NAME, key + ".negative");
        }
        if (type == DiscountType.PERCENTAGE && value.compareTo(HUNDRED) > 0) {
            throw new BadRequestAlertException(
                    "Discount percentage cannot be more than 100", ENTITY_NAME, key + ".percentage");
        }
    }

    // ---------------------------------------------------------------- rules and visit tiers

    /**
     * Stores every rule type that applies to the billing type: the option sent, or the default one.
     * Insurance-only rules sent for a CASH setup are ignored.
     */
    private void replaceRulesAndTiers(FollowUpSetup setup, FollowUpSetupSaveVM vm) {
        Map<FollowUpRuleType, String> chosen = new EnumMap<>(FollowUpRuleType.class);
        for (FollowUpRuleVM rule : Objects.requireNonNullElse(vm.rules(), List.<FollowUpRuleVM>of())) {
            if (chosen.put(rule.ruleType(), rule.ruleOption()) != null) {
                throw new BadRequestAlertException(
                        "Rule " + rule.ruleType() + " is sent more than once", ENTITY_NAME, "rule.duplicate");
            }
            if (!rule.ruleType().getOptions().contains(rule.ruleOption())) {
                throw new BadRequestAlertException(
                        "Invalid option " + rule.ruleOption() + " for rule " + rule.ruleType(),
                        ENTITY_NAME, "rule.option.invalid");
            }
        }

        List<FollowUpRule> rules = new ArrayList<>();
        for (FollowUpRuleType type : FollowUpRuleType.values()) {
            if (!type.appliesTo(setup.getBillingType())) {
                continue;
            }
            rules.add(FollowUpRule.builder()
                    .followUpSetupId(setup.getId())
                    .ruleType(type)
                    .ruleOption(chosen.getOrDefault(type, type.getDefaultOption()))
                    .build());
        }

        List<FollowUpVisitTier> tiers = new ArrayList<>();
        Set<Integer> numbers = new HashSet<>();
        for (FollowUpVisitTierVM tier : Objects.requireNonNullElse(vm.visitTiers(), List.<FollowUpVisitTierVM>of())) {
            if (tier.visitNumber() > setup.getMaxFollowUps()) {
                throw new BadRequestAlertException(
                        "Follow up number " + tier.visitNumber() + " is more than the number of follow ups ("
                                + setup.getMaxFollowUps() + ")", ENTITY_NAME, "tier.number.outOfRange");
            }
            if (!numbers.add(tier.visitNumber())) {
                throw new BadRequestAlertException(
                        "Follow up number " + tier.visitNumber() + " is entered more than once",
                        ENTITY_NAME, "tier.number.duplicate");
            }
            DiscountType discountType = null;
            BigDecimal discountValue = null;
            if (tier.feeMode() == FollowUpFeeMode.DISCOUNT) {
                if (tier.discountType() == null || tier.discountValue() == null) {
                    throw new BadRequestAlertException(
                            "Discount type and value are required for follow up number " + tier.visitNumber(),
                            ENTITY_NAME, "tier.discount.required");
                }
                validateDiscount(tier.discountType(), tier.discountValue(), "tier.discount");
                discountType = tier.discountType();
                discountValue = tier.discountValue();
            }
            tiers.add(FollowUpVisitTier.builder()
                    .followUpSetupId(setup.getId())
                    .visitNumber(tier.visitNumber())
                    .feeMode(tier.feeMode())
                    .discountType(discountType)
                    .discountValue(discountValue)
                    .build());
        }

        ruleRepository.deleteAllBySetupId(setup.getId());
        tierRepository.deleteAllBySetupId(setup.getId());
        ruleRepository.saveAll(rules);
        tierRepository.saveAll(tiers);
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
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, String> payors = names(rows.stream().map(FollowUpSetup::getPayorId),
                payorRepository::findAllById, Payor::getId, Payor::getName);
        Map<Long, String> departments = names(rows.stream().map(FollowUpSetup::getDepartmentId),
                departmentsRepository::findAllById, Department::getId, Department::getName);
        Map<Long, String> services = names(rows.stream().map(FollowUpSetup::getServiceId),
                serviceRepository::findAllById, ServiceSetup::getId, ServiceSetup::getName);

        List<Long> ids = rows.stream().map(FollowUpSetup::getId).toList();
        Map<Long, List<FollowUpRuleVM>> rulesBySetup = ruleRepository.findAllByFollowUpSetupIdIn(ids).stream()
                .sorted(Comparator.comparing(FollowUpRule::getRuleType))
                .collect(Collectors.groupingBy(FollowUpRule::getFollowUpSetupId,
                        Collectors.mapping(FollowUpRuleVM::of, Collectors.toList())));
        Map<Long, List<FollowUpVisitTierVM>> tiersBySetup = tierRepository.findAllByFollowUpSetupIdIn(ids).stream()
                .sorted(Comparator.comparing(FollowUpVisitTier::getVisitNumber))
                .collect(Collectors.groupingBy(FollowUpVisitTier::getFollowUpSetupId,
                        Collectors.mapping(FollowUpVisitTierVM::of, Collectors.toList())));

        return rows.stream()
                .map(row -> FollowUpSetupResponseVM.of(
                        row,
                        payors.get(row.getPayorId()),
                        departments.get(row.getDepartmentId()),
                        services.get(row.getServiceId()),
                        rulesBySetup.getOrDefault(row.getId(), List.of()),
                        tiersBySetup.getOrDefault(row.getId(), List.of())))
                .toList();
    }

    private static <E> Map<Long, String> names(
            Stream<Long> ids,
            Function<Collection<Long>, List<E>> loader,
            Function<E, Long> idOf,
            Function<E, String> nameOf
    ) {
        // A HashMap on purpose: rows without a payor / department / service look up a null id,
        // and immutable maps (Map.of) throw on get(null)
        Map<Long, String> result = new java.util.HashMap<>();
        Set<Long> wanted = ids.filter(Objects::nonNull).collect(Collectors.toSet());
        if (wanted.isEmpty()) {
            return result;
        }
        loader.apply(wanted).forEach(e -> result.putIfAbsent(idOf.apply(e), Objects.toString(nameOf.apply(e), "")));
        return result;
    }
}
