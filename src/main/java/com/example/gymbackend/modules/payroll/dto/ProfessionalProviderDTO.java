package com.example.gymbackend.modules.payroll.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfessionalProviderDTO {
    private Long id;
    private String fullName;
    private String documentOrRuc;
    private String providerType; // PERSONA_NATURAL, SOCIEDAD
    private String taxRegime; // GENERAL, RIMPE_EMPRENDEDOR, RIMPE_NEGOCIO_POPULAR
    private String defaultServiceConcept;
    private Boolean hasUniversityDegree;
    private Boolean accountingRequired;
    private String specialty;
    private String contractReference;
    private String contractRateType;
    private BigDecimal contractRateAmount;
    private String phone;
    private String email;
    private String bankAccountInfo;
    private Long branchId;
    private String branchName;
    private Boolean hasFixedSchedule;
    private Boolean hasExclusivity;
    private Boolean identicalMonthlyPay;
    private Boolean permanentRole;
    private String dependencyRiskLevel; // BAJO, MEDIO, ALTO
    private Boolean dualRoleAlert; // PRO-13: also registered as Employee
    private String riskReviewNotes;
    private LocalDate lastRiskReviewDate;
    private String notes;
    private Boolean isActive;
}
