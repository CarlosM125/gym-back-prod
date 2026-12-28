package com.example.gymbackend.modules.payroll.model;

import com.example.gymbackend.model.BaseEntity;
import com.example.gymbackend.model.Branch;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "payroll_advances", indexes = {
    @Index(name = "idx_payroll_adv_emp_status", columnList = "employee_id, status, cancelled"),
    @Index(name = "idx_payroll_adv_date", columnList = "advance_date")
})
@Getter
@Setter
public class PayrollAdvance extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "employee_name", nullable = false, length = 150)
    private String employeeName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "advance_date", nullable = false)
    private LocalDate advanceDate;

    @Column(nullable = false)
    private Double amount;

    @Column(name = "payment_method", nullable = false, length = 30)
    private String paymentMethod = "EFECTIVO";

    @Column(nullable = false, length = 20)
    private String status = "PENDIENTE"; // PENDIENTE, DESCONTADO

    @Column(name = "deducted_in_payment_id")
    private Long deductedInPaymentId;

    @Column(name = "linked_expense_id")
    private Long linkedExpenseId;

    @Column(name = "recorded_by", length = 100)
    private String recordedBy;

    @Column(length = 300)
    private String notes;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private Boolean cancelled = false;
}
