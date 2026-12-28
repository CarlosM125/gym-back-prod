package com.example.gymbackend.modules.payroll.model;

import com.example.gymbackend.model.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "payroll_settings")
@Getter
@Setter
public class PayrollSettings extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Salario Básico Unificado (SBU) vigente en Ecuador (2026: 482.00; 2027: 500.00 Decreto 538).
     */
    @Column(name = "sbu_amount", nullable = false)
    private Double sbuAmount = 482.0;

    /**
     * Porcentaje de aporte personal al IESS descontado al empleado (9.45%).
     */
    @Column(name = "iess_personal_rate", nullable = false)
    private Double iessPersonalRate = 9.45;

    /**
     * Porcentaje de aporte patronal al IESS asumido por el empleador (11.15%).
     */
    @Column(name = "iess_employer_rate", nullable = false)
    private Double iessEmployerRate = 11.15;

    /**
     * Aporte IECE asumido por el empleador (0.50%).
     */
    @Column(name = "iece_rate")
    private Double ieceRate = 0.50;

    /**
     * Aporte SECAP asumido por el empleador (0.50%).
     */
    @Column(name = "secap_rate")
    private Double secapRate = 0.50;

    /**
     * Porcentaje de Fondos de Reserva tras cumplir 1 año laboral (8.33%).
     */
    @Column(name = "reserve_fund_rate", nullable = false)
    private Double reserveFundRate = 8.33;

    /**
     * Porcentaje legal de participación de utilidades para trabajadores (Ecuador: 15%).
     */
    @Column(name = "profit_sharing_rate", nullable = false)
    private Double profitSharingRate = 15.0;

    /**
     * SIERRA_ORIENTE (1 ago - 31 jul, pago hasta 15 ago) o COSTA_GALAPAGOS (1 mar - 28/29 feb, pago hasta 15 mar).
     */
    @Column(name = "decimo14_region", length = 25)
    private String decimo14Region = "SIERRA_ORIENTE";

    /**
     * Días calendario de vacaciones por año según Código del Trabajo (Ecuador: 15 días).
     */
    @Column(name = "annual_vacation_days")
    private Integer annualVacationDays = 15;

    /**
     * Parámetro activable Ley de Alivio Financiero (Sec. 5.1): aportes al IESS sobre décimos 13° y 14°.
     */
    @Column(name = "aporta_decimos")
    private Boolean aportaDecimos = false;

    /**
     * Fecha desde la cual aplica APORTA_DECIMOS (solo valores devengados desde esta fecha).
     */
    @Column(name = "aporta_decimos_effective_date")
    private LocalDate aportaDecimosEffectiveDate;

    /**
     * Tarifa IVA vigente por defecto para facturas de honorarios (ej. 15.0%).
     */
    @Column(name = "default_iva_rate")
    private Double defaultIvaRate = 15.0;

    /**
     * Calificación SRI del gimnasio: AGENTE_RETENCION, CONTRIBUYENTE_ESPECIAL, NO_AGENTE_RETENCION.
     */
    @Column(name = "company_sri_status", length = 30)
    private String companySriStatus = "AGENTE_RETENCION";

    /**
     * Valor de canasta básica familiar usado para tope de rebaja de gastos personales en IR (default 800.00).
     */
    @Column(name = "basic_family_basket")
    private Double basicFamilyBasket = 800.0;

    @Column(name = "effective_year", nullable = false)
    private Integer effectiveYear = 2026;

    /**
     * Vigencia versionada (Principio 4.1): fecha de inicio de aplicación de esta versión.
     */
    @Column(name = "effective_from")
    private LocalDate effectiveFrom;

    /**
     * Vigencia versionada: fecha de fin (null = vigente abierta).
     */
    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "legal_reference", length = 250)
    private String legalReference;

    @Column(name = "approved_by", length = 100)
    private String approvedBy;

    @Column(length = 300)
    private String notes;
}
