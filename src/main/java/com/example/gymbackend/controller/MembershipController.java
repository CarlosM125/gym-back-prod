package com.example.gymbackend.controller;

import com.example.gymbackend.payload.dto.MembershipDTO;
import com.example.gymbackend.payload.response.ApiResponse;
import com.example.gymbackend.service.MembershipService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/memberships")
@RequiredArgsConstructor
public class MembershipController {

    private final MembershipService membershipService;

    @PostMapping("/renew")
    public ResponseEntity<ApiResponse<MembershipDTO>> renewMembership(@RequestBody MembershipDTO dto) {
        MembershipDTO saved = membershipService.createOrRenewMembership(dto);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(saved, "Membership successfully renewed"));
    }

    @PutMapping("/customer/{id}/start-date")
    public ResponseEntity<ApiResponse<MembershipDTO>> updateActiveMembershipStartDate(
            @PathVariable Long id,
            @RequestBody Map<String, String> payload) {
        String rawStartDate = payload != null ? payload.get("startDate") : null;
        if (rawStartDate == null || rawStartDate.isBlank()) {
            throw new IllegalArgumentException("La fecha de inicio de la membresía es obligatoria (formato YYYY-MM-DD).");
        }
        final LocalDate newStartDate;
        try {
            newStartDate = LocalDate.parse(rawStartDate.trim());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Formato de fecha de inicio inválido. Usa el formato YYYY-MM-DD.");
        }
        return ResponseEntity.ok(ApiResponse.success(
                membershipService.updateActiveMembershipStartDate(id, newStartDate), 
                "Membership start date updated"
        ));
    }

    @GetMapping("/expiring-today")
    public ResponseEntity<ApiResponse<List<MembershipDTO>>> getExpiringToday() {
        return ResponseEntity.ok(ApiResponse.success(membershipService.getExpiringToday(), "Expiring memberships fetched successfully"));
    }

    @GetMapping("/expiring")
    public ResponseEntity<ApiResponse<List<MembershipDTO>>> getExpiring(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ResponseEntity.ok(ApiResponse.success(
                membershipService.getExpiringBetween(fromDate, toDate), "Expiring memberships fetched"));
    }

    @GetMapping("/historical-stats")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getHistoricalStats(@RequestParam(defaultValue = "2026") int year) {
        return ResponseEntity.ok(ApiResponse.success(membershipService.getFinancialStatsByYear(year), "Historical statistics loaded"));
    }

    @GetMapping("/dashboard-stats")
    public ResponseEntity<ApiResponse<com.example.gymbackend.payload.dto.DashboardStatsDTO>> getDashboardStats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) Long planId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(ApiResponse.success(
                membershipService.getDashboardStats(startDate, endDate, branchId, planId, status), 
                "Dashboard statistics loaded"));
    }

    @GetMapping("/plans")
    public ResponseEntity<ApiResponse<List<com.example.gymbackend.payload.dto.MembershipPlanDTO>>> getPlans() {
        return ResponseEntity.ok(ApiResponse.success(membershipService.getAllPlans(), "Plans loaded"));
    }

    @PostMapping("/plans")
    public ResponseEntity<ApiResponse<com.example.gymbackend.payload.dto.MembershipPlanDTO>> createPlan(@RequestBody com.example.gymbackend.payload.dto.MembershipPlanDTO dto) {
        return ResponseEntity.ok(ApiResponse.success(membershipService.createPlan(dto), "Plan created"));
    }

    @PutMapping("/plans/{id}")
    public ResponseEntity<ApiResponse<com.example.gymbackend.payload.dto.MembershipPlanDTO>> updatePlan(@PathVariable Long id, @RequestBody com.example.gymbackend.payload.dto.MembershipPlanDTO dto) {
        return ResponseEntity.ok(ApiResponse.success(membershipService.updatePlan(id, dto), "Plan updated"));
    }

    @GetMapping("/history/customer/{customerId}")
    public ResponseEntity<ApiResponse<List<com.example.gymbackend.payload.dto.CustomerHistoryDTO>>> getCustomerHistory(@PathVariable Long customerId) {
        return ResponseEntity.ok(ApiResponse.success(membershipService.getCustomerHistory(customerId), "Customer history loaded"));
    }

    @PutMapping("/transactions/{id}/cancel")
    public ResponseEntity<ApiResponse<com.example.gymbackend.payload.dto.CustomerHistoryDTO>> cancelTransaction(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> payload) {
        String reason = payload != null ? payload.get("reason") : null;
        return ResponseEntity.ok(ApiResponse.success(
                membershipService.cancelTransaction(id, reason),
                "Cobro de membresía anulado correctamente"
        ));
    }
}
