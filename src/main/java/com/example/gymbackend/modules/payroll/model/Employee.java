package com.example.gymbackend.modules.payroll.model;

import com.example.gymbackend.model.BaseEntity;
import com.example.gymbackend.model.Branch;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "employees")
@Getter
@Setter
public class Employee extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "document_id", length = 30)
    private String documentId;

    @Column(nullable = false, length = 80)
    private String position = "Recepcionista";

    @Column(length = 40)
    private String phone;

    @Column(length = 120)
    private String email;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "linked_user_id")
    private Long linkedUserId;

    /**
     * MENSUAL, QUINCENAL, POR_HORA, COMISION, MIXTO
     */
    @Column(name = "payment_scheme", nullable = false, length = 25)
    private String paymentScheme = "MENSUAL";

    @Column(name = "base_salary", nullable = false)
    private Double baseSalary = 0.0;

    @Column(name = "hourly_rate")
    private Double hourlyRate;

    @Column(name = "iess_affiliated", nullable = false, columnDefinition = "boolean default false")
    private Boolean iessAffiliated = false;

    @Column(name = "monthlyize_benefits", nullable = false, columnDefinition = "boolean default false")
    private Boolean monthlyizeBenefits = false;

    @Column(name = "reserve_fund_eligible", nullable = false, columnDefinition = "boolean default false")
    private Boolean reserveFundEligible = false;

    @Column(name = "hire_date")
    private LocalDate hireDate;

    /**
     * Fecha de salida / terminación laboral (bloquea roles posteriores a esta fecha).
     */
    @Column(name = "termination_date")
    private LocalDate terminationDate;

    @Column(name = "termination_reason", length = 40)
    private String terminationReason;

    /**
     * Tipo de contrato: INDEFINIDO, JORNADA_PARCIAL, PRUEBA, TEMPORADA, EVENTUAL.
     */
    @Column(name = "contract_type", length = 30)
    private String contractType = "INDEFINIDO";

    /**
     * Cargas familiares registradas (EMP-02) para reparto de utilidades 5% e Impuesto a la Renta.
     */
    @Column(name = "family_dependents_count")
    private Integer familyDependentsCount = 0;

    /**
     * Proyección anual de gastos personales para rebaja de Impuesto a la Renta (IR-02).
     */
    @Column(name = "projected_annual_expenses")
    private Double projectedAnnualExpenses = 0.0;

    /**
     * Elección fondos de reserva (EMP-04): ROL_MENSUAL (pagado en rol) o FONDO_IESS (acumulado en IESS).
     */
    @Column(name = "reserve_fund_mode", length = 20)
    private String reserveFundMode = "ROL_MENSUAL";

    @Column(name = "emergency_contact", length = 180)
    private String emergencyContact;

    @Column(name = "bank_account_info", length = 180)
    private String bankAccountInfo;

    @Column(length = 300)
    private String notes;

    @Column(name = "is_active", nullable = false, columnDefinition = "boolean default true")
    private Boolean isActive = true;
}
