package com.dazzle.asklepios.web.rest.vm.procedure;

import com.dazzle.asklepios.domain.Procedure;
import com.dazzle.asklepios.domain.enumeration.Currency;
import com.dazzle.asklepios.domain.enumeration.ProcedureCategory;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * View Model for updating a Procedure via REST.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProcedureUpdateVM(
        @NotNull Long id,
        @NotEmpty String name,
        @NotEmpty String code,
        @NotNull ProcedureCategory categoryType,
        @NotNull Boolean isAppointable,
        String indications,
        String contraindications,
        String preparationInstructions,
        String recoveryNotes,
        @NotNull Currency currency,
        @NotNull BigDecimal price,
        @NotNull Boolean isActive,
        String lastModifiedBy,
        Long billingRuleId,
        List<String> relatedSurfaces,
        Boolean appliesToAllTeeth
) implements Serializable {

    public static ProcedureUpdateVM ofEntity(Procedure procedure) {
        return new ProcedureUpdateVM(
                procedure.getId(),
                procedure.getName(),
                procedure.getCode(),
                procedure.getCategoryType(),
                procedure.getIsAppointable(),
                procedure.getIndications(),
                procedure.getContraindications(),
                procedure.getPreparationInstructions(),
                procedure.getRecoveryNotes(),
                procedure.getCurrency(),
                procedure.getPrice(),
                procedure.getIsActive(),
                procedure.getLastModifiedBy(),
                procedure.getBillingRule() != null
                        ? procedure.getBillingRule().getId()
                        : null,
                procedure.getRelatedSurfaces() == null ? List.of() : List.copyOf(procedure.getRelatedSurfaces()),
                procedure.getAppliesToAllTeeth()
        );
    }
}
