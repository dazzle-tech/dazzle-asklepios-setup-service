package com.dazzle.asklepios.service;

import com.dazzle.asklepios.domain.CoverageClass;
import com.dazzle.asklepios.domain.InsuranceCompanyPolicy;
import com.dazzle.asklepios.domain.enumeration.CoverageClassCloneSection;
import com.dazzle.asklepios.domain.enumeration.CoverageDiagnosisScope;
import com.dazzle.asklepios.repository.CoverageClassRepository;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageClonePreviewVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageCopaymentVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageDiagnosisRefVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageDiscountVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageExclusionVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoveragePreApprovalItemVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoveragePreApprovalVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageTermExclusionVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageTermItemVM;
import com.dazzle.asklepios.web.rest.vm.coverage.CoverageTermVM;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Lists what a contract clone can copy: the active classes of the contract, each with its rule tabs,
 * the active rules of every tab as table rows with the same columns as the tab, and under each rule
 * its own lists (readings, limit exclusions, pre-approval items), which are copied with the rule.
 */
@Service
@Transactional(readOnly = true)
public class CoverageClonePreviewService {

    private static final String ALL = "All";
    private static final String NONE = "-";
    private static final Pageable EVERY_ROW = Pageable.unpaged();

    private static final List<String> COPAYMENT_COLUMNS =
            List.of("Facility", "Department", "Encounter Type", "Value Type", "Value");
    private static final List<String> TERM_COLUMNS =
            List.of("Coverage Type", "Diagnoses", "Facility", "Department", "Encounter Type", "Limit Value");
    private static final List<String> DISCOUNT_COLUMNS =
            List.of("Category", "Subcategory", "Item", "Encounter Type", "Discount Type", "Value");
    private static final List<String> EXCLUSION_COLUMNS =
            List.of("Excluded Type", "Result", "Encounter Type", "Excluded Result");
    private static final List<String> PRE_APPROVAL_COLUMNS = List.of(
            "Approval Type", "Facility", "Department", "Encounter Type", "Level", "Scope", "Diagnoses", "Value Type", "Limit Value"
    );
    private static final List<String> READING_COLUMNS =
            List.of("Category", "Subcategory", "Item", "Value Type", "Limit Value");
    private static final List<String> LIMIT_EXCLUSION_COLUMNS = List.of("Category", "Subcategory", "Item");
    private static final List<String> PRE_APPROVAL_ITEM_COLUMNS = List.of("Item Type", "Category", "Item", "Diagnoses");

    private final CoverageClassRepository coverageClassRepository;
    private final CoverageRuleService coverageRuleService;

    public CoverageClonePreviewService(
            CoverageClassRepository coverageClassRepository,
            CoverageRuleService coverageRuleService
    ) {
        this.coverageClassRepository = coverageClassRepository;
        this.coverageRuleService = coverageRuleService;
    }

    /** Active classes of the contract, the default class first. */
    public List<CoverageClonePreviewVM> preview(Long contractId) {
        return coverageClassRepository.findByCoverageContract_IdInAndIsActiveTrue(List.of(contractId))
                .stream()
                .sorted(Comparator.comparing((CoverageClass coverageClass) -> !Boolean.TRUE.equals(coverageClass.getIsDefault()))
                        .thenComparing(CoverageClass::getName, String.CASE_INSENSITIVE_ORDER))
                .map(this::classPreview)
                .toList();
    }

    private CoverageClonePreviewVM classPreview(CoverageClass coverageClass) {
        List<CoverageClonePreviewVM.Section> sections = Arrays.stream(CoverageClassCloneSection.values())
                .map(section -> section(coverageClass.getId(), section))
                .toList();
        InsuranceCompanyPolicy policy = coverageClass.getInsuranceCompanyPolicy();
        return new CoverageClonePreviewVM(
                coverageClass.getId(),
                coverageClass.getName(),
                Boolean.TRUE.equals(coverageClass.getIsDefault()),
                policy == null ? null : policy.getPolicyName(),
                sections
        );
    }

    private CoverageClonePreviewVM.Section section(Long classId, CoverageClassCloneSection section) {
        return switch (section) {
            case CO_PAYMENT -> new CoverageClonePreviewVM.Section(
                    section,
                    COPAYMENT_COLUMNS,
                    coverageRuleService.listCopayments(classId, true, EVERY_ROW).map(this::copaymentRow).toList()
            );
            case COVERAGE, COVERAGE_LIMIT, CASH_LIMIT -> new CoverageClonePreviewVM.Section(
                    section,
                    TERM_COLUMNS,
                    coverageRuleService.listTerms(classId, section.termType(), true, EVERY_ROW)
                            .map(term -> termRow(section, term))
                            .toList()
            );
            case DISCOUNT -> new CoverageClonePreviewVM.Section(
                    section,
                    DISCOUNT_COLUMNS,
                    coverageRuleService.listDiscounts(classId, true, EVERY_ROW).map(this::discountRow).toList()
            );
            case EXCLUSION -> new CoverageClonePreviewVM.Section(
                    section,
                    EXCLUSION_COLUMNS,
                    coverageRuleService.listExclusions(classId, true, EVERY_ROW).map(this::exclusionRow).toList()
            );
            case PRE_APPROVAL -> new CoverageClonePreviewVM.Section(
                    section,
                    PRE_APPROVAL_COLUMNS,
                    coverageRuleService.listPreApprovals(classId, true, EVERY_ROW).map(this::preApprovalRow).toList()
            );
        };
    }

    private CoverageClonePreviewVM.Rule copaymentRow(CoverageCopaymentVM copayment) {
        return new CoverageClonePreviewVM.Rule(copayment.id(), List.of(
                orDefault(copayment.facilityName(), ALL),
                Boolean.TRUE.equals(copayment.allDepartments()) ? ALL : orDefault(copayment.departmentName(), ALL),
                enumOrAll(copayment.encounterType()),
                enumOrNone(copayment.valueType()),
                amount(copayment.valueAmount())
        ), List.of());
    }

    private CoverageClonePreviewVM.Rule termRow(CoverageClassCloneSection section, CoverageTermVM term) {
        List<CoverageClonePreviewVM.Detail> details = new ArrayList<>();
        details.add(new CoverageClonePreviewVM.Detail(
                readingsTitle(section),
                READING_COLUMNS,
                coverageRuleService.listTermItems(term.id(), true, EVERY_ROW).map(this::readingRow).toList()
        ));
        if (section == CoverageClassCloneSection.COVERAGE_LIMIT) {
            details.add(new CoverageClonePreviewVM.Detail(
                    "Limit exclusions",
                    LIMIT_EXCLUSION_COLUMNS,
                    coverageRuleService.listTermExclusions(term.id(), true, EVERY_ROW).map(this::limitExclusionRow).toList()
            ));
        }
        return new CoverageClonePreviewVM.Rule(term.id(), List.of(
                enumOrNone(term.diagnosisScope()),
                diagnoses(term.diagnosisScope(), term.diagnoses()),
                orDefault(term.facilityName(), ALL),
                Boolean.TRUE.equals(term.allDepartments()) ? ALL : orDefault(term.departmentName(), ALL),
                enumOrAll(term.encounterType()),
                amount(term.limitValue())
        ), nonEmpty(details));
    }

    private CoverageClonePreviewVM.Rule discountRow(CoverageDiscountVM discount) {
        return new CoverageClonePreviewVM.Rule(discount.id(), List.of(
                enumOrAll(discount.billingItemType()),
                orDefault(discount.subcategoryLabel(), ALL),
                orDefault(discount.serviceName(), ALL),
                enumOrAll(discount.encounterType()),
                enumOrNone(discount.discountType()),
                amount(discount.discountValue())
        ), List.of());
    }

    private CoverageClonePreviewVM.Rule exclusionRow(CoverageExclusionVM exclusion) {
        String result = exclusion.serviceName() != null && !exclusion.serviceName().isBlank()
                ? exclusion.serviceName()
                : Boolean.TRUE.equals(exclusion.allDiagnoses()) || exclusion.diagnoses().isEmpty()
                        ? enumOrAll(exclusion.billingItemType())
                        : diagnoses(CoverageDiagnosisScope.SPECIFIC_DIAGNOSIS, exclusion.diagnoses());
        return new CoverageClonePreviewVM.Rule(exclusion.id(), List.of(
                enumOrNone(exclusion.exclusionType()),
                result,
                enumOrAll(exclusion.encounterType()),
                enumOrNone(exclusion.excludedResult())
        ), List.of());
    }

    private CoverageClonePreviewVM.Rule preApprovalRow(CoveragePreApprovalVM preApproval) {
        List<CoverageClonePreviewVM.Detail> details = nonEmpty(List.of(new CoverageClonePreviewVM.Detail(
                "Pre-approval items",
                PRE_APPROVAL_ITEM_COLUMNS,
                coverageRuleService.listPreApprovalItems(preApproval.id(), true, EVERY_ROW)
                        .map(this::preApprovalItemRow)
                        .toList()
        )));
        return new CoverageClonePreviewVM.Rule(preApproval.id(), List.of(
                enumOrNone(preApproval.approvalScope()),
                orDefault(preApproval.facilityName(), ALL),
                orDefault(preApproval.departmentName(), ALL),
                enumOrAll(preApproval.encounterType()),
                enumOrNone(preApproval.targetLevel()),
                orDefault(preApproval.scopeLabel(), NONE),
                diagnoses(preApproval.diagnosisScope(), preApproval.diagnoses()),
                enumOrNone(preApproval.valueType()),
                amount(preApproval.limitValue())
        ), details);
    }

    private List<String> readingRow(CoverageTermItemVM item) {
        return List.of(
                enumOrAll(item.billingItemType()),
                orDefault(item.subcategoryLabel(), ALL),
                orDefault(item.serviceName(), ALL),
                enumOrNone(item.valueType()),
                amount(item.limitValue())
        );
    }

    private List<String> limitExclusionRow(CoverageTermExclusionVM exclusion) {
        return List.of(
                enumOrAll(exclusion.billingItemType()),
                orDefault(exclusion.subcategoryLabel(), ALL),
                orDefault(exclusion.serviceName(), ALL)
        );
    }

    private List<String> preApprovalItemRow(CoveragePreApprovalItemVM item) {
        return List.of(
                enumOrNone(item.itemType()),
                enumOrAll(item.serviceCategory()),
                orDefault(item.serviceName(), ALL),
                Boolean.TRUE.equals(item.allDiagnoses()) || item.diagnoses() == null || item.diagnoses().isEmpty()
                        ? ALL
                        : diagnoses(CoverageDiagnosisScope.SPECIFIC_DIAGNOSIS, item.diagnoses())
        );
    }

    private static String readingsTitle(CoverageClassCloneSection section) {
        return switch (section) {
            case COVERAGE_LIMIT -> "Limit readings";
            case CASH_LIMIT -> "Cash limit readings";
            default -> "Coverage readings";
        };
    }

    /** Lists under a rule that have rows; an empty list is not shown. */
    private static List<CoverageClonePreviewVM.Detail> nonEmpty(List<CoverageClonePreviewVM.Detail> details) {
        return details.stream().filter(detail -> !detail.rows().isEmpty()).toList();
    }

    private static String diagnoses(CoverageDiagnosisScope scope, List<CoverageDiagnosisRefVM> diagnoses) {
        if (scope != CoverageDiagnosisScope.SPECIFIC_DIAGNOSIS || diagnoses == null || diagnoses.isEmpty()) {
            return ALL;
        }
        return diagnoses.stream()
                .map(diagnosis -> orDefault(diagnosis.diagnosisCode(), diagnosis.diagnosisName()))
                .collect(Collectors.joining(", "));
    }

    private static String enumOrAll(Enum<?> value) {
        return value == null ? ALL : humanize(value);
    }

    private static String enumOrNone(Enum<?> value) {
        return value == null ? NONE : humanize(value);
    }

    private static String humanize(Enum<?> value) {
        return Arrays.stream(value.name().toLowerCase(Locale.ROOT).split("_"))
                .filter(word -> !word.isEmpty())
                .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1))
                .collect(Collectors.joining(" "));
    }

    private static String amount(BigDecimal value) {
        return value == null ? NONE : value.stripTrailingZeros().toPlainString();
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
