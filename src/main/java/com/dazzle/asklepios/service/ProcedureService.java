package com.dazzle.asklepios.service;

import com.dazzle.asklepios.domain.Facility;
import com.dazzle.asklepios.domain.Procedure;
import com.dazzle.asklepios.domain.enumeration.ProcedureCategory;
import com.dazzle.asklepios.domain.enumeration.ToothSurface;
import com.dazzle.asklepios.repository.ProcedureRepository;
import com.dazzle.asklepios.repository.ProcedureSpecifications;
import com.dazzle.asklepios.web.rest.errors.BadRequestAlertException;
import com.dazzle.asklepios.web.rest.errors.NotFoundAlertException;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static org.apache.commons.lang3.exception.ExceptionUtils.getRootCause;

@Service
@Transactional
public class ProcedureService {

    private static final Logger LOG = LoggerFactory.getLogger(ProcedureService.class);

    private final ProcedureRepository procedureRepository;
    private final ProcedureItemsService procedureItemsService;
    private final EntityManager em;
    private final PriceListCatalogSyncService priceListCatalogSyncService;

    public ProcedureService(
            ProcedureRepository procedureRepository,
            ProcedureItemsService procedureItemsService,
            EntityManager em,
            PriceListCatalogSyncService priceListCatalogSyncService
    ) {
        this.procedureRepository = procedureRepository;
        this.procedureItemsService = procedureItemsService;
        this.em = em;
        this.priceListCatalogSyncService = priceListCatalogSyncService;
    }

    public Procedure create(Long facilityId, Procedure incoming) {
        LOG.info("[CREATE] Request to create Procedure for facilityId={} payload={}", facilityId, incoming);

        if (facilityId == null) {
            throw new BadRequestAlertException("Facility id is required", "procedure", "facility.required");
        }
        if (incoming == null) {
            throw new BadRequestAlertException("Procedure payload is required", "procedure", "payload.required");
        }

        Procedure entity = Procedure.builder()
                .name(incoming.getName())
                .code(incoming.getCode())
                .categoryType(incoming.getCategoryType())
                .isAppointable(Boolean.TRUE.equals(incoming.getIsAppointable()))
                .indications(incoming.getIndications())
                .contraindications(incoming.getContraindications())
                .preparationInstructions(incoming.getPreparationInstructions())
                .recoveryNotes(incoming.getRecoveryNotes())
                .relatedSurfaces(normalizeRelatedSurfaces(incoming.getRelatedSurfaces()))
                .appliesToAllTeeth(appliesToAllTeeth(incoming.getCategoryType(), incoming.getAppliesToAllTeeth()))
                .isActive(Boolean.TRUE.equals(incoming.getIsActive()))
                .facility(refFacility(facilityId))
                .currency(incoming.getCurrency())
                .price(incoming.getPrice())
                .build();

        try {
            Procedure saved = procedureRepository.saveAndFlush(entity);
            LOG.info("Successfully created procedure id={} name='{}' for facilityId={}", saved.getId(), saved.getName(), facilityId);
            return saved;
        } catch (DataIntegrityViolationException | JpaSystemException ex) {
            Throwable root = getRootCause(ex);
            String message = (root != null ? root.getMessage() : ex.getMessage());
            String msgLower = message != null ? message.toLowerCase() : "";

            LOG.error("Database constraint violation while creating procedure: {}", message, ex);

            if (msgLower.contains("uk_procedure_facility_name_code_categorytype")
                    || msgLower.contains("unique constraint")
                    || msgLower.contains("duplicate key")
                    || msgLower.contains("duplicate entry")) {
                throw new BadRequestAlertException(
                        "A procedure with the same name, code, and category already exists in this facility.",
                        "procedure",
                        "unique.facility.name_code_category"
                );
            }
            throw new BadRequestAlertException(
                    "Database constraint violated while creating procedure (check facility, unique fields, or required values).",
                    "procedure",
                    "db.constraint"
            );
        }
    }

    /** Only a dental procedure can be for all teeth; a procedure of any other category never is. */
    private static boolean appliesToAllTeeth(ProcedureCategory categoryType, Boolean appliesToAllTeeth) {
        return categoryType == ProcedureCategory.DENTAL_PROCEDURE && Boolean.TRUE.equals(appliesToAllTeeth);
    }

    private List<String> normalizeRelatedSurfaces(List<String> relatedSurfaces) {
        if (relatedSurfaces == null) {
            return null;
        }
        List<String> normalized = relatedSurfaces.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .distinct()
                .toList();
        for (String surface : normalized) {
            try {
                ToothSurface.valueOf(surface);
            } catch (IllegalArgumentException ex) {
                throw new BadRequestAlertException(
                        "Unknown surface: " + surface,
                        "procedure",
                        "relatedSurfaces.invalid"
                );
            }
        }
        return normalized;
    }

    public Optional<Procedure> update(Long id, Long facilityId, Procedure incoming) {
        LOG.info("[UPDATE] Request to update Procedure id={} facilityId={} payload={}", id, facilityId, incoming);

        if (incoming == null) {
            throw new BadRequestAlertException("Procedure payload is required", "procedure", "payload.required");
        }

        Procedure existing = procedureRepository.findById(id)
                .orElseThrow(() -> new NotFoundAlertException("Procedure not found with id " + id, "procedure", "notfound"));

        if (facilityId != null && (existing.getFacility() == null || !facilityId.equals(existing.getFacility().getId()))) {
            throw new BadRequestAlertException("Procedure does not belong to the given facility.", "procedure", "facility.mismatch");
        }

        existing.setName(incoming.getName());
        existing.setCode(incoming.getCode());
        existing.setCategoryType(incoming.getCategoryType());
        existing.setIsAppointable(incoming.getIsAppointable());
        existing.setIndications(incoming.getIndications());
        existing.setContraindications(incoming.getContraindications());
        existing.setPreparationInstructions(incoming.getPreparationInstructions());
        existing.setRecoveryNotes(incoming.getRecoveryNotes());
        // Omitted (null) keeps the configured surfaces; an empty list clears them.
        if (incoming.getRelatedSurfaces() != null) {
            existing.setRelatedSurfaces(normalizeRelatedSurfaces(incoming.getRelatedSurfaces()));
        }
        // Omitted (null) keeps the configured tooth scope; it is cleared when the procedure is no longer dental.
        existing.setAppliesToAllTeeth(appliesToAllTeeth(
                incoming.getCategoryType(),
                incoming.getAppliesToAllTeeth() != null ? incoming.getAppliesToAllTeeth() : existing.getAppliesToAllTeeth()
        ));
        existing.setIsActive(incoming.getIsActive());
        existing.setFacility(refFacility(facilityId));
        existing.setCurrency(incoming.getCurrency());
        existing.setPrice(incoming.getPrice());
        existing.setBillingRule(incoming.getBillingRule());

        try {
            Procedure updated = procedureRepository.saveAndFlush(existing);
            if (!Boolean.TRUE.equals(updated.getIsActive())) {
                priceListCatalogSyncService.deactivateCatalogItem(
                        com.dazzle.asklepios.domain.enumeration.PriceListItemType.PROCEDURE,
                        updated.getId()
                );
            }
            LOG.info("Successfully updated procedure id={} (name='{}')", updated.getId(), updated.getName());
            return Optional.of(updated);
        } catch (DataIntegrityViolationException | JpaSystemException ex) {
            Throwable root = getRootCause(ex);
            String message = (root != null ? root.getMessage() : ex.getMessage());
            String msgLower = message != null ? message.toLowerCase() : "";

            LOG.error("Database constraint violation while updating procedure: {}", message, ex);

            if (msgLower.contains("uk_procedure_facility_name_code_categorytype")
                    || msgLower.contains("unique constraint")
                    || msgLower.contains("duplicate key")
                    || msgLower.contains("duplicate entry")) {
                throw new BadRequestAlertException(
                        "A procedure with the same name, code, and category already exists in this facility.",
                        "procedure",
                        "unique.facility.name_code_category"
                );
            }
            throw new BadRequestAlertException(
                    "Database constraint violated while updating procedure (check facility, unique fields, or required values).",
                    "procedure",
                    "db.constraint"
            );
        }
    }

    @Transactional(readOnly = true)
    public List<Procedure> findAll() {
        LOG.debug("Fetching all Procedures (no facility filter)");
        return procedureRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Page<Procedure> findAll(Boolean isActive, Pageable pageable) {
        return findAll(isActive, null, null, null, null, pageable);
    }

    /** Optional filters combined with AND, so the setup screen can search several columns at once. */
    @Transactional(readOnly = true)
    public Page<Procedure> findAll(
            Boolean isActive,
            Long facilityId,
            ProcedureCategory categoryType,
            String name,
            String code,
            Pageable pageable
    ) {
        LOG.debug(
                "Fetching paged Procedures isActive={} facilityId={} categoryType={} name={} code={} pageable={}",
                isActive, facilityId, categoryType, name, code, pageable
        );
        return procedureRepository.findAll(
                ProcedureSpecifications.search(isActive, facilityId, categoryType, name, code),
                pageable
        );
    }

    @Transactional(readOnly = true)
    public Page<Procedure> findByCategory(ProcedureCategory categoryType, Boolean isActive, Pageable pageable) {
        LOG.debug("Fetching Procedures by categoryType={}", categoryType);
        return isActive == null
                ? procedureRepository.findByCategoryType(categoryType, pageable)
                : procedureRepository.findByCategoryTypeAndIsActive(categoryType, isActive, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Procedure> findByCodeContainingIgnoreCase(String code, Boolean isActive, Pageable pageable) {
        LOG.debug("Fetching Procedures by code='{}'", code);
        return isActive == null
                ? procedureRepository.findByCodeContainingIgnoreCase(code, pageable)
                : procedureRepository.findByCodeContainingIgnoreCaseAndIsActive(code, isActive, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Procedure> findByNameContainingIgnoreCase(String name, Boolean isActive, Pageable pageable) {
        LOG.debug("Fetching Procedures by name='{}'", name);
        return isActive == null
                ? procedureRepository.findByNameContainingIgnoreCase(name, pageable)
                : procedureRepository.findByNameContainingIgnoreCaseAndIsActive(name, isActive, pageable);
    }

    public Optional<Procedure> toggleIsActive(Long id) {
        LOG.info("Toggling isActive for Procedure id={}", id);
        return procedureRepository.findById(id)
                .map(entity -> {
                    entity.setIsActive(!Boolean.TRUE.equals(entity.getIsActive()));
                    entity.setLastModifiedDate(Instant.now());
                    Procedure saved = procedureRepository.save(entity);
                    if (!Boolean.TRUE.equals(saved.getIsActive())) {
                        priceListCatalogSyncService.deactivateCatalogItem(
                                com.dazzle.asklepios.domain.enumeration.PriceListItemType.PROCEDURE,
                                saved.getId()
                        );
                    }
                    LOG.info("Procedure id={} active status changed to {}", id, saved.getIsActive());
                    return saved;
                });
    }
    @Transactional(readOnly = true)
    public Page<Procedure> findByFacility(Long facilityId, Pageable pageable) {
        LOG.debug("Fetching Procedures by facilityId={} pageable={}", facilityId, pageable);
        if (facilityId == null) {
            throw new BadRequestAlertException("Facility id is required", "procedure", "facility.required");
        }
        return procedureRepository.findByFacility_Id(facilityId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Procedure> findActiveByFacility(Long facilityId, Pageable pageable) {

        LOG.debug("Fetching ACTIVE Procedures by facilityId={} pageable={}", facilityId, pageable);

        return procedureRepository.findByFacility_IdAndIsActiveTrue(facilityId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Procedure> findByFacilityAndOptionalCategory(Long facilityId, ProcedureCategory category, Boolean isActive, Pageable pageable) {
        if (facilityId == null) {
            throw new BadRequestAlertException("Facility id is required", "procedure", "facility.required");
        }

        if (category != null) {
            return isActive == null
                    ? procedureRepository.findByFacility_IdAndCategoryType(facilityId, category, pageable)
                    : procedureRepository.findByFacility_IdAndCategoryTypeAndIsActive(facilityId, category, isActive, pageable);
        }

        return isActive == null
                ? procedureRepository.findByFacility_Id(facilityId, pageable)
                : procedureRepository.findByFacility_IdAndIsActive(facilityId, isActive, pageable);
    }

    @Transactional(readOnly = true)
    public Optional<Procedure> findOne(Long id) {
        LOG.debug("Fetching single Procedure by id={}", id);
        return procedureRepository.findById(id);
    }


    @Transactional(readOnly = true)
    public Page<Procedure> findActiveByFacilityAndOptionalCategory(Long facilityId, ProcedureCategory category, Pageable pageable) {
        LOG.debug("Fetching ACTIVE Procedures by facilityId={} category={} pageable={}", facilityId, category, pageable);

        if (facilityId == null) {
            throw new BadRequestAlertException("Facility id is required", "procedure", "facility.required");
        }

        if (category != null) {
            return procedureRepository.findByFacility_IdAndIsActiveTrueAndCategoryType(facilityId, category, pageable);
        }

        return procedureRepository.findByFacility_IdAndIsActiveTrue(facilityId, pageable);
    }

    public Page<Procedure> findActiveAppointable(Pageable pageable) {
        LOG.debug("Fetching Active Appointable Procedures pageable={}", pageable);
        return procedureRepository.findByIsActiveTrueAndIsAppointableTrue(pageable);
    }

    @Transactional(readOnly = true)
    public Page<Procedure> searchActiveByFacilityAndCategory(
            Long facilityId,
            ProcedureCategory category,
            String name,
            Pageable pageable
    ) {
        LOG.debug(
                "Searching ACTIVE Procedures by facilityId={} category={} name={} pageable={}",
                facilityId,
                category,
                name,
                pageable
        );

        if (facilityId == null) {
            throw new BadRequestAlertException(
                    "Facility id is required",
                    "procedure",
                    "facility.required"
            );
        }

        if (category == null) {
            throw new BadRequestAlertException(
                    "Procedure category is required",
                    "procedure",
                    "category.required"
            );
        }

        if (name == null || name.trim().isEmpty()) {
            return procedureRepository
                    .findByFacility_IdAndIsActiveTrueAndCategoryType(
                            facilityId,
                            category,
                            pageable
                    );
        }

        return procedureRepository
                .findByFacility_IdAndIsActiveTrueAndCategoryTypeAndNameContainingIgnoreCase(
                        facilityId,
                        category,
                        name.trim(),
                        pageable
                );
    }


    @Transactional(readOnly = true)
    public List<Procedure> findByIds(List<Long> ids) {
        LOG.debug("[GET PROCEDURES BY IDS] ids={}", ids);

        List<Procedure> results = procedureRepository.findAllById(ids);

        if (results.isEmpty()) {
            throw new NotFoundAlertException(
                    "No procedures found for given ids",
                    "procedure",
                    "notfound"
            );
        }

        return results;
    }



    /**
     * Active procedures linked to a department (and specialty when given).
     * These are the default procedures of a visit opened in that department.
     */
    @Transactional(readOnly = true)
    public Page<Procedure> findProceduresByDepartment(Long departmentId, String specialty, Pageable pageable) {
        LOG.debug("[GET PROCEDURES BY DEPARTMENT] departmentId={} specialty={} pageable={}",
                departmentId, specialty, pageable);

        List<Long> procedureIds = procedureItemsService.findLinkedProcedureIds(departmentId, specialty);
        if (procedureIds.isEmpty()) {
            return Page.empty(pageable);
        }

        return procedureRepository.findByIdInAndIsActiveTrue(procedureIds, pageable);
    }

    private Facility refFacility(Long facilityId) {
        return em.getReference(Facility.class, facilityId);
    }
}
