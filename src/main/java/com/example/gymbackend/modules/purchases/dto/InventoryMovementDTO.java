package com.example.gymbackend.modules.purchases.dto;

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
public class InventoryMovementDTO {
    private Long id;
    private LocalDate movementDate;
    private LocalDateTime movementDateTime;
    private Long productId;
    private String productName;
    private Long branchId;
    private String branchName;
    private String movementType;
    private Integer quantityDelta;
    private Integer stockBefore;
    private Integer stockAfter;
    private Double unitCost;
    private String referenceType;
    private Long referenceId;
    private String recordedBy;
    private String notes;
}
