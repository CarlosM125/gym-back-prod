package com.example.gymbackend.payload.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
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

    // LOPDP Consents & Policy tracking
    private Boolean consentGiven;
    private LocalDateTime consentGivenAt;
    private Boolean biometricConsentGiven;
    private LocalDateTime biometricConsentAt;
    private String privacyPolicyVersion;

    // LOPDP Art. 21 Minors - Legal representative
    private String legalRepresentativeName;
    private String legalRepresentativeDoc;
    private Boolean legalRepresentativeConsent;

    // Membership summary for lists
    private String currentPlanName;
    private LocalDate currentStartDate;
    private LocalDate currentEndDate;
    private Integer currentMaxEntries;
    private Integer currentEntriesUsed;
    private Integer currentEntriesRemaining;
    private String membershipStatus;
}
