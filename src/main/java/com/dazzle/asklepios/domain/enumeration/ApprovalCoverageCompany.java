package com.dazzle.asklepios.domain.enumeration;

/**
 * Who decides pre-approval for patients of a coverage contract.
 * WASEEL: the Waseel online contract only.
 * NPHIES: the coverage contract only (local approval, nothing goes to Waseel).
 * HYBRID: the Waseel online contract first, then the coverage contract adds its own rules
 * for every patient of the insurance company; requests still go to Waseel.
 */
public enum ApprovalCoverageCompany {
    WASEEL,
    NPHIES,
    HYBRID
}
