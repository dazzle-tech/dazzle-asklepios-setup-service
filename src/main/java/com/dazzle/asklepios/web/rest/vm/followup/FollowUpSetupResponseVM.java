package com.dazzle.asklepios.web.rest.vm.followup;

import com.dazzle.asklepios.domain.FollowUpSetup;
import com.dazzle.asklepios.domain.enumeration.DiscountType;
import com.dazzle.asklepios.domain.enumeration.biling.BillingType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record FollowUpSetupResponseVM(
        Long id,
        BillingType billingType,
        Long payorId,
        String payorName,
        Integer periodDays,
        Long departmentId,
        String departmentName,
        Long serviceId,
        String serviceName,
        DiscountType discountType,
        BigDecimal discountValue,
        Integer maxFollowUps,
        Boolean isActive,
        List<FollowUpRuleVM> rules,
        List<FollowUpVisitTierVM> visitTiers,
        String createdBy,
        Instant createdDate,
        String lastModifiedBy,
        Instant lastModifiedDate
) {
    public static FollowUpSetupResponseVM of(
            FollowUpSetup e,
            String payorName,
            String departmentName,
            String serviceName,
            List<FollowUpRuleVM> rules,
            List<FollowUpVisitTierVM> visitTiers
    ) {
        return new FollowUpSetupResponseVM(
                e.getId(),
                e.getBillingType(),
                e.getPayorId(),
                payorName,
                e.getPeriodDays(),
                e.getDepartmentId(),
                departmentName,
                e.getServiceId(),
                serviceName,
                e.getDiscountType(),
                e.getDiscountValue(),
                e.getMaxFollowUps(),
                e.getIsActive(),
                rules,
                visitTiers,
                e.getCreatedBy(),
                e.getCreatedDate(),
                e.getLastModifiedBy(),
                e.getLastModifiedDate());
    }
}
