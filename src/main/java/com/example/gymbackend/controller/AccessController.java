package com.example.gymbackend.controller;

import com.example.gymbackend.payload.dto.AccessCheckRequestDTO;
import com.example.gymbackend.payload.dto.AccessCheckResponseDTO;
import com.example.gymbackend.payload.dto.AccessLogDTO;
import com.example.gymbackend.payload.dto.FaceGalleryItemDTO;
import com.example.gymbackend.payload.response.ApiResponse;
import com.example.gymbackend.service.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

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
    public ResponseEntity<ApiResponse<Map<String, Object>>> getGalleryVersion() {
        return ResponseEntity.ok(ApiResponse.success(accessService.getGalleryVersion(), "Gallery version loaded"));
    }

    @GetMapping("/logs")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAccessLogsReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(ApiResponse.success(
                accessService.getAccessLogsReport(fromDate, toDate, branchId, search),
                "Access logs report loaded"));
    }

    @GetMapping("/customer/{customerId}")
    public ResponseEntity<ApiResponse<List<AccessLogDTO>>> getCustomerAccessLogs(@PathVariable Long customerId) {
        return ResponseEntity.ok(ApiResponse.success(
                accessService.getCustomerAccessLogs(customerId),
                "Customer access logs loaded"));
    }
}
