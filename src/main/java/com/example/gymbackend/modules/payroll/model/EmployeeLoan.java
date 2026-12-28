package com.example.gymbackend.modules.payroll.model;

import com.example.gymbackend.model.BaseEntity;
import com.example.gymbackend.model.Branch;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Préstamos en cuotas, préstamos IESS (quirografario/hipotecario) y retenciones judiciales (Sec. 6.8 y 6.10).
 */
@Entity
@Table(name = "payroll_employee_loans", indexes = {
    @Index(name = "idx_emp_loans_emp_status", columnList = "employee_id, status"),
    @Index(name = "idx_emp_loans_date", columnList = "start_date")
})
@Getter
@Setter
public class EmployeeLoan extends BaseEntity {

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

    /**
     * PRESTAMO_EMPRESA, QUIROGRAFARIO_IESS, HIPOTECARIO_IESS, RETENCION_JUDICIAL
     */
    @Column(name = "loan_type", nullable = false, length = 30)
    private String loanType = "PRESTAMO_EMPRESA";

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "installments_total", nullable = false)
    private Integer installmentsTotal = 1;

    @Column(name = "installments_paid", nullable = false)
    private Integer installmentsPaid = 0;

    @Column(name = "installment_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal installmentAmount = BigDecimal.ZERO;

    @Column(name = "remaining_balance", nullable = false, precision = 12, scale = 2)
    private BigDecimal remainingBalance = BigDecimal.ZERO;

    @Column(name = "payment_method", length = 30)
    private String paymentMethod = "TRANSFERENCIA";

    @Column(name = "reference_document", length = 120)
    private String referenceDocument;

    /**
     * ACTIVO, PAGADO, ANULADO
     */
    @Column(nullable = false, length = 20)
    private String status = "ACTIVO";

    @Column(name = "linked_expense_id")
    private Long linkedExpenseId;

    @Column(name = "recorded_by", length = 100)
    private String recordedBy;

    @Column(length = 300)
    private String notes;
}
