package com.dazzle.asklepios.service;

import com.dazzle.asklepios.domain.CoverageClass;
import com.dazzle.asklepios.domain.CoverageContract;
import com.dazzle.asklepios.domain.InsuranceCompanyPolicy;
import com.dazzle.asklepios.domain.enumeration.CoverageClassCloneSection;
import com.dazzle.asklepios.repository.CoverageClassRepository;
import com.dazzle.asklepios.web.rest.errors.BadRequestAlertException;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageContractCloneVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageContractResponseVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageContractSaveVM;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Copies a coverage contract: a new contract with the details the user entered (prefilled from
 * the source), and the active classes of the source the user picked, each with the rule tabs and
 * the rules picked for it, with all their details.
 *
 * <p>The copy starts inactive, so it never clashes with the source's active price list period;
 * the user reviews it and activates it. A class keeps its policy link only when the copy has the
 * same insurance company (a policy belongs to one insurance company) and the policy is active.
 * Everything is copied in one transaction: if any part fails, nothing is saved.
 */
@Service
@Transactional
public class CoverageContractCloneService {

    private static final Logger LOG = LoggerFactory.getLogger(CoverageContractCloneService.class);
    private static final String ENTITY = "coverageContract";

    private final CoverageContractService coverageContractService;
    private final CoverageClassRepository coverageClassRepository;
    private final CoverageClassCloneService coverageClassCloneService;

    public CoverageContractCloneService(
            CoverageContractService coverageContractService,
            CoverageClassRepository coverageClassRepository,
            CoverageClassCloneService coverageClassCloneService
    ) {
        this.coverageContractService = coverageContractService;
        this.coverageClassRepository = coverageClassRepository;
        this.coverageClassCloneService = coverageClassCloneService;
    }

    public CoverageContractResponseVM cloneContract(Long sourceContractId, CoverageContractCloneVM vm) {
        LOG.debug("Clone coverage contract sourceId={} payload={}", sourceContractId, vm);
        CoverageContract source = coverageContractService.getEntity(sourceContractId);
        Map<Long, CoverageClass> sourceClasses = activeClassesById(source.getId());
        List<CoverageContractCloneVM.ClassSelection> selections = validSelections(vm.classes(), sourceClasses);

        Long targetId = coverageContractService.create(inactiveCopy(vm.contract())).id();
        CoverageContract target = coverageContractService.getEntity(targetId);
        boolean sameInsuranceCompany = Objects.equals(source.getInsurancePayerId(), target.getInsurancePayerId());

        for (CoverageContractCloneVM.ClassSelection selection : selections) {
            CoverageClass coverageClass = sourceClasses.get(selection.classId());
            coverageClassCloneService.copyClass(
                    coverageClass,
                    targetId,
                    coverageClass.getName(),
                    sectionsOf(selection),
                    sameInsuranceCompany && hasActivePolicy(coverageClass),
                    Boolean.TRUE.equals(coverageClass.getIsDefault())
            );
        }

        LOG.info(
                "[COVERAGE_CONTRACT_CLONE] sourceId={} targetId={} classesCopied={} of {} policyLinksCopied={}",
                sourceContractId,
                targetId,
                selections.size(),
                sourceClasses.size(),
                sameInsuranceCompany
        );
        return coverageContractService.get(targetId);
    }

    private Map<Long, CoverageClass> activeClassesById(Long contractId) {
        return coverageClassRepository.findByCoverageContract_IdInAndIsActiveTrue(List.of(contractId))
                .stream()
                .collect(Collectors.toMap(CoverageClass::getId, Function.identity()));
    }

    /** Every picked class must be an active class of the source, picked once. No classes copies the contract only. */
    private static List<CoverageContractCloneVM.ClassSelection> validSelections(
            List<CoverageContractCloneVM.ClassSelection> selections,
            Map<Long, CoverageClass> sourceClasses
    ) {
        if (selections == null || selections.isEmpty()) {
            return List.of();
        }
        Set<Long> seen = new HashSet<>();
        for (CoverageContractCloneVM.ClassSelection selection : selections) {
            if (!sourceClasses.containsKey(selection.classId())) {
                throw new BadRequestAlertException(
                        "Class #" + selection.classId() + " is not an active class of the source contract.",
                        ENTITY,
                        "cloneClassNotFound"
                );
            }
            if (!seen.add(selection.classId())) {
                throw new BadRequestAlertException(
                        "Class #" + selection.classId() + " was picked more than once.",
                        ENTITY,
                        "cloneClassDuplicated"
                );
            }
        }
        return selections;
    }

    /** Picked tabs, each with its picked rule ids (null for every rule of the tab). */
    private static Map<CoverageClassCloneSection, Set<Long>> sectionsOf(CoverageContractCloneVM.ClassSelection selection) {
        Map<CoverageClassCloneSection, Set<Long>> sections = new EnumMap<>(CoverageClassCloneSection.class);
        if (selection.sections() != null) {
            for (CoverageContractCloneVM.SectionSelection section : selection.sections()) {
                sections.put(section.section(), section.ruleIds() == null ? null : Set.copyOf(section.ruleIds()));
            }
        }
        return sections;
    }

    private static CoverageContractSaveVM inactiveCopy(CoverageContractSaveVM vm) {
        return new CoverageContractSaveVM(
                vm.guarantorType(),
                vm.companyId(),
                vm.coverageBasis(),
                vm.insurancePayerId(),
                vm.priceListSetupId(),
                vm.parentPayerId(),
                vm.approvalCoverageCompany(),
                false
        );
    }

    private static boolean hasActivePolicy(CoverageClass coverageClass) {
        InsuranceCompanyPolicy policy = coverageClass.getInsuranceCompanyPolicy();
        return policy != null && !Boolean.FALSE.equals(policy.getIsActive());
    }
}
