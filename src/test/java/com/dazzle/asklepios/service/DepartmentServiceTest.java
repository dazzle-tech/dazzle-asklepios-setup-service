package com.dazzle.asklepios.service;

import com.dazzle.asklepios.domain.Department;
import com.dazzle.asklepios.domain.Facility;
import com.dazzle.asklepios.domain.enumeration.AgeUnit;
import com.dazzle.asklepios.domain.enumeration.DepartmentType;
import com.dazzle.asklepios.domain.enumeration.EncounterType;
import com.dazzle.asklepios.domain.enumeration.FacilityType;
import com.dazzle.asklepios.repository.DepartmentsRepository;
import com.dazzle.asklepios.repository.FacilityRepository;
import com.dazzle.asklepios.repository.ResourceRepository;
import com.dazzle.asklepios.repository.UserBookableDepartmentRepository;
import com.dazzle.asklepios.repository.UserDepartmentRepository;
import com.dazzle.asklepios.repository.UserRepository;
import com.dazzle.asklepios.web.rest.errors.BadRequestAlertException;
import com.dazzle.asklepios.web.rest.vm.department.DepartmentCreateVM;
import com.dazzle.asklepios.web.rest.vm.department.DepartmentUpdateVM;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DepartmentServiceTest {

    @Mock
    private DepartmentsRepository departmentRepository;

    @Mock
    private UserDepartmentRepository userDepartmentRepository;

    @Mock
    private FacilityRepository facilityRepository;

    @Mock
    private ResourceRepository resourceRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserBookableDepartmentRepository userBookableDepartmentRepository;

    @InjectMocks
    private DepartmentService departmentService;

    private Facility facility;
    private Department department;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);

        facility = Facility.builder()
                .id(1L)
                .name("Facility One")
                .isActive(true)
                .type(FacilityType.HOSPITAL)
                .code("76438")
                .build();

        department = Department.builder()
                .id(1L)
                .name("Cardiology")
                .facility(facility)
                .type(DepartmentType.OUTPATIENT_CLINIC)
                .appointable(true)
                .code("CARD01")
                .encounterType(EncounterType.CLINIC)
                .isActive(true)
                .defaultDurationMinutes(30)
                .defaultBufferBeforeMinutes(0)
                .defaultBufferAfterMinutes(0)
                .requirePractitioner(true)
                .requireBilling(false)
                .requirePreAssessment(false)
                .build();
    }

    @Test
    void testCreateDepartment_Success() {
        var vm = new DepartmentCreateVM(
                "Cardiology", facility.getId(), DepartmentType.OUTPATIENT_CLINIC,
                true, "CARD01", "123456", "email@test.com", EncounterType.CLINIC, true, "tester", true, true, false,
                false, 1, 30, 0, 0, true, false, false, false,
                true, 1, AgeUnit.DAYS, 12, AgeUnit.YEARS,
                List.of()
        );

        when(facilityRepository.findById(facility.getId())).thenReturn(Optional.of(facility));
        when(departmentRepository.save(any(Department.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Department result = departmentService.create(vm);

        assertThat(result).isNotNull();
        assertThat(result.getName()).isEqualTo("Cardiology");
        assertThat(result.getFacility()).isEqualTo(facility);
        assertThat(result.getAgeSpecific()).isTrue();
        assertThat(result.getFromAge()).isEqualTo(1);
        assertThat(result.getFromAgeUnit()).isEqualTo(AgeUnit.DAYS);
        assertThat(result.getToAge()).isEqualTo(12);
        assertThat(result.getToAgeUnit()).isEqualTo(AgeUnit.YEARS);
        assertThat(result.getTeleconsultationEnabled()).isFalse();
        verify(departmentRepository).save(any(Department.class));
    }

    @Test
    void testCreateDepartment_FacilityNotFound() {
        var vm = new DepartmentCreateVM(
                "Cardiology", 99L, DepartmentType.OUTPATIENT_CLINIC,
                true, "CARD01", "123456", "email@test.com", EncounterType.CLINIC, true, "tester", true, true, false,
                false, 1, 30, 0, 0, true, false, false, false,
                true, 1, AgeUnit.DAYS, 12, AgeUnit.YEARS,
                List.of()
        );

        when(facilityRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(BadRequestAlertException.class, () -> {
            departmentService.create(vm);
        });
    }

    @Test
    void testUpdateDepartment_Success() {
        var vm = new DepartmentUpdateVM(
                5000L, "Updated Name", facility.getId(), DepartmentType.OUTPATIENT_CLINIC,
                true, "NEW01", "111", "new@test.com", EncounterType.CLINIC, false, true, true, false,
                false, 1, 30, 0, 0, true, false, false, false,
                true, 1, AgeUnit.DAYS, 12, AgeUnit.YEARS,
                List.of()
        );

        when(facilityRepository.findById(facility.getId())).thenReturn(Optional.of(facility));
        when(departmentRepository.findById(department.getId())).thenReturn(Optional.of(department));
        when(departmentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Optional<Department> updated = departmentService.update(department.getId(), vm);

        assertThat(updated).isPresent();
        assertThat(updated.get().getName()).isEqualTo("Updated Name");
        assertThat(updated.get().getAgeSpecific()).isTrue();
        assertThat(updated.get().getFromAge()).isEqualTo(1);
        assertThat(updated.get().getToAge()).isEqualTo(12);
    }

    @Test
    void testCreateDepartment_AgeSpecificRangeInvalidAcrossUnits() {
        var vm = new DepartmentCreateVM(
                "Cardiology", facility.getId(), DepartmentType.OUTPATIENT_CLINIC,
                true, "CARD01", "123456", "email@test.com", EncounterType.CLINIC, true, "tester", true, true, false,
                false, 1, 30, 0, 0, true, false, false, false,
                true, 12, AgeUnit.YEARS, 1, AgeUnit.DAYS,
                List.of()
        );

        when(facilityRepository.findById(facility.getId())).thenReturn(Optional.of(facility));

        assertThrows(BadRequestAlertException.class, () -> departmentService.create(vm));
        verify(departmentRepository, never()).save(any(Department.class));
    }

    @Test
    void testCreateDepartment_AgeSpecific_FromOnly_IsAllowed() {
        var vm = new DepartmentCreateVM(
                "Cardiology", facility.getId(), DepartmentType.OUTPATIENT_CLINIC,
                true, "CARD01", "123456", "email@test.com", EncounterType.CLINIC, true, "tester", true, true, false,
                false, 1, 30, 0, 0, true, false, false, false,
                true, 1, AgeUnit.DAYS, null, null,
                List.of()
        );

        when(facilityRepository.findById(facility.getId())).thenReturn(Optional.of(facility));
        when(departmentRepository.save(any(Department.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Department result = departmentService.create(vm);

        assertThat(result.getAgeSpecific()).isTrue();
        assertThat(result.getFromAge()).isEqualTo(1);
        assertThat(result.getFromAgeUnit()).isEqualTo(AgeUnit.DAYS);
        assertThat(result.getToAge()).isNull();
        assertThat(result.getToAgeUnit()).isNull();
    }

    @Test
    void testCreateDepartment_AgeSpecific_ToOnly_IsAllowed() {
        var vm = new DepartmentCreateVM(
                "Cardiology", facility.getId(), DepartmentType.OUTPATIENT_CLINIC,
                true, "CARD01", "123456", "email@test.com", EncounterType.CLINIC, true, "tester", true, true, false,
                false, 1, 30, 0, 0, true, false, false, false,
                true, null, null, 12, AgeUnit.YEARS,
                List.of()
        );

        when(facilityRepository.findById(facility.getId())).thenReturn(Optional.of(facility));
        when(departmentRepository.save(any(Department.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Department result = departmentService.create(vm);

        assertThat(result.getAgeSpecific()).isTrue();
        assertThat(result.getFromAge()).isNull();
        assertThat(result.getFromAgeUnit()).isNull();
        assertThat(result.getToAge()).isEqualTo(12);
        assertThat(result.getToAgeUnit()).isEqualTo(AgeUnit.YEARS);
    }

    @Test
    void testCreateDepartment_AgeSpecific_IncompleteFromPair_IsInvalid() {
        var vm = new DepartmentCreateVM(
                "Cardiology", facility.getId(), DepartmentType.OUTPATIENT_CLINIC,
                true, "CARD01", "123456", "email@test.com", EncounterType.CLINIC, true, "tester", true, true, false,
                false, 1, 30, 0, 0, true, false, false, false,
                true, 1, null, null, null,
                List.of()
        );

        when(facilityRepository.findById(facility.getId())).thenReturn(Optional.of(facility));

        assertThrows(BadRequestAlertException.class, () -> departmentService.create(vm));
        verify(departmentRepository, never()).save(any(Department.class));
    }

    @Test
    void testUpdateDepartment_DisablingAgeSpecificClearsRange() {
        department.setAgeSpecific(true);
        department.setFromAge(1);
        department.setFromAgeUnit(AgeUnit.DAYS);
        department.setToAge(12);
        department.setToAgeUnit(AgeUnit.YEARS);

        var vm = new DepartmentUpdateVM(
                department.getId(), "Updated Name", facility.getId(), DepartmentType.OUTPATIENT_CLINIC,
                true, "NEW01", "111", "new@test.com", EncounterType.CLINIC, false, true, true, false,
                false, 1, 30, 0, 0, true, false, false, false,
                false, null, null, null, null,
                List.of()
        );

        when(facilityRepository.findById(facility.getId())).thenReturn(Optional.of(facility));
        when(departmentRepository.findById(department.getId())).thenReturn(Optional.of(department));
        when(departmentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Optional<Department> updated = departmentService.update(department.getId(), vm);

        assertThat(updated).isPresent();
        assertThat(updated.get().getAgeSpecific()).isFalse();
        assertThat(updated.get().getFromAge()).isNull();
        assertThat(updated.get().getFromAgeUnit()).isNull();
        assertThat(updated.get().getToAge()).isNull();
        assertThat(updated.get().getToAgeUnit()).isNull();
    }

    @Test
    void testIsPatientAgeAllowed_AgeSpecificDisabled_ReturnsTrue() {
        department.setAgeSpecific(false);
        when(departmentRepository.findById(department.getId())).thenReturn(Optional.of(department));

        boolean allowed = departmentService.isPatientAgeAllowed(department.getId(), LocalDate.now().minusYears(90));

        assertThat(allowed).isTrue();
    }

    @Test
    void testIsPatientAgeAllowed_AgeSpecificEnabledWithinRange_ReturnsTrue() {
        department.setAgeSpecific(true);
        department.setFromAge(1);
        department.setFromAgeUnit(AgeUnit.DAYS);
        department.setToAge(12);
        department.setToAgeUnit(AgeUnit.YEARS);
        when(departmentRepository.findById(department.getId())).thenReturn(Optional.of(department));

        boolean allowed = departmentService.isPatientAgeAllowed(department.getId(), LocalDate.now().minusYears(10));

        assertThat(allowed).isTrue();
    }

    @Test
    void testIsPatientAgeAllowed_AgeSpecificEnabledOutOfRange_ReturnsFalse() {
        department.setAgeSpecific(true);
        department.setFromAge(1);
        department.setFromAgeUnit(AgeUnit.DAYS);
        department.setToAge(12);
        department.setToAgeUnit(AgeUnit.YEARS);
        when(departmentRepository.findById(department.getId())).thenReturn(Optional.of(department));

        boolean allowed = departmentService.isPatientAgeAllowed(department.getId(), LocalDate.now().minusYears(20));

        assertThat(allowed).isFalse();
    }

    @Test
    void testToggleIsActive() {
        Facility linkedFacility = Facility.builder()
                .id(2L)
                .name("Facility Two")
                .isActive(true)
                .type(FacilityType.HOSPITAL)
                .code("76439")
                .defaultTeleConsultationDepartment(department)
                .build();
        when(departmentRepository.findById(department.getId())).thenReturn(Optional.of(department));
        when(departmentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(facilityRepository.findByDefaultTeleConsultationDepartment_Id(department.getId()))
                .thenReturn(List.of(linkedFacility));

        Optional<Department> toggled = departmentService.toggleIsActive(department.getId());

        assertThat(toggled).isPresent();
        assertThat(toggled.get().getIsActive()).isFalse();
        assertThat(linkedFacility.getDefaultTeleConsultationDepartment()).isNull();
        verify(userDepartmentRepository).updateActiveByDepartmentId(department.getId(),false);
        verify(facilityRepository).saveAll(List.of(linkedFacility));
    }

    @Test
    void testFindAll_Paginated_MapsToVM() {
        var pageable = PageRequest.of(0, 10);
        Page<Department> page = new PageImpl<>(List.of(department), pageable, 1);

        when(departmentRepository.findAll(pageable)).thenReturn(page);

        Page<Department> result = departmentService.findAll(pageable);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getName()).isEqualTo("Cardiology");
        assertThat(result.getContent().get(0).getCode()).isEqualTo("CARD01");
        verify(departmentRepository).findAll(pageable);
    }

    @Test
    void testFindByFacilityId_Paginated() {
        var pageable = PageRequest.of(0, 5);
        Page<Department> page = new PageImpl<>(List.of(department), pageable, 1);

        when(departmentRepository.findByFacilityId(facility.getId(), pageable)).thenReturn(page);

        Page<Department> result = departmentService.findByFacilityId(facility.getId(), pageable);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).getName()).isEqualTo("Cardiology");
        verify(departmentRepository).findByFacilityId(facility.getId(), pageable);
    }

    @Test
    void testFindByDepartmentType_Paginated() {
        var pageable = PageRequest.of(0, 5);
        Page<Department> page = new PageImpl<>(List.of(department), pageable, 1);

        when(departmentRepository.findByType(DepartmentType.OUTPATIENT_CLINIC, pageable))
                .thenReturn(page);

        Page<Department> result = departmentService.findByDepartmentType(DepartmentType.OUTPATIENT_CLINIC, pageable);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).getName()).isEqualTo("Cardiology");
        verify(departmentRepository).findByType(DepartmentType.OUTPATIENT_CLINIC, pageable);
    }

    @Test
    void testFindByDepartmentName_Paginated() {
        var pageable = PageRequest.of(0, 5);
        Page<Department> page = new PageImpl<>(List.of(department), pageable, 1);

        when(departmentRepository.findByNameContainingIgnoreCase("Card", pageable))
                .thenReturn(page);

        Page<Department> result = departmentService.findByDepartmentName("Card", pageable);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).getName()).isEqualTo("Cardiology");
        verify(departmentRepository).findByNameContainingIgnoreCase("Card", pageable);
    }

    @Test
    void testFindOne_Found() {
        when(departmentRepository.findById(department.getId())).thenReturn(Optional.of(department));

        Optional<Department> result = departmentService.findOne(department.getId());

        assertThat(result).isPresent();
        assertThat(result.get()).isEqualTo(department);
        verify(departmentRepository).findById(department.getId());
    }

    @Test
    void testFindOne_NotFound() {
        when(departmentRepository.findById(99L)).thenReturn(Optional.empty());

        Optional<Department> result = departmentService.findOne(99L);

        assertThat(result).isEmpty();
        verify(departmentRepository).findById(99L);
    }
}
