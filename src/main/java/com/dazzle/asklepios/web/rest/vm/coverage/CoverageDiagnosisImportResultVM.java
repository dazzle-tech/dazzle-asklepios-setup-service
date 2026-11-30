package com.dazzle.asklepios.web.rest.vm.coverage;

import java.util.List;

/**
 * Diagnosis codes read from an imported Excel sheet: the codes found in the ICD catalog,
 * and the codes that do not exist there.
 */
public record CoverageDiagnosisImportResultVM(
        List<CoverageDiagnosisRefVM> diagnoses,
        List<String> notFoundCodes
) {
    public CoverageDiagnosisImportResultVM {
        diagnoses = diagnoses == null ? List.of() : List.copyOf(diagnoses);
        notFoundCodes = notFoundCodes == null ? List.of() : List.copyOf(notFoundCodes);
    }
}
