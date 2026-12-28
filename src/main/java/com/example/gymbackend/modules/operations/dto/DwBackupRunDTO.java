package com.example.gymbackend.modules.operations.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DwBackupRunDTO {
    private Long id;
    private LocalDateTime runDateTime;
    private String runType;
    private String status;
    private String fileName;
    private Long fileSizeBytes;
    private String sha256Checksum;
    private Boolean encrypted;
    private Boolean cloudUploaded;
    private String targetInfo;
    private String details;
    private String performedBy;
}
