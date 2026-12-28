package com.example.gymbackend.controller;

import com.example.gymbackend.payload.dto.CustomerDTO;
import com.example.gymbackend.payload.dto.CustomerDataExportDTO;
import com.example.gymbackend.payload.response.ApiResponse;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;
    private final AuditLogService auditLogService;

    @PostMapping
    public ResponseEntity<ApiResponse<CustomerDTO>> registerCustomer(@RequestBody CustomerDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(customerService.registerCustomer(dto), "Customer registered successfully"));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<CustomerDTO>>> getAllCustomers() {
        return ResponseEntity.ok(ApiResponse.success(customerService.getAllCustomers(), "Customers fetched"));
    }

    @GetMapping("/paged")
    public ResponseEntity<ApiResponse<org.springframework.data.domain.Page<CustomerDTO>>> getCustomersPaged(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "ALL") String filterStatus) {
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(page, size, org.springframework.data.domain.Sort.by("id").descending());
        return ResponseEntity.ok(ApiResponse.success(customerService.getCustomersPaged(search, filterStatus, pageable), "Customers fetched"));
    }

    @GetMapping("/by-document/{documentId}")
    public ResponseEntity<ApiResponse<CustomerDTO>> getByDocument(@PathVariable String documentId) {
        return ResponseEntity.ok(ApiResponse.success(
                customerService.getCustomerByDocumentId(documentId), "Customer found"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<CustomerDTO>> updateCustomer(@PathVariable Long id, @RequestBody CustomerDTO dto) {
        return ResponseEntity.ok(ApiResponse.success(
                customerService.updateCustomer(id, dto), "Customer updated successfully"));
    }

    @PutMapping("/{id}/face-descriptor")
    public ResponseEntity<ApiResponse<CustomerDTO>> updateFaceDescriptor(
            @PathVariable Long id,
            @RequestBody Map<String, Object> payload) {
        String faceDescriptor = payload.get("faceDescriptor") != null ? payload.get("faceDescriptor").toString() : null;
        String profileImageUrl = payload.get("profileImageUrl") != null ? payload.get("profileImageUrl").toString() : null;
        Boolean biometricConsentGiven = parseOptionalBoolean(payload.get("biometricConsentGiven"));
        String privacyPolicyVersion = payload.get("privacyPolicyVersion") != null ? payload.get("privacyPolicyVersion").toString() : null;
        return ResponseEntity.ok(ApiResponse.success(
                customerService.updateFaceDescriptor(id, faceDescriptor, profileImageUrl, biometricConsentGiven, privacyPolicyVersion),
                "Face descriptor updated successfully"));
    }

    @DeleteMapping("/{id}/biometrics")
    public ResponseEntity<ApiResponse<CustomerDTO>> revokeBiometrics(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                customerService.revokeBiometrics(id),
                "Datos biométricos y fotografía facial revocados correctamente según la LOPDP."));
    }

    @GetMapping("/{id}/export")
    public ResponseEntity<ApiResponse<CustomerDataExportDTO>> exportCustomerData(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                customerService.exportCustomerData(id),
                "Exportación de datos personales generada según Art. 13 y 17 LOPDP."));
    }

    @GetMapping("/biometrics/inactive-summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getInactiveBiometricsSummary(
            @RequestParam(defaultValue = "12") int months) {
        return ResponseEntity.ok(ApiResponse.success(
                customerService.getInactiveBiometricsSummary(months),
                "Resumen de retención biométrica calculado."));
    }

    @PostMapping("/biometrics/purge-inactive")
    public ResponseEntity<ApiResponse<Map<String, Object>>> purgeInactiveBiometrics(
            @RequestParam(defaultValue = "12") int months) {
        return ResponseEntity.ok(ApiResponse.success(
                customerService.purgeInactiveBiometrics(months),
                "Purga de datos biométricos inactivos ejecutada."));
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getRecentAuditLogs() {
        return ResponseEntity.ok(ApiResponse.success(
                auditLogService.getRecentAuditLogs(),
                "Registros de auditoría LOPDP obtenidos."));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteCustomer(@PathVariable Long id) {
        customerService.deleteCustomer(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Customer successfully anonymized and logically deleted."));
    }

    private Boolean parseOptionalBoolean(Object value) {
        if (value == null) return null;
        if (value instanceof Boolean b) return b;
        return Boolean.parseBoolean(value.toString());
    }
}
