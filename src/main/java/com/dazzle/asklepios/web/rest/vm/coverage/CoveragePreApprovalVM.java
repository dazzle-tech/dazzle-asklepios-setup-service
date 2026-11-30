package com.dazzle.asklepios.web.rest.vm.coverage;

import com.dazzle.asklepios.domain.enumeration.CoverageApprovalScope;
import com.dazzle.asklepios.domain.enumeration.CoverageDiagnosisScope;
import com.dazzle.asklepios.domain.enumeration.CoveragePreApprovalLevel;
import com.dazzle.asklepios.domain.enumeration.EncounterType;
import com.dazzle.asklepios.domain.enumeration.biling.BillingItemTypes;
import com.dazzle.asklepios.domain.enumeration.biling.InsuranceCoverageType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record CoveragePreApprovalVM(
        Long id,
        CoverageApprovalScope approvalScope,
        Long facilityId,
        String facilityName,
        Long departmentId,
        String departmentName,
        EncounterType encounterType,
        InsuranceCoverageType valueType,
        BigDecimal limitValue,
        CoveragePreApprovalLevel targetLevel,
        BillingItemTypes source,
        Long sourceId,
        String subcategoryKey,
        CoverageDiagnosisScope diagnosisScope,
        List<CoverageDiagnosisRefVM> diagnoses,
        List<Long> diagnosisIds,
        String scopeLabel,
        Boolean isActive,
        Instant createdDate,
        Instant lastModifiedDate
) {
    public CoveragePreApprovalVM {
        diagnoses = diagnoses == null ? List.of() : List.copyOf(diagnoses);
        diagnosisIds = diagnosisIds == null ? List.of() : List.copyOf(diagnosisIds);
    }
}
