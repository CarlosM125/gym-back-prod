package com.example.gymbackend.payload.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;

@Data
@Builder
public class FaceGalleryItemDTO {
    private Long id;
    private String fullName;
    private String documentId;
    private Integer pinZkteco;
    private String profileImageUrl;
    private String faceDescriptor;
    private String currentPlanName;
    private LocalDate currentStartDate;
    private LocalDate currentEndDate;
    private Integer maxEntries;
    private Integer entriesUsed;
    private Integer entriesRemaining;
    private String membershipStatus;
}
