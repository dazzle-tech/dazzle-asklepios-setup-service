package com.dazzle.asklepios.web.rest.vm.followup;

import com.dazzle.asklepios.domain.enumeration.DiscountType;
import com.dazzle.asklepios.domain.enumeration.biling.BillingType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/**
 * Create / update payload. payorId only for INSURANCE.
 * departmentId null = all departments. Service discount fields are used only when serviceId is given.
 * rules: rule types left out get their default option; insurance-only rules are dropped for CASH.
 * visitTiers: consultation fee per follow up number (1..maxFollowUps); missing numbers = full fee.
 */
public record FollowUpSetupSaveVM(
        @NotNull BillingType billingType,
        Long payorId,
        @NotNull @Min(1) Integer periodDays,
        Long departmentId,
        Long serviceId,
        DiscountType discountType,
        @DecimalMin("0") BigDecimal discountValue,
        @NotNull @Min(1) Integer maxFollowUps,
        Boolean isActive,
        List<@Valid FollowUpRuleVM> rules,
        List<@Valid FollowUpVisitTierVM> visitTiers
) {
}
