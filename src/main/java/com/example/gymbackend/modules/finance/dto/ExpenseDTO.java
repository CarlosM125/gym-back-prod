package com.example.gymbackend.modules.finance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExpenseDTO {
    private Long id;
    private LocalDate expenseDate;
    private LocalDateTime expenseDateTime;
    private Long branchId;
    private String branchName;
    private Long categoryId;
    private String categoryName;
    private String categoryCode;
    private String expenseGroup;
    private String description;
    private String vendorName;
    private String invoiceNumber;
    private Double amount;
    private String paymentMethod;
    private String status;
    private Long recurringExpenseId;
    private String billingPeriod;
    private String recordedBy;
    private String notes;
    private Boolean cancelled;
}
