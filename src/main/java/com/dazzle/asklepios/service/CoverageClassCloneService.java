package com.dazzle.asklepios.service;

import com.dazzle.asklepios.domain.CoverageClass;
import com.dazzle.asklepios.domain.CoverageCopayment;
import com.dazzle.asklepios.domain.CoverageDiscount;
import com.dazzle.asklepios.domain.CoverageExclusion;
import com.dazzle.asklepios.domain.CoveragePreApproval;
import com.dazzle.asklepios.domain.CoveragePreApprovalItem;
import com.dazzle.asklepios.domain.CoverageTerm;
import com.dazzle.asklepios.domain.CoverageTermExclusion;
import com.dazzle.asklepios.domain.CoverageTermItem;
import com.dazzle.asklepios.domain.enumeration.CoverageClassCloneSection;
import com.dazzle.asklepios.repository.CoverageCopaymentRepository;
import com.dazzle.asklepios.repository.CoverageDiscountRepository;
import com.dazzle.asklepios.repository.CoverageExclusionRepository;
import com.dazzle.asklepios.repository.CoveragePreApprovalItemRepository;
import com.dazzle.asklepios.repository.CoveragePreApprovalRepository;
import com.dazzle.asklepios.repository.CoverageTermExclusionRepository;
import com.dazzle.asklepios.repository.CoverageTermItemRepository;
import com.dazzle.asklepios.repository.CoverageTermRepository;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageClassCloneVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageClassResponseVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageClassSaveVM;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Copies a coverage class into a new class of the same contract, with the rule tabs the user picks
 * (co-payment, coverages, coverage limit, cash limit, discount, exclusions, pre-approval) and their
 * details: limit readings and exclusions, and pre-approval items. Only active rules are copied;
 * a contract clone can also pick single rules of a tab.
 */
@Service
@Transactional
public class CoverageClassCloneService {

    private static final Logger LOG = LoggerFactory.getLogger(CoverageClassCloneService.class);

    private final CoverageClassService coverageClassService;
    private final CoverageCopaymentRepository copaymentRepository;
    private final CoverageTermRepository termRepository;
    private final CoverageTermItemRepository termItemRepository;
    private final CoverageTermExclusionRepository termExclusionRepository;
    private final CoverageDiscountRepository discountRepository;
    private final CoverageExclusionRepository exclusionRepository;
    private final CoveragePreApprovalRepository preApprovalRepository;
    private final CoveragePreApprovalItemRepository preApprovalItemRepository;

    public CoverageClassCloneService(
            CoverageClassService coverageClassService,
            CoverageCopaymentRepository copaymentRepository,
            CoverageTermRepository termRepository,
            CoverageTermItemRepository termItemRepository,
            CoverageTermExclusionRepository termExclusionRepository,
            CoverageDiscountRepository discountRepository,
            CoverageExclusionRepository exclusionRepository,
            CoveragePreApprovalRepository preApprovalRepository,
            CoveragePreApprovalItemRepository preApprovalItemRepository
    ) {
        this.coverageClassService = coverageClassService;
        this.copaymentRepository = copaymentRepository;
        this.termRepository = termRepository;
        this.termItemRepository = termItemRepository;
        this.termExclusionRepository = termExclusionRepository;
        this.discountRepository = discountRepository;
        this.exclusionRepository = exclusionRepository;
        this.preApprovalRepository = preApprovalRepository;
        this.preApprovalItemRepository = preApprovalItemRepository;
    }

    public CoverageClassResponseVM cloneClass(Long sourceClassId, CoverageClassCloneVM vm) {
        LOG.debug("Clone coverage class sourceId={} payload={}", sourceClassId, vm);
        CoverageClass source = coverageClassService.getEntity(sourceClassId);
        return copyClass(
                source,
                source.getCoverageContract().getId(),
                vm.name(),
                vm.sections(),
                Boolean.TRUE.equals(vm.copyPolicyLink()),
                false
        );
    }

    /**
     * Copies a class into the given contract (the same contract or another one) under the given
     * name, with the chosen rule tabs. Used by class clone (never default, the source keeps that role)
     * and by contract clone (keeps the default class).
     */
    public CoverageClassResponseVM copyClass(
            CoverageClass source,
            Long targetContractId,
            String name,
            Set<CoverageClassCloneSection> sections,
            boolean copyPolicyLink,
            boolean isDefault
    ) {
        Map<CoverageClassCloneSection, Set<Long>> everyRule = new EnumMap<>(CoverageClassCloneSection.class);
        if (sections != null) {
            sections.forEach(section -> everyRule.put(section, null));
        }
        return copyClass(source, targetContractId, name, everyRule, copyPolicyLink, isDefault);
    }

    /**
     * Same as above, with the rules to copy for each tab: a null rule set copies every active rule
     * of the tab. Ids that are not active rules of the source class and tab are ignored.
     */
    public CoverageClassResponseVM copyClass(
            CoverageClass source,
            Long targetContractId,
            String name,
            Map<CoverageClassCloneSection, Set<Long>> sections,
            boolean copyPolicyLink,
            boolean isDefault
    ) {
        Long targetId = coverageClassService
                .create(new CoverageClassSaveVM(targetContractId, name, true, isDefault))
                .id();

        if (copyPolicyLink && source.getInsuranceCompanyPolicy() != null) {
            coverageClassService.linkPolicy(targetId, source.getInsuranceCompanyPolicy().getId());
        }

        CoverageClass target = coverageClassService.getEntity(targetId);
        for (CoverageClassCloneSection section : CoverageClassCloneSection.values()) {
            if (sections.containsKey(section)) {
                copySection(section, sections.get(section), source, target);
            }
        }

        LOG.info(
                "[COVERAGE_CLASS_CLONE] sourceId={} targetId={} targetContractId={} sections={}",
                source.getId(),
                targetId,
                targetContractId,
                sections
        );
        return coverageClassService.get(targetId);
    }

    private void copySection(
            CoverageClassCloneSection section,
            Set<Long> ruleIds,
            CoverageClass source,
            CoverageClass target
    ) {
        switch (section) {
            case CO_PAYMENT -> copyCopayments(ruleIds, source, target);
            case COVERAGE, COVERAGE_LIMIT, CASH_LIMIT -> copyTerms(section, ruleIds, source, target);
            case DISCOUNT -> copyDiscounts(ruleIds, source, target);
            case EXCLUSION -> copyExclusions(ruleIds, source, target);
            case PRE_APPROVAL -> copyPreApprovals(ruleIds, source, target);
        }
    }

    /** A null rule set picks every rule of the tab. */
    private static boolean isPicked(Set<Long> ruleIds, Long ruleId) {
        return ruleIds == null || ruleIds.contains(ruleId);
    }

    private void copyCopayments(Set<Long> ruleIds, CoverageClass source, CoverageClass target) {
        copaymentRepository.saveAll(
                copaymentRepository.findByCoverageClass_IdAndIsActiveTrueOrderByLastModifiedDateDesc(source.getId())
                        .stream()
                        .filter(copayment -> isPicked(ruleIds, copayment.getId()))
                        .map(copayment -> CoverageCopayment.builder()
                                .coverageClass(target)
                                .facilityId(copayment.getFacilityId())
                                .allDepartments(copayment.getAllDepartments())
                                .departmentId(copayment.getDepartmentId())
                                .encounterType(copayment.getEncounterType())
                                .valueType(copayment.getValueType())
                                .valueAmount(copayment.getValueAmount())
                                .isActive(true)
                                .build())
                        .toList()
        );
    }

    private void copyTerms(
            CoverageClassCloneSection section,
            Set<Long> ruleIds,
            CoverageClass source,
            CoverageClass target
    ) {
        for (CoverageTerm term : termRepository.findByCoverageClass_IdAndTermTypeAndIsActiveTrue(source.getId(), section.termType())) {
            if (!isPicked(ruleIds, term.getId())) {
                continue;
            }
            CoverageTerm copy = termRepository.save(CoverageTerm.builder()
                    .coverageClass(target)
                    .termType(term.getTermType())
                    .diagnosisScope(term.getDiagnosisScope())
                    .diagnosisId(term.getDiagnosisId())
                    .diagnosisIds(copyOf(term.getDiagnosisIds()))
                    .facilityId(term.getFacilityId())
                    .allDepartments(term.getAllDepartments())
                    .departmentId(term.getDepartmentId())
                    .encounterType(term.getEncounterType())
                    .periodBasis(term.getPeriodBasis())
                    .coverageBasis(term.getCoverageBasis())
                    .valueType(term.getValueType())
                    .limitValue(term.getLimitValue())
                    .isActive(true)
                    .build());
            copyTermItems(term, copy);
            copyTermExclusions(term, copy);
        }
    }

    private void copyTermItems(CoverageTerm source, CoverageTerm target) {
        termItemRepository.saveAll(
                termItemRepository.findByCoverageTerm_IdAndIsActiveTrue(source.getId())
                        .stream()
                        .map(item -> CoverageTermItem.builder()
                                .coverageTerm(target)
                                .categoryScope(item.getCategoryScope())
                                .billingItemType(item.getBillingItemType())
                                .serviceId(item.getServiceId())
                                .subcategoryKey(item.getSubcategoryKey())
                                .itemName(item.getItemName())
                                .valueType(item.getValueType())
                                .limitValue(item.getLimitValue())
                                .isActive(true)
                                .build())
                        .toList()
        );
    }

    private void copyTermExclusions(CoverageTerm source, CoverageTerm target) {
        termExclusionRepository.saveAll(
                termExclusionRepository.findByCoverageTerm_IdAndIsActiveTrue(source.getId())
                        .stream()
                        .map(exclusion -> CoverageTermExclusion.builder()
                                .coverageTerm(target)
                                .categoryScope(exclusion.getCategoryScope())
                                .billingItemType(exclusion.getBillingItemType())
                                .subcategoryKey(exclusion.getSubcategoryKey())
                                .serviceId(exclusion.getServiceId())
                                .itemName(exclusion.getItemName())
                                .isActive(true)
                                .build())
                        .toList()
        );
    }

    private void copyDiscounts(Set<Long> ruleIds, CoverageClass source, CoverageClass target) {
        discountRepository.saveAll(
                discountRepository.findByCoverageClass_IdAndIsActiveTrue(source.getId())
                        .stream()
                        .filter(discount -> isPicked(ruleIds, discount.getId()))
                        .map(discount -> CoverageDiscount.builder()
                                .coverageClass(target)
                                .targetType(discount.getTargetType())
                                .billingItemType(discount.getBillingItemType())
                                .serviceId(discount.getServiceId())
                                .subcategoryKey(discount.getSubcategoryKey())
                                .itemName(discount.getItemName())
                                .encounterType(discount.getEncounterType())
                                .discountType(discount.getDiscountType())
                                .discountValue(discount.getDiscountValue())
                                .isActive(true)
                                .build())
                        .toList()
        );
    }

    private void copyExclusions(Set<Long> ruleIds, CoverageClass source, CoverageClass target) {
        exclusionRepository.saveAll(
                exclusionRepository.findByCoverageClass_IdAndIsActiveTrue(source.getId())
                        .stream()
                        .filter(exclusion -> isPicked(ruleIds, exclusion.getId()))
                        .map(exclusion -> CoverageExclusion.builder()
                                .coverageClass(target)
                                .exclusionType(exclusion.getExclusionType())
                                .billingItemType(exclusion.getBillingItemType())
                                .serviceId(exclusion.getServiceId())
                                .itemName(exclusion.getItemName())
                                .allDiagnoses(exclusion.getAllDiagnoses())
                                .diagnosisId(exclusion.getDiagnosisId())
                                .diagnosisIds(copyOf(exclusion.getDiagnosisIds()))
                                .encounterType(exclusion.getEncounterType())
                                .excludedResult(exclusion.getExcludedResult())
                                .isActive(true)
                                .build())
                        .toList()
        );
    }

    private void copyPreApprovals(Set<Long> ruleIds, CoverageClass source, CoverageClass target) {
        for (CoveragePreApproval preApproval : preApprovalRepository.findByCoverageClass_IdAndIsActiveTrue(source.getId())) {
            if (!isPicked(ruleIds, preApproval.getId())) {
                continue;
            }
            CoveragePreApproval copy = preApprovalRepository.save(CoveragePreApproval.builder()
                    .coverageClass(target)
                    .approvalScope(preApproval.getApprovalScope())
                    .facilityId(preApproval.getFacilityId())
                    .departmentId(preApproval.getDepartmentId())
                    .encounterType(preApproval.getEncounterType())
                    .valueType(preApproval.getValueType())
                    .limitValue(preApproval.getLimitValue())
                    .targetLevel(preApproval.getTargetLevel())
                    .source(preApproval.getSource())
                    .sourceId(preApproval.getSourceId())
                    .subcategoryKey(preApproval.getSubcategoryKey())
                    .diagnosisScope(preApproval.getDiagnosisScope())
                    .diagnosisIds(copyOf(preApproval.getDiagnosisIds()))
                    .isActive(true)
                    .build());
            copyPreApprovalItems(preApproval, copy);
        }
    }

    private void copyPreApprovalItems(CoveragePreApproval source, CoveragePreApproval target) {
        preApprovalItemRepository.saveAll(
                preApprovalItemRepository.findByPreApproval_IdAndIsActiveTrue(source.getId())
                        .stream()
                        .map(item -> CoveragePreApprovalItem.builder()
                                .preApproval(target)
                                .itemType(item.getItemType())
                                .serviceCategory(item.getServiceCategory())
                                .serviceId(item.getServiceId())
                                .itemName(item.getItemName())
                                .allDiagnoses(item.getAllDiagnoses())
                                .diagnosisId(item.getDiagnosisId())
                                .diagnosisIds(copyOf(item.getDiagnosisIds()))
                                .isActive(true)
                                .build())
                        .toList()
        );
    }

    private static List<Long> copyOf(List<Long> ids) {
        return ids == null ? new ArrayList<>() : new ArrayList<>(ids);
    }
}
