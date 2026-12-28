package com.example.gymbackend.modules.purchases.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockAdjustmentDTO {
    private Long productId;
    private Long branchId;
    private String adjustmentType; // ENTRADA, SALIDA
    private Integer quantity;
    private Double unitCost;
    private String notes;
}
