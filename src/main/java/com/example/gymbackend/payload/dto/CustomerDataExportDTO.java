package com.example.gymbackend.payload.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Portable data export package for LOPDP Ecuador Rights of Access (Art. 13) and Portability (Art. 17).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerDataExportDTO {
    private LocalDateTime exportedAt;
    private String legalBasis;
    private String dataController;
    private PersonalData personalData;
    private ConsentData consents;
    private LegalRepresentativeData legalRepresentative;
    private List<MembershipRecord> memberships;
    private List<CustomerHistoryDTO> paymentHistory;
    private List<AttendanceRecord> attendanceLogs;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PersonalData {
        private Long id;
        private String fullName;
        private String documentId;
        private String email;
        private String phone;
        private LocalDate birthDate;
        private String status;
        private String homeBranchName;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConsentData {
        private Boolean generalConsentGiven;
        private LocalDateTime generalConsentGivenAt;
        private Boolean biometricConsentGiven;
        private LocalDateTime biometricConsentGivenAt;
        private String privacyPolicyVersion;
        private Boolean hasFacialBiometricTemplate;
        private Boolean hasProfilePhoto;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LegalRepresentativeData {
        private String fullName;
        private String documentId;
        private Boolean consentGiven;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MembershipRecord {
        private Long id;
        private String planName;
        private String branchName;
        private LocalDate startDate;
        private LocalDate endDate;
        private String status;
        private Integer maxEntries;
        private Integer entriesUsed;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AttendanceRecord {
        private LocalDateTime checkedAt;
        private LocalDate accessDate;
        private String branchName;
        private String planName;
        private String accessStatus;
        private String source;
        private Boolean entryCounted;
    }
}
