package com.example.gymbackend.modules.finance;

import com.example.gymbackend.model.*;
import com.example.gymbackend.modules.finance.dto.ExpenseDTO;
import com.example.gymbackend.modules.finance.dto.OwnerEquityMovementDTO;
import com.example.gymbackend.modules.finance.dto.ProductConsumptionDTO;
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
import com.example.gymbackend.modules.finance.service.FinanceServiceImpl;
import com.example.gymbackend.modules.finance.service.FinancialReportingServiceImpl;
import com.example.gymbackend.modules.payroll.repository.PayrollPaymentRepository;
import com.example.gymbackend.modules.payroll.repository.ProfessionalInvoiceRepository;
import com.example.gymbackend.modules.purchases.repository.PurchaseRepository;
import com.example.gymbackend.modules.purchases.service.InventoryKardexService;
import com.example.gymbackend.repository.*;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.service.ResendEmailService;
import com.example.gymbackend.service.impl.CashRegisterServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FinanceModuleTest {

    @Mock private ExpenseCategoryRepository categoryRepository;
    @Mock private ExpenseRepository expenseRepository;
    @Mock private RecurringExpenseRepository recurringRepository;
    @Mock private ProductConsumptionRepository consumptionRepository;
    @Mock private OwnerEquityMovementRepository equityRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private ProductRepository productRepository;
    @Mock private InventoryKardexService kardexService;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private FinanceServiceImpl financeService;

    @Test
    void registerAndPayAndCancelExpense_updatesStatusAndAudits() {
        ExpenseCategory rent = new ExpenseCategory();
        rent.setId(1L);
        rent.setCode("RENT");
        rent.setName("Arriendo / Renta");
        rent.setExpenseGroup("FIXED");

        when(categoryRepository.findById(1L)).thenReturn(Optional.of(rent));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> {
            Expense e = inv.getArgument(0);
            if (e.getId() == null) e.setId(10L);
            return e;
        });

        ExpenseDTO created = financeService.registerExpense(ExpenseDTO.builder()
                .categoryId(1L)
                .description("Arriendo Diciembre")
                .amount(850.5)
                .paymentMethod("TRANSFERENCIA")
                .status("PENDIENTE")
                .expenseDate(LocalDate.of(2026, 12, 1))
                .build(), "admin");

        assertEquals(10L, created.getId());
        assertEquals("PENDIENTE", created.getStatus());
        assertEquals(850.5, created.getAmount());
        assertEquals("Arriendo / Renta", created.getCategoryName());

        Expense stored = new Expense();
        stored.setId(10L);
        stored.setCategory(rent);
        stored.setCategoryName("Arriendo / Renta");
        stored.setDescription("Arriendo Diciembre");
        stored.setAmount(850.5);
        stored.setPaymentMethod("TRANSFERENCIA");
        stored.setStatus("PENDIENTE");
        stored.setCancelled(false);
        when(expenseRepository.findById(10L)).thenReturn(Optional.of(stored));

        ExpenseDTO paid = financeService.markExpensePaid(10L, "TRANSFERENCIA", LocalDate.of(2026, 12, 2), "FAC-001", "admin");
        assertEquals("PAGADO", paid.getStatus());
        assertEquals("FAC-001", paid.getInvoiceNumber());

        ExpenseDTO cancelled = financeService.cancelExpense(10L, "admin");
        assertTrue(Boolean.TRUE.equals(cancelled.getCancelled()));
        verify(auditLogService, times(3)).record(eq("expenses"), eq(10L), anyString(), isNull(), anyMap());
    }

    @Test
    void generateRecurringExpenses_isIdempotentPerBillingPeriod() {
        ExpenseCategory rent = new ExpenseCategory();
        rent.setId(1L);
        rent.setName("Arriendo / Renta");
        rent.setCode("RENT");

        RecurringExpense tpl = new RecurringExpense();
        tpl.setId(5L);
        tpl.setName("Arriendo Local");
        tpl.setCategory(rent);
        tpl.setDefaultAmount(600.0);
        tpl.setPaymentMethod("TRANSFERENCIA");
        tpl.setDayOfMonth(5);
        tpl.setIsActive(true);

        when(recurringRepository.findAllWithRelations()).thenReturn(List.of(tpl));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(rent));
        when(expenseRepository.findFirstByRecurringExpenseIdAndBillingPeriodAndCancelledFalse(5L, "2026-12"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new Expense()));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> {
            Expense e = inv.getArgument(0);
            e.setId(99L);
            return e;
        });

        Map<String, Object> first = financeService.generateRecurringExpensesForPeriod("2026-12", "admin");
        assertEquals(1, first.get("generatedCount"));
        assertEquals(0, first.get("skippedCount"));

        Map<String, Object> second = financeService.generateRecurringExpensesForPeriod("2026-12", "admin");
        assertEquals(0, second.get("generatedCount"));
        assertEquals(1, second.get("skippedCount"));
    }

    @Test
    void productConsumption_deductsStockAndRestoresOnCancel() {
        Product water = new Product();
        water.setId(7L);
        water.setName("Botella Agua 500ml");
        water.setCategory("Bebidas");
        water.setPrice(1.0);
        water.setCost(0.35);
        water.setTrackStock(true);
        water.setStock(10);

        when(productRepository.findById(7L)).thenReturn(Optional.of(water));
        when(consumptionRepository.save(any(ProductConsumption.class))).thenAnswer(inv -> {
            ProductConsumption c = inv.getArgument(0);
            if (c.getId() == null) c.setId(21L);
            return c;
        });

        ProductConsumptionDTO created = financeService.registerConsumption(ProductConsumptionDTO.builder()
                .productId(7L)
                .quantity(3)
                .reason("CONSUMO_INTERNO")
                .build(), "recepcion");

        assertEquals(7, water.getStock());
        assertEquals(1.05, created.getTotalCost());

        ProductConsumption stored = new ProductConsumption();
        stored.setId(21L);
        stored.setProduct(water);
        stored.setProductName(water.getName());
        stored.setQuantity(3);
        stored.setUnitCost(0.35);
        stored.setTotalCost(1.05);
        stored.setReason("CONSUMO_INTERNO");
        stored.setCancelled(false);
        when(consumptionRepository.findById(21L)).thenReturn(Optional.of(stored));

        ProductConsumptionDTO cancelled = financeService.cancelConsumption(21L, "admin");
        assertTrue(Boolean.TRUE.equals(cancelled.getCancelled()));
        assertEquals(10, water.getStock());
    }

    @Test
    void cashRegisterSummary_calculatesNetTotalAndNetCashInDrawerAccurately() {
        MembershipTransactionRepository txRepo = mock(MembershipTransactionRepository.class);
        ProductSaleRepository saleRepo = mock(ProductSaleRepository.class);
        AccessLogRepository accessRepo = mock(AccessLogRepository.class);
        BranchRepository brRepo = mock(BranchRepository.class);
        CashCloseReportRepository reportRepo = mock(CashCloseReportRepository.class);
        ExpenseRepository expRepo = mock(ExpenseRepository.class);
        ProductConsumptionRepository consRepo = mock(ProductConsumptionRepository.class);
        OwnerEquityMovementRepository eqRepo = mock(OwnerEquityMovementRepository.class);
        ResendEmailService emailSvc = mock(ResendEmailService.class);

        CashRegisterServiceImpl cashService = new CashRegisterServiceImpl(
                txRepo, saleRepo, accessRepo, brRepo, reportRepo, expRepo, consRepo, eqRepo, emailSvc);

        LocalDate today = LocalDate.of(2026, 12, 24);

        MembershipTransaction memTx = new MembershipTransaction();
        memTx.setId(1L);
        memTx.setAmountPaid(35.0);
        memTx.setPaymentMethod("EFECTIVO");
        memTx.setTransactionDate(today.atTime(9, 0));

        ProductSale sale = new ProductSale();
        sale.setId(2L);
        sale.setProductName("Agua");
        sale.setQuantity(2);
        sale.setUnitPrice(1.5);
        sale.setTotalAmount(3.0);
        sale.setPaymentMethod("TRANSFERENCIA");
        sale.setSaleDate(today);
        sale.setSaleDateTime(today.atTime(10, 0));
        sale.setCancelled(false);

        Expense cashExpense = new Expense();
        cashExpense.setId(3L);
        cashExpense.setExpenseDate(today);
        cashExpense.setExpenseDateTime(today.atTime(11, 0));
        cashExpense.setCategoryName("Limpieza");
        cashExpense.setDescription("Cloro y trapos");
        cashExpense.setAmount(10.0);
        cashExpense.setPaymentMethod("EFECTIVO");
        cashExpense.setStatus("PAGADO");
        cashExpense.setCancelled(false);

        Expense pendingExpense = new Expense();
        pendingExpense.setId(4L);
        pendingExpense.setExpenseDate(today);
        pendingExpense.setExpenseDateTime(today.atTime(12, 0));
        pendingExpense.setCategoryName("Arriendo");
        pendingExpense.setDescription("Renta pendiente");
        pendingExpense.setAmount(500.0);
        pendingExpense.setPaymentMethod("TRANSFERENCIA");
        pendingExpense.setStatus("PENDIENTE");
        pendingExpense.setCancelled(false);

        OwnerEquityMovement ownerDraw = new OwnerEquityMovement();
        ownerDraw.setId(5L);
        ownerDraw.setMovementType("OWNER_DRAW");
        ownerDraw.setMovementDate(today);
        ownerDraw.setMovementDateTime(today.atTime(15, 0));
        ownerDraw.setOwnerName("Carlos");
        ownerDraw.setDescription("Retiro personal almuerzo");
        ownerDraw.setAmount(new BigDecimal("15.00"));
        ownerDraw.setPaymentMethod("EFECTIVO");
        ownerDraw.setCancelled(false);

        when(txRepo.findForCashRegister(isNull(), any(LocalDateTime.class), any(LocalDateTime.class))).thenReturn(List.of(memTx));
        when(saleRepo.findByDateRangeAndBranch(today, today, null)).thenReturn(List.of(sale));
        when(expRepo.findForCashRegister(today, today, null)).thenReturn(List.of(cashExpense, pendingExpense));
        when(consRepo.findByDateRangeAndBranch(today, today, null)).thenReturn(List.of());
        when(eqRepo.findForCashRegister(today, today, null)).thenReturn(List.of(ownerDraw));
        when(accessRepo.findFilteredLogs(any(), any(), isNull(), isNull())).thenReturn(List.of());

        Map<String, Object> summary = cashService.getCashSummary(today, today, null);
        @SuppressWarnings("unchecked")
        Map<String, Object> totals = (Map<String, Object>) summary.get("totals");

        // Ventas y gastos operativos del negocio NO se contaminan por retiros personales
        assertEquals(38.0, totals.get("grandTotal"));
        assertEquals(10.0, totals.get("expenseTotal"));
        assertEquals(500.0, totals.get("pendingExpenseTotal"));
        assertEquals(15.0, totals.get("ownerDrawsTotal"));
        assertEquals(28.0, totals.get("netOperatingTotal")); // 38 - 10 (negocio puro)
        assertEquals(13.0, totals.get("netTotal"));          // 38 - 10 - 15 (caja real)
        assertEquals(10.0, totals.get("netCashInDrawer"));   // 35 efectivo - 10 egreso - 15 retiro personal
        assertEquals(3.0, totals.get("netTransferTotal"));
    }

    @Test
    void ownerEquityMovementAndPnl_keepsOperatingProfitCleanFromOwnerDraws() {
        when(equityRepository.save(any(OwnerEquityMovement.class))).thenAnswer(inv -> {
            OwnerEquityMovement m = inv.getArgument(0);
            if (m.getId() == null) m.setId(30L);
            return m;
        });

        OwnerEquityMovementDTO draw = financeService.registerEquityMovement(OwnerEquityMovementDTO.builder()
                .movementType("OWNER_DRAW")
                .ownerName("Propietario")
                .description("Retiro personal vivienda")
                .amount(new BigDecimal("200.00"))
                .paymentMethod("TRANSFERENCIA")
                .movementDate(LocalDate.of(2026, 12, 20))
                .build(), "admin");

        assertEquals(30L, draw.getId());
        assertEquals("OWNER_DRAW", draw.getMovementType());
        assertEquals(new BigDecimal("200.00"), draw.getAmount());

        // Now verify P&L excludes OWNER_DRAW and OWNER_CAPITAL from operatingNetProfit
        MembershipTransactionRepository txRepo = mock(MembershipTransactionRepository.class);
        ProductSaleRepository saleRepo = mock(ProductSaleRepository.class);
        ExpenseRepository expRepo = mock(ExpenseRepository.class);
        ProductConsumptionRepository consRepo = mock(ProductConsumptionRepository.class);
        OwnerEquityMovementRepository eqRepo = mock(OwnerEquityMovementRepository.class);
        PurchaseRepository purchRepo = mock(PurchaseRepository.class);
        PayrollPaymentRepository payRepo = mock(PayrollPaymentRepository.class);
        ProfessionalInvoiceRepository invRepo = mock(ProfessionalInvoiceRepository.class);

        FinancialReportingServiceImpl reporting = new FinancialReportingServiceImpl(
                txRepo, saleRepo, expRepo, consRepo, eqRepo, purchRepo, payRepo, invRepo);

        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);

        MembershipTransaction mt = new MembershipTransaction();
        mt.setAmountPaid(1000.0);
        mt.setCreatedAt(from.atTime(10, 0));

        Product water = new Product();
        water.setCost(0.40);
        ProductSale ps = new ProductSale();
        ps.setProduct(water);
        ps.setProductName("Agua");
        ps.setQuantity(100);
        ps.setTotalAmount(100.0);
        ps.setSaleDate(from);
        ps.setCancelled(false);

        ExpenseCategory rentCat = new ExpenseCategory();
        rentCat.setCode("RENT");
        rentCat.setName("Arriendo");
        rentCat.setExpenseGroup("FIXED");
        Expense rentExp = new Expense();
        rentExp.setCategory(rentCat);
        rentExp.setCategoryName("Arriendo");
        rentExp.setAmount(400.0);
        rentExp.setStatus("PAGADO");
        rentExp.setCancelled(false);
        rentExp.setExpenseDate(from);

        OwnerEquityMovement eqDraw = new OwnerEquityMovement();
        eqDraw.setMovementType("OWNER_DRAW");
        eqDraw.setOwnerName("Dueño");
        eqDraw.setDescription("Uso personal");
        eqDraw.setAmount(new BigDecimal("200.00"));
        eqDraw.setPaymentMethod("EFECTIVO");
        eqDraw.setMovementDate(from);
        eqDraw.setCancelled(false);

        when(txRepo.findForCashRegister(isNull(), any(), any())).thenReturn(List.of());
        when(txRepo.findForCashRegister(isNull(), eq(from.atStartOfDay()), eq(to.plusDays(1).atStartOfDay())))
                .thenReturn(List.of(mt));
        when(saleRepo.findByDateRangeAndBranch(any(), any(), isNull())).thenReturn(List.of());
        when(saleRepo.findByDateRangeAndBranch(from, to, null)).thenReturn(List.of(ps));
        when(expRepo.findForCashRegister(any(), any(), isNull())).thenReturn(List.of());
        when(expRepo.findForCashRegister(from, to, null)).thenReturn(List.of(rentExp));
        when(consRepo.findByDateRangeAndBranch(any(), any(), isNull())).thenReturn(List.of());
        when(eqRepo.findForCashRegister(any(), any(), isNull())).thenReturn(List.of());
        when(eqRepo.findForCashRegister(from, to, null)).thenReturn(List.of(eqDraw));
        when(purchRepo.findFiltered(any(), any(), isNull(), isNull(), eq("PENDIENTE"))).thenReturn(List.of());
        when(payRepo.findFiltered(any(), any(), isNull(), isNull())).thenReturn(List.of());
        when(invRepo.findFiltered(any(), any(), isNull())).thenReturn(List.of());

        Map<String, Object> report = reporting.getProfitAndLoss(from, to, null);
        @SuppressWarnings("unchecked")
        Map<String, Object> pnl = (Map<String, Object>) report.get("pnl");
        @SuppressWarnings("unchecked")
        Map<String, Object> cashEq = (Map<String, Object>) report.get("cashAndEquity");

        // Revenue = 1000 + 100 = 1100; COGS = 100 * 0.40 = 40 -> Gross = 1060; OpEx = 400 -> Net Operating Profit = 660!
        // Owner draw ($200) does NOT touch operatingNetProfit ($660), only reduces retainedCashFlow ($1100 - $400 - $200 = $500)!
        assertEquals(1100.0, pnl.get("totalOperatingRevenue"));
        assertEquals(40.0, pnl.get("productCogs"));
        assertEquals(1060.0, pnl.get("grossProfit"));
        assertEquals(400.0, pnl.get("totalOperatingExpenses"));
        assertEquals(660.0, pnl.get("operatingNetProfit"));
        assertEquals(200.0, cashEq.get("ownerDrawsTotal"));
        assertEquals(500.0, cashEq.get("retainedCashFlow"));

        String csv = reporting.exportSriCsv("OWNER_EQUITY", from, to, null);
        assertTrue(csv.contains("RETIRO_PROPIETARIO"));
        assertTrue(csv.contains("NO_AFECTA_PNL_PATRIMONIAL"));
    }

    @Test
    void dailyPassSeparation_splitsDailyPassesFromProductsAcrossCashPnlAndSriCsv() {
        MembershipTransactionRepository txRepo = mock(MembershipTransactionRepository.class);
        ProductSaleRepository saleRepo = mock(ProductSaleRepository.class);
        AccessLogRepository accessRepo = mock(AccessLogRepository.class);
        BranchRepository brRepo = mock(BranchRepository.class);
        CashCloseReportRepository reportRepo = mock(CashCloseReportRepository.class);
        ExpenseRepository expRepo = mock(ExpenseRepository.class);
        ProductConsumptionRepository consRepo = mock(ProductConsumptionRepository.class);
        OwnerEquityMovementRepository eqRepo = mock(OwnerEquityMovementRepository.class);
        ResendEmailService emailSvc = mock(ResendEmailService.class);
        PurchaseRepository purchRepo = mock(PurchaseRepository.class);
        PayrollPaymentRepository payRepo = mock(PayrollPaymentRepository.class);
        ProfessionalInvoiceRepository invRepo = mock(ProfessionalInvoiceRepository.class);

        LocalDate today = LocalDate.of(2026, 12, 30);

        MembershipTransaction memTx = new MembershipTransaction();
        memTx.setId(1L);
        memTx.setAmountPaid(35.0);
        memTx.setPaymentMethod("EFECTIVO");
        memTx.setTransactionDate(today.atTime(8, 30));

        Product passProd = new Product();
        passProd.setCategory("Pases Diarios");
        passProd.setPrice(3.0);
        ProductSale dailyPassSale = new ProductSale();
        dailyPassSale.setId(2L);
        dailyPassSale.setProduct(passProd);
        dailyPassSale.setProductName("Pase Diario");
        dailyPassSale.setCategory("Pases Diarios");
        dailyPassSale.setQuantity(4);
        dailyPassSale.setUnitPrice(3.0);
        dailyPassSale.setTotalAmount(12.0);
        dailyPassSale.setPaymentMethod("EFECTIVO");
        dailyPassSale.setSaleDate(today);
        dailyPassSale.setSaleDateTime(today.atTime(9, 15));
        dailyPassSale.setCancelled(false);

        Product waterProd = new Product();
        waterProd.setCategory("Bebidas");
        waterProd.setCost(0.40);
        ProductSale waterSale = new ProductSale();
        waterSale.setId(3L);
        waterSale.setProduct(waterProd);
        waterSale.setProductName("Agua 500ml");
        waterSale.setCategory("Bebidas");
        waterSale.setQuantity(5);
        waterSale.setUnitPrice(1.0);
        waterSale.setTotalAmount(5.0);
        waterSale.setPaymentMethod("TRANSFERENCIA");
        waterSale.setSaleDate(today);
        waterSale.setSaleDateTime(today.atTime(10, 0));
        waterSale.setCancelled(false);

        when(txRepo.findForCashRegister(isNull(), any(), any())).thenReturn(List.of());
        when(txRepo.findForCashRegister(isNull(), eq(today.atStartOfDay()), eq(today.plusDays(1).atStartOfDay())))
                .thenReturn(List.of(memTx));
        when(saleRepo.findByDateRangeAndBranch(any(), any(), isNull())).thenReturn(List.of());
        when(saleRepo.findByDateRangeAndBranch(today, today, null)).thenReturn(List.of(dailyPassSale, waterSale));
        when(expRepo.findForCashRegister(any(), any(), isNull())).thenReturn(List.of());
        when(consRepo.findByDateRangeAndBranch(any(), any(), isNull())).thenReturn(List.of());
        when(eqRepo.findForCashRegister(any(), any(), isNull())).thenReturn(List.of());
        when(accessRepo.findFilteredLogs(any(), any(), isNull(), isNull())).thenReturn(List.of());
        when(purchRepo.findFiltered(any(), any(), isNull(), isNull(), eq("PENDIENTE"))).thenReturn(List.of());
        when(payRepo.findFiltered(any(), any(), isNull(), isNull())).thenReturn(List.of());
        when(invRepo.findFiltered(any(), any(), isNull())).thenReturn(List.of());

        CashRegisterServiceImpl cashService = new CashRegisterServiceImpl(
                txRepo, saleRepo, accessRepo, brRepo, reportRepo, expRepo, consRepo, eqRepo, emailSvc);
        Map<String, Object> summary = cashService.getCashSummary(today, today, null);
        @SuppressWarnings("unchecked")
        Map<String, Object> totals = (Map<String, Object>) summary.get("totals");

        assertEquals(35.0, totals.get("membershipTotal"));
        assertEquals(12.0, totals.get("dailyPassTotal"));
        assertEquals(4, totals.get("dailyPassCount"));
        assertEquals(5.0, totals.get("productTotal"));
        assertEquals(5, totals.get("productUnits"));
        assertEquals(52.0, totals.get("grandTotal")); // 35 + 12 + 5
        assertEquals(47.0, totals.get("cashTotal"));  // 35 + 12
        assertEquals(5.0, totals.get("transferTotal"));

        String emailHtml = cashService.renderDailyReportHtml(today, null);
        assertTrue(emailHtml.contains("Pases Diarios"));
        assertTrue(emailHtml.contains("$12.00"));

        FinancialReportingServiceImpl reporting = new FinancialReportingServiceImpl(
                txRepo, saleRepo, expRepo, consRepo, eqRepo, purchRepo, payRepo, invRepo);
        Map<String, Object> pnlReport = reporting.getProfitAndLoss(today, today, null);
        @SuppressWarnings("unchecked")
        Map<String, Object> pnl = (Map<String, Object>) pnlReport.get("pnl");

        assertEquals(35.0, pnl.get("membershipRevenue"));
        assertEquals(12.0, pnl.get("dailyPassRevenue"));
        assertEquals(4, pnl.get("dailyPassCount"));
        assertEquals(5.0, pnl.get("productRevenue"));
        assertEquals(52.0, pnl.get("totalOperatingRevenue"));
        assertEquals(2.0, pnl.get("productCogs")); // Only 5 waters * 0.40, zero COGS for daily passes

        String salesCsv = reporting.exportSriCsv("SALES", today, today, null);
        assertTrue(salesCsv.contains("PASE_DIARIO"));
        assertTrue(salesCsv.contains("PRODUCTO"));

        String pnlCsv = reporting.exportSriCsv("PNL_SUMMARY", today, today, null);
        assertTrue(pnlCsv.contains("Ingresos por Pases Diarios"));
    }

    @Test
    void cancelledMembershipTransaction_isExcludedFromCashRegisterPnlAndSriCsv() {
        MembershipTransactionRepository txRepo = mock(MembershipTransactionRepository.class);
        ProductSaleRepository saleRepo = mock(ProductSaleRepository.class);
        AccessLogRepository accessRepo = mock(AccessLogRepository.class);
        BranchRepository brRepo = mock(BranchRepository.class);
        CashCloseReportRepository reportRepo = mock(CashCloseReportRepository.class);
        ExpenseRepository expRepo = mock(ExpenseRepository.class);
        ProductConsumptionRepository consRepo = mock(ProductConsumptionRepository.class);
        OwnerEquityMovementRepository eqRepo = mock(OwnerEquityMovementRepository.class);
        ResendEmailService emailSvc = mock(ResendEmailService.class);
        PurchaseRepository purchRepo = mock(PurchaseRepository.class);
        PayrollPaymentRepository payRepo = mock(PayrollPaymentRepository.class);
        ProfessionalInvoiceRepository invRepo = mock(ProfessionalInvoiceRepository.class);

        LocalDate today = LocalDate.of(2026, 12, 30);

        MembershipTransaction validTx = new MembershipTransaction();
        validTx.setId(1L);
        validTx.setAmountPaid(35.0);
        validTx.setPaymentMethod("EFECTIVO");
        validTx.setTransactionDate(today.atTime(9, 0));
        validTx.setCancelled(false);

        MembershipTransaction errTx = new MembershipTransaction();
        errTx.setId(2L);
        errTx.setAmountPaid(300.0);
        errTx.setPaymentMethod("EFECTIVO");
        errTx.setTransactionDate(today.atTime(10, 0));
        errTx.setCancelled(true);
        errTx.setCancelReason("Error al crear cliente duplicado");

        when(txRepo.findForCashRegister(isNull(), any(), any())).thenReturn(List.of());
        when(txRepo.findForCashRegister(isNull(), eq(today.atStartOfDay()), eq(today.plusDays(1).atStartOfDay())))
                .thenReturn(List.of(validTx, errTx));
        when(saleRepo.findByDateRangeAndBranch(any(), any(), isNull())).thenReturn(List.of());
        when(expRepo.findForCashRegister(any(), any(), isNull())).thenReturn(List.of());
        when(consRepo.findByDateRangeAndBranch(any(), any(), isNull())).thenReturn(List.of());
        when(eqRepo.findForCashRegister(any(), any(), isNull())).thenReturn(List.of());
        when(accessRepo.findFilteredLogs(any(), any(), isNull(), isNull())).thenReturn(List.of());
        when(purchRepo.findFiltered(any(), any(), isNull(), isNull(), eq("PENDIENTE"))).thenReturn(List.of());
        when(payRepo.findFiltered(any(), any(), isNull(), isNull())).thenReturn(List.of());
        when(invRepo.findFiltered(any(), any(), isNull())).thenReturn(List.of());

        CashRegisterServiceImpl cashService = new CashRegisterServiceImpl(
                txRepo, saleRepo, accessRepo, brRepo, reportRepo, expRepo, consRepo, eqRepo, emailSvc);
        Map<String, Object> summary = cashService.getCashSummary(today, today, null);
        @SuppressWarnings("unchecked")
        Map<String, Object> totals = (Map<String, Object>) summary.get("totals");

        // El cobro anulado de $300 NO suma en caja ni en total de membresías
        assertEquals(35.0, totals.get("membershipTotal"));
        assertEquals(1, totals.get("membershipCount"));
        assertEquals(1, totals.get("cancelledMembershipCount"));
        assertEquals(35.0, totals.get("grandTotal"));
        assertEquals(35.0, totals.get("cashTotal"));

        String html = cashService.renderDailyReportHtml(today, null);
        assertTrue(html.contains("ANULADA"));
        assertTrue(html.contains("Error al crear cliente duplicado"));

        FinancialReportingServiceImpl reporting = new FinancialReportingServiceImpl(
                txRepo, saleRepo, expRepo, consRepo, eqRepo, purchRepo, payRepo, invRepo);
        Map<String, Object> pnlReport = reporting.getProfitAndLoss(today, today, null);
        @SuppressWarnings("unchecked")
        Map<String, Object> pnl = (Map<String, Object>) pnlReport.get("pnl");

        assertEquals(35.0, pnl.get("membershipRevenue"));
        assertEquals(1, pnl.get("membershipCount"));
        assertEquals(35.0, pnl.get("totalOperatingRevenue"));

        String salesCsv = reporting.exportSriCsv("SALES", today, today, null);
        assertTrue(salesCsv.contains("35.00"));
        assertFalse(salesCsv.contains("300.00"));
    }
}
