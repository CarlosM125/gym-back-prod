package com.example.gymbackend.modules.operations;

import com.example.gymbackend.modules.finance.service.FinancialReportingService;
import com.example.gymbackend.modules.operations.dto.DwBackupRunDTO;
import com.example.gymbackend.modules.operations.model.DwBackupRun;
import com.example.gymbackend.modules.operations.model.DwMonthlySnapshot;
import com.example.gymbackend.modules.operations.repository.DwBackupRunRepository;
import com.example.gymbackend.modules.operations.repository.DwMonthlySnapshotRepository;
import com.example.gymbackend.modules.operations.service.OperationsServiceImpl;
import com.example.gymbackend.repository.AccessLogRepository;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.repository.CustomerRepository;
import com.example.gymbackend.repository.MembershipRepository;
import com.example.gymbackend.repository.SystemAuditLogRepository;
import com.example.gymbackend.service.AuditLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OperationsModuleTest {

    @Mock private DwMonthlySnapshotRepository dwSnapshotRepository;
    @Mock private DwBackupRunRepository backupRunRepository;
    @Mock private FinancialReportingService financialReportingService;
    @Mock private AccessLogRepository accessLogRepository;
    @Mock private SystemAuditLogRepository systemAuditLogRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private MembershipRepository membershipRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private OperationsServiceImpl operationsService;

    @Test
    void refreshDataWarehouseAndExportSql_generatesZeroPiiIdempotentUpsert() {
        when(branchRepository.findAll()).thenReturn(List.of());
        when(membershipRepository.findAll()).thenReturn(List.of());
        when(accessLogRepository.findFilteredLogs(any(), any(), isNull(), isNull())).thenReturn(List.of());
        when(dwSnapshotRepository.findByYearMonthAndBranchKey(anyString(), eq("ALL"))).thenReturn(Optional.empty());
        Map<String, Object> pnlMap = Map.ofEntries(
                Map.entry("membershipRevenue", 1200.0),
                Map.entry("membershipCount", 40),
                Map.entry("productRevenue", 150.0),
                Map.entry("productUnits", 100),
                Map.entry("totalOperatingRevenue", 1350.0),
                Map.entry("productCogs", 50.0),
                Map.entry("internalConsumptionsCost", 10.0),
                Map.entry("grossProfit", 1290.0),
                Map.entry("fixedExpenses", 400.0),
                Map.entry("payrollExpenses", 300.0),
                Map.entry("honorariosExpenses", 100.0),
                Map.entry("otherOperatingExpenses", 40.0),
                Map.entry("totalOperatingExpenses", 840.0),
                Map.entry("operatingNetProfit", 450.0),
                Map.entry("operatingMarginPct", 33.33)
        );
        when(financialReportingService.getProfitAndLoss(any(), any(), isNull())).thenReturn(Map.of(
                "pnl", pnlMap,
                "cashAndEquity", Map.of(
                        "inventoryPurchasesPaid", 60.0,
                        "ownerCapitalTotal", 0.0,
                        "ownerDrawsTotal", 150.0,
                        "retainedCashFlow", 300.0
                )
        ));

        DwMonthlySnapshot savedSnap = new DwMonthlySnapshot();
        savedSnap.setYearMonth("2026-12");
        savedSnap.setBranchKey("ALL");
        savedSnap.setBranchName("Todas las sucursales");
        savedSnap.setTotalOperatingRevenue(new BigDecimal("1350.00"));
        savedSnap.setOperatingNetProfit(new BigDecimal("450.00"));
        savedSnap.setOwnerDrawsTotal(new BigDecimal("150.00"));
        savedSnap.setRetainedCashFlow(new BigDecimal("300.00"));
        savedSnap.setLastComputedAt(LocalDateTime.now());

        when(dwSnapshotRepository.save(any(DwMonthlySnapshot.class))).thenAnswer(inv -> inv.getArgument(0));
        when(dwSnapshotRepository.findAllByOrderByYearMonthDescBranchKeyAsc()).thenReturn(List.of(savedSnap));
        when(backupRunRepository.save(any(DwBackupRun.class))).thenAnswer(inv -> {
            DwBackupRun r = inv.getArgument(0);
            r.setId(1L);
            return r;
        });

        Map<String, Object> refresh = operationsService.refreshDataWarehouse(1, "admin");
        assertEquals(1, refresh.get("snapshotsUpserted"));

        String sql = operationsService.exportDataWarehouseUpsertSql();
        assertTrue(sql.contains("INSERT INTO dw_monthly_snapshots"));
        assertTrue(sql.contains("ON CONFLICT (year_month, branch_key) DO UPDATE SET"));
        assertTrue(sql.contains("'2026-12'"));
        assertTrue(sql.contains("450.00"));
    }

    @Test
    void retentionPurge_enforcesMinimum12MonthsAndSupportsDryRunAndExecution() {
        // Guardrail: cannot purge logs younger than 12 months
        assertThrows(IllegalArgumentException.class,
                () -> operationsService.archiveAndPurgeOldLogs(6, true, "admin"));

        when(accessLogRepository.countByCheckedAtBefore(any())).thenReturn(500L);
        when(systemAuditLogRepository.countByPerformedAtBefore(any())).thenReturn(120L);

        // Dry run does NOT delete anything
        Map<String, Object> preview = operationsService.archiveAndPurgeOldLogs(24, true, "admin");
        assertEquals(true, preview.get("dryRun"));
        assertEquals(500L, preview.get("eligibleAccessLogs"));
        assertEquals(120L, preview.get("eligibleAuditLogs"));
        assertEquals(0, preview.get("deletedAccessLogs"));
        verify(accessLogRepository, never()).deleteOlderThan(any());

        // Real execution deletes only non-tributary logs and audits the run
        when(accessLogRepository.deleteOlderThan(any())).thenReturn(500);
        when(systemAuditLogRepository.deleteOlderThan(any())).thenReturn(120);
        when(backupRunRepository.save(any(DwBackupRun.class))).thenAnswer(inv -> {
            DwBackupRun r = inv.getArgument(0);
            r.setId(9L);
            return r;
        });

        Map<String, Object> executed = operationsService.archiveAndPurgeOldLogs(24, false, "admin");
        assertEquals(500, executed.get("deletedAccessLogs"));
        assertEquals(120, executed.get("deletedAuditLogs"));
        assertEquals(true, executed.get("sriTaxTablesProtected"));
        verify(auditLogService).record(eq("operations_retention"), eq(9L), eq("LOG_RETENTION_PURGE"), isNull(), anyMap());
    }

    @Test
    void recordBackupRun_persistsEncryptedMetadata() {
        when(backupRunRepository.save(any(DwBackupRun.class))).thenAnswer(inv -> {
            DwBackupRun r = inv.getArgument(0);
            r.setId(44L);
            return r;
        });

        DwBackupRunDTO res = operationsService.recordBackupRun(DwBackupRunDTO.builder()
                .runType("DAILY_BACKUP")
                .status("SUCCESS")
                .fileName("gym_local_2026-12-25.dump.enc")
                .fileSizeBytes(245000L)
                .sha256Checksum("abc123def456")
                .encrypted(true)
                .cloudUploaded(true)
                .build(), "cron");

        assertEquals(44L, res.getId());
        assertTrue(Boolean.TRUE.equals(res.getEncrypted()));
        assertTrue(Boolean.TRUE.equals(res.getCloudUploaded()));
    }
}
