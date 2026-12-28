package com.example.gymbackend.modules.purchases.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseDTO {
    private Long id;
    private LocalDate purchaseDate;
    private LocalDateTime purchaseDateTime;
    private Long supplierId;
    private String supplierName;
    private Long branchId;
    private String branchName;
    private String invoiceNumber;
    private Double subtotal;
    private Double taxAmount;
    private Double totalAmount;
    private String paymentMethod;
    private String paymentStatus; // PAGADA, CREDITO
    private LocalDate dueDate;
    private LocalDate paidDate;
    private Long linkedExpenseId;
    private String recordedBy;
    private String notes;
    private Boolean cancelled;
    private List<PurchaseItemDTO> items;
}
