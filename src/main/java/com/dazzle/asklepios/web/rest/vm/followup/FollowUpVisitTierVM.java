package com.dazzle.asklepios.web.rest.vm.followup;

import com.dazzle.asklepios.domain.FollowUpVisitTier;
import com.dazzle.asklepios.domain.enumeration.DiscountType;
import com.dazzle.asklepios.domain.enumeration.FollowUpFeeMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Consultation fee of follow up number {@code visitNumber}; discount fields only for DISCOUNT. */
public record FollowUpVisitTierVM(
        @NotNull @Min(1) Integer visitNumber,
        @NotNull FollowUpFeeMode feeMode,
        DiscountType discountType,
        @DecimalMin("0") BigDecimal discountValue
) {
    public static FollowUpVisitTierVM of(FollowUpVisitTier tier) {
        return new FollowUpVisitTierVM(
                tier.getVisitNumber(), tier.getFeeMode(), tier.getDiscountType(), tier.getDiscountValue());
    }
}
