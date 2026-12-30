package com.example.gymbackend.modules.operations.model;

import com.example.gymbackend.model.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Tabla agregada del Data Warehouse (Modelo Estrella — SIN PII).
 * Permite mantener 10+ años de historia financiera y operativa en la nube ocupando < 15 MB.
 */
@Entity
@Table(name = "dw_monthly_snapshots", uniqueConstraints = {
    @UniqueConstraint(name = "uk_dw_monthly_ym_branch", columnNames = {"year_month", "branch_key"})
}, indexes = {
    @Index(name = "idx_dw_monthly_ym", columnList = "year_month")
})
@Getter
@Setter
public class DwMonthlySnapshot extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "year_month", nullable = false, length = 7)
    private String yearMonth; // YYYY-MM

    @Column(name = "branch_key", nullable = false, length = 20)
    private String branchKey = "ALL"; // "ALL" o branchId

    @Column(name = "branch_name", nullable = false, length = 120)
    private String branchName = "Todas las sucursales";

    @Column(name = "membership_revenue", nullable = false, precision = 12, scale = 2)
    private BigDecimal membershipRevenue = BigDecimal.ZERO;

    @Column(name = "membership_count", nullable = false)
    private Integer membershipCount = 0;

    @Column(name = "daily_pass_revenue", precision = 12, scale = 2)
    private BigDecimal dailyPassRevenue = BigDecimal.ZERO;

    @Column(name = "daily_pass_count")
    private Integer dailyPassCount = 0;

    @Column(name = "product_revenue", nullable = false, precision = 12, scale = 2)
    private BigDecimal productRevenue = BigDecimal.ZERO;

    @Column(name = "product_units", nullable = false)
    private Integer productUnits = 0;

    @Column(name = "total_operating_revenue", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalOperatingRevenue = BigDecimal.ZERO;

    @Column(name = "product_cogs", nullable = false, precision = 12, scale = 2)
    private BigDecimal productCogs = BigDecimal.ZERO;

    @Column(name = "internal_consumptions_cost", nullable = false, precision = 12, scale = 2)
    private BigDecimal internalConsumptionsCost = BigDecimal.ZERO;

    @Column(name = "gross_profit", nullable = false, precision = 12, scale = 2)
    private BigDecimal grossProfit = BigDecimal.ZERO;

    @Column(name = "fixed_expenses", nullable = false, precision = 12, scale = 2)
    private BigDecimal fixedExpenses = BigDecimal.ZERO;

    @Column(name = "payroll_expenses", nullable = false, precision = 12, scale = 2)
    private BigDecimal payrollExpenses = BigDecimal.ZERO;

    @Column(name = "honorarios_expenses", nullable = false, precision = 12, scale = 2)
    private BigDecimal honorariosExpenses = BigDecimal.ZERO;

    @Column(name = "other_operating_expenses", nullable = false, precision = 12, scale = 2)
    private BigDecimal otherOperatingExpenses = BigDecimal.ZERO;

    @Column(name = "total_operating_expenses", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalOperatingExpenses = BigDecimal.ZERO;

    @Column(name = "operating_net_profit", nullable = false, precision = 12, scale = 2)
    private BigDecimal operatingNetProfit = BigDecimal.ZERO;

    @Column(name = "operating_margin_pct", nullable = false, precision = 7, scale = 2)
    private BigDecimal operatingMarginPct = BigDecimal.ZERO;

    @Column(name = "inventory_purchases_paid", nullable = false, precision = 12, scale = 2)
    private BigDecimal inventoryPurchasesPaid = BigDecimal.ZERO;

    @Column(name = "owner_capital_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal ownerCapitalTotal = BigDecimal.ZERO;

    @Column(name = "owner_draws_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal ownerDrawsTotal = BigDecimal.ZERO;

    @Column(name = "retained_cash_flow", nullable = false, precision = 12, scale = 2)
    private BigDecimal retainedCashFlow = BigDecimal.ZERO;

    @Column(name = "attendance_count", nullable = false)
    private Long attendanceCount = 0L;

    @Column(name = "unique_customers_attended", nullable = false)
    private Long uniqueCustomersAttended = 0L;

    @Column(name = "active_members_snapshot", nullable = false)
    private Long activeMembersSnapshot = 0L;

    @Column(name = "last_computed_at", nullable = false)
    private LocalDateTime lastComputedAt;
}
