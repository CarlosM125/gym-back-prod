package com.example.gymbackend.payload.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MembershipPlanDTO {
    private Long id;
    private String name;
    private String description;
    private Double priceAmount;
    private Integer durationMonths;
    private Integer durationDays;
    private String durationUnit; // MONTHS or DAYS
    private Integer maxEntries;  // null = unlimited
    private Boolean isPromotion;
    private Boolean isActive;
}
