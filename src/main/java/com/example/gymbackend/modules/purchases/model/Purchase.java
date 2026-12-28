package com.example.gymbackend.modules.purchases.model;

import com.example.gymbackend.model.BaseEntity;
import com.example.gymbackend.model.Branch;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "purchases", indexes = {
    @Index(name = "idx_purchases_date_cancelled", columnList = "purchase_date, cancelled"),
    @Index(name = "idx_purchases_supplier", columnList = "supplier_id"),
    @Index(name = "idx_purchases_status", columnList = "payment_status, due_date")
})
@Getter
@Setter
public class Purchase extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "purchase_date", nullable = false)
    private LocalDate purchaseDate;

    @Column(name = "purchase_date_time", nullable = false)
    private LocalDateTime purchaseDateTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id")
    private Supplier supplier;

    @Column(name = "supplier_name", nullable = false, length = 150)
    private String supplierName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "invoice_number", length = 80)
    private String invoiceNumber;

    @Column(nullable = false)
    private Double subtotal = 0.0;

    @Column(name = "tax_amount", nullable = false)
    private Double taxAmount = 0.0;

    @Column(name = "total_amount", nullable = false)
    private Double totalAmount = 0.0;

    @Column(name = "payment_method", nullable = false, length = 30)
    private String paymentMethod = "EFECTIVO"; // EFECTIVO, TRANSFERENCIA, TARJETA

    @Column(name = "payment_status", nullable = false, length = 20)
    private String paymentStatus = "PAGADA"; // PAGADA, CREDITO

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "paid_date")
    private LocalDate paidDate;

    @Column(name = "linked_expense_id")
    private Long linkedExpenseId;

    @Column(name = "recorded_by", length = 100)
    private String recordedBy;

    @Column(length = 300)
    private String notes;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private Boolean cancelled = false;

    @OneToMany(mappedBy = "purchase", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PurchaseItem> items = new ArrayList<>();
}
