package com.example.gymbackend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "membership_id")
    private Membership membership;

    @Column(name = "customer_name", length = 200)
    private String customerName;

    @Column(name = "document_id", length = 100)
    private String documentId;

    @Column(name = "access_status", length = 30, nullable = false)
    private String accessStatus; // ACTIVE, EXPIRING_SOON, EXPIRED, NO_ENTRIES, NO_MEMBERSHIP, NOT_FOUND

    @Column(name = "days_remaining")
    private Integer daysRemaining;

    @Column(name = "entries_remaining")
    private Integer entriesRemaining;

    @Column(name = "max_entries")
    private Integer maxEntries;

    @Column(name = "entry_counted", columnDefinition = "boolean default true")
    private Boolean entryCounted = true;

    @Column(name = "access_date")
    private LocalDate accessDate;

    @Column(name = "plan_name", length = 150)
    private String planName;

    @Column(name = "source", length = 30)
    private String source; // PC_KIOSK, MANUAL, ZKTECO, HIKVISION

    @Column(name = "confidence")
    private Double confidence;

    @Column(name = "checked_at", nullable = false)
    private LocalDateTime checkedAt;
}
