package com.example.gymbackend.modules.operations.service;

import com.example.gymbackend.model.AccessLog;
import com.example.gymbackend.model.Branch;
import com.example.gymbackend.modules.finance.service.FinancialReportingService;
import com.example.gymbackend.modules.operations.dto.DwBackupRunDTO;
import com.example.gymbackend.modules.operations.model.DwBackupRun;
import com.example.gymbackend.modules.operations.model.DwMonthlySnapshot;
import com.example.gymbackend.modules.operations.repository.DwBackupRunRepository;
import com.example.gymbackend.modules.operations.repository.DwMonthlySnapshotRepository;
import com.example.gymbackend.repository.AccessLogRepository;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.repository.CustomerRepository;
import com.example.gymbackend.repository.MembershipRepository;
import com.example.gymbackend.repository.SystemAuditLogRepository;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OperationsServiceImpl implements OperationsService {

    private static final double SUPABASE_FREE_LIMIT_MB = 500.0;
    private static final Set<String> ALLOWED_RUN_TYPES = Set.of(
            "DAILY_BACKUP", "ANNUAL_ARCHIVE", "DW_ETL_SYNC", "LOG_RETENTION_PURGE", "RESTORE_VERIFY");
    private static final Set<String> ALLOWED_STATUSES = Set.of("SUCCESS", "WARNING", "FAILED");

    private final DwMonthlySnapshotRepository dwSnapshotRepository;
    private final DwBackupRunRepository backupRunRepository;
    private final FinancialReportingService financialReportingService;
    private final AccessLogRepository accessLogRepository;
    private final SystemAuditLogRepository systemAuditLogRepository;
    private final CustomerRepository customerRepository;
    private final MembershipRepository membershipRepository;
    private final BranchRepository branchRepository;
    private final AuditLogService auditLogService;
    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getDatabaseHealth(int retentionMonths) {
        int safeMonths = Math.max(12, Math.min(120, retentionMonths));
        LocalDateTime cutoff = AppTime.now().minusMonths(safeMonths);

        double totalDbSizeMb = 0.0;
        List<Map<String, Object>> topTables = new ArrayList<>();
        try {
            Long dbBytes = jdbcTemplate.queryForObject("SELECT pg_database_size(current_database())", Long.class);
            if (dbBytes != null) {
                totalDbSizeMb = round2(dbBytes / (1024.0 * 1024.0));
            }
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT relname AS table_name, " +
                    "pg_total_relation_size(relid) AS total_bytes, " +
                    "n_live_tup AS estimated_rows " +
                    "FROM pg_stat_user_tables " +
                    "ORDER BY pg_total_relation_size(relid) DESC LIMIT 12");
            for (Map<String, Object> r : rows) {
                long bytes = r.get("total_bytes") instanceof Number ? ((Number) r.get("total_bytes")).longValue() : 0L;
                long estRows = r.get("estimated_rows") instanceof Number ? ((Number) r.get("estimated_rows")).longValue() : 0L;
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("tableName", String.valueOf(r.get("table_name")));
                item.put("sizeKb", round2(bytes / 1024.0));
                item.put("sizeMb", round2(bytes / (1024.0 * 1024.0)));
                item.put("estimatedRows", estRows);
                topTables.add(item);
            }
        } catch (Exception ignored) {
            // Graceful fallback for non-PostgreSQL test environments
        }

        long totalAccessLogs = accessLogRepository.count();
        long oldAccessLogs = accessLogRepository.countByCheckedAtBefore(cutoff);
        long totalAuditLogs = systemAuditLogRepository.count();
        long oldAuditLogs = systemAuditLogRepository.countByPerformedAtBefore(cutoff);
        long totalCustomers = customerRepository.count();
        long dwSnapshotsCount = dwSnapshotRepository.count();
        List<DwBackupRun> runs = backupRunRepository.findTop30ByOrderByRunDateTimeDescIdDesc();

        DwBackupRun lastSuccessBackup = runs.stream()
                .filter(r -> "DAILY_BACKUP".equalsIgnoreCase(r.getRunType()) && "SUCCESS".equalsIgnoreCase(r.getStatus()))
                .findFirst().orElse(null);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("checkedAt", AppTime.now());
        res.put("totalDbSizeMb", totalDbSizeMb);
        res.put("supabaseFreeLimitMb", SUPABASE_FREE_LIMIT_MB);
        res.put("supabaseFreeUsagePct", round2((totalDbSizeMb / SUPABASE_FREE_LIMIT_MB) * 100.0));
        res.put("totalCustomers", totalCustomers);
        res.put("totalAccessLogs", totalAccessLogs);
        res.put("oldAccessLogsEligible", oldAccessLogs);
        res.put("totalAuditLogs", totalAuditLogs);
        res.put("oldAuditLogsEligible", oldAuditLogs);
        res.put("retentionMonths", safeMonths);
        res.put("retentionCutoffDate", cutoff.toLocalDate());
        res.put("dwSnapshotsCount", dwSnapshotsCount);
        res.put("estimatedDwSizeKb", round2(dwSnapshotsCount * 0.45)); // ~450 bytes per monthly fact row
        res.put("lastBackupAt", lastSuccessBackup != null ? lastSuccessBackup.getRunDateTime() : null);
        res.put("lastBackupFile", lastSuccessBackup != null ? lastSuccessBackup.getFileName() : null);
        res.put("lastBackupEncrypted", lastSuccessBackup != null && Boolean.TRUE.equals(lastSuccessBackup.getEncrypted()));
        res.put("topTables", topTables);
        return res;
    }

    @Override
    @Transactional
    public Map<String, Object> refreshDataWarehouse(int monthsBack, String triggeredBy) {
        int safeMonths = Math.max(1, Math.min(60, monthsBack));
        YearMonth currentYm = YearMonth.from(AppTime.today());
        List<Branch> branches = branchRepository.findAll();
        long activeMembersNow = membershipRepository.findAll().stream()
                .filter(m -> "ACTIVE".equalsIgnoreCase(m.getStatus())
                        && m.getEndDate() != null
                        && m.getEndDate().isAfter(AppTime.today()))
                .count();

        int upserted = 0;
        LocalDateTime now = AppTime.now();

        for (int i = 0; i < safeMonths; i++) {
            YearMonth ym = currentYm.minusMonths(i);
            // Global ALL snapshot
            upsertMonthlySnapshot(ym, null, "ALL", "Todas las sucursales", activeMembersNow, now);
            upserted++;

            // Per-branch snapshots
            for (Branch b : branches) {
                upsertMonthlySnapshot(ym, b.getId(), String.valueOf(b.getId()), b.getName(), activeMembersNow, now);
                upserted++;
            }
        }

        DwBackupRun run = new DwBackupRun();
        run.setRunDateTime(now);
        run.setRunType("DW_ETL_SYNC");
        run.setStatus("SUCCESS");
        run.setTargetInfo("dw_monthly_snapshots (local)");
        run.setDetails("Actualizados " + upserted + " snapshots mensuales (" + safeMonths + " meses, 0% PII).");
        run.setPerformedBy(triggeredBy != null && !triggeredBy.isBlank() ? triggeredBy : "sistema");
        backupRunRepository.save(run);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("monthsProcessed", safeMonths);
        out.put("snapshotsUpserted", upserted);
        out.put("computedAt", now);
        return out;
    }

    @SuppressWarnings("unchecked")
    private void upsertMonthlySnapshot(
            YearMonth ym, Long branchId, String branchKey, String branchName, long activeMembersNow, LocalDateTime now) {
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        Map<String, Object> report = financialReportingService.getProfitAndLoss(start, end, branchId);
        Map<String, Object> pnl = (Map<String, Object>) report.get("pnl");
        Map<String, Object> ce = (Map<String, Object>) report.get("cashAndEquity");

        List<AccessLog> logs = accessLogRepository.findFilteredLogs(
                start.atStartOfDay(), end.plusDays(1).atStartOfDay().minusNanos(1), branchId, null);
        long attendanceCount = logs.stream().filter(l -> Boolean.TRUE.equals(l.getEntryCounted())).count();
        long uniqueAttended = logs.stream()
                .filter(l -> l.getCustomer() != null)
                .map(l -> l.getCustomer().getId())
                .distinct()
                .count();

        DwMonthlySnapshot snap = dwSnapshotRepository.findByYearMonthAndBranchKey(ym.toString(), branchKey)
                .orElseGet(DwMonthlySnapshot::new);
        snap.setYearMonth(ym.toString());
        snap.setBranchKey(branchKey);
        snap.setBranchName(branchName);
        snap.setMembershipRevenue(bdObj(pnl.get("membershipRevenue")));
        snap.setMembershipCount(intObj(pnl.get("membershipCount")));
        snap.setDailyPassRevenue(bdObj(pnl.get("dailyPassRevenue")));
        snap.setDailyPassCount(intObj(pnl.get("dailyPassCount")));
        snap.setProductRevenue(bdObj(pnl.get("productRevenue")));
        snap.setProductUnits(intObj(pnl.get("productUnits")));
        snap.setTotalOperatingRevenue(bdObj(pnl.get("totalOperatingRevenue")));
        snap.setProductCogs(bdObj(pnl.get("productCogs")));
        snap.setInternalConsumptionsCost(bdObj(pnl.get("internalConsumptionsCost")));
        snap.setGrossProfit(bdObj(pnl.get("grossProfit")));
        snap.setFixedExpenses(bdObj(pnl.get("fixedExpenses")));
        snap.setPayrollExpenses(bdObj(pnl.get("payrollExpenses")));
        snap.setHonorariosExpenses(bdObj(pnl.get("honorariosExpenses")));
        snap.setOtherOperatingExpenses(bdObj(pnl.get("otherOperatingExpenses")));
        snap.setTotalOperatingExpenses(bdObj(pnl.get("totalOperatingExpenses")));
        snap.setOperatingNetProfit(bdObj(pnl.get("operatingNetProfit")));
        snap.setOperatingMarginPct(bdObj(pnl.get("operatingMarginPct")));
        snap.setInventoryPurchasesPaid(bdObj(ce.get("inventoryPurchasesPaid")));
        snap.setOwnerCapitalTotal(bdObj(ce.get("ownerCapitalTotal")));
        snap.setOwnerDrawsTotal(bdObj(ce.get("ownerDrawsTotal")));
        snap.setRetainedCashFlow(bdObj(ce.get("retainedCashFlow")));
        snap.setAttendanceCount(attendanceCount);
        snap.setUniqueCustomersAttended(uniqueAttended);
        snap.setActiveMembersSnapshot(ym.equals(YearMonth.from(AppTime.today())) ? activeMembersNow : snap.getActiveMembersSnapshot());
        snap.setLastComputedAt(now);

        dwSnapshotRepository.save(snap);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DwMonthlySnapshot> getDataWarehouseSnapshots() {
        return dwSnapshotRepository.findAllByOrderByYearMonthDescBranchKeyAsc();
    }

    @Override
    @Transactional(readOnly = true)
    public String exportDataWarehouseUpsertSql() {
        List<DwMonthlySnapshot> all = dwSnapshotRepository.findAllByOrderByYearMonthDescBranchKeyAsc();
        StringBuilder sb = new StringBuilder();
        sb.append("-- Friends Fitness Cloud Data Warehouse Sync (ZERO PII — Aggregated Monthly Facts)\n");
        sb.append("-- Generated at: ").append(AppTime.now()).append(" (America/Guayaquil)\n\n");
        sb.append("BEGIN;\n");
        for (DwMonthlySnapshot s : all) {
            sb.append("INSERT INTO dw_monthly_snapshots (year_month, branch_key, branch_name, ")
              .append("membership_revenue, membership_count, daily_pass_revenue, daily_pass_count, product_revenue, product_units, total_operating_revenue, ")
              .append("product_cogs, internal_consumptions_cost, gross_profit, ")
              .append("fixed_expenses, payroll_expenses, honorarios_expenses, other_operating_expenses, total_operating_expenses, ")
              .append("operating_net_profit, operating_margin_pct, inventory_purchases_paid, ")
              .append("owner_capital_total, owner_draws_total, retained_cash_flow, ")
              .append("attendance_count, unique_customers_attended, active_members_snapshot, last_computed_at) VALUES (")
              .append(sqlStr(s.getYearMonth())).append(", ")
              .append(sqlStr(s.getBranchKey())).append(", ")
              .append(sqlStr(s.getBranchName())).append(", ")
              .append(s.getMembershipRevenue()).append(", ")
              .append(s.getMembershipCount()).append(", ")
              .append(s.getDailyPassRevenue() != null ? s.getDailyPassRevenue() : BigDecimal.ZERO).append(", ")
              .append(s.getDailyPassCount() != null ? s.getDailyPassCount() : 0).append(", ")
              .append(s.getProductRevenue()).append(", ")
              .append(s.getProductUnits()).append(", ")
              .append(s.getTotalOperatingRevenue()).append(", ")
              .append(s.getProductCogs()).append(", ")
              .append(s.getInternalConsumptionsCost()).append(", ")
              .append(s.getGrossProfit()).append(", ")
              .append(s.getFixedExpenses()).append(", ")
              .append(s.getPayrollExpenses()).append(", ")
              .append(s.getHonorariosExpenses()).append(", ")
              .append(s.getOtherOperatingExpenses()).append(", ")
              .append(s.getTotalOperatingExpenses()).append(", ")
              .append(s.getOperatingNetProfit()).append(", ")
              .append(s.getOperatingMarginPct()).append(", ")
              .append(s.getInventoryPurchasesPaid()).append(", ")
              .append(s.getOwnerCapitalTotal()).append(", ")
              .append(s.getOwnerDrawsTotal()).append(", ")
              .append(s.getRetainedCashFlow()).append(", ")
              .append(s.getAttendanceCount()).append(", ")
              .append(s.getUniqueCustomersAttended()).append(", ")
              .append(s.getActiveMembersSnapshot()).append(", ")
              .append("NOW()) ")
              .append("ON CONFLICT (year_month, branch_key) DO UPDATE SET ")
              .append("branch_name = EXCLUDED.branch_name, ")
              .append("membership_revenue = EXCLUDED.membership_revenue, ")
              .append("membership_count = EXCLUDED.membership_count, ")
              .append("daily_pass_revenue = EXCLUDED.daily_pass_revenue, ")
              .append("daily_pass_count = EXCLUDED.daily_pass_count, ")
              .append("product_revenue = EXCLUDED.product_revenue, ")
              .append("product_units = EXCLUDED.product_units, ")
              .append("total_operating_revenue = EXCLUDED.total_operating_revenue, ")
              .append("product_cogs = EXCLUDED.product_cogs, ")
              .append("internal_consumptions_cost = EXCLUDED.internal_consumptions_cost, ")
              .append("gross_profit = EXCLUDED.gross_profit, ")
              .append("fixed_expenses = EXCLUDED.fixed_expenses, ")
              .append("payroll_expenses = EXCLUDED.payroll_expenses, ")
              .append("honorarios_expenses = EXCLUDED.honorarios_expenses, ")
              .append("other_operating_expenses = EXCLUDED.other_operating_expenses, ")
              .append("total_operating_expenses = EXCLUDED.total_operating_expenses, ")
              .append("operating_net_profit = EXCLUDED.operating_net_profit, ")
              .append("operating_margin_pct = EXCLUDED.operating_margin_pct, ")
              .append("inventory_purchases_paid = EXCLUDED.inventory_purchases_paid, ")
              .append("owner_capital_total = EXCLUDED.owner_capital_total, ")
              .append("owner_draws_total = EXCLUDED.owner_draws_total, ")
              .append("retained_cash_flow = EXCLUDED.retained_cash_flow, ")
              .append("attendance_count = EXCLUDED.attendance_count, ")
              .append("unique_customers_attended = EXCLUDED.unique_customers_attended, ")
              .append("active_members_snapshot = EXCLUDED.active_members_snapshot, ")
              .append("last_computed_at = NOW();\n");
        }
        sb.append("COMMIT;\n");
        return sb.toString();
    }

    @Override
    @Transactional
    public Map<String, Object> archiveAndPurgeOldLogs(int retentionMonths, boolean dryRun, String performedBy) {
        if (retentionMonths < 12) {
            throw new IllegalArgumentException("Por seguridad y trazabilidad, la retención mínima de logs operativos es de 12 meses.");
        }
        LocalDateTime cutoff = AppTime.now().minusMonths(retentionMonths);
        long eligibleAccess = accessLogRepository.countByCheckedAtBefore(cutoff);
        long eligibleAudit = systemAuditLogRepository.countByPerformedAtBefore(cutoff);

        int deletedAccess = 0;
        int deletedAudit = 0;

        if (!dryRun && (eligibleAccess > 0 || eligibleAudit > 0)) {
            deletedAccess = accessLogRepository.deleteOlderThan(cutoff);
            deletedAudit = systemAuditLogRepository.deleteOlderThan(cutoff);

            String user = performedBy != null && !performedBy.isBlank() ? performedBy : "sistema";
            DwBackupRun run = new DwBackupRun();
            run.setRunDateTime(AppTime.now());
            run.setRunType("LOG_RETENTION_PURGE");
            run.setStatus("SUCCESS");
            run.setTargetInfo("access_logs + system_audit_logs (>" + retentionMonths + " meses)");
            run.setDetails("Depurados " + deletedAccess + " access_logs y " + deletedAudit
                    + " system_audit_logs anteriores a " + cutoff.toLocalDate() + ". Tablas tributarias SRI (7 años) intactas.");
            run.setPerformedBy(user);
            backupRunRepository.save(run);

            auditLogService.record("operations_retention", run.getId(), "LOG_RETENTION_PURGE", null,
                    Map.of("retentionMonths", retentionMonths, "deletedAccessLogs", deletedAccess,
                            "deletedAuditLogs", deletedAudit, "performedBy", user));
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("dryRun", dryRun);
        res.put("retentionMonths", retentionMonths);
        res.put("cutoffDate", cutoff.toLocalDate());
        res.put("eligibleAccessLogs", eligibleAccess);
        res.put("eligibleAuditLogs", eligibleAudit);
        res.put("deletedAccessLogs", deletedAccess);
        res.put("deletedAuditLogs", deletedAudit);
        res.put("sriTaxTablesProtected", true);
        return res;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DwBackupRunDTO> getRecentBackupRuns() {
        return backupRunRepository.findTop30ByOrderByRunDateTimeDescIdDesc().stream()
                .map(this::toRunDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public DwBackupRunDTO recordBackupRun(DwBackupRunDTO dto, String performedBy) {
        String runType = (dto.getRunType() != null && ALLOWED_RUN_TYPES.contains(dto.getRunType().trim().toUpperCase()))
                ? dto.getRunType().trim().toUpperCase() : "DAILY_BACKUP";
        String status = (dto.getStatus() != null && ALLOWED_STATUSES.contains(dto.getStatus().trim().toUpperCase()))
                ? dto.getStatus().trim().toUpperCase() : "SUCCESS";

        DwBackupRun run = new DwBackupRun();
        run.setRunDateTime(dto.getRunDateTime() != null ? dto.getRunDateTime() : AppTime.now());
        run.setRunType(runType);
        run.setStatus(status);
        run.setFileName(dto.getFileName());
        run.setFileSizeBytes(dto.getFileSizeBytes());
        run.setSha256Checksum(dto.getSha256Checksum());
        run.setEncrypted(Boolean.TRUE.equals(dto.getEncrypted()));
        run.setCloudUploaded(Boolean.TRUE.equals(dto.getCloudUploaded()));
        run.setTargetInfo(dto.getTargetInfo());
        run.setDetails(dto.getDetails());
        run.setPerformedBy(performedBy != null && !performedBy.isBlank() ? performedBy : "sistema");

        DwBackupRun saved = backupRunRepository.save(run);
        return toRunDTO(saved);
    }

    private DwBackupRunDTO toRunDTO(DwBackupRun r) {
        return DwBackupRunDTO.builder()
                .id(r.getId())
                .runDateTime(r.getRunDateTime())
                .runType(r.getRunType())
                .status(r.getStatus())
                .fileName(r.getFileName())
                .fileSizeBytes(r.getFileSizeBytes())
                .sha256Checksum(r.getSha256Checksum())
                .encrypted(Boolean.TRUE.equals(r.getEncrypted()))
                .cloudUploaded(Boolean.TRUE.equals(r.getCloudUploaded()))
                .targetInfo(r.getTargetInfo())
                .details(r.getDetails())
                .performedBy(r.getPerformedBy())
                .build();
    }

    private BigDecimal bdObj(Object val) {
        if (val instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue()).setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private int intObj(Object val) {
        return val instanceof Number n ? n.intValue() : 0;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private String sqlStr(String s) {
        if (s == null) return "''";
        return "'" + s.replace("'", "''") + "'";
    }
}
