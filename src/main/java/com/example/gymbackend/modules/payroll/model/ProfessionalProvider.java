package com.example.gymbackend.modules.payroll.model;

import com.example.gymbackend.model.BaseEntity;
import com.example.gymbackend.model.Branch;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Prestador de Servicios Profesionales con Factura / Honorarios (Sec. 6.15 PRO-01, PRO-02, PRO-12, PRO-13).
 * Fuera del rol de nómina de dependencia.
 */
@Entity
@Table(name = "payroll_professional_providers", indexes = {
    @Index(name = "idx_prof_prov_ruc", columnList = "document_or_ruc")
})
@Getter
@Setter
public class ProfessionalProvider extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false, length = 160)
    private String fullName;

    @Column(name = "document_or_ruc", nullable = false, length = 20)
    private String documentOrRuc;

    /**
     * PERSONA_NATURAL, SOCIEDAD
     */
    @Column(name = "provider_type", nullable = false, length = 25)
    private String providerType = "PERSONA_NATURAL";

    /**
     * GENERAL, RIMPE_EMPRENDEDOR, RIMPE_NEGOCIO_POPULAR
     */
    @Column(name = "tax_regime", nullable = false, length = 30)
    private String taxRegime = "GENERAL";

    /**
     * ENTRENADOR_DEPORTISTA, PN_INTELECTO, DOCENCIA_PN, PN_MANO_OBRA, SOCIEDAD_SERVICIOS, OTRO_SERVICIO
     */
    @Column(name = "default_service_concept", nullable = false, length = 35)
    private String defaultServiceConcept = "ENTRENADOR_DEPORTISTA";

    @Column(name = "has_university_degree", nullable = false, columnDefinition = "boolean default false")
    private Boolean hasUniversityDegree = false;

    @Column(name = "accounting_required", nullable = false, columnDefinition = "boolean default false")
    private Boolean accountingRequired = false;

    @Column(length = 100)
    private String specialty = "Instructor Externo";

    @Column(name = "contract_reference", length = 120)
    private String contractReference;

    /**
     * POR_CLASE, POR_HORA, VALOR_FIJO, POR_CLIENTE
     */
    @Column(name = "contract_rate_type", length = 25)
    private String contractRateType = "POR_CLASE";

    @Column(name = "contract_rate_amount", precision = 12, scale = 2)
    private BigDecimal contractRateAmount;

    @Column(length = 40)
    private String phone;

    @Column(length = 120)
    private String email;

    @Column(name = "bank_account_info", length = 180)
    private String bankAccountInfo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    // Indicadores PRO-12: evaluación de posible riesgo de relación de dependencia encubierta
    @Column(name = "has_fixed_schedule", columnDefinition = "boolean default false")
    private Boolean hasFixedSchedule = false;

    @Column(name = "has_exclusivity", columnDefinition = "boolean default false")
    private Boolean hasExclusivity = false;

    @Column(name = "identical_monthly_pay", columnDefinition = "boolean default false")
    private Boolean identicalMonthlyPay = false;

    @Column(name = "permanent_role", columnDefinition = "boolean default false")
    private Boolean permanentRole = false;

    @Column(name = "risk_review_notes", length = 300)
    private String riskReviewNotes;

    @Column(name = "last_risk_review_date")
    private LocalDate lastRiskReviewDate;

    @Column(length = 300)
    private String notes;

    @Column(name = "is_active", nullable = false, columnDefinition = "boolean default true")
    private Boolean isActive = true;
}
