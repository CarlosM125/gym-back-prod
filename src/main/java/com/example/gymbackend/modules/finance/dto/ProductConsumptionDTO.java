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
public class ProductConsumptionDTO {
    private Long id;
    private LocalDate consumptionDate;
    private LocalDateTime consumptionDateTime;
    private Long productId;
    private String productName;
    private String category;
    private Integer quantity;
    private Double unitCost;
    private Double totalCost;
    private String reason;
    private Long branchId;
    private String branchName;
    private String recordedBy;
    private String notes;
    private Boolean cancelled;
}
