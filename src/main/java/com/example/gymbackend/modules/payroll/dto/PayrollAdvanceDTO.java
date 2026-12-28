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
public class PayrollAdvanceDTO {
    private Long id;
    private Long employeeId;
    private String employeeName;
    private Long branchId;
    private String branchName;
    private LocalDate advanceDate;
    private Double amount;
    private String paymentMethod;
    private String status;
    private Long deductedInPaymentId;
    private Long linkedExpenseId;
    private String recordedBy;
    private String notes;
    private Boolean cancelled;
}
