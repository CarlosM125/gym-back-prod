package com.example.gymbackend.modules.purchases.service;

import com.example.gymbackend.modules.purchases.dto.InventoryMovementDTO;
import com.example.gymbackend.modules.purchases.dto.PurchaseDTO;
import com.example.gymbackend.modules.purchases.dto.StockAdjustmentDTO;
import com.example.gymbackend.modules.purchases.dto.SupplierDTO;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface PurchaseService {

    // Suppliers
    List<SupplierDTO> getSuppliers(boolean includeInactive);
    SupplierDTO createSupplier(SupplierDTO dto);
    SupplierDTO updateSupplier(Long id, SupplierDTO dto);

    // Purchases
    List<PurchaseDTO> getPurchases(LocalDate fromDate, LocalDate toDate, Long branchId, Long supplierId, String paymentStatus);
    PurchaseDTO registerPurchase(PurchaseDTO dto, String recordedBy);
    PurchaseDTO payCreditPurchase(Long id, String paymentMethod, LocalDate paidDate, String invoiceNumber, String performedBy);
    PurchaseDTO cancelPurchase(Long id, String performedBy);

    // Kardex & Inventory Valuation
    List<InventoryMovementDTO> getKardex(LocalDate fromDate, LocalDate toDate, Long productId, String movementType);
    InventoryMovementDTO registerStockAdjustment(StockAdjustmentDTO dto, String recordedBy);
    Map<String, Object> getInventorySummary();
}
