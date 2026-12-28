package com.example.gymbackend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "membership_plans")
@Getter
@Setter
public class MembershipPlan extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private Double priceAmount;

    @Column(name = "duration_months")
    private Integer durationMonths;

    // Legacy NOT NULL column — also used directly when durationUnit = 'DAYS'
    @Column(name = "duration_days", nullable = false)
    private Integer durationDays = 30;

    @Column(name = "duration_unit", length = 15)
    private String durationUnit = "MONTHS"; // MONTHS or DAYS

    @Column(name = "max_entries")
    private Integer maxEntries; // null = unlimited entries

    @Column(name = "is_promotion")
    private Boolean isPromotion;

    @Column(name = "is_active", columnDefinition = "boolean default true")
    private Boolean isActive = true;

    @PrePersist
    @PreUpdate
    public void syncLegacyFields() {
        if ("DAYS".equalsIgnoreCase(this.durationUnit)) {
            if (this.durationDays == null || this.durationDays <= 0) {
                this.durationDays = 30;
            }
            if (this.durationMonths == null) {
                this.durationMonths = Math.max(1, (int) Math.round(this.durationDays / 30.0));
            }
        } else {
            this.durationUnit = "MONTHS";
            if (this.durationMonths != null && this.durationMonths > 0) {
                this.durationDays = this.durationMonths * 30;
            } else {
                this.durationMonths = 1;
                this.durationDays = 30;
            }
        }
    }
}
