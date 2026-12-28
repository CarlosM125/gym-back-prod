package com.example.gymbackend.modules.purchases.controller;

import com.example.gymbackend.modules.purchases.dto.InventoryMovementDTO;
import com.example.gymbackend.modules.purchases.dto.PurchaseDTO;
import com.example.gymbackend.modules.purchases.dto.StockAdjustmentDTO;
import com.example.gymbackend.modules.purchases.dto.SupplierDTO;
import com.example.gymbackend.modules.purchases.service.PurchaseService;
import com.example.gymbackend.payload.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/purchases")
@RequiredArgsConstructor
public class PurchaseController {

    private final PurchaseService purchaseService;

    @GetMapping("/suppliers")
    public ResponseEntity<ApiResponse<List<SupplierDTO>>> getSuppliers(
            @RequestParam(defaultValue = "true") boolean includeInactive) {
        return ResponseEntity.ok(ApiResponse.success(
                purchaseService.getSuppliers(includeInactive),
                "Proveedores cargados"));
    }

    @PostMapping("/suppliers")
    public ResponseEntity<ApiResponse<SupplierDTO>> createSupplier(@RequestBody SupplierDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(purchaseService.createSupplier(dto), "Proveedor creado"));
    }

    @PutMapping("/suppliers/{id}")
    public ResponseEntity<ApiResponse<SupplierDTO>> updateSupplier(
            @PathVariable Long id,
            @RequestBody SupplierDTO dto) {
        return ResponseEntity.ok(ApiResponse.success(
                purchaseService.updateSupplier(id, dto),
                "Proveedor actualizado"));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<PurchaseDTO>>> getPurchases(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) String paymentStatus) {
        return ResponseEntity.ok(ApiResponse.success(
                purchaseService.getPurchases(fromDate, toDate, branchId, supplierId, paymentStatus),
                "Compras cargadas"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<PurchaseDTO>> registerPurchase(
            @RequestBody PurchaseDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(purchaseService.registerPurchase(dto, user), "Compra registrada e inventario actualizado"));
    }

    @PutMapping("/{id}/pay")
    public ResponseEntity<ApiResponse<PurchaseDTO>> payCreditPurchase(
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
                purchaseService.payCreditPurchase(id, paymentMethod, paidDate, invoiceNumber, user),
                "Compra a crédito marcada como pagada"));
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<PurchaseDTO>> cancelPurchase(
            @PathVariable Long id,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.ok(ApiResponse.success(
                purchaseService.cancelPurchase(id, user),
                "Compra anulada y stock revertido"));
    }

    @GetMapping("/kardex")
    public ResponseEntity<ApiResponse<List<InventoryMovementDTO>>> getKardex(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) String movementType) {
        return ResponseEntity.ok(ApiResponse.success(
                purchaseService.getKardex(fromDate, toDate, productId, movementType),
                "Kardex cargado"));
    }

    @PostMapping("/kardex/adjust")
    public ResponseEntity<ApiResponse<InventoryMovementDTO>> registerStockAdjustment(
            @RequestBody StockAdjustmentDTO dto,
            Authentication authentication) {
        String user = authentication != null ? authentication.getName() : "sistema";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(purchaseService.registerStockAdjustment(dto, user), "Ajuste de inventario registrado"));
    }

    @GetMapping("/inventory-summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getInventorySummary() {
        return ResponseEntity.ok(ApiResponse.success(
                purchaseService.getInventorySummary(),
                "Resumen de inventario y márgenes cargado"));
    }
}
