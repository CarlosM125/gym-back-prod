package com.example.gymbackend.service;

import com.example.gymbackend.config.AuditConfig;
import com.example.gymbackend.model.SystemAuditLog;
import com.example.gymbackend.model.User;
import com.example.gymbackend.repository.SystemAuditLogRepository;
import com.example.gymbackend.repository.UserRepository;
import com.example.gymbackend.util.AppTime;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final SystemAuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    /**
     * Records a non-PII operational/LOPDP audit event into system_audit_logs.
     * Note: production schema constrains table_name to varchar(50) and action to varchar(20).
     */
    public void record(String tableName, Long recordId, String action, Map<String, Object> oldData, Map<String, Object> newData) {
        try {
            SystemAuditLog entry = new SystemAuditLog();
            entry.setTableName(truncate(tableName, 50));
            entry.setRecordId(recordId);
            entry.setAction(truncate(action, 20));
            entry.setOldData(oldData != null ? objectMapper.writeValueAsString(oldData) : null);
            entry.setNewData(newData != null ? objectMapper.writeValueAsString(newData) : null);
            entry.setPerformedBy(AuditConfig.resolveCurrentAuditorId());
            entry.setPerformedAt(AppTime.now());
            auditLogRepository.save(entry);
        } catch (Exception e) {
            log.error("Failed to persist SystemAuditLog [table={}, recordId={}, action={}]: {}",
                    tableName, recordId, action, e.getMessage());
        }
    }

    public List<Map<String, Object>> getRecentAuditLogs() {
        List<SystemAuditLog> logs = auditLogRepository.findTop100ByOrderByPerformedAtDesc();
        Map<Long, String> userMap = userRepository.findAll().stream()
                .collect(Collectors.toMap(User::getId, User::getUsername, (a, b) -> a));

        return logs.stream().map(entry -> {
            Map<String, Object> row = new HashMap<>();
            row.put("id", entry.getId());
            row.put("tableName", entry.getTableName());
            row.put("recordId", entry.getRecordId());
            row.put("action", entry.getAction());
            row.put("oldData", entry.getOldData());
            row.put("newData", entry.getNewData());
            row.put("performedBy", entry.getPerformedBy());
            row.put("performedByLabel", resolveActorLabel(entry.getPerformedBy(), userMap));
            row.put("performedAt", entry.getPerformedAt());
            return row;
        }).collect(Collectors.toList());
    }

    private String resolveActorLabel(Long performedBy, Map<Long, String> userMap) {
        if (performedBy == null) return "Sistema";
        if (performedBy == -1L) return "Sistema / Anónimo";
        if (performedBy == -2L) return "Kiosco Facial";
        if (performedBy == -3L) return "Tarea Programada (CRON)";
        if (performedBy == 0L) return "Usuario ERP";
        return userMap.getOrDefault(performedBy, "Usuario #" + performedBy);
    }

    private String truncate(String value, int maxLen) {
        if (value == null) return null;
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
