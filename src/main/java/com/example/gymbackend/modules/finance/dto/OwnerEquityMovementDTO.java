package com.example.gymbackend.modules.finance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerEquityMovementDTO {
    private Long id;
    private String movementType; // OWNER_DRAW, OWNER_CAPITAL
    private LocalDate movementDate;
    private LocalDateTime movementDateTime;
    private Long branchId;
    private String branchName;
    private String ownerName;
    private String description;
    private BigDecimal amount;
    private String paymentMethod;
    private String referenceNumber;
    private String recordedBy;
    private String notes;
    private Boolean cancelled;
}
