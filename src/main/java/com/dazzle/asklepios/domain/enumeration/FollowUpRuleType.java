package com.dazzle.asklepios.domain.enumeration;

import java.util.List;

/**
 * Catalog of follow up rules. Each rule type has a fixed list of options; the first one is the default.
 * The setup screen reads this catalog (GET /api/setup/follow-up-setup/rule-types), so adding a rule here
 * shows it in the screen without UI changes. The follow up episode logic implements one handler per type.
 */
public enum FollowUpRuleType {

    /**
     * What the patient pays of the insurance patient share on follow up visits. The max limit (most the patient
     * pays) comes from the patient's insurance:
     * SHARED_MAX_LIMIT  - the follow ups continue on the same max limit as the first visit (one balance);
     * MAX_LIMIT_PER_VISIT - every visit has its own full max limit;
     * NO_PATIENT_SHARE  - the patient pays only on the first visit; follow ups have no patient share.
     */
    PATIENT_SHARE(true, "Patient Share on Follow Ups",
            "SHARED_MAX_LIMIT", "MAX_LIMIT_PER_VISIT", "NO_PATIENT_SHARE"),

    /** Whether the index visit pre-approval covers the follow ups. */
    PRE_APPROVAL(true, "Pre-Approval",
            "REUSE_INDEX_APPROVAL", "NEW_APPROVAL_REQUIRED"),

    /**
     * How the follow up claim is sent: under the first visit NPHIES episode (linked to it, carrying its
     * approvals) or as a claim of its own episode. Each visit keeps its own claim (claims are per invoice).
     */
    CLAIM_MODE(true, "Claim",
            "SAME_EPISODE", "SEPARATE_EPISODE"),

    /** Which practitioner the follow up must be with. */
    PRACTITIONER(false, "Practitioner",
            "ANY_IN_DEPARTMENT", "SAME_PRACTITIONER", "SAME_SPECIALTY"),

    /** Whether the follow up must carry the index visit diagnosis. */
    DIAGNOSIS(false, "Diagnosis",
            "NOT_REQUIRED", "SAME_DIAGNOSIS"),

    /** Where the follow up period (days) starts counting from. */
    PERIOD_START(false, "Period Starts From",
            "INDEX_VISIT", "LAST_VISIT");

    private final boolean insuranceOnly;
    private final String label;
    private final List<String> options;

    FollowUpRuleType(boolean insuranceOnly, String label, String... options) {
        this.insuranceOnly = insuranceOnly;
        this.label = label;
        this.options = List.of(options);
    }

    public boolean isInsuranceOnly() {
        return insuranceOnly;
    }

    public String getLabel() {
        return label;
    }

    public List<String> getOptions() {
        return options;
    }

    public String getDefaultOption() {
        return options.get(0);
    }

    public boolean appliesTo(com.dazzle.asklepios.domain.enumeration.biling.BillingType billingType) {
        return !insuranceOnly || billingType == com.dazzle.asklepios.domain.enumeration.biling.BillingType.INSURANCE;
    }
}
