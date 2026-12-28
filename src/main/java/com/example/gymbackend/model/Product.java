package com.example.gymbackend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "products")
@Getter
@Setter
public class Product extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 60)
    private String category = "Bebidas";

    @Column(nullable = false)
    private Double price;

    @Column
    private Double cost;

    @Column(name = "track_stock", columnDefinition = "boolean default false")
    private Boolean trackStock = false;

    @Column(name = "stock", columnDefinition = "integer default 0")
    private Integer stock = 0;

    @Column(name = "is_active", columnDefinition = "boolean default true")
    private Boolean isActive = true;
}
