package com.example.gymbackend.payload.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class AccessLogDTO {
    private Long id;
    private Long customerId;
    private String customerName;
    private String documentId;
    private String profileImageUrl;
    private String accessStatus;
    private Integer daysRemaining;
    private String planName;
    private String source;
    private LocalDateTime checkedAt;
}
