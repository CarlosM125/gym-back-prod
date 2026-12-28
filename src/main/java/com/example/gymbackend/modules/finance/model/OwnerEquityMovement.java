package com.example.gymbackend.modules.finance.model;

import com.example.gymbackend.model.BaseEntity;
import com.example.gymbackend.model.Branch;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Movimientos Patrimoniales del Propietario (Grupo Contable EQUITY):
 * - OWNER_DRAW: Retiro personal del propietario (resta caja/banco real, NO es gasto operativo ni deducible SRI).
 * - OWNER_CAPITAL: Aporte de capital personal del propietario (suma caja/banco real, NO es ingreso por ventas).
 */
@Entity
@Table(name = "owner_equity_movements", indexes = {
    @Index(name = "idx_owner_equity_date_cancelled", columnList = "movement_date, cancelled"),
    @Index(name = "idx_owner_equity_type", columnList = "movement_type")
})
@Getter
@Setter
public class OwnerEquityMovement extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * OWNER_DRAW (Retiro personal del propietario) o OWNER_CAPITAL (Aporte de capital del propietario).
     */
    @Column(name = "movement_type", nullable = false, length = 25)
    private String movementType = "OWNER_DRAW";

    @Column(name = "movement_date", nullable = false)
    private LocalDate movementDate;

    @Column(name = "movement_date_time", nullable = false)
    private LocalDateTime movementDateTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "owner_name", nullable = false, length = 120)
    private String ownerName = "Propietario";

    @Column(nullable = false, length = 250)
    private String description;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "payment_method", nullable = false, length = 30)
    private String paymentMethod = "EFECTIVO"; // EFECTIVO, TRANSFERENCIA, TARJETA

    @Column(name = "reference_number", length = 80)
    private String referenceNumber;

    @Column(name = "recorded_by", length = 100)
    private String recordedBy;

    @Column(length = 300)
    private String notes;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private Boolean cancelled = false;
}
