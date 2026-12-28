package com.example.gymbackend.modules.finance.model;

import com.example.gymbackend.model.BaseEntity;
import com.example.gymbackend.model.Branch;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "recurring_expenses")
@Getter
@Setter
public class RecurringExpense extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private ExpenseCategory category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "vendor_name", length = 150)
    private String vendorName;

    @Column(name = "default_amount", nullable = false)
    private Double defaultAmount;

    @Column(name = "payment_method", nullable = false, length = 30)
    private String paymentMethod = "TRANSFERENCIA";

    @Column(name = "day_of_month", nullable = false)
    private Integer dayOfMonth = 1; // 1..28

    @Column(length = 300)
    private String notes;

    @Column(name = "is_active", nullable = false, columnDefinition = "boolean default true")
    private Boolean isActive = true;
}
