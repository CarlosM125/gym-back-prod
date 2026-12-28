package com.example.gymbackend.modules.payroll.model;

import com.example.gymbackend.model.BaseEntity;
import com.example.gymbackend.model.Branch;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Factura de Servicios Profesionales / Honorarios con cálculo de retenciones SRI y conformidad obligatoria (Sec. 6.15 y 7.4).
 */
@Entity
@Table(name = "payroll_professional_invoices", indexes = {
    @Index(name = "idx_prof_inv_provider_num", columnList = "provider_id, invoice_number"),
    @Index(name = "idx_prof_inv_access_key", columnList = "sri_access_key"),
    @Index(name = "idx_prof_inv_date", columnList = "invoice_date")
})
@Getter
@Setter
public class ProfessionalInvoice extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "provider_id", nullable = false)
    private ProfessionalProvider provider;

    @Column(name = "provider_name", nullable = false, length = 160)
    private String providerName;

    @Column(name = "provider_ruc", nullable = false, length = 20)
    private String providerRuc;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "invoice_number", nullable = false, length = 40)
    private String invoiceNumber;

    /**
     * Clave de acceso SRI (49 dígitos) para control de duplicados PRO-05.
     */
    @Column(name = "sri_access_key", length = 60)
    private String sriAccessKey;

    @Column(name = "invoice_date", nullable = false)
    private LocalDate invoiceDate;

    @Column(name = "service_period", length = 25)
    private String servicePeriod;

    @Column(name = "service_description", nullable = false, length = 250)
    private String serviceDescription;

    @Column(name = "sessions_or_hours", precision = 10, scale = 2)
    private BigDecimal sessionsOrHours;

    @Column(name = "service_concept", nullable = false, length = 35)
    private String serviceConcept = "ENTRENADOR_DEPORTISTA";

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "iva_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal ivaRate = new BigDecimal("15.00");

    @Column(name = "iva_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal ivaAmount = BigDecimal.ZERO;

    @Column(name = "total_invoice", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalInvoice = BigDecimal.ZERO;

    @Column(name = "renta_retention_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal rentaRetentionRate = BigDecimal.ZERO;

    @Column(name = "renta_retention_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal rentaRetentionAmount = BigDecimal.ZERO;

    @Column(name = "iva_retention_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal ivaRetentionRate = BigDecimal.ZERO;

    @Column(name = "iva_retention_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal ivaRetentionAmount = BigDecimal.ZERO;

    @Column(name = "net_to_pay", nullable = false, precision = 12, scale = 2)
    private BigDecimal netToPay = BigDecimal.ZERO;

    // PRO-07: Plazo legal de 5 días para emitir comprobante de retención
    @Column(name = "retention_number", length = 40)
    private String retentionNumber;

    /**
     * PENDIENTE, EMITIDA, NO_APLICA, ANULADA
     */
    @Column(name = "retention_status", nullable = false, length = 20)
    private String retentionStatus = "PENDIENTE";

    @Column(name = "retention_due_date")
    private LocalDate retentionDueDate;

    @Column(name = "retention_issued_date")
    private LocalDate retentionIssuedDate;

    // PRO-08 / Criterio 13: Conformidad del servicio obligatoria antes de pagar
    @Column(name = "service_conformity_approved", nullable = false, columnDefinition = "boolean default false")
    private Boolean serviceConformityApproved = false;

    @Column(name = "service_conformity_by", length = 100)
    private String serviceConformityBy;

    @Column(name = "service_conformity_at")
    private LocalDateTime serviceConformityAt;

    /**
     * REGISTRADA, CONFORMIDAD_OK, PAGADA, ANULADA
     */
    @Column(name = "payment_status", nullable = false, length = 25)
    private String paymentStatus = "REGISTRADA";

    @Column(name = "payment_date")
    private LocalDate paymentDate;

    @Column(name = "payment_method", length = 30)
    private String paymentMethod = "TRANSFERENCIA";

    @Column(name = "linked_expense_id")
    private Long linkedExpenseId;

    @Column(name = "recorded_by", length = 100)
    private String recordedBy;

    @Column(length = 300)
    private String notes;
}
