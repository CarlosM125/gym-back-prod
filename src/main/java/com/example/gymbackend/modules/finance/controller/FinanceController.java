package com.example.gymbackend.modules.finance.controller;

import com.example.gymbackend.modules.finance.dto.ExpenseCategoryDTO;
import com.example.gymbackend.modules.finance.dto.ExpenseDTO;
import com.example.gymbackend.modules.finance.dto.OwnerEquityMovementDTO;
import com.example.gymbackend.modules.finance.dto.ProductConsumptionDTO;
import com.example.gymbackend.modules.finance.dto.RecurringExpenseDTO;
import com.example.gymbackend.modules.finance.service.FinanceService;
import com.example.gymbackend.modules.finance.service.FinancialReportingService;
import com.example.gymbackend.payload.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/finance")
@RequiredArgsConstructor
public class FinanceController {

    private final FinanceService financeService;
    private final FinancialReportingService financialReportingService;

    @GetMapping("/categories")
    public ResponseEntity<ApiResponse<List<ExpenseCategoryDTO>>> getCategories(
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return ResponseEntity.ok(ApiResponse.success(
                financeService.getCategories(includeInactive),
                "Categorías de gasto cargadas"));
    }

    @PostMapping("/categories")
    public ResponseEntity<ApiResponse<ExpenseCategoryDTO>> createCategory(@RequestBody ExpenseCategoryDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(financeService.createCategory(dto), "Categoría creada"));
    }

    @GetMapping("/expenses")
    public ResponseEntity<ApiResponse<List<ExpenseDTO>>> getExpenses(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(ApiResponse.success(
                financeService.getExpenses(fromDate, toDate, branchId, categoryId, status),
                "Egresos cargados"));
    }

    @PostMapping("/expenses")
    public ResponseEntity<ApiResponse<ExpenseDTO>> registerExpense(
            @RequestBody ExpenseDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(financeService.registerExpense(dto, user), "Egreso registrado"));
    }

    @PutMapping("/expenses/{id}/pay")
    public ResponseEntity<ApiResponse<ExpenseDTO>> markExpensePaid(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> body,
            Authentication authentication) {
        String paymentMethod = body != null && body.get("paymentMethod") != null
                ? body.get("paymentMethod").toString()
                : null;
        LocalDate paidDate = body != null && body.get("paidDate") != null && !body.get("paidDate").toString().isBlank()
                ? LocalDate.parse(body.get("paidDate").toString())
                : null;
        String invoiceNumber = body != null && body.get("invoiceNumber") != null
                ? body.get("invoiceNumber").toString()
                : null;
        String user = authentication != null ? authentication.getName() : "sistema";

        return ResponseEntity.ok(ApiResponse.success(
                financeService.markExpensePaid(id, paymentMethod, paidDate, invoiceNumber, user),
                "Egreso marcado como pagado"));
    }

    @PutMapping("/expenses/{id}/cancel")
    public ResponseEntity<ApiResponse<ExpenseDTO>> cancelExpense(
            @PathVariable Long id,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                financeService.cancelExpense(id, user),
                "Egreso anulado"));
    }

    @GetMapping("/expenses/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getExpenseSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long branchId) {
        return ResponseEntity.ok(ApiResponse.success(
                financeService.getExpenseSummary(fromDate, toDate, branchId),
                "Resumen de egresos cargado"));
    }

    @GetMapping("/recurring")
    public ResponseEntity<ApiResponse<List<RecurringExpenseDTO>>> getRecurringExpenses(
            @RequestParam(required = false) String period) {
        return ResponseEntity.ok(ApiResponse.success(
                financeService.getRecurringExpenses(period),
                "Gastos fijos cargados"));
    }

    @PostMapping("/recurring")
    public ResponseEntity<ApiResponse<RecurringExpenseDTO>> createRecurringExpense(@RequestBody RecurringExpenseDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(financeService.createRecurringExpense(dto), "Gasto fijo creado"));
    }

    @PutMapping("/recurring/{id}")
    public ResponseEntity<ApiResponse<RecurringExpenseDTO>> updateRecurringExpense(
            @PathVariable Long id,
            @RequestBody RecurringExpenseDTO dto) {
        return ResponseEntity.ok(ApiResponse.success(
                financeService.updateRecurringExpense(id, dto),
                "Gasto fijo actualizado"));
    }

    @PostMapping("/recurring/generate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> generateRecurringExpenses(
            @RequestParam(required = false) String period,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        Map<String, Object> result = financeService.generateRecurringExpensesForPeriod(period, user);
        return ResponseEntity.ok(ApiResponse.success(result, "Gastos fijos del período generados"));
    }

    @GetMapping("/consumptions")
    public ResponseEntity<ApiResponse<List<ProductConsumptionDTO>>> getConsumptions(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long branchId) {
        return ResponseEntity.ok(ApiResponse.success(
                financeService.getConsumptions(fromDate, toDate, branchId),
                "Consumos internos cargados"));
    }

    @PostMapping("/consumptions")
    public ResponseEntity<ApiResponse<ProductConsumptionDTO>> registerConsumption(
            @RequestBody ProductConsumptionDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(financeService.registerConsumption(dto, user), "Consumo interno registrado"));
    }

    @PutMapping("/consumptions/{id}/cancel")
    public ResponseEntity<ApiResponse<ProductConsumptionDTO>> cancelConsumption(
            @PathVariable Long id,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                financeService.cancelConsumption(id, user),
                "Consumo interno anulado"));
    }

    // =========================================================================
    // OWNER EQUITY MOVEMENTS (Patrimonial: Retiros personales & Aportes capital)
    // =========================================================================

    @GetMapping("/equity")
    public ResponseEntity<ApiResponse<List<OwnerEquityMovementDTO>>> getEquityMovements(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) String movementType) {
        return ResponseEntity.ok(ApiResponse.success(
                financeService.getEquityMovements(fromDate, toDate, branchId, movementType),
                "Movimientos patrimoniales cargados"));
    }

    @PostMapping("/equity")
    public ResponseEntity<ApiResponse<OwnerEquityMovementDTO>> registerEquityMovement(
            @RequestBody OwnerEquityMovementDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        financeService.registerEquityMovement(dto, user),
                        "Movimiento patrimonial registrado"));
    }

    @PutMapping("/equity/{id}/cancel")
    public ResponseEntity<ApiResponse<OwnerEquityMovementDTO>> cancelEquityMovement(
            @PathVariable Long id,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                financeService.cancelEquityMovement(id, user),
                "Movimiento patrimonial anulado"));
    }

    @GetMapping("/equity/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getEquitySummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long branchId) {
        return ResponseEntity.ok(ApiResponse.success(
                financeService.getEquitySummary(fromDate, toDate, branchId),
                "Resumen patrimonial cargado"));
    }

    // =========================================================================
    // FASE 4: ESTADO DE RESULTADOS (P&L) GERENCIAL & EXPORTACIÓN CONTABLE SRI
    // =========================================================================

    @GetMapping("/pnl")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getProfitAndLoss(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long branchId) {
        return ResponseEntity.ok(ApiResponse.success(
                financialReportingService.getProfitAndLoss(fromDate, toDate, branchId),
                "Estado de Resultados (P&L) generado"));
    }

    @GetMapping("/exports/sri-csv")
    public ResponseEntity<byte[]> exportSriCsv(
            @RequestParam(defaultValue = "PNL_SUMMARY") String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long branchId) {
        String csv = financialReportingService.exportSriCsv(type, fromDate, toDate, branchId);
        String safeType = type.toLowerCase().replaceAll("[^a-z0-9_]", "");
        String filename = "friends_fitness_" + safeType + "_" + (fromDate != null ? fromDate : "inicio") + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
