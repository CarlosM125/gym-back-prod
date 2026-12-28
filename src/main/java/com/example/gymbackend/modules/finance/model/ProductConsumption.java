package com.example.gymbackend.modules.finance.model;

import com.example.gymbackend.model.BaseEntity;
import com.example.gymbackend.model.Branch;
import com.example.gymbackend.model.Product;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "product_consumptions", indexes = {
    @Index(name = "idx_prod_consumptions_date", columnList = "consumption_date, cancelled"),
    @Index(name = "idx_prod_consumptions_branch_date", columnList = "branch_id, consumption_date")
})
@Getter
@Setter
public class ProductConsumption extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "consumption_date", nullable = false)
    private LocalDate consumptionDate;

    @Column(name = "consumption_date_time", nullable = false)
    private LocalDateTime consumptionDateTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "product_name", nullable = false, length = 120)
    private String productName;

    @Column(length = 60)
    private String category;

    @Column(nullable = false)
    private Integer quantity = 1;

    @Column(name = "unit_cost", nullable = false)
    private Double unitCost = 0.0;

    @Column(name = "total_cost", nullable = false)
    private Double totalCost = 0.0;

    /**
     * CONSUMO_INTERNO (staff / operación), CORTESIA (cliente / promo), MERMA (daño / vencimiento).
     */
    @Column(nullable = false, length = 30)
    private String reason = "CONSUMO_INTERNO";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(name = "recorded_by", length = 100)
    private String recordedBy;

    @Column(length = 300)
    private String notes;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private Boolean cancelled = false;
}
