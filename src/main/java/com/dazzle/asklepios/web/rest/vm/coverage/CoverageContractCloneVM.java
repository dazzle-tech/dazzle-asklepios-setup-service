package com.dazzle.asklepios.web.rest.vm.coverage;

import com.dazzle.asklepios.domain.enumeration.CoverageClassCloneSection;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.io.Serializable;
import java.util.List;
import java.util.Set;

/**
 * Copies a coverage contract into a new contract.
 *
 * @param contract details of the new contract; it is saved inactive
 * @param classes  active classes of the source to copy, each with the rule tabs and rules to copy;
 *                 classes left out are not copied and tabs left out start empty
 */
public record CoverageContractCloneVM(
        @Valid
        @NotNull
        CoverageContractSaveVM contract,

        @Valid
        List<ClassSelection> classes
) implements Serializable {

    /**
     * @param classId  an active class of the source contract
     * @param sections rule tabs of that class to copy
     */
    public record ClassSelection(
            @NotNull
            Long classId,

            @Valid
            List<SectionSelection> sections
    ) implements Serializable {}

    /**
     * @param section a rule tab of the class
     * @param ruleIds active rules of that tab to copy; null copies every active rule of the tab
     */
    public record SectionSelection(
            @NotNull
            CoverageClassCloneSection section,

            Set<Long> ruleIds
    ) implements Serializable {}
}
