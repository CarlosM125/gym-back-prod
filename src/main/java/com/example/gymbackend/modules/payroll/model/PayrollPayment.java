package com.example.gymbackend.modules.payroll.model;

import com.example.gymbackend.model.BaseEntity;
import com.example.gymbackend.model.Branch;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "payroll_payments", indexes = {
    @Index(name = "idx_payroll_pay_date_cancelled", columnList = "payment_date, cancelled"),
    @Index(name = "idx_payroll_pay_emp_period", columnList = "employee_id, period_label")
})
@Getter
@Setter
public class PayrollPayment extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "employee_name", nullable = false, length = 150)
    private String employeeName;

    @Column(name = "employee_doc", length = 30)
    private String employeeDoc;

    @Column(name = "employee_position", length = 80)
    private String employeePosition;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "period_label", nullable = false, length = 25)
    private String periodLabel; // e.g. 2026-12, 2026-12-Q1, 2026-12-Q2

    /**
     * ROL_REGULAR, DECIMO_TERCERO, DECIMO_CUARTO, UTILIDADES, LIQUIDACION
     */
    @Column(name = "payment_type", length = 30)
    private String paymentType = "ROL_REGULAR";

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Column(name = "payment_date_time", nullable = false)
    private LocalDateTime paymentDateTime;

    /**
     * Estado del flujo de nómina (Sec. 8.3): BORRADOR, APROBADO, PAGADO.
     */
    @Column(name = "workflow_status", length = 20)
    private String workflowStatus = "PAGADO";

    @Column(name = "approved_by", length = 100)
    private String approvedBy;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "days_worked")
    private Integer daysWorked = 30;

    @Column(name = "base_amount", nullable = false)
    private Double baseAmount = 0.0;

    @Column(name = "hours_worked")
    private Double hoursWorked;

    @Column(name = "hourly_pay", nullable = false)
    private Double hourlyPay = 0.0;

    @Column(nullable = false)
    private Double commissions = 0.0;

    @Column(nullable = false)
    private Double bonuses = 0.0;

    @Column(name = "overtime_pay", nullable = false)
    private Double overtimePay = 0.0;

    @Column(name = "night_hours")
    private Double nightHours = 0.0;

    @Column(name = "night_surcharge_amount")
    private Double nightSurchargeAmount = 0.0;

    @Column(name = "supplementary_hours_50")
    private Double supplementaryHours50 = 0.0;

    @Column(name = "supplementary_50_amount")
    private Double supplementary50Amount = 0.0;

    @Column(name = "supplementary_hours_100")
    private Double supplementaryHours100 = 0.0;

    @Column(name = "supplementary_100_amount")
    private Double supplementary100Amount = 0.0;

    @Column(name = "extraordinary_hours_100")
    private Double extraordinaryHours100 = 0.0;

    @Column(name = "extraordinary_100_amount")
    private Double extraordinary100Amount = 0.0;

    @Column(name = "decimo_tercero_amount")
    private Double decimoTerceroAmount = 0.0;

    @Column(name = "decimo_cuarto_amount")
    private Double decimoCuartoAmount = 0.0;

    @Column(name = "reserve_fund_amount")
    private Double reserveFundAmount = 0.0;

    @Column(name = "profit_sharing_amount")
    private Double profitSharingAmount = 0.0;

    @Column(name = "gross_total", nullable = false)
    private Double grossTotal = 0.0;

    @Column(name = "advances_deducted", nullable = false)
    private Double advancesDeducted = 0.0;

    @Column(name = "loans_deducted")
    private Double loansDeducted = 0.0;

    @Column(name = "iess_deduction", nullable = false)
    private Double iessDeduction = 0.0;

    @Column(name = "decimos_iess_personal_deduction")
    private Double decimosIessPersonalDeduction = 0.0;

    @Column(name = "income_tax_deduction")
    private Double incomeTaxDeduction = 0.0;

    @Column(name = "employer_iess_contribution")
    private Double employerIessContribution = 0.0;

    @Column(name = "iece_contribution")
    private Double ieceContribution = 0.0;

    @Column(name = "secap_contribution")
    private Double secapContribution = 0.0;

    @Column(name = "decimos_iess_employer_contribution")
    private Double decimosIessEmployerContribution = 0.0;

    @Column(name = "vacation_provision")
    private Double vacationProvision = 0.0;

    @Column(name = "total_employer_cost")
    private Double totalEmployerCost = 0.0;

    @Column(name = "iess_personal_rate_applied")
    private Double iessPersonalRateApplied;

    @Column(name = "iess_employer_rate_applied")
    private Double iessEmployerRateApplied;

    @Column(name = "aporta_decimos_applied")
    private Boolean aportaDecimosApplied = false;

    @Column(name = "settings_version_id")
    private Long settingsVersionId;

    @Column(name = "other_deductions", nullable = false)
    private Double otherDeductions = 0.0;

    @Column(name = "net_paid", nullable = false)
    private Double netPaid = 0.0;

    @Column(name = "payment_method", nullable = false, length = 30)
    private String paymentMethod = "TRANSFERENCIA";

    @Column(name = "linked_expense_id")
    private Long linkedExpenseId;

    @Column(name = "recorded_by", length = 100)
    private String recordedBy;

    @Column(length = 300)
    private String notes;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private Boolean cancelled = false;
}
