package com.example.gymbackend.modules.finance.service;

import com.example.gymbackend.exception.ResourceNotFoundException;
import com.example.gymbackend.model.Branch;
import com.example.gymbackend.model.Product;
import com.example.gymbackend.modules.finance.dto.ExpenseCategoryDTO;
import com.example.gymbackend.modules.finance.dto.ExpenseDTO;
import com.example.gymbackend.modules.finance.dto.OwnerEquityMovementDTO;
import com.example.gymbackend.modules.finance.dto.ProductConsumptionDTO;
import com.example.gymbackend.modules.finance.dto.RecurringExpenseDTO;
import com.example.gymbackend.modules.finance.model.Expense;
import com.example.gymbackend.modules.finance.model.ExpenseCategory;
import com.example.gymbackend.modules.finance.model.OwnerEquityMovement;
import com.example.gymbackend.modules.finance.model.ProductConsumption;
import com.example.gymbackend.modules.finance.model.RecurringExpense;
import com.example.gymbackend.modules.finance.repository.ExpenseCategoryRepository;
import com.example.gymbackend.modules.finance.repository.ExpenseRepository;
import com.example.gymbackend.modules.finance.repository.OwnerEquityMovementRepository;
import com.example.gymbackend.modules.finance.repository.ProductConsumptionRepository;
import com.example.gymbackend.modules.finance.repository.RecurringExpenseRepository;
import com.example.gymbackend.modules.purchases.service.InventoryKardexService;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.repository.ProductRepository;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FinanceServiceImpl implements FinanceService {

    private static final Set<String> ALLOWED_METHODS = Set.of("EFECTIVO", "TRANSFERENCIA", "TARJETA");
    private static final Set<String> ALLOWED_CONSUMPTION_REASONS = Set.of("CONSUMO_INTERNO", "CORTESIA", "MERMA");
    private static final Set<String> ALLOWED_EQUITY_TYPES = Set.of("OWNER_DRAW", "OWNER_CAPITAL");

    private final ExpenseCategoryRepository categoryRepository;
    private final ExpenseRepository expenseRepository;
    private final RecurringExpenseRepository recurringRepository;
    private final ProductConsumptionRepository consumptionRepository;
    private final OwnerEquityMovementRepository equityRepository;
    private final BranchRepository branchRepository;
    private final ProductRepository productRepository;
    private final InventoryKardexService kardexService;
    private final AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public List<ExpenseCategoryDTO> getCategories(boolean includeInactive) {
        return categoryRepository.findAllByOrderByNameAsc().stream()
                .filter(c -> includeInactive || !Boolean.FALSE.equals(c.getIsActive()))
                .map(this::toCategoryDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ExpenseCategoryDTO createCategory(ExpenseCategoryDTO dto) {
        if (dto.getName() == null || dto.getName().isBlank()) {
            throw new IllegalArgumentException("El nombre de la categoría es obligatorio.");
        }
        String name = dto.getName().trim();
        if (categoryRepository.findByNameIgnoreCase(name).isPresent()) {
            throw new IllegalArgumentException("Ya existe una categoría con ese nombre.");
        }
        String code = (dto.getCode() != null && !dto.getCode().isBlank())
                ? dto.getCode().trim().toUpperCase().replaceAll("[^A-Z0-9_]", "_")
                : name.toUpperCase().replaceAll("[^A-Z0-9]", "_");
        if (code.length() > 40) code = code.substring(0, 40);
        if (categoryRepository.findByCodeIgnoreCase(code).isPresent()) {
            code = code.substring(0, Math.min(34, code.length())) + "_" + (System.currentTimeMillis() % 10000);
        }

        ExpenseCategory cat = new ExpenseCategory();
        cat.setName(name);
        cat.setCode(code);
        cat.setExpenseGroup(dto.getExpenseGroup() != null && !dto.getExpenseGroup().isBlank()
                ? dto.getExpenseGroup().trim().toUpperCase()
                : "OPERATING");
        cat.setDescription(dto.getDescription() != null ? dto.getDescription().trim() : null);
        cat.setIsActive(true);
        return toCategoryDTO(categoryRepository.save(cat));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExpenseDTO> getExpenses(LocalDate fromDate, LocalDate toDate, Long branchId, Long categoryId, String status) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();
        String normalizedStatus = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status))
                ? status.trim().toUpperCase()
                : null;
        return expenseRepository.findFiltered(start, end, branchId, categoryId, normalizedStatus).stream()
                .map(this::toExpenseDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ExpenseDTO registerExpense(ExpenseDTO dto, String recordedBy) {
        if (dto.getDescription() == null || dto.getDescription().isBlank()) {
            throw new IllegalArgumentException("La descripción del gasto es obligatoria.");
        }
        if (dto.getAmount() == null || dto.getAmount() <= 0) {
            throw new IllegalArgumentException("El monto debe ser mayor a 0.");
        }

        ExpenseCategory category = resolveCategory(dto.getCategoryId(), dto.getCategoryCode());
        Branch branch = dto.getBranchId() != null
                ? branchRepository.findById(dto.getBranchId()).orElse(null)
                : null;

        LocalDate today = AppTime.today();
        LocalDate expenseDate = dto.getExpenseDate() != null ? dto.getExpenseDate() : today;
        LocalDateTime expenseDateTime = expenseDate.equals(today) ? AppTime.now() : expenseDate.atTime(12, 0);

        String method = normalizePaymentMethod(dto.getPaymentMethod());
        String status = "PENDIENTE".equalsIgnoreCase(dto.getStatus()) ? "PENDIENTE" : "PAGADO";

        Expense expense = new Expense();
        expense.setExpenseDate(expenseDate);
        expense.setExpenseDateTime(expenseDateTime);
        expense.setBranch(branch);
        expense.setCategory(category);
        expense.setCategoryName(category != null ? category.getName() : (dto.getCategoryName() != null ? dto.getCategoryName() : "Otros Gastos Operativos"));
        expense.setDescription(dto.getDescription().trim());
        expense.setVendorName(blankToNull(dto.getVendorName()));
        expense.setInvoiceNumber(blankToNull(dto.getInvoiceNumber()));
        expense.setAmount(round2(dto.getAmount()));
        expense.setPaymentMethod(method);
        expense.setStatus(status);
        expense.setRecurringExpenseId(dto.getRecurringExpenseId());
        expense.setBillingPeriod(blankToNull(dto.getBillingPeriod()));
        expense.setRecordedBy(recordedBy != null && !recordedBy.isBlank() ? recordedBy : "sistema");
        expense.setNotes(blankToNull(dto.getNotes()));
        expense.setCancelled(false);

        Expense saved = expenseRepository.save(expense);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("category", saved.getCategoryName());
        auditMeta.put("amount", saved.getAmount());
        auditMeta.put("paymentMethod", saved.getPaymentMethod());
        auditMeta.put("status", saved.getStatus());
        auditMeta.put("expenseDate", saved.getExpenseDate().toString());
        auditLogService.record("expenses", saved.getId(), "EXPENSE_CREATE", null, auditMeta);

        return toExpenseDTO(saved);
    }

    @Override
    @Transactional
    public ExpenseDTO markExpensePaid(Long id, String paymentMethod, LocalDate paidDate, String invoiceNumber, String performedBy) {
        Expense expense = expenseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Egreso no encontrado: " + id));
        if (Boolean.TRUE.equals(expense.getCancelled())) {
            throw new IllegalArgumentException("No se puede pagar un egreso anulado.");
        }
        if ("PAGADO".equalsIgnoreCase(expense.getStatus())) {
            return toExpenseDTO(expense);
        }

        LocalDate today = AppTime.today();
        LocalDate effectiveDate = paidDate != null ? paidDate : today;
        expense.setStatus("PAGADO");
        expense.setExpenseDate(effectiveDate);
        expense.setExpenseDateTime(effectiveDate.equals(today) ? AppTime.now() : effectiveDate.atTime(12, 0));
        if (paymentMethod != null && !paymentMethod.isBlank()) {
            expense.setPaymentMethod(normalizePaymentMethod(paymentMethod));
        }
        if (invoiceNumber != null && !invoiceNumber.isBlank()) {
            expense.setInvoiceNumber(invoiceNumber.trim());
        }

        Expense saved = expenseRepository.save(expense);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("status", "PAGADO");
        auditMeta.put("amount", saved.getAmount());
        auditMeta.put("paymentMethod", saved.getPaymentMethod());
        auditMeta.put("paidDate", saved.getExpenseDate().toString());
        auditMeta.put("performedBy", performedBy);
        auditLogService.record("expenses", saved.getId(), "EXPENSE_PAY", null, auditMeta);

        return toExpenseDTO(saved);
    }

    @Override
    @Transactional
    public ExpenseDTO cancelExpense(Long id, String performedBy) {
        Expense expense = expenseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Egreso no encontrado: " + id));
        if (Boolean.TRUE.equals(expense.getCancelled())) {
            return toExpenseDTO(expense);
        }

        expense.setCancelled(true);
        Expense saved = expenseRepository.save(expense);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("category", saved.getCategoryName());
        auditMeta.put("amount", saved.getAmount());
        auditMeta.put("performedBy", performedBy);
        auditLogService.record("expenses", saved.getId(), "EXPENSE_CANCEL", null, auditMeta);

        return toExpenseDTO(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getExpenseSummary(LocalDate fromDate, LocalDate toDate, Long branchId) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();

        List<Expense> expenses = expenseRepository.findForCashRegister(start, end, branchId);
        List<Object[]> categoryRows = expenseRepository.sumPaidByCategory(start, end, branchId);

        double paidTotal = 0;
        double pendingTotal = 0;
        double cashPaid = 0;
        double transferPaid = 0;
        double cardPaid = 0;
        int paidCount = 0;
        int pendingCount = 0;

        for (Expense e : expenses) {
            if (Boolean.TRUE.equals(e.getCancelled())) continue;
            double amt = e.getAmount() != null ? e.getAmount() : 0.0;
            if ("PENDIENTE".equalsIgnoreCase(e.getStatus())) {
                pendingTotal += amt;
                pendingCount++;
            } else {
                paidTotal += amt;
                paidCount++;
                switch (normalizePaymentMethod(e.getPaymentMethod())) {
                    case "EFECTIVO" -> cashPaid += amt;
                    case "TRANSFERENCIA" -> transferPaid += amt;
                    case "TARJETA" -> cardPaid += amt;
                }
            }
        }

        List<Map<String, Object>> byCategory = new ArrayList<>();
        for (Object[] row : categoryRows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("categoryName", row[0]);
            item.put("count", ((Number) row[1]).intValue());
            item.put("totalAmount", round2(((Number) row[2]).doubleValue()));
            byCategory.add(item);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("fromDate", start);
        res.put("toDate", end);
        res.put("paidTotal", round2(paidTotal));
        res.put("paidCount", paidCount);
        res.put("pendingTotal", round2(pendingTotal));
        res.put("pendingCount", pendingCount);
        res.put("cashPaid", round2(cashPaid));
        res.put("transferPaid", round2(transferPaid));
        res.put("cardPaid", round2(cardPaid));
        res.put("byCategory", byCategory);
        return res;
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecurringExpenseDTO> getRecurringExpenses(String billingPeriod) {
        String period = normalizePeriod(billingPeriod);
        return recurringRepository.findAllWithRelations().stream()
                .map(r -> {
                    RecurringExpenseDTO dto = toRecurringDTO(r);
                    Optional<Expense> existing = expenseRepository
                            .findFirstByRecurringExpenseIdAndBillingPeriodAndCancelledFalse(r.getId(), period);
                    if (existing.isPresent()) {
                        dto.setPeriodStatus(existing.get().getStatus());
                        dto.setGeneratedExpenseId(existing.get().getId());
                    } else {
                        dto.setPeriodStatus("NOT_GENERATED");
                    }
                    return dto;
                })
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public RecurringExpenseDTO createRecurringExpense(RecurringExpenseDTO dto) {
        if (dto.getName() == null || dto.getName().isBlank()) {
            throw new IllegalArgumentException("El nombre del gasto fijo es obligatorio.");
        }
        if (dto.getDefaultAmount() == null || dto.getDefaultAmount() <= 0) {
            throw new IllegalArgumentException("El monto mensual debe ser mayor a 0.");
        }
        int day = dto.getDayOfMonth() != null ? Math.max(1, Math.min(28, dto.getDayOfMonth())) : 1;

        RecurringExpense r = new RecurringExpense();
        r.setName(dto.getName().trim());
        r.setCategory(resolveCategory(dto.getCategoryId(), null));
        r.setBranch(dto.getBranchId() != null ? branchRepository.findById(dto.getBranchId()).orElse(null) : null);
        r.setVendorName(blankToNull(dto.getVendorName()));
        r.setDefaultAmount(round2(dto.getDefaultAmount()));
        r.setPaymentMethod(normalizePaymentMethod(dto.getPaymentMethod()));
        r.setDayOfMonth(day);
        r.setNotes(blankToNull(dto.getNotes()));
        r.setIsActive(dto.getIsActive() == null || dto.getIsActive());

        return toRecurringDTO(recurringRepository.save(r));
    }

    @Override
    @Transactional
    public RecurringExpenseDTO updateRecurringExpense(Long id, RecurringExpenseDTO dto) {
        RecurringExpense r = recurringRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Plantilla de gasto fijo no encontrada: " + id));

        if (dto.getName() != null && !dto.getName().isBlank()) r.setName(dto.getName().trim());
        if (dto.getCategoryId() != null) r.setCategory(resolveCategory(dto.getCategoryId(), null));
        if (dto.getBranchId() != null) {
            r.setBranch(branchRepository.findById(dto.getBranchId()).orElse(null));
        }
        if (dto.getVendorName() != null) r.setVendorName(blankToNull(dto.getVendorName()));
        if (dto.getDefaultAmount() != null && dto.getDefaultAmount() > 0) {
            r.setDefaultAmount(round2(dto.getDefaultAmount()));
        }
        if (dto.getPaymentMethod() != null && !dto.getPaymentMethod().isBlank()) {
            r.setPaymentMethod(normalizePaymentMethod(dto.getPaymentMethod()));
        }
        if (dto.getDayOfMonth() != null) {
            r.setDayOfMonth(Math.max(1, Math.min(28, dto.getDayOfMonth())));
        }
        if (dto.getNotes() != null) r.setNotes(blankToNull(dto.getNotes()));
        if (dto.getIsActive() != null) r.setIsActive(dto.getIsActive());

        return toRecurringDTO(recurringRepository.save(r));
    }

    @Override
    @Transactional
    public Map<String, Object> generateRecurringExpensesForPeriod(String billingPeriod, String recordedBy) {
        String period = normalizePeriod(billingPeriod);
        YearMonth ym = YearMonth.parse(period);
        List<RecurringExpense> templates = recurringRepository.findAllWithRelations().stream()
                .filter(r -> Boolean.TRUE.equals(r.getIsActive()))
                .collect(Collectors.toList());

        int generatedCount = 0;
        int skippedCount = 0;
        List<ExpenseDTO> createdList = new ArrayList<>();

        for (RecurringExpense r : templates) {
            Optional<Expense> alreadyExists = expenseRepository
                    .findFirstByRecurringExpenseIdAndBillingPeriodAndCancelledFalse(r.getId(), period);
            if (alreadyExists.isPresent()) {
                skippedCount++;
                continue;
            }

            int safeDay = Math.min(r.getDayOfMonth() != null ? r.getDayOfMonth() : 1, ym.lengthOfMonth());
            LocalDate dueDate = ym.atDay(safeDay);

            ExpenseDTO req = ExpenseDTO.builder()
                    .expenseDate(dueDate)
                    .branchId(r.getBranch() != null ? r.getBranch().getId() : null)
                    .categoryId(r.getCategory() != null ? r.getCategory().getId() : null)
                    .description(r.getName() + " (" + period + ")")
                    .vendorName(r.getVendorName())
                    .amount(r.getDefaultAmount())
                    .paymentMethod(r.getPaymentMethod())
                    .status("PENDIENTE")
                    .recurringExpenseId(r.getId())
                    .billingPeriod(period)
                    .notes(r.getNotes())
                    .build();

            createdList.add(registerExpense(req, recordedBy));
            generatedCount++;
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("billingPeriod", period);
        result.put("generatedCount", generatedCount);
        result.put("skippedCount", skippedCount);
        result.put("createdExpenses", createdList);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductConsumptionDTO> getConsumptions(LocalDate fromDate, LocalDate toDate, Long branchId) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();
        return consumptionRepository.findByDateRangeAndBranch(start, end, branchId).stream()
                .map(this::toConsumptionDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ProductConsumptionDTO registerConsumption(ProductConsumptionDTO dto, String recordedBy) {
        if (dto.getProductId() == null) {
            throw new IllegalArgumentException("Selecciona un producto para registrar el consumo o merma.");
        }
        int qty = (dto.getQuantity() != null && dto.getQuantity() > 0) ? dto.getQuantity() : 1;

        Product product = productRepository.findById(dto.getProductId())
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado: " + dto.getProductId()));

        int stockBefore = product.getStock() != null ? product.getStock() : 0;
        int stockAfter = stockBefore;
        if (Boolean.TRUE.equals(product.getTrackStock())) {
            if (stockBefore < qty) {
                throw new IllegalArgumentException(
                        "Stock insuficiente de " + product.getName() + " (disponible: " + stockBefore + ")");
            }
            stockAfter = stockBefore - qty;
            product.setStock(stockAfter);
            productRepository.save(product);
        }

        String reason = (dto.getReason() != null && ALLOWED_CONSUMPTION_REASONS.contains(dto.getReason().trim().toUpperCase()))
                ? dto.getReason().trim().toUpperCase()
                : "CONSUMO_INTERNO";

        double unitCost = (dto.getUnitCost() != null && dto.getUnitCost() >= 0)
                ? dto.getUnitCost()
                : (product.getCost() != null && product.getCost() >= 0 ? product.getCost() : 0.0);
        double totalCost = round2(unitCost * qty);

        LocalDate today = AppTime.today();
        LocalDate date = dto.getConsumptionDate() != null ? dto.getConsumptionDate() : today;
        LocalDateTime dateTime = date.equals(today) ? AppTime.now() : date.atTime(12, 0);

        Branch branch = dto.getBranchId() != null
                ? branchRepository.findById(dto.getBranchId()).orElse(null)
                : null;

        ProductConsumption c = new ProductConsumption();
        c.setConsumptionDate(date);
        c.setConsumptionDateTime(dateTime);
        c.setProduct(product);
        c.setProductName(product.getName());
        c.setCategory(product.getCategory());
        c.setQuantity(qty);
        c.setUnitCost(round2(unitCost));
        c.setTotalCost(totalCost);
        c.setReason(reason);
        c.setBranch(branch);
        c.setRecordedBy(recordedBy != null && !recordedBy.isBlank() ? recordedBy : "sistema");
        c.setNotes(blankToNull(dto.getNotes()));
        c.setCancelled(false);

        ProductConsumption saved = consumptionRepository.save(c);

        if (Boolean.TRUE.equals(product.getTrackStock())) {
            kardexService.recordMovement(
                    product, branch, reason, -qty, stockBefore, stockAfter,
                    unitCost, "CONSUMPTION", saved.getId(), date, saved.getRecordedBy(), saved.getNotes());
        }

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("productId", product.getId());
        auditMeta.put("quantity", qty);
        auditMeta.put("reason", reason);
        auditMeta.put("totalCost", totalCost);
        auditLogService.record("product_consumptions", saved.getId(), "CONSUMPTION_CREATE", null, auditMeta);

        return toConsumptionDTO(saved);
    }

    @Override
    @Transactional
    public ProductConsumptionDTO cancelConsumption(Long id, String performedBy) {
        ProductConsumption c = consumptionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Registro de consumo no encontrado: " + id));
        if (Boolean.TRUE.equals(c.getCancelled())) {
            return toConsumptionDTO(c);
        }

        c.setCancelled(true);
        if (c.getProduct() != null && Boolean.TRUE.equals(c.getProduct().getTrackStock())) {
            Product product = c.getProduct();
            int stockBefore = product.getStock() != null ? product.getStock() : 0;
            int stockAfter = stockBefore + c.getQuantity();
            product.setStock(stockAfter);
            productRepository.save(product);
            kardexService.recordMovement(
                    product, c.getBranch(), "ANULACION_CONSUMO", c.getQuantity(), stockBefore, stockAfter,
                    c.getUnitCost(), "CONSUMPTION", c.getId(), AppTime.today(), performedBy,
                    "Anulación de consumo #" + c.getId());
        }

        ProductConsumption saved = consumptionRepository.save(c);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("quantity", saved.getQuantity());
        auditMeta.put("reason", saved.getReason());
        auditMeta.put("performedBy", performedBy);
        auditLogService.record("product_consumptions", saved.getId(), "CONSUMPTION_CANCEL", null, auditMeta);

        return toConsumptionDTO(saved);
    }

    // =========================================================================
    // OWNER EQUITY MOVEMENTS (Retiros del Propietario & Aportes de Capital)
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public List<OwnerEquityMovementDTO> getEquityMovements(
            LocalDate fromDate, LocalDate toDate, Long branchId, String movementType) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();
        String normType = (movementType != null && !movementType.isBlank() && !"ALL".equalsIgnoreCase(movementType))
                ? movementType.trim().toUpperCase()
                : null;
        return equityRepository.findFiltered(start, end, branchId, normType).stream()
                .map(this::toEquityDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public OwnerEquityMovementDTO registerEquityMovement(OwnerEquityMovementDTO dto, String recordedBy) {
        if (dto.getAmount() == null || dto.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto del movimiento patrimonial debe ser mayor a 0.");
        }
        if (dto.getDescription() == null || dto.getDescription().isBlank()) {
            throw new IllegalArgumentException("La descripción / motivo del movimiento patrimonial es obligatoria.");
        }
        String type = (dto.getMovementType() != null && ALLOWED_EQUITY_TYPES.contains(dto.getMovementType().trim().toUpperCase()))
                ? dto.getMovementType().trim().toUpperCase()
                : "OWNER_DRAW";
        Branch branch = dto.getBranchId() != null
                ? branchRepository.findById(dto.getBranchId()).orElse(null)
                : null;

        LocalDate today = AppTime.today();
        LocalDate moveDate = dto.getMovementDate() != null ? dto.getMovementDate() : today;
        LocalDateTime moveDateTime = moveDate.equals(today) ? AppTime.now() : moveDate.atTime(12, 0);
        String method = normalizePaymentMethod(dto.getPaymentMethod());
        BigDecimal amount = dto.getAmount().setScale(2, RoundingMode.HALF_UP);
        String user = (recordedBy != null && !recordedBy.isBlank()) ? recordedBy : "sistema";

        OwnerEquityMovement m = new OwnerEquityMovement();
        m.setMovementType(type);
        m.setMovementDate(moveDate);
        m.setMovementDateTime(moveDateTime);
        m.setBranch(branch);
        m.setOwnerName(dto.getOwnerName() != null && !dto.getOwnerName().isBlank() ? dto.getOwnerName().trim() : "Propietario");
        m.setDescription(dto.getDescription().trim());
        m.setAmount(amount);
        m.setPaymentMethod(method);
        m.setReferenceNumber(blankToNull(dto.getReferenceNumber()));
        m.setRecordedBy(user);
        m.setNotes(blankToNull(dto.getNotes()));
        m.setCancelled(false);

        OwnerEquityMovement saved = equityRepository.save(m);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("movementType", type);
        auditMeta.put("ownerName", saved.getOwnerName());
        auditMeta.put("amount", amount);
        auditMeta.put("paymentMethod", method);
        auditMeta.put("movementDate", moveDate.toString());
        auditLogService.record("owner_equity_movements", saved.getId(), "OWNER_EQUITY_CREATE", null, auditMeta);

        return toEquityDTO(saved);
    }

    @Override
    @Transactional
    public OwnerEquityMovementDTO cancelEquityMovement(Long id, String performedBy) {
        OwnerEquityMovement m = equityRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Movimiento patrimonial no encontrado: " + id));
        if (Boolean.TRUE.equals(m.getCancelled())) {
            return toEquityDTO(m);
        }
        m.setCancelled(true);
        OwnerEquityMovement saved = equityRepository.save(m);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("movementType", saved.getMovementType());
        auditMeta.put("amount", saved.getAmount());
        auditMeta.put("performedBy", performedBy);
        auditLogService.record("owner_equity_movements", saved.getId(), "OWNER_EQUITY_CANCEL", null, auditMeta);

        return toEquityDTO(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getEquitySummary(LocalDate fromDate, LocalDate toDate, Long branchId) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();
        List<OwnerEquityMovement> items = equityRepository.findForCashRegister(start, end, branchId);

        BigDecimal drawsTotal = BigDecimal.ZERO;
        BigDecimal drawsCash = BigDecimal.ZERO;
        BigDecimal drawsTransfer = BigDecimal.ZERO;
        int drawsCount = 0;

        BigDecimal capitalTotal = BigDecimal.ZERO;
        BigDecimal capitalCash = BigDecimal.ZERO;
        BigDecimal capitalTransfer = BigDecimal.ZERO;
        int capitalCount = 0;

        for (OwnerEquityMovement m : items) {
            if (Boolean.TRUE.equals(m.getCancelled())) continue;
            BigDecimal amt = m.getAmount() != null ? m.getAmount() : BigDecimal.ZERO;
            String method = normalizePaymentMethod(m.getPaymentMethod());
            if ("OWNER_CAPITAL".equalsIgnoreCase(m.getMovementType())) {
                capitalTotal = capitalTotal.add(amt);
                capitalCount++;
                if ("EFECTIVO".equals(method)) capitalCash = capitalCash.add(amt);
                else if ("TRANSFERENCIA".equals(method)) capitalTransfer = capitalTransfer.add(amt);
            } else {
                drawsTotal = drawsTotal.add(amt);
                drawsCount++;
                if ("EFECTIVO".equals(method)) drawsCash = drawsCash.add(amt);
                else if ("TRANSFERENCIA".equals(method)) drawsTransfer = drawsTransfer.add(amt);
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("fromDate", start);
        res.put("toDate", end);
        res.put("ownerDrawsTotal", drawsTotal.setScale(2, RoundingMode.HALF_UP).doubleValue());
        res.put("ownerDrawsCash", drawsCash.setScale(2, RoundingMode.HALF_UP).doubleValue());
        res.put("ownerDrawsTransfer", drawsTransfer.setScale(2, RoundingMode.HALF_UP).doubleValue());
        res.put("ownerDrawsCount", drawsCount);
        res.put("ownerCapitalTotal", capitalTotal.setScale(2, RoundingMode.HALF_UP).doubleValue());
        res.put("ownerCapitalCash", capitalCash.setScale(2, RoundingMode.HALF_UP).doubleValue());
        res.put("ownerCapitalTransfer", capitalTransfer.setScale(2, RoundingMode.HALF_UP).doubleValue());
        res.put("ownerCapitalCount", capitalCount);
        res.put("netEquityFlow", capitalTotal.subtract(drawsTotal).setScale(2, RoundingMode.HALF_UP).doubleValue());
        return res;
    }

    private OwnerEquityMovementDTO toEquityDTO(OwnerEquityMovement m) {
        return OwnerEquityMovementDTO.builder()
                .id(m.getId())
                .movementType(m.getMovementType())
                .movementDate(m.getMovementDate())
                .movementDateTime(m.getMovementDateTime())
                .branchId(m.getBranch() != null ? m.getBranch().getId() : null)
                .branchName(m.getBranch() != null ? m.getBranch().getName() : null)
                .ownerName(m.getOwnerName())
                .description(m.getDescription())
                .amount(m.getAmount())
                .paymentMethod(m.getPaymentMethod())
                .referenceNumber(m.getReferenceNumber())
                .recordedBy(m.getRecordedBy())
                .notes(m.getNotes())
                .cancelled(Boolean.TRUE.equals(m.getCancelled()))
                .build();
    }

    private ExpenseCategory resolveCategory(Long categoryId, String categoryCode) {
        if (categoryId != null) {
            return categoryRepository.findById(categoryId)
                    .orElseThrow(() -> new IllegalArgumentException("Categoría de gasto no encontrada."));
        }
        if (categoryCode != null && !categoryCode.isBlank()) {
            return categoryRepository.findByCodeIgnoreCase(categoryCode.trim())
                    .orElse(null);
        }
        return categoryRepository.findByCodeIgnoreCase("OTHER").orElse(null);
    }

    private String normalizePaymentMethod(String method) {
        if (method == null || method.isBlank()) return "EFECTIVO";
        String m = method.trim().toUpperCase();
        return ALLOWED_METHODS.contains(m) ? m : "EFECTIVO";
    }

    private String normalizePeriod(String billingPeriod) {
        if (billingPeriod != null && billingPeriod.matches("\\d{4}-\\d{2}")) {
            return billingPeriod;
        }
        return YearMonth.from(AppTime.today()).toString();
    }

    private String blankToNull(String value) {
        return (value != null && !value.isBlank()) ? value.trim() : null;
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private ExpenseCategoryDTO toCategoryDTO(ExpenseCategory c) {
        return ExpenseCategoryDTO.builder()
                .id(c.getId())
                .name(c.getName())
                .code(c.getCode())
                .expenseGroup(c.getExpenseGroup())
                .description(c.getDescription())
                .isActive(c.getIsActive())
                .build();
    }

    private ExpenseDTO toExpenseDTO(Expense e) {
        return ExpenseDTO.builder()
                .id(e.getId())
                .expenseDate(e.getExpenseDate())
                .expenseDateTime(e.getExpenseDateTime())
                .branchId(e.getBranch() != null ? e.getBranch().getId() : null)
                .branchName(e.getBranch() != null ? e.getBranch().getName() : null)
                .categoryId(e.getCategory() != null ? e.getCategory().getId() : null)
                .categoryName(e.getCategoryName())
                .categoryCode(e.getCategory() != null ? e.getCategory().getCode() : null)
                .expenseGroup(e.getCategory() != null ? e.getCategory().getExpenseGroup() : null)
                .description(e.getDescription())
                .vendorName(e.getVendorName())
                .invoiceNumber(e.getInvoiceNumber())
                .amount(e.getAmount())
                .paymentMethod(e.getPaymentMethod())
                .status(e.getStatus())
                .recurringExpenseId(e.getRecurringExpenseId())
                .billingPeriod(e.getBillingPeriod())
                .recordedBy(e.getRecordedBy())
                .notes(e.getNotes())
                .cancelled(Boolean.TRUE.equals(e.getCancelled()))
                .build();
    }

    private RecurringExpenseDTO toRecurringDTO(RecurringExpense r) {
        return RecurringExpenseDTO.builder()
                .id(r.getId())
                .name(r.getName())
                .categoryId(r.getCategory() != null ? r.getCategory().getId() : null)
                .categoryName(r.getCategory() != null ? r.getCategory().getName() : null)
                .branchId(r.getBranch() != null ? r.getBranch().getId() : null)
                .branchName(r.getBranch() != null ? r.getBranch().getName() : null)
                .vendorName(r.getVendorName())
                .defaultAmount(r.getDefaultAmount())
                .paymentMethod(r.getPaymentMethod())
                .dayOfMonth(r.getDayOfMonth())
                .notes(r.getNotes())
                .isActive(Boolean.TRUE.equals(r.getIsActive()))
                .build();
    }

    private ProductConsumptionDTO toConsumptionDTO(ProductConsumption c) {
        return ProductConsumptionDTO.builder()
                .id(c.getId())
                .consumptionDate(c.getConsumptionDate())
                .consumptionDateTime(c.getConsumptionDateTime())
                .productId(c.getProduct() != null ? c.getProduct().getId() : null)
                .productName(c.getProductName())
                .category(c.getCategory())
                .quantity(c.getQuantity())
                .unitCost(c.getUnitCost())
                .totalCost(c.getTotalCost())
                .reason(c.getReason())
                .branchId(c.getBranch() != null ? c.getBranch().getId() : null)
                .branchName(c.getBranch() != null ? c.getBranch().getName() : null)
                .recordedBy(c.getRecordedBy())
                .notes(c.getNotes())
                .cancelled(Boolean.TRUE.equals(c.getCancelled()))
                .build();
    }
}
