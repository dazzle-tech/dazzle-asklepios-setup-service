package com.dazzle.asklepios.service;

import com.dazzle.asklepios.domain.Department;
import com.dazzle.asklepios.domain.Facility;
import com.dazzle.asklepios.domain.Resource;
import com.dazzle.asklepios.domain.User;
import com.dazzle.asklepios.domain.UserBookableDepartment;
import com.dazzle.asklepios.domain.enumeration.AgeUnit;
import com.dazzle.asklepios.domain.enumeration.DayOfWeek;
import com.dazzle.asklepios.domain.enumeration.DepartmentType;
import com.dazzle.asklepios.domain.enumeration.EncounterType;
import com.dazzle.asklepios.repository.DepartmentSpecifications;
import com.dazzle.asklepios.repository.DepartmentsRepository;
import com.dazzle.asklepios.repository.FacilityRepository;
import com.dazzle.asklepios.repository.ResourceRepository;
import com.dazzle.asklepios.repository.UserBookableDepartmentRepository;
import com.dazzle.asklepios.repository.UserDepartmentRepository;
import com.dazzle.asklepios.repository.UserRepository;
import com.dazzle.asklepios.security.SecurityUtils;
import com.dazzle.asklepios.service.dto.workingDay.WorkingDayJson;
import com.dazzle.asklepios.web.rest.errors.BadRequestAlertException;
import com.dazzle.asklepios.web.rest.vm.department.DepartmentCreateVM;
import com.dazzle.asklepios.web.rest.vm.department.DepartmentUpdateVM;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
public class DepartmentService {

    private static final Logger LOG = LoggerFactory.getLogger(DepartmentService.class);

    private final DepartmentsRepository departmentRepository;
    private final FacilityRepository facilityRepository;
    private final UserDepartmentRepository userDepartmentRepository;
    private final ResourceRepository resourceRepository;
    private final UserRepository userRepository;
    private final UserBookableDepartmentRepository userBookableDepartmentRepository;

    public DepartmentService(
            DepartmentsRepository departmentRepository,
            FacilityRepository facilityRepository,
            UserDepartmentRepository userDepartmentRepository,
            ResourceRepository resourceRepository,
            UserRepository userRepository, UserBookableDepartmentRepository userBookableDepartmentRepository) {
        this.departmentRepository = departmentRepository;
        this.facilityRepository = facilityRepository;
        this.userDepartmentRepository = userDepartmentRepository;
        this.resourceRepository = resourceRepository;
        this.userRepository = userRepository;
        this.userBookableDepartmentRepository = userBookableDepartmentRepository;
    }

    public Department create(DepartmentCreateVM departmentVM) {
        LOG.debug("Request to create Department : {}", departmentVM);

        Facility facility = facilityRepository.findById(departmentVM.facilityId())
                .orElseThrow(() -> new BadRequestAlertException(
                        "Facility not found with id " + departmentVM.facilityId(),
                        "facility",
                        "notfound"
                ));

        Department department = Department.builder()
                .name(departmentVM.name())
                .facility(facility)
                .type(departmentVM.departmentType())
                .appointable(departmentVM.appointable())
                .code(departmentVM.departmentCode())
                .phoneNumber(departmentVM.phoneNumber())
                .email(departmentVM.email())
                .encounterType(departmentVM.encounterType())
                .isActive(departmentVM.isActive())
                .hasMedicalSheets(departmentVM.hasMedicalSheets())
                .hasNurseMedicalSheets(departmentVM.hasNurseMedicalSheets())
                .teleconsultationEnabled(Boolean.TRUE.equals(departmentVM.teleconsultationEnabled()))
                .parallelCapacityEnabled(departmentVM.parallelCapacityEnabled())
                .parallelCapacityValue(departmentVM.parallelCapacityValue())
                .defaultDurationMinutes(departmentVM.defaultDurationMinutes())
                .defaultBufferBeforeMinutes(departmentVM.defaultBufferBeforeMinutes())
                .defaultBufferAfterMinutes(departmentVM.defaultBufferAfterMinutes())
                .requirePractitioner(true)
                .requireBilling(departmentVM.requireBilling())
                .requirePreAssessment(departmentVM.requirePreAssessment())
                .assignPractitionerOnVisitStart(Boolean.TRUE.equals(departmentVM.assignPractitionerOnVisitStart()))
                .ageSpecific(Boolean.TRUE.equals(departmentVM.ageSpecific()))
                .fromAge(departmentVM.fromAge())
                .fromAgeUnit(departmentVM.fromAgeUnit())
                .toAge(departmentVM.toAge())
                .toAgeUnit(departmentVM.toAgeUnit())
                .workingDays(normalizeWorkingDays(departmentVM.workingDays()))
                .build();

        validateDepartment(department);

        LOG.debug("Created department: {}", department);
        return departmentRepository.save(department);
    }

    public Optional<Department> update(Long id, DepartmentUpdateVM departmentVM) {
        LOG.debug("Request to update Department id={} with {}", id, departmentVM);

        Department department = departmentRepository.findById(id)
                .orElseThrow(() -> new BadRequestAlertException(
                        "Department not found with id " + id,
                        "department",
                        "notfound"
                ));

        if (departmentVM.facilityId() != null) {
            Facility facility = facilityRepository.findById(departmentVM.facilityId())
                    .orElseThrow(() -> new BadRequestAlertException(
                            "Facility not found with id " + departmentVM.facilityId(),
                            "facility",
                            "notfound"
                    ));
            department.setFacility(facility);
        }

        if (departmentVM.name() != null) department.setName(departmentVM.name());
        if (departmentVM.departmentType() != null) department.setType(departmentVM.departmentType());
        if (departmentVM.appointable() != null) department.setAppointable(departmentVM.appointable());
        if (departmentVM.departmentCode() != null) department.setCode(departmentVM.departmentCode());
        if (departmentVM.phoneNumber() != null) department.setPhoneNumber(departmentVM.phoneNumber());
        if (departmentVM.email() != null) department.setEmail(departmentVM.email());
        if (departmentVM.encounterType() != null) department.setEncounterType(departmentVM.encounterType());
        if (departmentVM.isActive() != null) department.setIsActive(departmentVM.isActive());

        if (departmentVM.hasMedicalSheets() != null) {
            department.setHasMedicalSheets(departmentVM.hasMedicalSheets());
        }
        if (departmentVM.hasNurseMedicalSheets() != null) {
            department.setHasNurseMedicalSheets(departmentVM.hasNurseMedicalSheets());
        }
        if (departmentVM.teleconsultationEnabled() != null) {
            department.setTeleconsultationEnabled(departmentVM.teleconsultationEnabled());
        }

        if (departmentVM.parallelCapacityEnabled() != null) {
            department.setParallelCapacityEnabled(departmentVM.parallelCapacityEnabled());
        }
        if (departmentVM.parallelCapacityValue() != null) {
            department.setParallelCapacityValue(departmentVM.parallelCapacityValue());
        }
        if (departmentVM.defaultDurationMinutes() != null) {
            department.setDefaultDurationMinutes(departmentVM.defaultDurationMinutes());
        }
        if (departmentVM.defaultBufferBeforeMinutes() != null) {
            department.setDefaultBufferBeforeMinutes(departmentVM.defaultBufferBeforeMinutes());
        }
        if (departmentVM.defaultBufferAfterMinutes() != null) {
            department.setDefaultBufferAfterMinutes(departmentVM.defaultBufferAfterMinutes());
        }

        if (departmentVM.requireBilling() != null) {
            department.setRequireBilling(departmentVM.requireBilling());
        }
        if (departmentVM.requirePreAssessment() != null) {
            department.setRequirePreAssessment(departmentVM.requirePreAssessment());
        }
        if (departmentVM.assignPractitionerOnVisitStart() != null) {
            department.setAssignPractitionerOnVisitStart(departmentVM.assignPractitionerOnVisitStart());
        }
        if (departmentVM.ageSpecific() != null) {
            department.setAgeSpecific(departmentVM.ageSpecific());
        }
            department.setFromAge(departmentVM.fromAge());
            department.setFromAgeUnit(departmentVM.fromAgeUnit());
            department.setToAge(departmentVM.toAge());
            department.setToAgeUnit(departmentVM.toAgeUnit());

        if (departmentVM.workingDays() != null) {
            department.setWorkingDays(normalizeWorkingDays(departmentVM.workingDays()));
        }

        validateDepartment(department);

        Department updated = departmentRepository.save(department);
        clearFacilityDefaultIfNotEligible(updated);
        LOG.debug("Updated department: {}", updated);

        return Optional.of(updated);
    }

    private void clearFacilityDefaultIfNotEligible(Department department) {
        if (department.getId() == null) {
            return;
        }
        if (!Boolean.TRUE.equals(department.getIsActive()) || !Boolean.TRUE.equals(department.getTeleconsultationEnabled())) {
            List<Facility> facilities = facilityRepository.findByDefaultTeleConsultationDepartment_Id(department.getId());
            if (facilities.isEmpty()) {
                return;
            }
            facilities.forEach(facility -> facility.setDefaultTeleConsultationDepartment(null));
            facilityRepository.saveAll(facilities);
        }
    }

    private void validateDepartment(Department department) {
        validateParallelCapacity(department);
        validateAppointableRequirements(department);
        validateEncounterType(department);
        validateAgeSpecificRange(department);
    }

    private void validateAgeSpecificRange(Department department) {
        if (!Boolean.TRUE.equals(department.getAgeSpecific())) {
            clearAgeSpecificRange(department);
            return;
        }

        boolean hasFromValue = department.getFromAge() != null;
        boolean hasFromUnit = department.getFromAgeUnit() != null;
        boolean hasToValue = department.getToAge() != null;
        boolean hasToUnit = department.getToAgeUnit() != null;

        if (hasFromValue != hasFromUnit || hasToValue != hasToUnit) {
            throw new BadRequestAlertException(
                    "Each provided age bound must include both value and unit",
                    "department",
                    "agerangeincomplete"
            );
        }

        if (!hasFromValue && !hasToValue) {
            throw new BadRequestAlertException(
                    "Provide at least one bound: fromAge/fromAgeUnit or toAge/toAgeUnit when ageSpecific is true",
                    "department",
                    "agerangerequired"
            );
        }

        if ((hasFromValue && department.getFromAge() < 0) || (hasToValue && department.getToAge() < 0)) {
            throw new BadRequestAlertException(
                    "fromAge and toAge must be 0 or greater when ageSpecific is true",
                    "department",
                    "agerangeinvalid"
            );
        }

        if (!hasFromValue || !hasToValue) {
            return;
        }

        LocalDateTime basePoint = LocalDateTime.of(2000, 1, 1, 0, 0);
        LocalDateTime fromBoundary = addAge(basePoint, department.getFromAge(), department.getFromAgeUnit());
        LocalDateTime toBoundary = addAge(basePoint, department.getToAge(), department.getToAgeUnit());

        if (fromBoundary.isAfter(toBoundary)) {
            throw new BadRequestAlertException(
                    "fromAge must be less than or equal to toAge when ageSpecific is true",
                    "department",
                    "agerangeorderinvalid"
            );
        }
    }

    private void clearAgeSpecificRange(Department department) {
        department.setAgeSpecific(false);
        department.setFromAge(null);
        department.setFromAgeUnit(null);
        department.setToAge(null);
        department.setToAgeUnit(null);
    }

    private LocalDateTime addAge(LocalDateTime basePoint, Integer value, AgeUnit unit) {
        long amount = value.longValue();

        return switch (unit) {
            case HOURS -> basePoint.plusHours(amount);
            case DAYS -> basePoint.plusDays(amount);
            case WEEKS -> basePoint.plusWeeks(amount);
            case MONTHS -> basePoint.plusMonths(amount);
            case YEARS -> basePoint.plusYears(amount);
        };
    }

    @Transactional(readOnly = true)
    public boolean isPatientAgeAllowed(Long departmentId, LocalDate dateOfBirth) {
        LOG.debug("Request to check patient age eligibility for departmentId={} dateOfBirth={}", departmentId, dateOfBirth);

        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new BadRequestAlertException(
                        "Department not found with id " + departmentId,
                        "department",
                        "notfound"
                ));

        if (dateOfBirth == null) {
            throw new BadRequestAlertException(
                    "dateOfBirth is required",
                    "department",
                    "dateofbirthrequired"
            );
        }

        LocalDate today = LocalDate.now();
        if (dateOfBirth.isAfter(today)) {
            throw new BadRequestAlertException(
                    "dateOfBirth cannot be in the future",
                    "department",
                    "dateofbirthinvalid"
            );
        }

        if (!Boolean.TRUE.equals(department.getAgeSpecific())) {
            return true;
        }

        boolean hasFromValue = department.getFromAge() != null;
        boolean hasFromUnit = department.getFromAgeUnit() != null;
        boolean hasToValue = department.getToAge() != null;
        boolean hasToUnit = department.getToAgeUnit() != null;

        if (hasFromValue != hasFromUnit || hasToValue != hasToUnit) {
            throw new BadRequestAlertException(
                    "Department age range is misconfigured",
                    "department",
                    "agerangeincomplete"
            );
        }

        boolean fromAllowed = true;
        if (hasFromValue) {
            LocalDate minBirthDate = subtractFromDate(today, department.getFromAge(), department.getFromAgeUnit());
            fromAllowed = !dateOfBirth.isAfter(minBirthDate);
        }

        boolean toAllowed = true;
        if (hasToValue) {
            LocalDate maxBirthDate = subtractFromDate(today, department.getToAge(), department.getToAgeUnit());
            toAllowed = !dateOfBirth.isBefore(maxBirthDate);
        }

        return fromAllowed && toAllowed;
    }

    private LocalDate subtractFromDate(LocalDate baseDate, Integer value, AgeUnit unit) {
        long amount = value.longValue();

        return switch (unit) {
            case YEARS -> baseDate.minusYears(amount);
            case MONTHS -> baseDate.minusMonths(amount);
            case WEEKS -> baseDate.minusWeeks(amount);
            case DAYS -> baseDate.minusDays(amount);
            case HOURS -> throw new BadRequestAlertException(
                    "HOURS not supported with dateOfBirth (date only)",
                    "department",
                    "invalidageunit"
            );
        };
    }

    private void validateEncounterType(Department department) {
        if (Boolean.TRUE.equals(department.getAppointable())) {
            if (department.getEncounterType() == null) {
                throw new BadRequestAlertException(
                        "encounterType",
                        "department",
                        "Encounter Type is required for appointable department"
                );
            }
        }
        validateWorkingDays(department.getWorkingDays());
    }

    private void validateParallelCapacity(Department department) {
        if (Boolean.TRUE.equals(department.getParallelCapacityEnabled()) && Boolean.TRUE.equals(department.getAppointable())) {
            if (department.getParallelCapacityValue() == null || department.getParallelCapacityValue() < 1) {
                throw new BadRequestAlertException(
                        "parallelCapacityValue must be at least 1 when parallelCapacityEnabled is true",
                        "department",
                        "parallelcapacityinvalid"
                );
            }
        }
    }

    private void validateAppointableRequirements(Department department) {
        if (Boolean.TRUE.equals(department.getAppointable())) {
            if (department.getDefaultDurationMinutes() == null || department.getDefaultDurationMinutes() <= 0) {
                throw new BadRequestAlertException(
                        "defaultDurationMinutes must be greater than 0 when appointable is true",
                        "department",
                        "defaultdurationinvalid"
                );
            }

            if (department.getDefaultBufferBeforeMinutes() == null || department.getDefaultBufferBeforeMinutes() < 0) {
                throw new BadRequestAlertException(
                        "defaultBufferBeforeMinutes must be 0 or greater when appointable is true",
                        "department",
                        "bufferbeforeinvalid"
                );
            }

            if (department.getDefaultBufferAfterMinutes() == null || department.getDefaultBufferAfterMinutes() < 0) {
                throw new BadRequestAlertException(
                        "defaultBufferAfterMinutes must be 0 or greater when appointable is true",
                        "department",
                        "bufferafterinvalid"
                );
            }

            if (department.getRequirePractitioner() == null) {
                throw new BadRequestAlertException(
                        "requirePractitioner must not be null when appointable is true",
                        "department",
                        "requirepractitionerinvalid"
                );
            }

            if (department.getRequireBilling() == null) {
                throw new BadRequestAlertException(
                        "requireBilling must not be null when appointable is true",
                        "department",
                        "requirebillinginvalid"
                );
            }

            if (department.getRequirePreAssessment() == null) {
                throw new BadRequestAlertException(
                        "requirePreAssessment must not be null when appointable is true",
                        "department",
                        "requirepreassessmentinvalid"
                );
            }
        }
    }

    private List<WorkingDayJson> normalizeWorkingDays(List<WorkingDayJson> workingDays) {
        if (workingDays == null || workingDays.isEmpty()) {
            return List.of();
        }

        return workingDays.stream()
                .map(item -> WorkingDayJson.builder()
                        .dayOfWeek(item.getDayOfWeek())
                        .isWorking(item.getIsWorking())
                        .build())
                .toList();
    }

    private void validateWorkingDays(List<WorkingDayJson> workingDays) {
        if (workingDays == null || workingDays.isEmpty()) {
            return;
        }

        Set<DayOfWeek> uniqueDays = workingDays.stream()
                .map(WorkingDayJson::getDayOfWeek)
                .collect(Collectors.toSet());

        if (uniqueDays.size() != workingDays.size()) {
            throw new BadRequestAlertException(
                    "Duplicate working day entries",
                    "departmentWorkingDay",
                    "duplicateworkingday"
            );
        }
    }

    @Transactional(readOnly = true)
    public Page<Department> findAll(Pageable pageable) {
        LOG.debug("Request to get Departments with pagination: {}", pageable);
        return departmentRepository.findAll(pageable);
    }

    /** Optional filters combined with AND, so the setup screen can search several columns at once. */
    @Transactional(readOnly = true)
    public Page<Department> findAll(
            Boolean isActive,
            Long facilityId,
            String name,
            DepartmentType type,
            Pageable pageable
    ) {
        return departmentRepository.findAll(
                DepartmentSpecifications.search(isActive, facilityId, name, type), pageable);
    }

    @Transactional(readOnly = true)
    public List<Department> findAll() {
        LOG.debug("Request to get Departments");
        return departmentRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Page<Department> findByFacilityId(Long facilityId, Pageable pageable) {
        LOG.debug("Request to get Departments by Facility with pagination facilityId={} pageable={}", facilityId, pageable);
        return departmentRepository.findByFacilityId(facilityId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Department> findByDepartmentType(DepartmentType type, Pageable pageable) {
        LOG.debug("Request to get Departments by Type with pagination type={} pageable={}", type, pageable);
        return departmentRepository.findByType(type, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Department> findActiveAppointableByDepartmentType(DepartmentType type, Pageable pageable) {
        LOG.debug("Request to get Active Appointable Departments by Type with pagination type={} pageable={}", type, pageable);
        return departmentRepository.findByAppointableTrueAndIsActiveTrueAndType(type, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Department> findByTypeAndFacilityId(DepartmentType type, Long facilityId, Pageable pageable) {
        LOG.debug("Request to get Departments by Type and Facility with pagination type={} facilityId={} pageable={}",
                type, facilityId, pageable);
        return departmentRepository.findByTypeAndFacilityId(type, facilityId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Department> findByTypeAndFacilityIdAndIsActive(DepartmentType type, Long facilityId, Pageable pageable) {
        LOG.debug("Request to get Active Departments by Type and Facility with pagination type={} facilityId={} pageable={}",
                type, facilityId, pageable);
        return departmentRepository.findByTypeAndFacilityIdAndIsActiveTrue(type, facilityId, pageable);
    }

    @Transactional(readOnly = true)
    public List<Department> findActiveByTypeAndFacility(DepartmentType type, Long facilityId) {
        LOG.debug("Request to get Active Departments by Type and Facility type={} facilityId={}",
                type, facilityId);
        return departmentRepository.findByTypeAndFacilityIdAndIsActiveTrue(type, facilityId);
    }

    @Transactional(readOnly = true)
    public Page<Department> findByDepartmentName(String name, Pageable pageable) {
        LOG.debug("Request to get Departments by Name with pagination name='{}' pageable={}", name, pageable);
        return departmentRepository.findByNameContainingIgnoreCase(name, pageable);
    }

    @Transactional(readOnly = true)
    public Optional<Department> findOne(Long id) {
        LOG.debug("Request to get Department : {}", id);
        return departmentRepository.findById(id);
    }

    public Optional<Department> toggleIsActive(Long id) {
        LOG.debug("Request to toggle Department isActive id={}", id);
        return departmentRepository.findById(id)
                .map(department -> {
                    boolean isActive = !Boolean.TRUE.equals(department.getIsActive());
                    department.setIsActive(isActive);
                    userDepartmentRepository.updateActiveByDepartmentId(department.getId(), isActive);

                    Department saved = departmentRepository.save(department);
                    clearFacilityDefaultIfNotEligible(saved);
                    return saved;
                });
    }

    @Transactional(readOnly = true)
    public List<Department> findActiveByFacilityId(Long facilityId) {
        LOG.debug("Request to get ACTIVE Departments by Facility facility_id={}", facilityId);
        return departmentRepository.findByFacilityIdAndIsActiveTrue(facilityId);
    }

    @Transactional(readOnly = true)
    public List<Department> findActiveTeleconsultationByFacilityId(Long facilityId) {
        LOG.debug("Request to get active teleconsultation Departments by Facility facility_id={}", facilityId);
        return departmentRepository.findByFacilityIdAndIsActiveTrueAndTeleconsultationEnabledTrue(facilityId);
    }

    @Transactional(readOnly = true)
    public Page<Department> findAppointableByDepartmentType(DepartmentType type, Long facilityId, Pageable pageable) {
        LOG.debug("Request to get appoitable Departments by Type with pagination type={} pageable={}", type, pageable);
        return departmentRepository.findByTypeAndAppointableTrueAndIsActiveTrueAndFacilityId(type, facilityId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Department> findAppointableDepartment(Long facilityId, Pageable pageable) {
        LOG.debug("Request to get appoitable Departments  with pagination  pageable={}", pageable);
        return departmentRepository.findByAppointableTrueAndIsActiveTrueAndFacilityId(facilityId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Department> findAppointableDepartmentByLoggedInFacility(Pageable pageable) {
        LOG.debug("Request to get appoitable Departments  with pagination  pageable={}", pageable);
        Long facilityId = getFacility();
        return departmentRepository.findByAppointableTrueAndIsActiveTrueAndFacilityId(facilityId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Department> findAppointableActiveByFacilityAndEncounterType(
            Long facilityId,
            EncounterType encounterType,
            Pageable pageable) {

        LOG.debug("Request to get appointable & active Departments by facilityId={} encounterType={} pageable={}",
                facilityId, encounterType, pageable);

        return departmentRepository
                .findByAppointableTrueAndIsActiveTrueAndFacilityIdAndEncounterType(
                        facilityId,
                        encounterType,
                        pageable
                );
    }

    @Transactional(readOnly = true)
    public List<Department> findDepartmentsLinkedToResourceType(String resourceType) {
        LOG.debug("Request to get Departments linked to resources of type={}", resourceType);

        List<Resource> resources =
                resourceRepository.findByResourceTypeAndIsActiveTrue(resourceType);

        List<Long> deptIds = resources.stream()
                .map(Resource::getResourceKey)
                .filter(Objects::nonNull)
                .map(Long::valueOf)
                .toList();

        if (deptIds.isEmpty()) {
            return List.of();
        }

        return departmentRepository.findByIdIn(deptIds);
    }

    @Transactional(readOnly = true)
    public List<Department> findDepartmentsLinkedToEmergencyResource() {
        return findDepartmentsLinkedToResourceType("EMERGENCY");
    }

    @Transactional(readOnly = true)
    public List<Department> findByIds(List<Long> ids) {
        return departmentRepository.findAllById(ids);
    }

    private Long getFacility() {

        return SecurityUtils.getCurrentUserFacility()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing mandatory claim 'tenant' in JWT."));

    }

    @Transactional(readOnly = true)
    public Page<Department> findActive(Pageable pageable) {
        LOG.debug("Request to get Active Departments pageable={}", pageable);
        return departmentRepository.findByIsActiveTrue(pageable);
    }

    @Transactional(readOnly = true)
    public List<Department> getBookableDepartmentsForLoggedInUser() {
        String login = SecurityUtils.getCurrentUserLogin()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not authenticated."));

        Long userId = userRepository.findByLogin(login)
                .map(User::getId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found: " + login));


        return userBookableDepartmentRepository
                .findAllByUser_Id(userId)
                .stream()
                .map(UserBookableDepartment::getDepartment)
                .filter(Objects::nonNull)
                .toList();
    }
}