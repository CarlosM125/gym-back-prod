package com.example.gymbackend.payload.dto;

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
public class ProductSaleDTO {
    private Long id;
    private Long productId;
    private String productName;
    private String category;
    private Integer quantity;
    private Double unitPrice;
    private Double totalAmount;
    private String paymentMethod;
    private Long branchId;
    private String branchName;
    private Long customerId;
    private String customerName;
    private String soldBy;
    private String notes;
    private LocalDate saleDate;
    private LocalDateTime saleDateTime;
    private Boolean cancelled;
}
