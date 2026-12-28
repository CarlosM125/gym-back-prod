package com.example.gymbackend.modules.payroll.model;

import com.example.gymbackend.model.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Permisos y licencias laborales con efecto en días del rol de pago (Sec. 6.5 PER-02/03/04/05).
 */
@Entity
@Table(name = "payroll_employee_leaves", indexes = {
    @Index(name = "idx_emp_leaves_emp_dates", columnList = "employee_id, start_date, end_date")
})
@Getter
@Setter
public class EmployeeLeave extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "employee_name", nullable = false, length = 150)
    private String employeeName;

    /**
     * ENFERMEDAD_EMPLEADOR, ENFERMEDAD_IESS, MATERNIDAD, PATERNIDAD, LACTANCIA,
     * CALAMIDAD_DOMESTICA, PERMISO_CON_SUELDO, PERMISO_SIN_SUELDO
     */
    @Column(name = "leave_type", nullable = false, length = 30)
    private String leaveType = "PERMISO_CON_SUELDO";

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "days_count", nullable = false)
    private Integer daysCount = 1;

    /**
     * Indica si la ausencia reduce días pagados por el empleador en el rol mensual.
     */
    @Column(name = "affects_pay", nullable = false, columnDefinition = "boolean default false")
    private Boolean affectsPay = false;

    /**
     * Porcentaje del sueldo que asume el empleador durante la licencia (ej. 100%, 50%, 25%, 0%).
     */
    @Column(name = "employer_pay_percentage", precision = 5, scale = 2)
    private BigDecimal employerPayPercentage = new BigDecimal("100.00");

    /**
     * SOLICITADA, APROBADA, RECHAZADA, CANCELADA
     */
    @Column(nullable = false, length = 20)
    private String status = "APROBADA";

    @Column(name = "support_document", length = 160)
    private String supportDocument;

    @Column(name = "recorded_by", length = 100)
    private String recordedBy;

    @Column(name = "approved_by", length = 100)
    private String approvedBy;

    @Column(length = 300)
    private String notes;
}
