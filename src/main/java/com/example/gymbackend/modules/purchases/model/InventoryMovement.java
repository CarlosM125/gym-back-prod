package com.example.gymbackend.modules.purchases.model;

import com.example.gymbackend.model.BaseEntity;
import com.example.gymbackend.model.Branch;
import com.example.gymbackend.model.Product;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "inventory_movements", indexes = {
    @Index(name = "idx_inv_mov_product_dt", columnList = "product_id, movement_date_time"),
    @Index(name = "idx_inv_mov_date_type", columnList = "movement_date, movement_type")
})
@Getter
@Setter
public class InventoryMovement extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "movement_date", nullable = false)
    private LocalDate movementDate;

    @Column(name = "movement_date_time", nullable = false)
    private LocalDateTime movementDateTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "product_name", nullable = false, length = 120)
    private String productName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    /**
     * COMPRA, ANULACION_COMPRA, VENTA, ANULACION_VENTA,
     * CONSUMO_INTERNO, CORTESIA, MERMA, ANULACION_CONSUMO,
     * AJUSTE_ENTRADA, AJUSTE_SALIDA.
     */
    @Column(name = "movement_type", nullable = false, length = 30)
    private String movementType;

    @Column(name = "quantity_delta", nullable = false)
    private Integer quantityDelta;

    @Column(name = "stock_before", nullable = false)
    private Integer stockBefore;

    @Column(name = "stock_after", nullable = false)
    private Integer stockAfter;

    @Column(name = "unit_cost")
    private Double unitCost;

    @Column(name = "reference_type", length = 30)
    private String referenceType; // PURCHASE, SALE, CONSUMPTION, MANUAL

    @Column(name = "reference_id")
    private Long referenceId;

    @Column(name = "recorded_by", length = 100)
    private String recordedBy;

    @Column(length = 300)
    private String notes;
}
