package com.example.gymbackend.modules.payroll.controller;

import com.example.gymbackend.modules.payroll.dto.EmployeeDTO;
import com.example.gymbackend.modules.payroll.dto.EmployeeLeaveDTO;
import com.example.gymbackend.modules.payroll.dto.EmployeeLoanDTO;
import com.example.gymbackend.modules.payroll.dto.EmployeeVacationDTO;
import com.example.gymbackend.modules.payroll.dto.PayrollAdvanceDTO;
import com.example.gymbackend.modules.payroll.dto.PayrollPaymentDTO;
import com.example.gymbackend.modules.payroll.dto.PayrollSettingsDTO;
import com.example.gymbackend.modules.payroll.dto.ProfessionalInvoiceDTO;
import com.example.gymbackend.modules.payroll.dto.ProfessionalProviderDTO;
import com.example.gymbackend.modules.payroll.dto.ProfitSharingPreviewDTO;
import com.example.gymbackend.modules.payroll.dto.SettlementPreviewDTO;
import com.example.gymbackend.modules.payroll.service.PayrollService;
import com.example.gymbackend.modules.payroll.service.ProfessionalServicesService;
import com.example.gymbackend.payload.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/payroll")
@RequiredArgsConstructor
public class PayrollController {

    private final PayrollService payrollService;
    private final ProfessionalServicesService professionalServicesService;

    // =========================================================================
    // EMPLOYEES
    // =========================================================================

    @GetMapping("/employees")
    public ResponseEntity<ApiResponse<List<EmployeeDTO>>> getEmployees(
            @RequestParam(defaultValue = "true") boolean includeInactive) {
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.getEmployees(includeInactive),
                "Personal cargado"));
    }

    @PostMapping("/employees")
    public ResponseEntity<ApiResponse<EmployeeDTO>> createEmployee(@RequestBody EmployeeDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(payrollService.createEmployee(dto), "Colaborador registrado"));
    }

    @PutMapping("/employees/{id}")
    public ResponseEntity<ApiResponse<EmployeeDTO>> updateEmployee(
            @PathVariable Long id,
            @RequestBody EmployeeDTO dto) {
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.updateEmployee(id, dto),
                "Colaborador actualizado"));
    }

    // =========================================================================
    // ADVANCES & INSTALLMENT LOANS
    // =========================================================================

    @GetMapping("/advances")
    public ResponseEntity<ApiResponse<List<PayrollAdvanceDTO>>> getAdvances(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.getAdvances(fromDate, toDate, employeeId, status),
                "Adelantos cargados"));
    }

    @PostMapping("/advances")
    public ResponseEntity<ApiResponse<PayrollAdvanceDTO>> registerAdvance(
            @RequestBody PayrollAdvanceDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(payrollService.registerAdvance(dto, user), "Adelanto registrado en caja"));
    }

    @PutMapping("/advances/{id}/cancel")
    public ResponseEntity<ApiResponse<PayrollAdvanceDTO>> cancelAdvance(
            @PathVariable Long id,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.cancelAdvance(id, user),
                "Adelanto anulado"));
    }

    @GetMapping("/loans")
    public ResponseEntity<ApiResponse<List<EmployeeLoanDTO>>> getLoans(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.getLoans(employeeId, status),
                "Préstamos y retenciones cargados"));
    }

    @PostMapping("/loans")
    public ResponseEntity<ApiResponse<EmployeeLoanDTO>> registerLoan(
            @RequestBody EmployeeLoanDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(payrollService.registerLoan(dto, user), "Préstamo / retención registrada"));
    }

    @PutMapping("/loans/{id}/cancel")
    public ResponseEntity<ApiResponse<EmployeeLoanDTO>> cancelLoan(
            @PathVariable Long id,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.cancelLoan(id, user),
                "Préstamo anulado"));
    }

    // =========================================================================
    // PAYROLL PAYMENTS & WORKFLOW
    // =========================================================================

    @GetMapping("/payments")
    public ResponseEntity<ApiResponse<List<PayrollPaymentDTO>>> getPayments(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) Long branchId) {
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.getPayments(fromDate, toDate, employeeId, branchId),
                "Pagos de nómina cargados"));
    }

    @PostMapping("/payments")
    public ResponseEntity<ApiResponse<PayrollPaymentDTO>> registerPayment(
            @RequestBody PayrollPaymentDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(payrollService.registerPayment(dto, user), "Rol de pago registrado"));
    }

    @PutMapping("/payments/{id}/approve")
    public ResponseEntity<ApiResponse<PayrollPaymentDTO>> approvePayment(
            @PathVariable Long id,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.approvePayment(id, user),
                "Rol de pago aprobado"));
    }

    @PutMapping("/payments/{id}/pay")
    public ResponseEntity<ApiResponse<PayrollPaymentDTO>> markPaymentPaid(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> body,
            Authentication authentication) {
        String method = body != null && body.get("paymentMethod") != null ? body.get("paymentMethod").toString() : null;
        LocalDate payDate = body != null && body.get("paymentDate") != null
                ? LocalDate.parse(body.get("paymentDate").toString()) : null;
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.markPaymentPaid(id, method, payDate, user),
                "Rol de pago liquidado y registrado en caja"));
    }

    @PutMapping("/payments/{id}/cancel")
    public ResponseEntity<ApiResponse<PayrollPaymentDTO>> cancelPayment(
            @PathVariable Long id,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.cancelPayment(id, user),
                "Rol de pago anulado"));
    }

    @GetMapping("/employees/{id}/benefits-preview")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getEmployeeBenefitsPreview(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.getEmployeeBenefitsPreview(id, date),
                "Cálculo automático de beneficios y antigüedad generado"));
    }

    // =========================================================================
    // VACATIONS & LEAVES (Sec. 6.5)
    // =========================================================================

    @GetMapping("/vacations")
    public ResponseEntity<ApiResponse<List<EmployeeVacationDTO>>> getVacations(
            @RequestParam(required = false) Long employeeId) {
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.getVacations(employeeId),
                "Vacaciones cargadas"));
    }

    @PostMapping("/vacations")
    public ResponseEntity<ApiResponse<EmployeeVacationDTO>> registerVacation(
            @RequestBody EmployeeVacationDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(payrollService.registerVacation(dto, user), "Vacaciones registradas"));
    }

    @PutMapping("/vacations/{id}/status")
    public ResponseEntity<ApiResponse<EmployeeVacationDTO>> updateVacationStatus(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        String status = body != null && body.get("status") != null ? body.get("status").toString() : "";
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.updateVacationStatus(id, status, user),
                "Estado de vacaciones actualizado"));
    }

    @GetMapping("/leaves")
    public ResponseEntity<ApiResponse<List<EmployeeLeaveDTO>>> getLeaves(
            @RequestParam(required = false) Long employeeId) {
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.getLeaves(employeeId),
                "Permisos y licencias cargados"));
    }

    @PostMapping("/leaves")
    public ResponseEntity<ApiResponse<EmployeeLeaveDTO>> registerLeave(
            @RequestBody EmployeeLeaveDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(payrollService.registerLeave(dto, user), "Permiso / licencia registrada"));
    }

    @PutMapping("/leaves/{id}/status")
    public ResponseEntity<ApiResponse<EmployeeLeaveDTO>> updateLeaveStatus(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        String status = body != null && body.get("status") != null ? body.get("status").toString() : "";
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.updateLeaveStatus(id, status, user),
                "Estado de permiso actualizado"));
    }

    // =========================================================================
    // EXACT PROFIT SHARING & SETTLEMENTS (Sec. 6.7 & 6.11)
    // =========================================================================

    @GetMapping("/utilidades/preview")
    public ResponseEntity<ApiResponse<ProfitSharingPreviewDTO>> previewProfitSharing(
            @RequestParam int fiscalYear,
            @RequestParam BigDecimal companyNetProfit) {
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.previewProfitSharing(fiscalYear, companyNetProfit),
                "Reparto legal de utilidades calculado"));
    }

    @GetMapping("/settlements/preview")
    public ResponseEntity<ApiResponse<SettlementPreviewDTO>> previewSettlement(
            @RequestParam Long employeeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate terminationDate,
            @RequestParam(defaultValue = "RENUNCIA_VOLUNTARIA") String causal) {
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.previewSettlement(employeeId, terminationDate, causal),
                "Simulación de finiquito calculada"));
    }

    @PostMapping("/settlements")
    public ResponseEntity<ApiResponse<PayrollPaymentDTO>> executeSettlement(
            @RequestBody SettlementPreviewDTO request,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(payrollService.executeSettlement(request, user), "Liquidación / finiquito ejecutado"));
    }

    // =========================================================================
    // PROFESSIONAL SERVICES / HONORARIOS WITH SRI RETENTIONS (Sec. 6.15 & 7.4)
    // =========================================================================

    @GetMapping("/contractors")
    public ResponseEntity<ApiResponse<List<ProfessionalProviderDTO>>> getProviders(
            @RequestParam(defaultValue = "true") boolean includeInactive) {
        return ResponseEntity.ok(ApiResponse.success(
                professionalServicesService.getProviders(includeInactive),
                "Prestadores de servicios profesionales cargados"));
    }

    @PostMapping("/contractors")
    public ResponseEntity<ApiResponse<ProfessionalProviderDTO>> createProvider(@RequestBody ProfessionalProviderDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(professionalServicesService.createProvider(dto), "Prestador registrado"));
    }

    @PutMapping("/contractors/{id}")
    public ResponseEntity<ApiResponse<ProfessionalProviderDTO>> updateProvider(
            @PathVariable Long id,
            @RequestBody ProfessionalProviderDTO dto) {
        return ResponseEntity.ok(ApiResponse.success(
                professionalServicesService.updateProvider(id, dto),
                "Prestador actualizado"));
    }

    @GetMapping("/contractors/invoices")
    public ResponseEntity<ApiResponse<List<ProfessionalInvoiceDTO>>> getContractorInvoices(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long providerId) {
        return ResponseEntity.ok(ApiResponse.success(
                professionalServicesService.getInvoices(fromDate, toDate, providerId),
                "Facturas de honorarios cargadas"));
    }

    @PostMapping("/contractors/invoices/preview")
    public ResponseEntity<ApiResponse<ProfessionalInvoiceDTO>> previewContractorInvoice(
            @RequestBody ProfessionalInvoiceDTO dto) {
        return ResponseEntity.ok(ApiResponse.success(
                professionalServicesService.previewInvoice(dto),
                "Retenciones SRI calculadas"));
    }

    @PostMapping("/contractors/invoices")
    public ResponseEntity<ApiResponse<ProfessionalInvoiceDTO>> registerContractorInvoice(
            @RequestBody ProfessionalInvoiceDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        professionalServicesService.registerInvoice(dto, user),
                        "Factura de honorarios registrada"));
    }

    @PutMapping("/contractors/invoices/{id}/conformity")
    public ResponseEntity<ApiResponse<ProfessionalInvoiceDTO>> approveInvoiceConformity(
            @PathVariable Long id,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                professionalServicesService.approveConformity(id, user),
                "Conformidad del servicio aprobada"));
    }

    @PutMapping("/contractors/invoices/{id}/retention")
    public ResponseEntity<ApiResponse<ProfessionalInvoiceDTO>> markRetentionIssued(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        String retentionNumber = body != null && body.get("retentionNumber") != null ? body.get("retentionNumber").toString() : null;
        LocalDate issuedDate = body != null && body.get("issuedDate") != null
                ? LocalDate.parse(body.get("issuedDate").toString()) : null;
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                professionalServicesService.markRetentionIssued(id, retentionNumber, issuedDate, user),
                "Comprobante de retención registrado"));
    }

    @PutMapping("/contractors/invoices/{id}/pay")
    public ResponseEntity<ApiResponse<ProfessionalInvoiceDTO>> payContractorInvoice(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> body,
            Authentication authentication) {
        String method = body != null && body.get("paymentMethod") != null ? body.get("paymentMethod").toString() : null;
        LocalDate payDate = body != null && body.get("paymentDate") != null
                ? LocalDate.parse(body.get("paymentDate").toString()) : null;
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                professionalServicesService.payInvoice(id, method, payDate, user),
                "Factura de honorarios pagada y contabilizada"));
    }

    @PutMapping("/contractors/invoices/{id}/cancel")
    public ResponseEntity<ApiResponse<ProfessionalInvoiceDTO>> cancelContractorInvoice(
            @PathVariable Long id,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                professionalServicesService.cancelInvoice(id, user),
                "Factura de honorarios anulada"));
    }

    // =========================================================================
    // VERSIONED SETTINGS, ALERTS & SUMMARY
    // =========================================================================

    @GetMapping("/settings")
    public ResponseEntity<ApiResponse<PayrollSettingsDTO>> getSettings(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        PayrollSettingsDTO dto = date != null ? payrollService.getSettingsForDate(date) : payrollService.getSettings();
        return ResponseEntity.ok(ApiResponse.success(dto, "Parámetros de ley cargados"));
    }

    @GetMapping("/settings/versions")
    public ResponseEntity<ApiResponse<List<PayrollSettingsDTO>>> getSettingsVersions() {
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.getSettingsVersions(),
                "Versiones históricas de parámetros cargadas"));
    }

    @PutMapping("/settings")
    public ResponseEntity<ApiResponse<PayrollSettingsDTO>> updateSettings(
            @RequestBody PayrollSettingsDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.saveSettingsVersion(dto, user),
                "Parámetros legales actualizados"));
    }

    @PostMapping("/settings/versions")
    public ResponseEntity<ApiResponse<PayrollSettingsDTO>> createSettingsVersion(
            @RequestBody PayrollSettingsDTO dto,
            Authentication authentication) {
        dto.setId(null);
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        payrollService.saveSettingsVersion(dto, user),
                        "Nueva versión de parámetros legales creada"));
    }

    @GetMapping("/alerts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getComplianceAlerts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(ApiResponse.success(
                professionalServicesService.getComplianceAlerts(date),
                "Alertas y obligaciones legales cargadas"));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long branchId) {
        return ResponseEntity.ok(ApiResponse.success(
                payrollService.getPayrollSummary(fromDate, toDate, branchId),
                "Resumen de nómina cargado"));
    }
}
