package com.example.gymbackend.controller;

import com.example.gymbackend.payload.dto.AccessCheckRequestDTO;
import com.example.gymbackend.payload.dto.AccessCheckResponseDTO;
import com.example.gymbackend.payload.dto.AccessLogDTO;
import com.example.gymbackend.payload.dto.FaceGalleryItemDTO;
import com.example.gymbackend.payload.response.ApiResponse;
import com.example.gymbackend.service.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/access")
@RequiredArgsConstructor
public class AccessController {

    private final AccessService accessService;

    @PostMapping("/check")
    public ResponseEntity<ApiResponse<AccessCheckResponseDTO>> checkAccess(@RequestBody AccessCheckRequestDTO request) {
        return ResponseEntity.ok(ApiResponse.success(accessService.checkAccess(request), "Access check completed"));
    }

    @GetMapping("/face-gallery")
    public ResponseEntity<ApiResponse<List<FaceGalleryItemDTO>>> getFaceGallery() {
        return ResponseEntity.ok(ApiResponse.success(accessService.getFaceGallery(), "Face gallery loaded"));
    }

    @GetMapping("/pending-enrollment")
    public ResponseEntity<ApiResponse<List<FaceGalleryItemDTO>>> getPendingEnrollment() {
        return ResponseEntity.ok(ApiResponse.success(accessService.getPendingFaceEnrollment(), "Pending face enrollments loaded"));
    }

    @GetMapping("/recent")
    public ResponseEntity<ApiResponse<List<AccessLogDTO>>> getRecentLogs() {
        return ResponseEntity.ok(ApiResponse.success(accessService.getRecentAccessLogs(), "Recent access logs loaded"));
    }

    @GetMapping("/gallery-version")
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> getGalleryVersion() {
        return ResponseEntity.ok(ApiResponse.success(accessService.getGalleryVersion(), "Gallery version loaded"));
    }
}
