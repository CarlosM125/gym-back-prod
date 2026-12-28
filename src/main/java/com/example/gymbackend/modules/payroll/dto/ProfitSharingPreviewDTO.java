package com.example.gymbackend.modules.payroll.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfitSharingPreviewDTO {
    private Integer fiscalYear;
    private BigDecimal companyNetProfit;
    private BigDecimal totalPool15;
    private BigDecimal pool10Days;
    private BigDecimal pool5Dependents;
    private BigDecimal sbuUsed;
    private BigDecimal legalCapPerEmployee; // 24 SBU
    private Integer totalEmployeeDays;
    private Integer totalWeightedDependents;
    private List<EmployeeProfitRow> rows;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EmployeeProfitRow {
        private Long employeeId;
        private String employeeName;
        private String position;
        private Boolean isActive;
        private Integer daysWorkedInYear;
        private Integer familyDependentsCount;
        private BigDecimal share10Days;
        private BigDecimal share5Dependents;
        private BigDecimal rawTotal;
        private BigDecimal payableAmount;
        private BigDecimal excessOverCap;
    }
}
