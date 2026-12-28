package com.example.gymbackend.modules.payroll.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PayrollSettingsDTO {
    private Long id;
    private Double sbuAmount;
    private Double iessPersonalRate;
    private Double iessEmployerRate;
    private Double ieceRate;
    private Double secapRate;
    private Double reserveFundRate;
    private Double profitSharingRate;
    private String decimo14Region;
    private Integer annualVacationDays;
    private Boolean aportaDecimos;
    private LocalDate aportaDecimosEffectiveDate;
    private Double defaultIvaRate;
    private String companySriStatus;
    private Double basicFamilyBasket;
    private Integer effectiveYear;
    private LocalDate effectiveFrom;
    private LocalDate effectiveTo;
    private String legalReference;
    private String approvedBy;
    private String notes;
}
