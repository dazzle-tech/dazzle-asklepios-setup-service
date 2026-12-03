package com.dazzle.asklepios.web.rest.vm.followup;

import com.dazzle.asklepios.domain.FollowUpRule;
import com.dazzle.asklepios.domain.enumeration.FollowUpRuleType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record FollowUpRuleVM(
        @NotNull FollowUpRuleType ruleType,
        @NotBlank String ruleOption
) {
    public static FollowUpRuleVM of(FollowUpRule rule) {
        return new FollowUpRuleVM(rule.getRuleType(), rule.getRuleOption());
    }
}
