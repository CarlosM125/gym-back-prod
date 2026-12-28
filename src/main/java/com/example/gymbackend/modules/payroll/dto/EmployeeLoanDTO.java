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
public class EmployeeLoanDTO {
    private Long id;
    private Long employeeId;
    private String employeeName;
    private Long branchId;
    private String branchName;
    private String loanType; // PRESTAMO_EMPRESA, QUIROGRAFARIO_IESS, HIPOTECARIO_IESS, RETENCION_JUDICIAL
    private LocalDate startDate;
    private BigDecimal totalAmount;
    private Integer installmentsTotal;
    private Integer installmentsPaid;
    private BigDecimal installmentAmount;
    private BigDecimal remainingBalance;
    private String paymentMethod;
    private String referenceDocument;
    private String status;
    private Long linkedExpenseId;
    private String recordedBy;
    private String notes;
}
