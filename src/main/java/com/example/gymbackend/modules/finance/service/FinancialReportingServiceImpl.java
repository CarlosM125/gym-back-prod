package com.example.gymbackend.modules.finance.service;

import com.example.gymbackend.model.MembershipTransaction;
import com.example.gymbackend.model.ProductSale;
import com.example.gymbackend.modules.finance.model.Expense;
import com.example.gymbackend.modules.finance.model.OwnerEquityMovement;
import com.example.gymbackend.modules.finance.model.ProductConsumption;
import com.example.gymbackend.modules.finance.repository.ExpenseRepository;
import com.example.gymbackend.modules.finance.repository.OwnerEquityMovementRepository;
import com.example.gymbackend.modules.finance.repository.ProductConsumptionRepository;
import com.example.gymbackend.modules.payroll.model.PayrollPayment;
import com.example.gymbackend.modules.payroll.model.ProfessionalInvoice;
import com.example.gymbackend.modules.payroll.repository.PayrollPaymentRepository;
import com.example.gymbackend.modules.payroll.repository.ProfessionalInvoiceRepository;
import com.example.gymbackend.modules.purchases.model.Purchase;
import com.example.gymbackend.modules.purchases.repository.PurchaseRepository;
import com.example.gymbackend.repository.MembershipTransactionRepository;
import com.example.gymbackend.repository.ProductSaleRepository;
import com.example.gymbackend.util.AppTime;
import com.example.gymbackend.util.DailyPassUtil;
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
public class FinancialReportingServiceImpl implements FinancialReportingService {

    private static final BigDecimal BD_100 = new BigDecimal("100");
    private static final BigDecimal BD_ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final MembershipTransactionRepository membershipTransactionRepository;
    private final ProductSaleRepository productSaleRepository;
    private final ExpenseRepository expenseRepository;
    private final ProductConsumptionRepository consumptionRepository;
    private final OwnerEquityMovementRepository equityRepository;
    private final PurchaseRepository purchaseRepository;
    private final PayrollPaymentRepository payrollPaymentRepository;
    private final ProfessionalInvoiceRepository professionalInvoiceRepository;

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getProfitAndLoss(LocalDate fromDate, LocalDate toDate, Long branchId) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();

        PeriodTotals current = computePeriodTotals(start, end, branchId, true);

        // Serie mensual de los últimos 6 meses (terminando en el mes de toDate)
        YearMonth endYm = YearMonth.from(end);
        List<Map<String, Object>> monthlySeries = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth ym = endYm.minusMonths(i);
            PeriodTotals mTotals = computePeriodTotals(ym.atDay(1), ym.atEndOfMonth(), branchId, false);
            Map<String, Object> pt = new LinkedHashMap<>();
            pt.put("month", ym.toString());
            pt.put("revenue", mTotals.totalOperatingRevenue.doubleValue());
            pt.put("directCost", mTotals.totalDirectCost.doubleValue());
            pt.put("operatingExpenses", mTotals.totalOperatingExpenses.doubleValue());
            pt.put("operatingNetProfit", mTotals.operatingNetProfit.doubleValue());
            pt.put("ownerDraws", mTotals.ownerDrawsTotal.doubleValue());
            pt.put("ownerCapital", mTotals.ownerCapitalTotal.doubleValue());
            pt.put("retainedCashFlow", mTotals.retainedCashFlow.doubleValue());
            monthlySeries.add(pt);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("fromDate", start);
        result.put("toDate", end);
        result.put("branchId", branchId);

        // Bloque 1: Estado de Resultados (P&L Contable / Rentabilidad Real del Gimnasio)
        Map<String, Object> pnl = new LinkedHashMap<>();
        pnl.put("membershipRevenue", current.membershipRevenue.doubleValue());
        pnl.put("membershipCount", current.membershipCount);
        pnl.put("dailyPassRevenue", current.dailyPassRevenue.doubleValue());
        pnl.put("dailyPassCount", current.dailyPassCount);
        pnl.put("productRevenue", current.productRevenue.doubleValue());
        pnl.put("productUnits", current.productUnits);
        pnl.put("totalOperatingRevenue", current.totalOperatingRevenue.doubleValue());
        pnl.put("productCogs", current.productCogs.doubleValue());
        pnl.put("internalConsumptionsCost", current.internalConsumptionsCost.doubleValue());
        pnl.put("totalDirectCost", current.totalDirectCost.doubleValue());
        pnl.put("grossProfit", current.grossProfit.doubleValue());
        pnl.put("grossMarginPct", current.grossMarginPct.doubleValue());
        pnl.put("fixedExpenses", current.fixedExpenses.doubleValue());
        pnl.put("payrollExpenses", current.payrollExpenses.doubleValue());
        pnl.put("honorariosExpenses", current.honorariosExpenses.doubleValue());
        pnl.put("otherOperatingExpenses", current.otherOperatingExpenses.doubleValue());
        pnl.put("totalOperatingExpenses", current.totalOperatingExpenses.doubleValue());
        pnl.put("operatingNetProfit", current.operatingNetProfit.doubleValue());
        pnl.put("operatingMarginPct", current.operatingMarginPct.doubleValue());
        result.put("pnl", pnl);

        // Bloque 2: Tesorería, Inventario y Patrimonio del Propietario
        Map<String, Object> cashAndEquity = new LinkedHashMap<>();
        cashAndEquity.put("inventoryPurchasesPaid", current.inventoryPurchasesPaid.doubleValue());
        cashAndEquity.put("operatingCashFlow", current.operatingCashFlow.doubleValue());
        cashAndEquity.put("ownerCapitalTotal", current.ownerCapitalTotal.doubleValue());
        cashAndEquity.put("ownerCapitalCount", current.ownerCapitalCount);
        cashAndEquity.put("ownerDrawsTotal", current.ownerDrawsTotal.doubleValue());
        cashAndEquity.put("ownerDrawsCount", current.ownerDrawsCount);
        cashAndEquity.put("netEquityFlow", current.netEquityFlow.doubleValue());
        cashAndEquity.put("retainedCashFlow", current.retainedCashFlow.doubleValue());
        cashAndEquity.put("pendingExpensesTotal", current.pendingExpensesTotal.doubleValue());
        cashAndEquity.put("pendingCreditPurchasesTotal", current.pendingCreditPurchasesTotal.doubleValue());
        result.put("cashAndEquity", cashAndEquity);

        // Bloque 3: Control Tributario y Laboral (IESS / SRI informativo)
        Map<String, Object> taxControl = new LinkedHashMap<>();
        taxControl.put("employeeIessTotal", current.employeeIessTotal.doubleValue());
        taxControl.put("employerIessTotal", current.employerIessTotal.doubleValue());
        taxControl.put("payrollIncomeTaxTotal", current.payrollIncomeTaxTotal.doubleValue());
        taxControl.put("honorariosRentaRetentionTotal", current.honorariosRentaRetentionTotal.doubleValue());
        taxControl.put("honorariosIvaRetentionTotal", current.honorariosIvaRetentionTotal.doubleValue());
        taxControl.put("honorariosIvaPaidTotal", current.honorariosIvaPaidTotal.doubleValue());
        result.put("taxControl", taxControl);

        result.put("operatingExpensesByCategory", current.expensesByCategory);
        result.put("branchBreakdown", current.branchBreakdown);
        result.put("monthlySeries", monthlySeries);
        return result;
    }

    private PeriodTotals computePeriodTotals(LocalDate start, LocalDate end, Long branchId, boolean includeDetails) {
        LocalDateTime startDt = start.atStartOfDay();
        LocalDateTime endExclusiveDt = end.plusDays(1).atStartOfDay();

        List<MembershipTransaction> memberships = membershipTransactionRepository.findForCashRegister(branchId, startDt, endExclusiveDt);
        List<ProductSale> productSales = productSaleRepository.findByDateRangeAndBranch(start, end, branchId);
        List<Expense> expenses = expenseRepository.findForCashRegister(start, end, branchId);
        List<ProductConsumption> consumptions = consumptionRepository.findByDateRangeAndBranch(start, end, branchId);
        List<OwnerEquityMovement> equityMovements = equityRepository.findForCashRegister(start, end, branchId);

        PeriodTotals t = new PeriodTotals();
        Map<String, BranchAgg> branchMap = new LinkedHashMap<>();
        Map<String, CategoryAgg> catMap = new LinkedHashMap<>();

        // 1. Membresías (ignora cobros anulados)
        for (MembershipTransaction tx : memberships) {
            if (Boolean.TRUE.equals(tx.getCancelled())) continue;
            BigDecimal amt = bd(tx.getAmountPaid());
            t.membershipRevenue = t.membershipRevenue.add(amt);
            t.membershipCount++;
            if (includeDetails) {
                BranchAgg b = branchMap.computeIfAbsent(branchLabel(tx.getBranch() != null ? tx.getBranch().getName() : null), BranchAgg::new);
                b.revenue = b.revenue.add(amt);
            }
        }

        // 2. Pases Diarios + Ventas de productos + COGS
        for (ProductSale s : productSales) {
            if (Boolean.TRUE.equals(s.getCancelled())) continue;
            BigDecimal amt = bd(s.getTotalAmount());
            int qty = s.getQuantity() != null ? s.getQuantity() : 0;
            boolean isDailyPass = DailyPassUtil.isDailyPassSale(s);
            BigDecimal unitCost = (!isDailyPass && s.getProduct() != null && s.getProduct().getCost() != null)
                    ? bd(s.getProduct().getCost())
                    : BD_ZERO;
            BigDecimal cogs = round2(unitCost.multiply(BigDecimal.valueOf(qty)));

            if (isDailyPass) {
                t.dailyPassRevenue = t.dailyPassRevenue.add(amt);
                t.dailyPassCount += qty;
            } else {
                t.productRevenue = t.productRevenue.add(amt);
                t.productUnits += qty;
                t.productCogs = t.productCogs.add(cogs);
            }

            if (includeDetails) {
                BranchAgg b = branchMap.computeIfAbsent(branchLabel(s.getBranch() != null ? s.getBranch().getName() : null), BranchAgg::new);
                b.revenue = b.revenue.add(amt);
                b.directCost = b.directCost.add(cogs);
            }
        }

        // 3. Consumos internos y mermas
        for (ProductConsumption c : consumptions) {
            if (Boolean.TRUE.equals(c.getCancelled())) continue;
            BigDecimal cost = bd(c.getTotalCost());
            t.internalConsumptionsCost = t.internalConsumptionsCost.add(cost);
            if (includeDetails) {
                BranchAgg b = branchMap.computeIfAbsent(branchLabel(c.getBranch() != null ? c.getBranch().getName() : null), BranchAgg::new);
                b.directCost = b.directCost.add(cost);
            }
        }

        // 4. Egresos operativos vs Compras de Inventario vs Pendientes
        for (Expense e : expenses) {
            if (Boolean.TRUE.equals(e.getCancelled())) continue;
            BigDecimal amt = bd(e.getAmount());
            if ("PENDIENTE".equalsIgnoreCase(e.getStatus())) {
                t.pendingExpensesTotal = t.pendingExpensesTotal.add(amt);
                continue;
            }
            String group = e.getCategory() != null && e.getCategory().getExpenseGroup() != null
                    ? e.getCategory().getExpenseGroup().toUpperCase() : "OPERATING";
            String code = e.getCategory() != null && e.getCategory().getCode() != null
                    ? e.getCategory().getCode().toUpperCase() : "OTHER";

            // Compras de mercadería van al flujo de caja de inventario (su costo en P&L entra vía COGS al venderse)
            if ("PURCHASE".equals(group) || "PURCHASES".equals(code)) {
                t.inventoryPurchasesPaid = t.inventoryPurchasesPaid.add(amt);
                continue;
            }

            if ("FIXED".equals(group)) {
                t.fixedExpenses = t.fixedExpenses.add(amt);
            } else if ("HONORARIOS".equals(code)) {
                t.honorariosExpenses = t.honorariosExpenses.add(amt);
            } else if ("PAYROLL".equals(group) || "PAYROLL".equals(code)) {
                t.payrollExpenses = t.payrollExpenses.add(amt);
            } else {
                t.otherOperatingExpenses = t.otherOperatingExpenses.add(amt);
            }

            if (includeDetails) {
                String catName = e.getCategoryName() != null ? e.getCategoryName() : "Otros";
                CategoryAgg ca = catMap.computeIfAbsent(catName, k -> new CategoryAgg(k, group));
                ca.count++;
                ca.total = ca.total.add(amt);

                BranchAgg b = branchMap.computeIfAbsent(branchLabel(e.getBranch() != null ? e.getBranch().getName() : null), BranchAgg::new);
                b.operatingExpenses = b.operatingExpenses.add(amt);
            }
        }

        // 5. Movimientos Patrimoniales del Propietario (Retiros y Aportes — NUNCA alteran ingresos ni gastos operativos)
        if (equityMovements != null) {
            for (OwnerEquityMovement eq : equityMovements) {
                if (Boolean.TRUE.equals(eq.getCancelled())) continue;
                BigDecimal amt = eq.getAmount() != null ? round2(eq.getAmount()) : BD_ZERO;
                if ("OWNER_CAPITAL".equalsIgnoreCase(eq.getMovementType())) {
                    t.ownerCapitalTotal = t.ownerCapitalTotal.add(amt);
                    t.ownerCapitalCount++;
                } else {
                    t.ownerDrawsTotal = t.ownerDrawsTotal.add(amt);
                    t.ownerDrawsCount++;
                    if (includeDetails) {
                        BranchAgg b = branchMap.computeIfAbsent(branchLabel(eq.getBranch() != null ? eq.getBranch().getName() : null), BranchAgg::new);
                        b.ownerDraws = b.ownerDraws.add(amt);
                    }
                }
            }
        }

        if (includeDetails) {
            // Compras a crédito pendientes
            List<Purchase> pendingPurchases = purchaseRepository.findFiltered(start, end, branchId, null, "PENDIENTE");
            for (Purchase p : pendingPurchases) {
                if (!Boolean.TRUE.equals(p.getCancelled())) {
                    t.pendingCreditPurchasesTotal = t.pendingCreditPurchasesTotal.add(bd(p.getTotalAmount()));
                }
            }

            // Control tributario y laboral (IESS + IR + Retenciones Honorarios)
            List<PayrollPayment> payrolls = payrollPaymentRepository.findFiltered(start, end, null, branchId);
            for (PayrollPayment p : payrolls) {
                if (Boolean.TRUE.equals(p.getCancelled())) continue;
                if (p.getWorkflowStatus() != null && !"PAGADO".equalsIgnoreCase(p.getWorkflowStatus())) continue;
                t.employeeIessTotal = t.employeeIessTotal.add(bd(p.getIessDeduction())).add(bd(p.getDecimosIessPersonalDeduction()));
                t.employerIessTotal = t.employerIessTotal.add(bd(p.getEmployerIessContribution()))
                        .add(bd(p.getIeceContribution()))
                        .add(bd(p.getSecapContribution()))
                        .add(bd(p.getDecimosIessEmployerContribution()));
                t.payrollIncomeTaxTotal = t.payrollIncomeTaxTotal.add(bd(p.getIncomeTaxDeduction()));
            }

            List<ProfessionalInvoice> invoices = professionalInvoiceRepository.findFiltered(start, end, null);
            for (ProfessionalInvoice inv : invoices) {
                if ("ANULADA".equalsIgnoreCase(inv.getPaymentStatus())) continue;
                if (branchId != null && (inv.getBranch() == null || !branchId.equals(inv.getBranch().getId()))) continue;
                t.honorariosRentaRetentionTotal = t.honorariosRentaRetentionTotal.add(inv.getRentaRetentionAmount() != null ? inv.getRentaRetentionAmount() : BD_ZERO);
                t.honorariosIvaRetentionTotal = t.honorariosIvaRetentionTotal.add(inv.getIvaRetentionAmount() != null ? inv.getIvaRetentionAmount() : BD_ZERO);
                t.honorariosIvaPaidTotal = t.honorariosIvaPaidTotal.add(inv.getIvaAmount() != null ? inv.getIvaAmount() : BD_ZERO);
            }
        }

        // Totales finales exactos en BigDecimal
        t.membershipRevenue = round2(t.membershipRevenue);
        t.dailyPassRevenue = round2(t.dailyPassRevenue);
        t.productRevenue = round2(t.productRevenue);
        t.totalOperatingRevenue = round2(t.membershipRevenue.add(t.dailyPassRevenue).add(t.productRevenue));
        t.productCogs = round2(t.productCogs);
        t.internalConsumptionsCost = round2(t.internalConsumptionsCost);
        t.totalDirectCost = round2(t.productCogs.add(t.internalConsumptionsCost));
        t.grossProfit = round2(t.totalOperatingRevenue.subtract(t.totalDirectCost));
        t.grossMarginPct = t.totalOperatingRevenue.compareTo(BigDecimal.ZERO) > 0
                ? t.grossProfit.multiply(BD_100).divide(t.totalOperatingRevenue, 2, RoundingMode.HALF_UP)
                : BD_ZERO;

        t.fixedExpenses = round2(t.fixedExpenses);
        t.payrollExpenses = round2(t.payrollExpenses);
        t.honorariosExpenses = round2(t.honorariosExpenses);
        t.otherOperatingExpenses = round2(t.otherOperatingExpenses);
        t.totalOperatingExpenses = round2(t.fixedExpenses.add(t.payrollExpenses).add(t.honorariosExpenses).add(t.otherOperatingExpenses));

        t.operatingNetProfit = round2(t.grossProfit.subtract(t.totalOperatingExpenses));
        t.operatingMarginPct = t.totalOperatingRevenue.compareTo(BigDecimal.ZERO) > 0
                ? t.operatingNetProfit.multiply(BD_100).divide(t.totalOperatingRevenue, 2, RoundingMode.HALF_UP)
                : BD_ZERO;

        t.inventoryPurchasesPaid = round2(t.inventoryPurchasesPaid);
        t.operatingCashFlow = round2(t.totalOperatingRevenue.subtract(t.totalOperatingExpenses).subtract(t.inventoryPurchasesPaid));
        t.ownerCapitalTotal = round2(t.ownerCapitalTotal);
        t.ownerDrawsTotal = round2(t.ownerDrawsTotal);
        t.netEquityFlow = round2(t.ownerCapitalTotal.subtract(t.ownerDrawsTotal));
        t.retainedCashFlow = round2(t.operatingCashFlow.add(t.netEquityFlow));
        t.pendingExpensesTotal = round2(t.pendingExpensesTotal);
        t.pendingCreditPurchasesTotal = round2(t.pendingCreditPurchasesTotal);

        if (includeDetails) {
            t.expensesByCategory = catMap.values().stream()
                    .sorted((a, b) -> b.total.compareTo(a.total))
                    .map(c -> {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("categoryName", c.name);
                        m.put("expenseGroup", c.group);
                        m.put("count", c.count);
                        m.put("totalAmount", round2(c.total).doubleValue());
                        return m;
                    }).collect(Collectors.toList());

            t.branchBreakdown = branchMap.values().stream()
                    .map(b -> {
                        BigDecimal net = round2(b.revenue.subtract(b.directCost).subtract(b.operatingExpenses));
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("branchName", b.name);
                        m.put("revenue", round2(b.revenue).doubleValue());
                        m.put("directCost", round2(b.directCost).doubleValue());
                        m.put("operatingExpenses", round2(b.operatingExpenses).doubleValue());
                        m.put("operatingNetProfit", net.doubleValue());
                        m.put("ownerDraws", round2(b.ownerDraws).doubleValue());
                        return m;
                    })
                    .sorted((a, b) -> Double.compare((Double) b.get("revenue"), (Double) a.get("revenue")))
                    .collect(Collectors.toList());
        }

        return t;
    }

    // =========================================================================
    // EXPORTACIÓN CONTABLE SRI (CSV UTF-8 BOM para Excel / Contador)
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public String exportSriCsv(String exportType, LocalDate fromDate, LocalDate toDate, Long branchId) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();
        String type = exportType != null ? exportType.trim().toUpperCase() : "PNL_SUMMARY";

        StringBuilder sb = new StringBuilder("\uFEFF"); // UTF-8 BOM for clean Excel accents in Spanish
        switch (type) {
            case "SALES" -> buildSalesCsv(sb, start, end, branchId);
            case "PURCHASES_EXPENSES" -> buildPurchasesExpensesCsv(sb, start, end, branchId);
            case "PAYROLL_HONORARIOS" -> buildPayrollHonorariosCsv(sb, start, end, branchId);
            case "OWNER_EQUITY" -> buildOwnerEquityCsv(sb, start, end, branchId);
            default -> buildPnlSummaryCsv(sb, start, end, branchId);
        }
        return sb.toString();
    }

    private void buildSalesCsv(StringBuilder sb, LocalDate start, LocalDate end, Long branchId) {
        sb.append("Tipo,Fecha,Sucursal,Cliente,Documento,Concepto,Cantidad,MetodoPago,TotalUSD,RegistradoPor\n");
        List<MembershipTransaction> memberships = membershipTransactionRepository.findForCashRegister(
                branchId, start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        for (MembershipTransaction tx : memberships) {
            if (Boolean.TRUE.equals(tx.getCancelled())) continue;
            LocalDate dt = tx.getCreatedAt() != null ? tx.getCreatedAt().toLocalDate()
                    : (tx.getTransactionDate() != null ? tx.getTransactionDate().toLocalDate() : start);
            sb.append(csvRow(
                    "MEMBRESIA", dt,
                    tx.getBranch() != null ? tx.getBranch().getName() : "General",
                    tx.getCustomer() != null ? tx.getCustomer().getFullName() : "Cliente",
                    tx.getCustomer() != null ? tx.getCustomer().getDocumentId() : "",
                    tx.getPlan() != null ? tx.getPlan().getName() : "Membresía",
                    1, tx.getPaymentMethod(), fmtDec(tx.getAmountPaid()), tx.getRecordedBy()
            ));
        }
        List<ProductSale> sales = productSaleRepository.findByDateRangeAndBranch(start, end, branchId);
        for (ProductSale s : sales) {
            if (Boolean.TRUE.equals(s.getCancelled())) continue;
            boolean isDailyPass = DailyPassUtil.isDailyPassSale(s);
            sb.append(csvRow(
                    isDailyPass ? "PASE_DIARIO" : "PRODUCTO", s.getSaleDate(),
                    s.getBranch() != null ? s.getBranch().getName() : "General",
                    s.getCustomer() != null ? s.getCustomer().getFullName() : "Consumidor Final",
                    s.getCustomer() != null ? s.getCustomer().getDocumentId() : "9999999999999",
                    s.getProductName(),
                    s.getQuantity(), s.getPaymentMethod(), fmtDec(s.getTotalAmount()), s.getSoldBy()
            ));
        }
    }

    private void buildPurchasesExpensesCsv(StringBuilder sb, LocalDate start, LocalDate end, Long branchId) {
        sb.append("Origen,Fecha,Sucursal,Categoria,GrupoContable,Proveedor,Factura,Descripcion,MetodoPago,Estado,MontoUSD\n");
        List<Expense> expenses = expenseRepository.findForCashRegister(start, end, branchId);
        for (Expense e : expenses) {
            if (Boolean.TRUE.equals(e.getCancelled())) continue;
            String grp = e.getCategory() != null ? e.getCategory().getExpenseGroup() : "OPERATING";
            sb.append(csvRow(
                    "EGRESO", e.getExpenseDate(),
                    e.getBranch() != null ? e.getBranch().getName() : "General",
                    e.getCategoryName(), grp,
                    e.getVendorName(), e.getInvoiceNumber(), e.getDescription(),
                    e.getPaymentMethod(), e.getStatus(), fmtDec(e.getAmount())
            ));
        }
    }

    private void buildPayrollHonorariosCsv(StringBuilder sb, LocalDate start, LocalDate end, Long branchId) {
        sb.append("Modulo,Fecha,Periodo,Beneficiario,CedulaRUC,TipoDocumento,BrutoSubtotalUSD,IVA_USD,IESS_Personal_USD,IESS_Patronal_IECE_SECAP_USD,Retencion_IR_USD,Retencion_IVA_USD,NetoPagadoUSD,CostoEmpleadorUSD,ComprobanteRetencion\n");
        List<PayrollPayment> payments = payrollPaymentRepository.findFiltered(start, end, null, branchId);
        for (PayrollPayment p : payments) {
            if (Boolean.TRUE.equals(p.getCancelled())) continue;
            double empIess = safe(p.getIessDeduction()) + safe(p.getDecimosIessPersonalDeduction());
            double patIess = safe(p.getEmployerIessContribution()) + safe(p.getIeceContribution())
                    + safe(p.getSecapContribution()) + safe(p.getDecimosIessEmployerContribution());
            sb.append(csvRow(
                    "NOMINA_DEPENDENCIA", p.getPaymentDate(), p.getPeriodLabel(),
                    p.getEmployeeName(), p.getEmployeeDoc(), p.getPaymentType(),
                    fmtDec(p.getGrossTotal()), "0.00", fmtDec(empIess), fmtDec(patIess),
                    fmtDec(p.getIncomeTaxDeduction()), "0.00",
                    fmtDec(p.getNetPaid()), fmtDec(p.getTotalEmployerCost()), ""
            ));
        }
        List<ProfessionalInvoice> invoices = professionalInvoiceRepository.findFiltered(start, end, null);
        for (ProfessionalInvoice inv : invoices) {
            if ("ANULADA".equalsIgnoreCase(inv.getPaymentStatus())) continue;
            if (branchId != null && (inv.getBranch() == null || !branchId.equals(inv.getBranch().getId()))) continue;
            sb.append(csvRow(
                    "HONORARIOS_FACTURA", inv.getInvoiceDate(), inv.getServicePeriod(),
                    inv.getProviderName(), inv.getProviderRuc(), "FACT " + inv.getInvoiceNumber(),
                    fmtDec(inv.getSubtotal()), fmtDec(inv.getIvaAmount()), "0.00", "0.00",
                    fmtDec(inv.getRentaRetentionAmount()), fmtDec(inv.getIvaRetentionAmount()),
                    fmtDec(inv.getNetToPay()), fmtDec(inv.getTotalInvoice()), inv.getRetentionNumber()
            ));
        }
    }

    private void buildOwnerEquityCsv(StringBuilder sb, LocalDate start, LocalDate end, Long branchId) {
        sb.append("Fecha,TipoMovimiento,Propietario,Sucursal,Descripcion,MetodoPago,Referencia,MontoUSD,EfectoCaja,EfectoUtilidad,RegistradoPor\n");
        List<OwnerEquityMovement> items = equityRepository.findForCashRegister(start, end, branchId);
        for (OwnerEquityMovement m : items) {
            if (Boolean.TRUE.equals(m.getCancelled())) continue;
            boolean isCap = "OWNER_CAPITAL".equalsIgnoreCase(m.getMovementType());
            sb.append(csvRow(
                    m.getMovementDate(),
                    isCap ? "APORTE_CAPITAL" : "RETIRO_PROPIETARIO",
                    m.getOwnerName(),
                    m.getBranch() != null ? m.getBranch().getName() : "General",
                    m.getDescription(), m.getPaymentMethod(), m.getReferenceNumber(),
                    fmtDec(m.getAmount()),
                    isCap ? "+ENTRADA" : "-SALIDA",
                    "NO_AFECTA_PNL_PATRIMONIAL",
                    m.getRecordedBy()
            ));
        }
    }

    private void buildPnlSummaryCsv(StringBuilder sb, LocalDate start, LocalDate end, Long branchId) {
        PeriodTotals t = computePeriodTotals(start, end, branchId, true);
        sb.append("Seccion,Concepto,ValorUSD,NotaContable\n");
        sb.append(csvRow("1_INGRESOS", "Ingresos por Membresias", t.membershipRevenue, t.membershipCount + " cobros"));
        sb.append(csvRow("1_INGRESOS", "Ingresos por Pases Diarios", t.dailyPassRevenue, t.dailyPassCount + " pases"));
        sb.append(csvRow("1_INGRESOS", "Ventas de Productos", t.productRevenue, t.productUnits + " unidades"));
        sb.append(csvRow("1_INGRESOS", "TOTAL INGRESOS OPERATIVOS", t.totalOperatingRevenue, "Excluye aportes de capital"));
        sb.append(csvRow("2_COSTOS", "Costo de Productos Vendidos (COGS)", t.productCogs.negate(), "Costo promedio ponderado"));
        sb.append(csvRow("2_COSTOS", "Consumos Internos y Mermas", t.internalConsumptionsCost.negate(), "Salidas sin ingreso"));
        sb.append(csvRow("2_UTILIDAD_BRUTA", "UTILIDAD BRUTA", t.grossProfit, "Margen " + t.grossMarginPct + "%"));
        sb.append(csvRow("3_GASTOS_OP", "Gastos Fijos (Arriendo / Servicios / Impuestos)", t.fixedExpenses.negate(), "Grupo FIXED"));
        sb.append(csvRow("3_GASTOS_OP", "Nomina Dependencia Pagada", t.payrollExpenses.negate(), "IESS Patronal+IECE+SECAP ref: $" + t.employerIessTotal));
        sb.append(csvRow("3_GASTOS_OP", "Servicios Profesionales / Honorarios", t.honorariosExpenses.negate(), "Ret IR: $" + t.honorariosRentaRetentionTotal + " / IVA: $" + t.honorariosIvaRetentionTotal));
        sb.append(csvRow("3_GASTOS_OP", "Otros Gastos Operativos", t.otherOperatingExpenses.negate(), "Limpieza, mantenimiento, marketing, otros"));
        sb.append(csvRow("4_RESULTADO", "UTILIDAD NETA OPERATIVA DEL GIMNASIO", t.operatingNetProfit, "Margen " + t.operatingMarginPct + "% (Libre de retiros personales)"));
        sb.append(csvRow("5_TESORERIA", "Compras de Inventario Pagadas", t.inventoryPurchasesPaid.negate(), "Flujo de caja por stock"));
        sb.append(csvRow("5_TESORERIA", "Flujo de Caja Operativo Real", t.operatingCashFlow, "Ingresos - Gastos Op - Compras Stock"));
        sb.append(csvRow("6_PATRIMONIO", "Aportes de Capital del Propietario", t.ownerCapitalTotal, "Patrimonial (No es venta)"));
        sb.append(csvRow("6_PATRIMONIO", "Retiros Personales del Propietario", t.ownerDrawsTotal.negate(), "Patrimonial (No es gasto deducible)"));
        sb.append(csvRow("6_PATRIMONIO", "LIQUIDEZ NETA RETENIDA EN EL NEGOCIO", t.retainedCashFlow, "Caja/banco neto tras movimientos patrimoniales"));
    }

    private String csvRow(Object... cols) {
        StringBuilder row = new StringBuilder();
        for (int i = 0; i < cols.length; i++) {
            if (i > 0) row.append(',');
            String s = cols[i] == null ? "" : String.valueOf(cols[i]);
            if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
                s = "\"" + s.replace("\"", "\"\"") + "\"";
            }
            row.append(s);
        }
        row.append('\n');
        return row.toString();
    }

    private String fmtDec(Double v) {
        return bd(v).toPlainString();
    }

    private String fmtDec(BigDecimal v) {
        return round2(v).toPlainString();
    }

    private double safe(Double v) {
        return v != null ? v : 0.0;
    }

    private BigDecimal bd(Double v) {
        if (v == null) return BD_ZERO;
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal round2(BigDecimal v) {
        if (v == null) return BD_ZERO;
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private String branchLabel(String name) {
        return (name != null && !name.isBlank()) ? name : "General";
    }

    private static class BranchAgg {
        final String name;
        BigDecimal revenue = BD_ZERO;
        BigDecimal directCost = BD_ZERO;
        BigDecimal operatingExpenses = BD_ZERO;
        BigDecimal ownerDraws = BD_ZERO;

        BranchAgg(String name) {
            this.name = name;
        }
    }

    private static class CategoryAgg {
        final String name;
        final String group;
        int count = 0;
        BigDecimal total = BD_ZERO;

        CategoryAgg(String name, String group) {
            this.name = name;
            this.group = group;
        }
    }

    private static class PeriodTotals {
        BigDecimal membershipRevenue = BD_ZERO;
        int membershipCount = 0;
        BigDecimal dailyPassRevenue = BD_ZERO;
        int dailyPassCount = 0;
        BigDecimal productRevenue = BD_ZERO;
        int productUnits = 0;
        BigDecimal totalOperatingRevenue = BD_ZERO;
        BigDecimal productCogs = BD_ZERO;
        BigDecimal internalConsumptionsCost = BD_ZERO;
        BigDecimal totalDirectCost = BD_ZERO;
        BigDecimal grossProfit = BD_ZERO;
        BigDecimal grossMarginPct = BD_ZERO;
        BigDecimal fixedExpenses = BD_ZERO;
        BigDecimal payrollExpenses = BD_ZERO;
        BigDecimal honorariosExpenses = BD_ZERO;
        BigDecimal otherOperatingExpenses = BD_ZERO;
        BigDecimal totalOperatingExpenses = BD_ZERO;
        BigDecimal operatingNetProfit = BD_ZERO;
        BigDecimal operatingMarginPct = BD_ZERO;
        BigDecimal inventoryPurchasesPaid = BD_ZERO;
        BigDecimal operatingCashFlow = BD_ZERO;
        BigDecimal ownerCapitalTotal = BD_ZERO;
        int ownerCapitalCount = 0;
        BigDecimal ownerDrawsTotal = BD_ZERO;
        int ownerDrawsCount = 0;
        BigDecimal netEquityFlow = BD_ZERO;
        BigDecimal retainedCashFlow = BD_ZERO;
        BigDecimal pendingExpensesTotal = BD_ZERO;
        BigDecimal pendingCreditPurchasesTotal = BD_ZERO;
        BigDecimal employeeIessTotal = BD_ZERO;
        BigDecimal employerIessTotal = BD_ZERO;
        BigDecimal payrollIncomeTaxTotal = BD_ZERO;
        BigDecimal honorariosRentaRetentionTotal = BD_ZERO;
        BigDecimal honorariosIvaRetentionTotal = BD_ZERO;
        BigDecimal honorariosIvaPaidTotal = BD_ZERO;
        List<Map<String, Object>> expensesByCategory = Collections.emptyList();
        List<Map<String, Object>> branchBreakdown = Collections.emptyList();
    }
}
