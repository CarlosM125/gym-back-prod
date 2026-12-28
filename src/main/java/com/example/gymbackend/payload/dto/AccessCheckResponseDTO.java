package com.example.gymbackend.payload.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
public class AccessCheckResponseDTO {
    private Long customerId;
    private String fullName;
    private String documentId;
    private Integer pinZkteco;
    private String profileImageUrl;
    private String homeBranchName;
    private String accessStatus;   // ACTIVE, EXPIRING_SOON, EXPIRED, NO_ENTRIES, NO_MEMBERSHIP, NOT_FOUND
    private String planName;
    private LocalDate startDate;
    private LocalDate endDate;
    private Long daysRemaining;
    private Integer maxEntries;
    private Integer entriesUsed;
    private Integer entriesRemaining;
    private Boolean entryCounted;
    private Boolean alreadyEnteredToday;
    private String message;
    private LocalDateTime checkedAt;
}
