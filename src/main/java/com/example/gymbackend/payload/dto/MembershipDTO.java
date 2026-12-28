package com.example.gymbackend.payload.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MembershipDTO {
    private Long id;
    private Long customerId;
    private Long branchId;
    private Long planId;
    private String planName;
    private Double amountPaid;
    private String paymentMethod; // EFECTIVO, TRANSFERENCIA, TARJETA
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer maxEntries;
    private Integer entriesUsed;
    private Integer entriesRemaining;
    private String status;
    private String customerFullName;
    private String documentId;
    private String profileImageUrl;
    private Boolean consentGiven;
    private String privacyPolicyVersion;
}
