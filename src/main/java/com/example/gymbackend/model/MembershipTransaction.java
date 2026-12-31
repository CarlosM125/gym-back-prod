package com.example.gymbackend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "membership_transactions")
@Getter
@Setter
public class MembershipTransaction extends BaseEntity {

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
    @JoinColumn(name = "plan_id")
    private MembershipPlan plan;

    @Column(name = "amount_paid", nullable = false)
    private Double amountPaid;

    @Column(name = "transaction_date")
    private LocalDateTime transactionDate;

    @Column(name = "payment_method", length = 30)
    private String paymentMethod; // EFECTIVO, TRANSFERENCIA, TARJETA

    @Column(name = "recorded_by", length = 100)
    private String recordedBy;

    @Column(name = "cancelled")
    private Boolean cancelled = false;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    @Column(name = "cancelled_by", length = 100)
    private String cancelledBy;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;
}
