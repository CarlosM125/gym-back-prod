package com.example.gymbackend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "cash_close_reports")
@Getter
@Setter
public class CashCloseReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "report_date", nullable = false)
    private LocalDate reportDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "branch_key", nullable = false, length = 30)
    private String branchKey = "ALL"; // "ALL" or branchId string for clean idempotency lookups

    @Column(name = "recipient_emails", length = 500)
    private String recipientEmails;

    @Column(nullable = false, length = 20)
    private String status; // SENT, FAILED

    @Column(name = "trigger_source", length = 20)
    private String triggerSource; // CRON, MANUAL

    @Column(name = "triggered_by", length = 100)
    private String triggeredBy;

    @Column(name = "grand_total")
    private Double grandTotal;

    @Column(name = "cash_total")
    private Double cashTotal;

    @Column(name = "transfer_total")
    private Double transferTotal;

    @Column(name = "card_total")
    private Double cardTotal;

    @Column(name = "membership_total")
    private Double membershipTotal;

    @Column(name = "daily_pass_total")
    private Double dailyPassTotal;

    @Column(name = "daily_pass_count")
    private Integer dailyPassCount;

    @Column(name = "product_total")
    private Double productTotal;

    @Column(name = "expense_total")
    private Double expenseTotal;

    @Column(name = "net_total")
    private Double netTotal;

    @Column(name = "attendance_count")
    private Integer attendanceCount;

    @Column(name = "provider_message_id", length = 150)
    private String providerMessageId;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "sent_at", nullable = false)
    private LocalDateTime sentAt;
}
