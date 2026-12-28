package com.example.gymbackend.modules.purchases.service;

import com.example.gymbackend.exception.ResourceNotFoundException;
import com.example.gymbackend.model.Branch;
import com.example.gymbackend.model.Product;
import com.example.gymbackend.modules.finance.dto.ExpenseDTO;
import com.example.gymbackend.modules.finance.service.FinanceService;
import com.example.gymbackend.modules.purchases.dto.InventoryMovementDTO;
import com.example.gymbackend.modules.purchases.dto.PurchaseDTO;
import com.example.gymbackend.modules.purchases.dto.PurchaseItemDTO;
import com.example.gymbackend.modules.purchases.dto.StockAdjustmentDTO;
import com.example.gymbackend.modules.purchases.dto.SupplierDTO;
import com.example.gymbackend.modules.purchases.model.InventoryMovement;
import com.example.gymbackend.modules.purchases.model.Purchase;
import com.example.gymbackend.modules.purchases.model.PurchaseItem;
import com.example.gymbackend.modules.purchases.model.Supplier;
import com.example.gymbackend.modules.purchases.repository.InventoryMovementRepository;
import com.example.gymbackend.modules.purchases.repository.PurchaseRepository;
import com.example.gymbackend.modules.purchases.repository.SupplierRepository;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.repository.ProductRepository;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PurchaseServiceImpl implements PurchaseService {

    private static final int LOW_STOCK_THRESHOLD = 5;
    private static final Set<String> ALLOWED_METHODS = Set.of("EFECTIVO", "TRANSFERENCIA", "TARJETA");

    private final SupplierRepository supplierRepository;
    private final PurchaseRepository purchaseRepository;
    private final InventoryMovementRepository movementRepository;
    private final ProductRepository productRepository;
    private final BranchRepository branchRepository;
    private final FinanceService financeService;
    private final InventoryKardexService kardexService;
    private final AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public List<SupplierDTO> getSuppliers(boolean includeInactive) {
        return supplierRepository.findAllByOrderByNameAsc().stream()
                .filter(s -> includeInactive || !Boolean.FALSE.equals(s.getIsActive()))
                .map(this::toSupplierDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public SupplierDTO createSupplier(SupplierDTO dto) {
        if (dto.getName() == null || dto.getName().isBlank()) {
            throw new IllegalArgumentException("El nombre del proveedor es obligatorio.");
        }
        Supplier s = new Supplier();
        s.setName(dto.getName().trim());
        s.setRucOrDoc(blankToNull(dto.getRucOrDoc()));
        s.setContactName(blankToNull(dto.getContactName()));
        s.setPhone(blankToNull(dto.getPhone()));
        s.setEmail(blankToNull(dto.getEmail()));
        s.setCategory(dto.getCategory() != null && !dto.getCategory().isBlank() ? dto.getCategory().trim() : "Bebidas");
        s.setNotes(blankToNull(dto.getNotes()));
        s.setIsActive(dto.getIsActive() == null || dto.getIsActive());
        return toSupplierDTO(supplierRepository.save(s));
    }

    @Override
    @Transactional
    public SupplierDTO updateSupplier(Long id, SupplierDTO dto) {
        Supplier s = supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Proveedor no encontrado: " + id));
        if (dto.getName() != null && !dto.getName().isBlank()) s.setName(dto.getName().trim());
        if (dto.getRucOrDoc() != null) s.setRucOrDoc(blankToNull(dto.getRucOrDoc()));
        if (dto.getContactName() != null) s.setContactName(blankToNull(dto.getContactName()));
        if (dto.getPhone() != null) s.setPhone(blankToNull(dto.getPhone()));
        if (dto.getEmail() != null) s.setEmail(blankToNull(dto.getEmail()));
        if (dto.getCategory() != null && !dto.getCategory().isBlank()) s.setCategory(dto.getCategory().trim());
        if (dto.getNotes() != null) s.setNotes(blankToNull(dto.getNotes()));
        if (dto.getIsActive() != null) s.setIsActive(dto.getIsActive());
        return toSupplierDTO(supplierRepository.save(s));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PurchaseDTO> getPurchases(LocalDate fromDate, LocalDate toDate, Long branchId, Long supplierId, String paymentStatus) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();
        String normStatus = (paymentStatus != null && !paymentStatus.isBlank() && !"ALL".equalsIgnoreCase(paymentStatus))
                ? paymentStatus.trim().toUpperCase()
                : null;
        return purchaseRepository.findFiltered(start, end, branchId, supplierId, normStatus).stream()
                .map(this::toPurchaseDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public PurchaseDTO registerPurchase(PurchaseDTO dto, String recordedBy) {
        if (dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new IllegalArgumentException("Agrega al menos un producto a la compra.");
        }

        Supplier supplier = dto.getSupplierId() != null
                ? supplierRepository.findById(dto.getSupplierId())
                    .orElseThrow(() -> new ResourceNotFoundException("Proveedor no encontrado: " + dto.getSupplierId()))
                : null;

        String supplierName = supplier != null
                ? supplier.getName()
                : (dto.getSupplierName() != null && !dto.getSupplierName().isBlank() ? dto.getSupplierName().trim() : "Proveedor General");

        Branch branch = dto.getBranchId() != null
                ? branchRepository.findById(dto.getBranchId()).orElse(null)
                : null;

        LocalDate today = AppTime.today();
        LocalDate purchaseDate = dto.getPurchaseDate() != null ? dto.getPurchaseDate() : today;
        LocalDateTime purchaseDateTime = purchaseDate.equals(today) ? AppTime.now() : purchaseDate.atTime(12, 0);

        String method = normalizePaymentMethod(dto.getPaymentMethod());
        String payStatus = "CREDITO".equalsIgnoreCase(dto.getPaymentStatus()) ? "CREDITO" : "PAGADA";

        Purchase purchase = new Purchase();
        purchase.setPurchaseDate(purchaseDate);
        purchase.setPurchaseDateTime(purchaseDateTime);
        purchase.setSupplier(supplier);
        purchase.setSupplierName(supplierName);
        purchase.setBranch(branch);
        purchase.setInvoiceNumber(blankToNull(dto.getInvoiceNumber()));
        purchase.setPaymentMethod(method);
        purchase.setPaymentStatus(payStatus);
        purchase.setDueDate("CREDITO".equals(payStatus) ? dto.getDueDate() : null);
        purchase.setPaidDate("PAGADA".equals(payStatus) ? purchaseDate : null);
        purchase.setRecordedBy(recordedBy != null && !recordedBy.isBlank() ? recordedBy : "sistema");
        purchase.setNotes(blankToNull(dto.getNotes()));
        purchase.setCancelled(false);

        double subtotal = 0.0;
        List<PurchaseItem> items = new ArrayList<>();
        // Track stock snapshots to log Kardex after purchase ID exists
        List<Object[]> pendingKardex = new ArrayList<>();

        for (PurchaseItemDTO itemDto : dto.getItems()) {
            if (itemDto.getProductId() == null) {
                throw new IllegalArgumentException("Cada línea de compra debe seleccionar un producto.");
            }
            if (itemDto.getQuantity() == null || itemDto.getQuantity() <= 0) {
                throw new IllegalArgumentException("La cantidad comprada debe ser mayor a 0.");
            }
            if (itemDto.getUnitCost() == null || itemDto.getUnitCost() < 0) {
                throw new IllegalArgumentException("El costo unitario debe ser válido.");
            }

            Product product = productRepository.findById(itemDto.getProductId())
                    .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado: " + itemDto.getProductId()));

            int qty = itemDto.getQuantity();
            double unitCost = round2(itemDto.getUnitCost());
            double lineTotal = round2(qty * unitCost);
            subtotal += lineTotal;

            int stockBefore = product.getStock() != null ? product.getStock() : 0;
            int stockAfter = stockBefore + qty;
            double prevCost = (product.getCost() != null && product.getCost() > 0) ? product.getCost() : 0.0;

            // Weighted Average Cost (Costo Promedio Ponderado)
            double newAvgCost;
            if (stockBefore > 0 && prevCost > 0) {
                newAvgCost = round2(((stockBefore * prevCost) + (qty * unitCost)) / (double) stockAfter);
            } else {
                newAvgCost = unitCost;
            }

            product.setTrackStock(true);
            product.setStock(stockAfter);
            product.setCost(newAvgCost);
            productRepository.save(product);

            PurchaseItem item = new PurchaseItem();
            item.setPurchase(purchase);
            item.setProduct(product);
            item.setProductName(product.getName());
            item.setQuantity(qty);
            item.setUnitCost(unitCost);
            item.setLineTotal(lineTotal);
            items.add(item);

            pendingKardex.add(new Object[]{product, qty, stockBefore, stockAfter, unitCost});
        }

        double tax = (dto.getTaxAmount() != null && dto.getTaxAmount() > 0) ? round2(dto.getTaxAmount()) : 0.0;
        double total = round2(subtotal + tax);

        purchase.setSubtotal(round2(subtotal));
        purchase.setTaxAmount(tax);
        purchase.setTotalAmount(total);
        purchase.setItems(items);

        Purchase saved = purchaseRepository.save(purchase);

        // Log Kardex entries for every purchased product
        String invNote = saved.getInvoiceNumber() != null ? "Factura " + saved.getInvoiceNumber() + " • " + supplierName : supplierName;
        for (Object[] k : pendingKardex) {
            Product product = (Product) k[0];
            int qty = (Integer) k[1];
            int stockBefore = (Integer) k[2];
            int stockAfter = (Integer) k[3];
            double unitCost = (Double) k[4];
            kardexService.recordMovement(
                    product, branch, "COMPRA", qty, stockBefore, stockAfter,
                    unitCost, "PURCHASE", saved.getId(), purchaseDate, saved.getRecordedBy(), invNote);
        }

        // Clean cross-module boundary: record corresponding expense via FinanceService
        String expenseDesc = "Compra mercadería: " + supplierName
                + (saved.getInvoiceNumber() != null ? " (" + saved.getInvoiceNumber() + ")" : "");
        ExpenseDTO linkedExpense = financeService.registerExpense(ExpenseDTO.builder()
                .expenseDate(purchaseDate)
                .branchId(branch != null ? branch.getId() : null)
                .categoryCode("PURCHASES")
                .categoryName("Compra de Mercadería")
                .description(expenseDesc)
                .vendorName(supplierName)
                .invoiceNumber(saved.getInvoiceNumber())
                .amount(total)
                .paymentMethod(method)
                .status("PAGADA".equals(payStatus) ? "PAGADO" : "PENDIENTE")
                .notes(saved.getNotes())
                .build(), saved.getRecordedBy());

        saved.setLinkedExpenseId(linkedExpense.getId());
        saved = purchaseRepository.save(saved);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("supplier", supplierName);
        auditMeta.put("totalAmount", total);
        auditMeta.put("paymentStatus", payStatus);
        auditMeta.put("itemsCount", items.size());
        auditMeta.put("linkedExpenseId", linkedExpense.getId());
        auditLogService.record("purchases", saved.getId(), "PURCHASE_CREATE", null, auditMeta);

        return toPurchaseDTO(saved);
    }

    @Override
    @Transactional
    public PurchaseDTO payCreditPurchase(Long id, String paymentMethod, LocalDate paidDate, String invoiceNumber, String performedBy) {
        Purchase purchase = purchaseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada: " + id));
        if (Boolean.TRUE.equals(purchase.getCancelled())) {
            throw new IllegalArgumentException("No se puede pagar una compra anulada.");
        }
        if ("PAGADA".equalsIgnoreCase(purchase.getPaymentStatus())) {
            return toPurchaseDTO(purchase);
        }

        LocalDate effectiveDate = paidDate != null ? paidDate : AppTime.today();
        String method = (paymentMethod != null && !paymentMethod.isBlank())
                ? normalizePaymentMethod(paymentMethod)
                : purchase.getPaymentMethod();

        purchase.setPaymentStatus("PAGADA");
        purchase.setPaymentMethod(method);
        purchase.setPaidDate(effectiveDate);
        if (invoiceNumber != null && !invoiceNumber.isBlank()) {
            purchase.setInvoiceNumber(invoiceNumber.trim());
        }

        if (purchase.getLinkedExpenseId() != null) {
            financeService.markExpensePaid(purchase.getLinkedExpenseId(), method, effectiveDate, invoiceNumber, performedBy);
        }

        Purchase saved = purchaseRepository.save(purchase);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("totalAmount", saved.getTotalAmount());
        auditMeta.put("paymentMethod", method);
        auditMeta.put("paidDate", effectiveDate.toString());
        auditMeta.put("performedBy", performedBy);
        auditLogService.record("purchases", saved.getId(), "PURCHASE_PAY", null, auditMeta);

        return toPurchaseDTO(saved);
    }

    @Override
    @Transactional
    public PurchaseDTO cancelPurchase(Long id, String performedBy) {
        Purchase purchase = purchaseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada: " + id));
        if (Boolean.TRUE.equals(purchase.getCancelled())) {
            return toPurchaseDTO(purchase);
        }

        // Reverse stock for every item in the purchase
        for (PurchaseItem item : purchase.getItems()) {
            Product product = item.getProduct();
            if (product != null) {
                int stockBefore = product.getStock() != null ? product.getStock() : 0;
                int stockAfter = Math.max(0, stockBefore - item.getQuantity());
                product.setStock(stockAfter);
                productRepository.save(product);

                kardexService.recordMovement(
                        product, purchase.getBranch(), "ANULACION_COMPRA",
                        -(stockBefore - stockAfter), stockBefore, stockAfter,
                        item.getUnitCost(), "PURCHASE", purchase.getId(),
                        AppTime.today(), performedBy,
                        "Anulación de compra #" + purchase.getId());
            }
        }

        purchase.setCancelled(true);
        Purchase saved = purchaseRepository.save(purchase);

        if (saved.getLinkedExpenseId() != null) {
            financeService.cancelExpense(saved.getLinkedExpenseId(), performedBy);
        }

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("totalAmount", saved.getTotalAmount());
        auditMeta.put("performedBy", performedBy);
        auditLogService.record("purchases", saved.getId(), "PURCHASE_CANCEL", null, auditMeta);

        return toPurchaseDTO(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryMovementDTO> getKardex(LocalDate fromDate, LocalDate toDate, Long productId, String movementType) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();
        String normType = (movementType != null && !movementType.isBlank() && !"ALL".equalsIgnoreCase(movementType))
                ? movementType.trim().toUpperCase()
                : null;
        return movementRepository.findFiltered(start, end, productId, normType).stream()
                .map(this::toMovementDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public InventoryMovementDTO registerStockAdjustment(StockAdjustmentDTO dto, String recordedBy) {
        if (dto.getProductId() == null) {
            throw new IllegalArgumentException("Selecciona un producto para ajustar inventario.");
        }
        if (dto.getQuantity() == null || dto.getQuantity() <= 0) {
            throw new IllegalArgumentException("La cantidad del ajuste debe ser mayor a 0.");
        }

        Product product = productRepository.findById(dto.getProductId())
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado: " + dto.getProductId()));
        Branch branch = dto.getBranchId() != null ? branchRepository.findById(dto.getBranchId()).orElse(null) : null;

        boolean isOut = "SALIDA".equalsIgnoreCase(dto.getAdjustmentType());
        int stockBefore = product.getStock() != null ? product.getStock() : 0;
        int qty = dto.getQuantity();
        if (isOut && stockBefore < qty) {
            throw new IllegalArgumentException("Stock insuficiente para rebajar (disponible: " + stockBefore + ").");
        }

        int delta = isOut ? -qty : qty;
        int stockAfter = stockBefore + delta;
        product.setTrackStock(true);
        product.setStock(stockAfter);
        if (!isOut && dto.getUnitCost() != null && dto.getUnitCost() >= 0) {
            product.setCost(round2(dto.getUnitCost()));
        }
        productRepository.save(product);

        InventoryMovement mov = kardexService.recordMovement(
                product, branch,
                isOut ? "AJUSTE_SALIDA" : "AJUSTE_ENTRADA",
                delta, stockBefore, stockAfter,
                dto.getUnitCost() != null ? dto.getUnitCost() : product.getCost(),
                "MANUAL", null, AppTime.today(), recordedBy,
                dto.getNotes() != null && !dto.getNotes().isBlank() ? dto.getNotes() : "Ajuste manual de inventario");

        return toMovementDTO(mov);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getInventorySummary() {
        List<Product> products = productRepository.findAllByOrderByNameAsc();

        double totalInventoryValue = 0.0;
        double totalRetailValue = 0.0;
        int lowStockCount = 0;
        int totalUnitsInStock = 0;
        List<Map<String, Object>> items = new ArrayList<>();

        for (Product p : products) {
            boolean active = p.getIsActive() == null || p.getIsActive();
            boolean trackStock = Boolean.TRUE.equals(p.getTrackStock());
            int stock = p.getStock() != null ? p.getStock() : 0;
            double price = p.getPrice() != null ? p.getPrice() : 0.0;
            double cost = p.getCost() != null ? p.getCost() : 0.0;
            double unitMargin = round2(price - cost);
            double marginPct = price > 0 ? round2((unitMargin / price) * 100.0) : 0.0;
            double valuationCost = trackStock ? round2(stock * cost) : 0.0;
            double valuationRetail = trackStock ? round2(stock * price) : 0.0;
            boolean lowStock = active && trackStock && stock <= LOW_STOCK_THRESHOLD;

            if (active && trackStock) {
                totalInventoryValue += valuationCost;
                totalRetailValue += valuationRetail;
                totalUnitsInStock += stock;
                if (lowStock) lowStockCount++;
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", p.getId());
            row.put("name", p.getName());
            row.put("category", p.getCategory());
            row.put("isActive", active);
            row.put("trackStock", trackStock);
            row.put("stock", stock);
            row.put("lowStock", lowStock);
            row.put("cost", round2(cost));
            row.put("price", round2(price));
            row.put("unitMargin", unitMargin);
            row.put("marginPct", marginPct);
            row.put("valuationCost", valuationCost);
            row.put("valuationRetail", valuationRetail);
            items.add(row);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("totalProducts", products.size());
        res.put("totalUnitsInStock", totalUnitsInStock);
        res.put("totalInventoryValue", round2(totalInventoryValue));
        res.put("totalRetailValue", round2(totalRetailValue));
        res.put("lowStockCount", lowStockCount);
        res.put("lowStockThreshold", LOW_STOCK_THRESHOLD);
        res.put("items", items);
        return res;
    }

    private String normalizePaymentMethod(String method) {
        if (method == null || method.isBlank()) return "EFECTIVO";
        String m = method.trim().toUpperCase();
        return ALLOWED_METHODS.contains(m) ? m : "EFECTIVO";
    }

    private String blankToNull(String value) {
        return (value != null && !value.isBlank()) ? value.trim() : null;
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private SupplierDTO toSupplierDTO(Supplier s) {
        return SupplierDTO.builder()
                .id(s.getId())
                .name(s.getName())
                .rucOrDoc(s.getRucOrDoc())
                .contactName(s.getContactName())
                .phone(s.getPhone())
                .email(s.getEmail())
                .category(s.getCategory())
                .notes(s.getNotes())
                .isActive(Boolean.TRUE.equals(s.getIsActive()))
                .build();
    }

    private PurchaseDTO toPurchaseDTO(Purchase p) {
        List<PurchaseItemDTO> itemDtos = p.getItems() != null
                ? p.getItems().stream().map(i -> PurchaseItemDTO.builder()
                        .id(i.getId())
                        .productId(i.getProduct() != null ? i.getProduct().getId() : null)
                        .productName(i.getProductName())
                        .quantity(i.getQuantity())
                        .unitCost(i.getUnitCost())
                        .lineTotal(i.getLineTotal())
                        .build()).collect(Collectors.toList())
                : List.of();

        return PurchaseDTO.builder()
                .id(p.getId())
                .purchaseDate(p.getPurchaseDate())
                .purchaseDateTime(p.getPurchaseDateTime())
                .supplierId(p.getSupplier() != null ? p.getSupplier().getId() : null)
                .supplierName(p.getSupplierName())
                .branchId(p.getBranch() != null ? p.getBranch().getId() : null)
                .branchName(p.getBranch() != null ? p.getBranch().getName() : null)
                .invoiceNumber(p.getInvoiceNumber())
                .subtotal(p.getSubtotal())
                .taxAmount(p.getTaxAmount())
                .totalAmount(p.getTotalAmount())
                .paymentMethod(p.getPaymentMethod())
                .paymentStatus(p.getPaymentStatus())
                .dueDate(p.getDueDate())
                .paidDate(p.getPaidDate())
                .linkedExpenseId(p.getLinkedExpenseId())
                .recordedBy(p.getRecordedBy())
                .notes(p.getNotes())
                .cancelled(Boolean.TRUE.equals(p.getCancelled()))
                .items(itemDtos)
                .build();
    }

    private InventoryMovementDTO toMovementDTO(InventoryMovement m) {
        return InventoryMovementDTO.builder()
                .id(m.getId())
                .movementDate(m.getMovementDate())
                .movementDateTime(m.getMovementDateTime())
                .productId(m.getProduct() != null ? m.getProduct().getId() : null)
                .productName(m.getProductName())
                .branchId(m.getBranch() != null ? m.getBranch().getId() : null)
                .branchName(m.getBranch() != null ? m.getBranch().getName() : null)
                .movementType(m.getMovementType())
                .quantityDelta(m.getQuantityDelta())
                .stockBefore(m.getStockBefore())
                .stockAfter(m.getStockAfter())
                .unitCost(m.getUnitCost())
                .referenceType(m.getReferenceType())
                .referenceId(m.getReferenceId())
                .recordedBy(m.getRecordedBy())
                .notes(m.getNotes())
                .build();
    }
}
