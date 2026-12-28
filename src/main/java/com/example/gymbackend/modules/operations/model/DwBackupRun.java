package com.example.gymbackend.modules.operations.model;

import com.example.gymbackend.model.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Bitácora auditable de respaldos 3-2-1, sincronizaciones ETL al Data Warehouse y archivos anuales.
 */
@Entity
@Table(name = "dw_backup_runs", indexes = {
    @Index(name = "idx_dw_backup_runs_dt", columnList = "run_date_time")
})
@Getter
@Setter
public class DwBackupRun extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_date_time", nullable = false)
    private LocalDateTime runDateTime;

    /**
     * DAILY_BACKUP, ANNUAL_ARCHIVE, DW_ETL_SYNC, LOG_RETENTION_PURGE, RESTORE_VERIFY
     */
    @Column(name = "run_type", nullable = false, length = 30)
    private String runType = "DAILY_BACKUP";

    /**
     * SUCCESS, WARNING, FAILED
     */
    @Column(nullable = false, length = 20)
    private String status = "SUCCESS";

    @Column(name = "file_name", length = 220)
    private String fileName;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @Column(name = "sha256_checksum", length = 64)
    private String sha256Checksum;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private Boolean encrypted = false;

    @Column(name = "cloud_uploaded", nullable = false, columnDefinition = "boolean default false")
    private Boolean cloudUploaded = false;

    @Column(name = "target_info", length = 200)
    private String targetInfo;

    @Column(length = 400)
    private String details;

    @Column(name = "performed_by", length = 100)
    private String performedBy;
}
