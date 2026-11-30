package com.dazzle.asklepios.web.rest.vm.coverage;

import com.dazzle.asklepios.domain.enumeration.CoverageClassCloneSection;

import java.io.Serializable;
import java.util.List;

/**
 * What a contract clone can copy: an active class of the source contract with its rule tabs,
 * and the active rules of each tab as table rows, so the user can pick them.
 */
public record CoverageClonePreviewVM(
        Long id,
        String name,
        Boolean isDefault,
        String policyName,
        List<Section> sections
) implements Serializable {

    /**
     * A rule tab of the class: its table columns (as on the tab) and its active rules.
     *
     * @param columns the column titles of the tab's table, in the order of each rule's cells
     */
    public record Section(
            CoverageClassCloneSection section,
            List<String> columns,
            List<Rule> rules
    ) implements Serializable {}

    /**
     * @param cells   the rule's values, one per column of its tab
     * @param details the rule's own lists (readings, limit exclusions, pre-approval items),
     *                copied with the rule
     */
    public record Rule(
            Long id,
            List<String> cells,
            List<Detail> details
    ) implements Serializable {}

    /** A list under a rule, shown as a small table. */
    public record Detail(
            String title,
            List<String> columns,
            List<List<String>> rows
    ) implements Serializable {}
}
