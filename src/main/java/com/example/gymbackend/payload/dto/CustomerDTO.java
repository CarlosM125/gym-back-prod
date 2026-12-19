package com.example.gymbackend.payload.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.time.LocalDate;

@Data
@Builder
public class CustomerDTO {
    private Long id;
    private String fullName;
    private String documentId;
    private String email;
    private String phone;
    private LocalDate birthDate;
    private Integer pinZkteco;
    private String profileImageUrl;
    private String faceDescriptor;
    private Boolean hasFaceDescriptor;
    private String status;
    private Long homeBranchId;
    private String homeBranchName;
    private LocalDateTime createdAt;
    // Optional: for registering with initial plan
    private Long initialPlanId;
    
    private Boolean consentGiven;

    // Membership summary for lists
    private String currentPlanName;
    private LocalDate currentStartDate;
    private LocalDate currentEndDate;
    private String membershipStatus;
}
