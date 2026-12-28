package com.example.gymbackend.modules.operations.controller;

import com.example.gymbackend.modules.operations.dto.DwBackupRunDTO;
import com.example.gymbackend.modules.operations.model.DwMonthlySnapshot;
import com.example.gymbackend.modules.operations.service.OperationsService;
import com.example.gymbackend.payload.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/operations")
@RequiredArgsConstructor
public class OperationsController {

    private final OperationsService operationsService;

    @GetMapping("/db-health")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDatabaseHealth(
            @RequestParam(defaultValue = "24") int retentionMonths) {
        return ResponseEntity.ok(ApiResponse.success(
                operationsService.getDatabaseHealth(retentionMonths),
                "Diagnóstico de salud y almacenamiento de base de datos cargado"));
    }

    @GetMapping("/dw/snapshots")
    public ResponseEntity<ApiResponse<List<DwMonthlySnapshot>>> getDataWarehouseSnapshots() {
        return ResponseEntity.ok(ApiResponse.success(
                operationsService.getDataWarehouseSnapshots(),
                "Snapshots mensuales del Data Warehouse cargados"));
    }

    @PostMapping("/dw/refresh")
    public ResponseEntity<ApiResponse<Map<String, Object>>> refreshDataWarehouse(
            @RequestParam(defaultValue = "12") int monthsBack,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                operationsService.refreshDataWarehouse(monthsBack, user),
                "Data Warehouse mensual actualizado sin PII"));
    }

    @GetMapping("/dw/export-sql")
    public ResponseEntity<byte[]> exportDataWarehouseSql() {
        String sql = operationsService.exportDataWarehouseUpsertSql();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"friends_fitness_dw_sync.sql\"")
                .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8))
                .body(sql.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/archive/purge-logs")
    public ResponseEntity<ApiResponse<Map<String, Object>>> archiveAndPurgeOldLogs(
            @RequestParam(defaultValue = "24") int retentionMonths,
            @RequestParam(defaultValue = "true") boolean dryRun,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                operationsService.archiveAndPurgeOldLogs(retentionMonths, dryRun, user),
                dryRun ? "Simulación de depuración de logs completada" : "Depuración de logs operativos antiguos ejecutada"));
    }

    @GetMapping("/runs")
    public ResponseEntity<ApiResponse<List<DwBackupRunDTO>>> getRecentBackupRuns() {
        return ResponseEntity.ok(ApiResponse.success(
                operationsService.getRecentBackupRuns(),
                "Historial de respaldos y ETL cargado"));
    }

    @PostMapping("/runs")
    public ResponseEntity<ApiResponse<DwBackupRunDTO>> recordBackupRun(
            @RequestBody DwBackupRunDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        operationsService.recordBackupRun(dto, user),
                        "Ejecución de respaldo/operación registrada"));
    }
}
