package com.example.gymbackend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "access_logs")
@Getter
@Setter
public class AccessLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "customer_name", length = 200)
    private String customerName;

    @Column(name = "document_id", length = 100)
    private String documentId;

    @Column(name = "access_status", length = 30, nullable = false)
    private String accessStatus; // ACTIVE, EXPIRING_SOON, EXPIRED, NO_MEMBERSHIP, NOT_FOUND

    @Column(name = "days_remaining")
    private Integer daysRemaining;

    @Column(name = "plan_name", length = 150)
    private String planName;

    @Column(name = "source", length = 30)
    private String source; // PC_KIOSK, MANUAL, ZKTECO, HIKVISION

    @Column(name = "confidence")
    private Double confidence;

    @Column(name = "checked_at", nullable = false)
    private LocalDateTime checkedAt;
}
