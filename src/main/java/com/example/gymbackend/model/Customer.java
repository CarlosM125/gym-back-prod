package com.example.gymbackend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Represents a gym member/client (the person who buys memberships).
 * This is NOT a system user — see User.java for login accounts.
 */
@Entity
@Table(name = "customers")
@Getter
@Setter
public class Customer extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "document_id", unique = true)
    private String documentId;

    @Column(name = "email")
    private String email;

    @Column(name = "phone")
    private String phone;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(name = "pin_zkteco", unique = true)
    private Integer pinZkteco;

    @Column(name = "profile_image_url")
    private String profileImageUrl;

    @Column(name = "face_descriptor", columnDefinition = "TEXT")
    private String faceDescriptor;

    @Column(name = "status", length = 20)
    private String status = "ACTIVE"; // ACTIVE, INACTIVE, DELETED

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "home_branch_id")
    private Branch homeBranch;

    // LOPDP Ecuador: General data processing consent (contractual / membership management)
    @Column(name = "consent_given", columnDefinition = "boolean default false")
    private Boolean consentGiven = false;

    @Column(name = "consent_given_at")
    private LocalDateTime consentGivenAt;

    // LOPDP Ecuador Art. 8, 25, 26: Separate optional consent for biometric facial recognition
    @Column(name = "biometric_consent_given", columnDefinition = "boolean default false")
    private Boolean biometricConsentGiven = false;

    @Column(name = "biometric_consent_at")
    private LocalDateTime biometricConsentAt;

    @Column(name = "privacy_policy_version", length = 20)
    private String privacyPolicyVersion;

    // LOPDP Ecuador Art. 21: Legal representative details for minors (< 18 years old)
    @Column(name = "legal_representative_name", length = 200)
    private String legalRepresentativeName;

    @Column(name = "legal_representative_doc", length = 50)
    private String legalRepresentativeDoc;

    @Column(name = "legal_representative_consent", columnDefinition = "boolean default false")
    private Boolean legalRepresentativeConsent = false;
}
