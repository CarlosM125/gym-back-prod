package com.example.gymbackend.service;

import com.example.gymbackend.payload.dto.AccessCheckRequestDTO;
import com.example.gymbackend.payload.dto.AccessCheckResponseDTO;
import com.example.gymbackend.payload.dto.AccessLogDTO;
import com.example.gymbackend.payload.dto.FaceGalleryItemDTO;

import java.util.List;

public interface AccessService {
    AccessCheckResponseDTO checkAccess(AccessCheckRequestDTO request);
    List<FaceGalleryItemDTO> getFaceGallery();
    List<FaceGalleryItemDTO> getPendingFaceEnrollment();
    List<AccessLogDTO> getRecentAccessLogs();
    java.util.Map<String, Object> getGalleryVersion();
}
