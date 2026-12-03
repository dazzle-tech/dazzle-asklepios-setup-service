package com.dazzle.asklepios.web.rest.vm.followup;

import com.dazzle.asklepios.domain.enumeration.FollowUpRuleType;

import java.util.List;

/** One entry of the rule catalog the setup screen renders. */
public record FollowUpRuleTypeVM(
        FollowUpRuleType ruleType,
        String label,
        boolean insuranceOnly,
        List<String> options,
        String defaultOption
) {
    public static FollowUpRuleTypeVM of(FollowUpRuleType type) {
        return new FollowUpRuleTypeVM(
                type, type.getLabel(), type.isInsuranceOnly(), type.getOptions(), type.getDefaultOption());
    }
}
