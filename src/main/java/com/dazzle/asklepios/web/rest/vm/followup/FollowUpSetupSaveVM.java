package com.dazzle.asklepios.web.rest.vm.followup;

import com.dazzle.asklepios.domain.enumeration.DiscountType;
import com.dazzle.asklepios.domain.enumeration.biling.BillingType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * Create / update payload. payorId is required for INSURANCE and ignored for CASH.
 * departmentId null = all departments. Discount fields are used only when serviceId is given.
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
        Boolean isActive
) {
}
