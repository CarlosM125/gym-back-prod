package com.example.gymbackend.modules.purchases.model;

import com.example.gymbackend.model.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "suppliers")
@Getter
@Setter
public class Supplier extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "ruc_or_doc", length = 30)
    private String rucOrDoc;

    @Column(name = "contact_name", length = 120)
    private String contactName;

    @Column(length = 40)
    private String phone;

    @Column(length = 120)
    private String email;

    @Column(length = 60)
    private String category = "Bebidas";

    @Column(length = 300)
    private String notes;

    @Column(name = "is_active", nullable = false, columnDefinition = "boolean default true")
    private Boolean isActive = true;
}
