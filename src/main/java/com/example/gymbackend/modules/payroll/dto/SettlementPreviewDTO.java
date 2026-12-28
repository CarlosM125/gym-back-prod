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
public class SettlementPreviewDTO {
    private Long employeeId;
    private String employeeName;
    private String position;
    private LocalDate hireDate;
    private LocalDate terminationDate;
    private String causal;
    private Integer completedYears;
    private Integer monthsOfService;
    private String tenureLabel;
    private BigDecimal lastMonthlySalary;
    private Integer pendingMonthDays;
    private BigDecimal pendingSalaryAmount;
    private BigDecimal proportionalDecimo13;
    private BigDecimal proportionalDecimo14;
    private BigDecimal unusedVacationDays;
    private BigDecimal unusedVacationAmount;
    private BigDecimal desahucioIndemnity;
    private BigDecimal despidoIndemnity;
    private BigDecimal grossSettlement;
    private BigDecimal pendingAdvancesDeduction;
    private BigDecimal activeLoansDeduction;
    private BigDecimal netSettlement;
    private String legalSummary;
    private String paymentMethod;
    private String notes;
}
