package com.example.gymbackend.payload.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
public class AccessLogDTO {
    private Long id;
    private Long customerId;
    private String customerName;
    private String documentId;
    private String profileImageUrl;
    private String branchName;
    private String accessStatus;
    private Integer daysRemaining;
    private Integer maxEntries;
    private Integer entriesRemaining;
    private Boolean entryCounted;
    private LocalDate accessDate;
    private String planName;
    private String source;
    private LocalDateTime checkedAt;
}
