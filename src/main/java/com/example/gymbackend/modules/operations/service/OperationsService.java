package com.example.gymbackend.modules.operations.service;

import com.example.gymbackend.modules.operations.dto.DwBackupRunDTO;
import com.example.gymbackend.modules.operations.model.DwMonthlySnapshot;

import java.util.List;
import java.util.Map;

public interface OperationsService {

    Map<String, Object> getDatabaseHealth(int retentionMonths);

    Map<String, Object> refreshDataWarehouse(int monthsBack, String triggeredBy);

    List<DwMonthlySnapshot> getDataWarehouseSnapshots();

    String exportDataWarehouseUpsertSql();

    Map<String, Object> archiveAndPurgeOldLogs(int retentionMonths, boolean dryRun, String performedBy);

    List<DwBackupRunDTO> getRecentBackupRuns();

    DwBackupRunDTO recordBackupRun(DwBackupRunDTO dto, String performedBy);
}
