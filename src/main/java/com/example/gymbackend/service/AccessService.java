package com.example.gymbackend.service;

import com.example.gymbackend.payload.dto.AccessCheckRequestDTO;
import com.example.gymbackend.payload.dto.AccessCheckResponseDTO;
import com.example.gymbackend.payload.dto.AccessLogDTO;
import com.example.gymbackend.payload.dto.FaceGalleryItemDTO;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface AccessService {
    AccessCheckResponseDTO checkAccess(AccessCheckRequestDTO request);
    List<FaceGalleryItemDTO> getFaceGallery();
    List<FaceGalleryItemDTO> getPendingFaceEnrollment();
    List<AccessLogDTO> getRecentAccessLogs();
    Map<String, Object> getGalleryVersion();
    Map<String, Object> getAccessLogsReport(LocalDate fromDate, LocalDate toDate, Long branchId, String search);
    List<AccessLogDTO> getCustomerAccessLogs(Long customerId);
}
