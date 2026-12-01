package com.dazzle.asklepios.domain.enumeration.biling;

public enum BillingCoverageType {
    SELF_PAY,
    INSURANCE,
    /** Instant contract from a referral letter; priced from the payer price list like insurance. */
    COVERAGE_LETTER;

    /** The coverage price lists are matched on. */
    public BillingCoverageType pricingCoverage() {
        return this == COVERAGE_LETTER ? INSURANCE : this;
    }
}
