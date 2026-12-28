package com.example.gymbackend.modules.finance.model;

import com.example.gymbackend.model.BaseEntity;
import com.example.gymbackend.model.Branch;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "expenses", indexes = {
    @Index(name = "idx_expenses_date_cancelled", columnList = "expense_date, cancelled"),
    @Index(name = "idx_expenses_branch_date", columnList = "branch_id, expense_date"),
    @Index(name = "idx_expenses_recurring_period", columnList = "recurring_expense_id, billing_period")
})
@Getter
@Setter
public class Expense extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    @Column(name = "expense_date_time", nullable = false)
    private LocalDateTime expenseDateTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private ExpenseCategory category;

    @Column(name = "category_name", nullable = false, length = 80)
    private String categoryName;

    @Column(nullable = false, length = 200)
    private String description;

    @Column(name = "vendor_name", length = 150)
    private String vendorName;

    @Column(name = "invoice_number", length = 80)
    private String invoiceNumber;

    @Column(nullable = false)
    private Double amount;

    @Column(name = "payment_method", nullable = false, length = 30)
    private String paymentMethod = "EFECTIVO"; // EFECTIVO, TRANSFERENCIA, TARJETA

    @Column(nullable = false, length = 20)
    private String status = "PAGADO"; // PAGADO, PENDIENTE

    @Column(name = "recurring_expense_id")
    private Long recurringExpenseId;

    @Column(name = "billing_period", length = 7)
    private String billingPeriod; // YYYY-MM when generated from recurring template

    @Column(name = "recorded_by", length = 100)
    private String recordedBy;

    @Column(length = 300)
    private String notes;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private Boolean cancelled = false;
}
