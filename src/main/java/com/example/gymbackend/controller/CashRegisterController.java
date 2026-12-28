package com.example.gymbackend.controller;

import com.example.gymbackend.payload.response.ApiResponse;
import com.example.gymbackend.service.CashRegisterService;
import com.example.gymbackend.service.ResendEmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/cash-register")
@RequiredArgsConstructor
public class CashRegisterController {

    private final CashRegisterService cashRegisterService;
    private final ResendEmailService resendEmailService;

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCashSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long branchId) {
        return ResponseEntity.ok(ApiResponse.success(
                cashRegisterService.getCashSummary(fromDate, toDate, branchId),
                "Cash register summary loaded"));
    }

    @GetMapping("/daily-report/preview")
    public ResponseEntity<ApiResponse<Map<String, Object>>> previewDailyReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long branchId) {
        String html = cashRegisterService.renderDailyReportHtml(date, branchId);
        Map<String, Object> data = new HashMap<>();
        data.put("html", html);
        data.put("emailConfigured", resendEmailService.isConfigured());
        data.put("defaultRecipients", resendEmailService.resolveRecipients(null));
        return ResponseEntity.ok(ApiResponse.success(data, "Daily cash report preview generated"));
    }

    @PostMapping("/send-daily-report")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendDailyReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean force,
            @RequestBody(required = false) Map<String, Object> body,
            Authentication authentication) {

        String overrideRecipients = body != null && body.get("recipients") != null
                ? body.get("recipients").toString()
                : null;
        if (date == null && body != null && body.get("date") != null && !body.get("date").toString().isBlank()) {
            date = LocalDate.parse(body.get("date").toString());
        }
        if (branchId == null && body != null && body.get("branchId") != null && !body.get("branchId").toString().isBlank()) {
            branchId = Long.valueOf(body.get("branchId").toString());
        }
        if (!force && body != null && Boolean.TRUE.equals(body.get("force"))) {
            force = true;
        }

        boolean isCron = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_CRON".equals(a.getAuthority()));
        String triggerSource = isCron ? "CRON" : "MANUAL";
        String triggeredBy = authentication != null ? authentication.getName() : "cron";

        Map<String, Object> result = cashRegisterService.sendDailyReport(
                date, branchId, overrideRecipients, force, triggerSource, triggeredBy);

        String msg = Boolean.TRUE.equals(result.get("alreadySent"))
                ? "El cierre de este día ya había sido enviado previamente"
                : "Cierre de caja enviado por correo exitosamente";
        return ResponseEntity.ok(ApiResponse.success(result, msg));
    }

    @GetMapping("/reports")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getRecentReports() {
        return ResponseEntity.ok(ApiResponse.success(
                cashRegisterService.getRecentReports(),
                "Recent daily cash reports loaded"));
    }
}
