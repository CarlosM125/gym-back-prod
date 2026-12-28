package com.example.gymbackend.modules.finance.model;

import com.example.gymbackend.model.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "expense_categories")
@Getter
@Setter
public class ExpenseCategory extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 80)
    private String name;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    /**
     * FIXED (renta, servicios, impuestos), OPERATING (mantenimiento, limpieza, marketing),
     * CONSUMPTION (consumos internos/insumos), PAYROLL, PURCHASE.
     */
    @Column(name = "expense_group", nullable = false, length = 30)
    private String expenseGroup = "OPERATING";

    @Column(length = 250)
    private String description;

    @Column(name = "is_active", nullable = false, columnDefinition = "boolean default true")
    private Boolean isActive = true;
}
