package com.example.gymbackend.controller;

import com.example.gymbackend.model.Branch;
import com.example.gymbackend.model.KioskDevice;
import com.example.gymbackend.payload.response.ApiResponse;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.repository.KioskDeviceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/kiosk-devices")
@RequiredArgsConstructor
public class KioskDeviceController {

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("America/Guayaquil");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final KioskDeviceRepository kioskDeviceRepository;
    private final BranchRepository branchRepository;

    @GetMapping("/validate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> validateAccess(Authentication authentication) {
        Map<String, Object> info = new HashMap<>();
        info.put("valid", true);
        info.put("principal", authentication != null ? authentication.getName() : "unknown");
        return ResponseEntity.ok(ApiResponse.success(info, "Kiosk access valid"));
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getAllDevices() {
        List<Map<String, Object>> list = kioskDeviceRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toMap)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(list, "Kiosk devices loaded"));
    }

    @PostMapping
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createDevice(@RequestBody Map<String, Object> payload) {
        String name = payload.get("name") != null ? payload.get("name").toString().trim() : "";
        if (name.isEmpty()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("El nombre del dispositivo es obligatorio"));
        }

        KioskDevice device = new KioskDevice();
        device.setName(name);
        device.setApiKey(generateApiKey());
        device.setIsActive(true);
        device.setCreatedAt(LocalDateTime.now(DEFAULT_ZONE));

        if (payload.get("branchId") != null && !payload.get("branchId").toString().isBlank()) {
            Long branchId = Long.valueOf(payload.get("branchId").toString());
            Branch branch = branchRepository.findById(branchId).orElse(null);
            device.setBranch(branch);
        }

        KioskDevice saved = kioskDeviceRepository.save(device);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(toMap(saved), "Llave de kiosco creada"));
    }

    @PutMapping("/{id}/toggle")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> toggleDevice(@PathVariable Long id) {
        KioskDevice device = kioskDeviceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Dispositivo no encontrado"));
        boolean current = device.getIsActive() == null || device.getIsActive();
        device.setIsActive(!current);
        KioskDevice saved = kioskDeviceRepository.save(device);
        return ResponseEntity.ok(ApiResponse.success(toMap(saved), "Estado actualizado"));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> deleteDevice(@PathVariable Long id) {
        kioskDeviceRepository.deleteById(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Dispositivo eliminado"));
    }

    private String generateApiKey() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return "gymk_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private Map<String, Object> toMap(KioskDevice d) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", d.getId());
        m.put("name", d.getName());
        m.put("apiKey", d.getApiKey());
        m.put("isActive", d.getIsActive() == null || d.getIsActive());
        m.put("branchId", d.getBranch() != null ? d.getBranch().getId() : null);
        m.put("branchName", d.getBranch() != null ? d.getBranch().getName() : null);
        m.put("lastUsedAt", d.getLastUsedAt());
        m.put("createdAt", d.getCreatedAt());
        return m;
    }
}
