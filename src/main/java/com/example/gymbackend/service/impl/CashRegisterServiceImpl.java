package com.example.gymbackend.service.impl;

import com.example.gymbackend.model.*;
import com.example.gymbackend.modules.finance.model.Expense;
import com.example.gymbackend.modules.finance.model.OwnerEquityMovement;
import com.example.gymbackend.modules.finance.model.ProductConsumption;
import com.example.gymbackend.modules.finance.repository.ExpenseRepository;
import com.example.gymbackend.modules.finance.repository.OwnerEquityMovementRepository;
import com.example.gymbackend.modules.finance.repository.ProductConsumptionRepository;
import com.example.gymbackend.repository.*;
import com.example.gymbackend.service.CashRegisterService;
import com.example.gymbackend.service.ResendEmailService;
import com.example.gymbackend.util.AppTime;
import com.example.gymbackend.util.DailyPassUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CashRegisterServiceImpl implements CashRegisterService {

    private static final Locale ES_EC = Locale.forLanguageTag("es-EC");
    private static final DateTimeFormatter LONG_DATE_FMT = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", ES_EC);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final MembershipTransactionRepository transactionRepository;
    private final ProductSaleRepository productSaleRepository;
    private final AccessLogRepository accessLogRepository;
    private final BranchRepository branchRepository;
    private final CashCloseReportRepository reportRepository;
    private final ExpenseRepository expenseRepository;
    private final ProductConsumptionRepository productConsumptionRepository;
    private final OwnerEquityMovementRepository ownerEquityRepository;
    private final ResendEmailService emailService;

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getCashSummary(LocalDate fromDate, LocalDate toDate, Long branchId) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today();
        LocalDate end = toDate != null ? toDate : start;
        LocalDateTime startDt = start.atStartOfDay();
        LocalDateTime endExclusiveDt = end.plusDays(1).atStartOfDay();

        // Filter by real cash collection date (createdAt, falling back to transactionDate for legacy rows)
        List<MembershipTransaction> membershipTxs = transactionRepository.findForCashRegister(
                branchId, startDt, endExclusiveDt);

        List<ProductSale> productSales = productSaleRepository.findByDateRangeAndBranch(start, end, branchId);

        List<Expense> expenses = expenseRepository.findForCashRegister(start, end, branchId);
        List<ProductConsumption> consumptions = productConsumptionRepository.findByDateRangeAndBranch(start, end, branchId);
        List<OwnerEquityMovement> equityMovements = ownerEquityRepository.findForCashRegister(start, end, branchId);

        List<AccessLog> attendanceLogs = accessLogRepository.findFilteredLogs(
                startDt, endExclusiveDt.minusNanos(1), branchId, null);

        double membershipTotal = 0;
        int activeMembershipCount = 0;
        int cancelledMembershipCount = 0;
        double dailyPassTotal = 0;
        int dailyPassCount = 0;
        int activeDailyPassSalesCount = 0;
        int cancelledDailyPassSalesCount = 0;
        double productTotal = 0;
        int productUnits = 0;
        int activeProductSalesCount = 0;
        int cancelledProductSalesCount = 0;

        double cashTotal = 0;
        double transferTotal = 0;
        double cardTotal = 0;
        double otherTotal = 0;

        List<Map<String, Object>> membershipItems = new ArrayList<>();
        for (MembershipTransaction tx : membershipTxs) {
            boolean isCancelled = Boolean.TRUE.equals(tx.getCancelled());
            double amount = tx.getAmountPaid() != null ? tx.getAmountPaid() : 0.0;
            String method = (tx.getPaymentMethod() != null && !tx.getPaymentMethod().isBlank())
                    ? tx.getPaymentMethod().toUpperCase()
                    : "EFECTIVO";

            if (!isCancelled) {
                membershipTotal += amount;
                activeMembershipCount++;
                switch (method) {
                    case "EFECTIVO" -> cashTotal += amount;
                    case "TRANSFERENCIA" -> transferTotal += amount;
                    case "TARJETA" -> cardTotal += amount;
                    default -> otherTotal += amount;
                }
            } else {
                cancelledMembershipCount++;
            }

            LocalDateTime recordedDt = tx.getCreatedAt() != null ? tx.getCreatedAt() : tx.getTransactionDate();
            LocalDate planStartDate = tx.getTransactionDate() != null ? tx.getTransactionDate().toLocalDate() : null;
            boolean startDateDiffers = recordedDt != null && planStartDate != null
                    && !recordedDt.toLocalDate().equals(planStartDate);

            Map<String, Object> row = new HashMap<>();
            row.put("id", tx.getId());
            row.put("dateTime", recordedDt);
            row.put("membershipStartDate", planStartDate);
            row.put("startDateDiffers", startDateDiffers);
            row.put("customerName", tx.getCustomer() != null ? tx.getCustomer().getFullName() : "Cliente");
            row.put("documentId", tx.getCustomer() != null ? tx.getCustomer().getDocumentId() : null);
            row.put("planName", tx.getPlan() != null ? tx.getPlan().getName() : "Membresía");
            row.put("amountPaid", round2(amount));
            row.put("paymentMethod", method);
            row.put("branchName", tx.getBranch() != null ? tx.getBranch().getName() : null);
            row.put("recordedBy", tx.getRecordedBy());
            row.put("cancelled", isCancelled);
            row.put("cancelReason", tx.getCancelReason());
            row.put("cancelledBy", tx.getCancelledBy());
            membershipItems.add(row);
        }

        Map<String, Map<String, Object>> breakdownMap = new LinkedHashMap<>();
        Map<String, Map<String, Object>> dailyPassBreakdownMap = new LinkedHashMap<>();
        List<Map<String, Object>> productSaleItems = new ArrayList<>();
        List<Map<String, Object>> dailyPassSaleItems = new ArrayList<>();

        for (ProductSale s : productSales) {
            boolean isCancelled = Boolean.TRUE.equals(s.getCancelled());
            boolean isDailyPass = DailyPassUtil.isDailyPassSale(s);
            double total = s.getTotalAmount() != null ? s.getTotalAmount() : 0.0;
            int qty = s.getQuantity() != null ? s.getQuantity() : 0;
            String method = (s.getPaymentMethod() != null && !s.getPaymentMethod().isBlank())
                    ? s.getPaymentMethod().toUpperCase()
                    : "EFECTIVO";

            if (!isCancelled) {
                switch (method) {
                    case "EFECTIVO" -> cashTotal += total;
                    case "TRANSFERENCIA" -> transferTotal += total;
                    case "TARJETA" -> cardTotal += total;
                    default -> otherTotal += total;
                }

                if (isDailyPass) {
                    dailyPassTotal += total;
                    dailyPassCount += qty;
                    activeDailyPassSalesCount++;

                    String key = s.getProductName();
                    Map<String, Object> b = dailyPassBreakdownMap.computeIfAbsent(key, k -> {
                        Map<String, Object> m = new HashMap<>();
                        m.put("productName", s.getProductName());
                        m.put("category", s.getCategory() != null ? s.getCategory() : DailyPassUtil.CATEGORY_DAILY_PASS);
                        m.put("unitsSold", 0);
                        m.put("totalAmount", 0.0);
                        return m;
                    });
                    b.put("unitsSold", ((Integer) b.get("unitsSold")) + qty);
                    b.put("totalAmount", round2(((Double) b.get("totalAmount")) + total));
                } else {
                    productTotal += total;
                    productUnits += qty;
                    activeProductSalesCount++;

                    String key = s.getProductName();
                    Map<String, Object> b = breakdownMap.computeIfAbsent(key, k -> {
                        Map<String, Object> m = new HashMap<>();
                        m.put("productName", s.getProductName());
                        m.put("category", s.getCategory() != null ? s.getCategory() : "Otros");
                        m.put("unitsSold", 0);
                        m.put("totalAmount", 0.0);
                        return m;
                    });
                    b.put("unitsSold", ((Integer) b.get("unitsSold")) + qty);
                    b.put("totalAmount", round2(((Double) b.get("totalAmount")) + total));
                }
            } else if (isDailyPass) {
                cancelledDailyPassSalesCount++;
            } else {
                cancelledProductSalesCount++;
            }

            Map<String, Object> row = new HashMap<>();
            row.put("id", s.getId());
            row.put("dateTime", s.getSaleDateTime());
            row.put("productName", s.getProductName());
            row.put("category", s.getCategory());
            row.put("isDailyPass", isDailyPass);
            row.put("quantity", qty);
            row.put("unitPrice", round2(s.getUnitPrice() != null ? s.getUnitPrice() : 0.0));
            row.put("totalAmount", round2(total));
            row.put("paymentMethod", method);
            row.put("branchName", s.getBranch() != null ? s.getBranch().getName() : null);
            row.put("customerName", s.getCustomer() != null ? s.getCustomer().getFullName() : null);
            row.put("soldBy", s.getSoldBy());
            row.put("notes", s.getNotes());
            row.put("cancelled", isCancelled);
            if (isDailyPass) {
                dailyPassSaleItems.add(row);
            } else {
                productSaleItems.add(row);
            }
        }

        List<Map<String, Object>> productBreakdown = breakdownMap.values().stream()
                .sorted((a, b) -> Double.compare((Double) b.get("totalAmount"), (Double) a.get("totalAmount")))
                .collect(Collectors.toList());
        List<Map<String, Object>> dailyPassBreakdown = dailyPassBreakdownMap.values().stream()
                .sorted((a, b) -> Double.compare((Double) b.get("totalAmount"), (Double) a.get("totalAmount")))
                .collect(Collectors.toList());

        // Expenses (paid outflows affect cash register; pending tracked separately)
        double expenseTotal = 0;
        int expenseCount = 0;
        double pendingExpenseTotal = 0;
        int pendingExpenseCount = 0;
        double expenseCashTotal = 0;
        double expenseTransferTotal = 0;
        double expenseCardTotal = 0;
        double expenseOtherTotal = 0;

        Map<String, Map<String, Object>> expenseCatMap = new LinkedHashMap<>();
        List<Map<String, Object>> expenseItems = new ArrayList<>();

        for (Expense e : expenses) {
            boolean isCancelled = Boolean.TRUE.equals(e.getCancelled());
            boolean isPending = "PENDIENTE".equalsIgnoreCase(e.getStatus());
            double amt = e.getAmount() != null ? e.getAmount() : 0.0;
            String method = (e.getPaymentMethod() != null && !e.getPaymentMethod().isBlank())
                    ? e.getPaymentMethod().toUpperCase()
                    : "EFECTIVO";

            if (!isCancelled) {
                if (isPending) {
                    pendingExpenseTotal += amt;
                    pendingExpenseCount++;
                } else {
                    expenseTotal += amt;
                    expenseCount++;
                    switch (method) {
                        case "EFECTIVO" -> expenseCashTotal += amt;
                        case "TRANSFERENCIA" -> expenseTransferTotal += amt;
                        case "TARJETA" -> expenseCardTotal += amt;
                        default -> expenseOtherTotal += amt;
                    }
                    String catKey = e.getCategoryName() != null ? e.getCategoryName() : "Otros";
                    Map<String, Object> catAgg = expenseCatMap.computeIfAbsent(catKey, k -> {
                        Map<String, Object> m = new HashMap<>();
                        m.put("categoryName", k);
                        m.put("count", 0);
                        m.put("totalAmount", 0.0);
                        return m;
                    });
                    catAgg.put("count", ((Integer) catAgg.get("count")) + 1);
                    catAgg.put("totalAmount", round2(((Double) catAgg.get("totalAmount")) + amt));
                }
            }

            Map<String, Object> row = new HashMap<>();
            row.put("id", e.getId());
            row.put("expenseDate", e.getExpenseDate());
            row.put("dateTime", e.getExpenseDateTime());
            row.put("categoryName", e.getCategoryName());
            row.put("description", e.getDescription());
            row.put("vendorName", e.getVendorName());
            row.put("invoiceNumber", e.getInvoiceNumber());
            row.put("amount", round2(amt));
            row.put("paymentMethod", method);
            row.put("status", e.getStatus());
            row.put("branchName", e.getBranch() != null ? e.getBranch().getName() : null);
            row.put("recordedBy", e.getRecordedBy());
            row.put("notes", e.getNotes());
            row.put("cancelled", isCancelled);
            expenseItems.add(row);
        }

        List<Map<String, Object>> expenseBreakdown = expenseCatMap.values().stream()
                .sorted((a, b) -> Double.compare((Double) b.get("totalAmount"), (Double) a.get("totalAmount")))
                .collect(Collectors.toList());

        // Internal product consumptions / courtesies / spoilage (non-revenue stock outflows)
        double consumptionCostTotal = 0;
        int consumptionUnits = 0;
        int consumptionCount = 0;
        List<Map<String, Object>> consumptionItems = new ArrayList<>();

        for (ProductConsumption c : consumptions) {
            boolean isCancelled = Boolean.TRUE.equals(c.getCancelled());
            int qty = c.getQuantity() != null ? c.getQuantity() : 0;
            double totalCost = c.getTotalCost() != null ? c.getTotalCost() : 0.0;
            if (!isCancelled) {
                consumptionCostTotal += totalCost;
                consumptionUnits += qty;
                consumptionCount++;
            }
            Map<String, Object> row = new HashMap<>();
            row.put("id", c.getId());
            row.put("dateTime", c.getConsumptionDateTime());
            row.put("productName", c.getProductName());
            row.put("quantity", qty);
            row.put("unitCost", round2(c.getUnitCost() != null ? c.getUnitCost() : 0.0));
            row.put("totalCost", round2(totalCost));
            row.put("reason", c.getReason());
            row.put("branchName", c.getBranch() != null ? c.getBranch().getName() : null);
            row.put("recordedBy", c.getRecordedBy());
            row.put("notes", c.getNotes());
            row.put("cancelled", isCancelled);
            consumptionItems.add(row);
        }

        long countedAttendance = attendanceLogs.stream()
                .filter(l -> Boolean.TRUE.equals(l.getEntryCounted()))
                .count();
        long uniqueAttendance = attendanceLogs.stream()
                .filter(l -> l.getCustomer() != null)
                .map(l -> l.getCustomer().getId())
                .distinct()
                .count();

        // Owner Equity Movements (Patrimonial: affects real cash/bank drawer, NEVER operating revenue or expenses!)
        double ownerDrawsTotal = 0;
        int ownerDrawsCount = 0;
        double ownerDrawsCash = 0;
        double ownerDrawsTransfer = 0;
        double ownerDrawsCard = 0;

        double ownerCapitalTotal = 0;
        int ownerCapitalCount = 0;
        double ownerCapitalCash = 0;
        double ownerCapitalTransfer = 0;
        double ownerCapitalCard = 0;

        List<Map<String, Object>> equityItems = new ArrayList<>();
        if (equityMovements != null) {
            for (OwnerEquityMovement eq : equityMovements) {
                boolean isCancelled = Boolean.TRUE.equals(eq.getCancelled());
                double amt = eq.getAmount() != null ? eq.getAmount().doubleValue() : 0.0;
                String method = (eq.getPaymentMethod() != null && !eq.getPaymentMethod().isBlank())
                        ? eq.getPaymentMethod().toUpperCase()
                        : "EFECTIVO";
                boolean isCapital = "OWNER_CAPITAL".equalsIgnoreCase(eq.getMovementType());

                if (!isCancelled) {
                    if (isCapital) {
                        ownerCapitalTotal += amt;
                        ownerCapitalCount++;
                        switch (method) {
                            case "EFECTIVO" -> ownerCapitalCash += amt;
                            case "TRANSFERENCIA" -> ownerCapitalTransfer += amt;
                            case "TARJETA" -> ownerCapitalCard += amt;
                        }
                    } else {
                        ownerDrawsTotal += amt;
                        ownerDrawsCount++;
                        switch (method) {
                            case "EFECTIVO" -> ownerDrawsCash += amt;
                            case "TRANSFERENCIA" -> ownerDrawsTransfer += amt;
                            case "TARJETA" -> ownerDrawsCard += amt;
                        }
                    }
                }

                Map<String, Object> row = new HashMap<>();
                row.put("id", eq.getId());
                row.put("movementDate", eq.getMovementDate());
                row.put("dateTime", eq.getMovementDateTime());
                row.put("movementType", eq.getMovementType());
                row.put("ownerName", eq.getOwnerName());
                row.put("description", eq.getDescription());
                row.put("amount", round2(amt));
                row.put("paymentMethod", method);
                row.put("referenceNumber", eq.getReferenceNumber());
                row.put("branchName", eq.getBranch() != null ? eq.getBranch().getName() : null);
                row.put("recordedBy", eq.getRecordedBy());
                row.put("notes", eq.getNotes());
                row.put("cancelled", isCancelled);
                equityItems.add(row);
            }
        }

        double grandTotal = round2(membershipTotal + dailyPassTotal + productTotal);
        double netOperatingTotal = round2(grandTotal - expenseTotal);
        double netTotal = round2(grandTotal + ownerCapitalTotal - expenseTotal - ownerDrawsTotal);
        double netCashInDrawer = round2(cashTotal + ownerCapitalCash - expenseCashTotal - ownerDrawsCash);
        double netTransferTotal = round2(transferTotal + ownerCapitalTransfer - expenseTransferTotal - ownerDrawsTransfer);
        double netCardTotal = round2(cardTotal + ownerCapitalCard - expenseCardTotal - ownerDrawsCard);

        Map<String, Object> totals = new HashMap<>();
        totals.put("membershipTotal", round2(membershipTotal));
        totals.put("membershipCount", activeMembershipCount);
        totals.put("cancelledMembershipCount", cancelledMembershipCount);
        totals.put("dailyPassTotal", round2(dailyPassTotal));
        totals.put("dailyPassCount", dailyPassCount);
        totals.put("dailyPassSalesCount", activeDailyPassSalesCount);
        totals.put("cancelledDailyPassSalesCount", cancelledDailyPassSalesCount);
        totals.put("productTotal", round2(productTotal));
        totals.put("productUnits", productUnits);
        totals.put("productSalesCount", activeProductSalesCount);
        totals.put("cancelledProductSalesCount", cancelledProductSalesCount);
        totals.put("grandTotal", grandTotal);
        totals.put("cashTotal", round2(cashTotal));
        totals.put("transferTotal", round2(transferTotal));
        totals.put("cardTotal", round2(cardTotal));
        totals.put("otherTotal", round2(otherTotal));
        totals.put("expenseTotal", round2(expenseTotal));
        totals.put("expenseCount", expenseCount);
        totals.put("pendingExpenseTotal", round2(pendingExpenseTotal));
        totals.put("pendingExpenseCount", pendingExpenseCount);
        totals.put("expenseCashTotal", round2(expenseCashTotal));
        totals.put("expenseTransferTotal", round2(expenseTransferTotal));
        totals.put("expenseCardTotal", round2(expenseCardTotal));
        totals.put("expenseOtherTotal", round2(expenseOtherTotal));
        totals.put("ownerDrawsTotal", round2(ownerDrawsTotal));
        totals.put("ownerDrawsCount", ownerDrawsCount);
        totals.put("ownerDrawsCash", round2(ownerDrawsCash));
        totals.put("ownerDrawsTransfer", round2(ownerDrawsTransfer));
        totals.put("ownerCapitalTotal", round2(ownerCapitalTotal));
        totals.put("ownerCapitalCount", ownerCapitalCount);
        totals.put("ownerCapitalCash", round2(ownerCapitalCash));
        totals.put("ownerCapitalTransfer", round2(ownerCapitalTransfer));
        totals.put("netOperatingTotal", netOperatingTotal);
        totals.put("netTotal", netTotal);
        totals.put("netCashInDrawer", netCashInDrawer);
        totals.put("netTransferTotal", netTransferTotal);
        totals.put("netCardTotal", netCardTotal);
        totals.put("consumptionCostTotal", round2(consumptionCostTotal));
        totals.put("consumptionUnits", consumptionUnits);
        totals.put("consumptionCount", consumptionCount);
        totals.put("attendanceCount", countedAttendance);
        totals.put("uniqueCustomersAttended", uniqueAttendance);
        totals.put("totalVisitorsCount", countedAttendance + dailyPassCount);

        Map<String, Object> response = new HashMap<>();
        response.put("fromDate", start);
        response.put("toDate", end);
        response.put("branchId", branchId);
        response.put("totals", totals);
        response.put("dailyPassBreakdown", dailyPassBreakdown);
        response.put("productBreakdown", productBreakdown);
        response.put("membershipItems", membershipItems);
        response.put("dailyPassSaleItems", dailyPassSaleItems);
        response.put("productSaleItems", productSaleItems);
        response.put("expenseBreakdown", expenseBreakdown);
        response.put("expenseItems", expenseItems);
        response.put("consumptionItems", consumptionItems);
        response.put("equityItems", equityItems);
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public String renderDailyReportHtml(LocalDate reportDate, Long branchId) {
        LocalDate targetDate = reportDate != null ? reportDate : AppTime.today();
        Map<String, Object> summary = getCashSummary(targetDate, targetDate, branchId);
        String branchLabel = resolveBranchLabel(branchId);
        return buildHtmlEmail(targetDate, branchLabel, summary);
    }

    @Override
    @Transactional
    public Map<String, Object> sendDailyReport(
            LocalDate reportDate,
            Long branchId,
            String overrideRecipients,
            boolean force,
            String triggerSource,
            String triggeredBy) {

        LocalDate targetDate = reportDate != null ? reportDate : AppTime.today();
        String branchKey = branchId != null ? branchId.toString() : "ALL";

        // Idempotency guard for automated cron retries
        if (!force) {
            Optional<CashCloseReport> existing = reportRepository
                    .findFirstByReportDateAndBranchKeyAndStatusOrderBySentAtDesc(targetDate, branchKey, "SENT");
            if (existing.isPresent()) {
                Map<String, Object> skipped = new HashMap<>();
                skipped.put("alreadySent", true);
                skipped.put("reportDate", targetDate);
                skipped.put("sentAt", existing.get().getSentAt());
                skipped.put("recipientEmails", existing.get().getRecipientEmails());
                skipped.put("grandTotal", existing.get().getGrandTotal());
                return skipped;
            }
        }

        Map<String, Object> summary = getCashSummary(targetDate, targetDate, branchId);
        @SuppressWarnings("unchecked")
        Map<String, Object> totals = (Map<String, Object>) summary.get("totals");

        String branchLabel = resolveBranchLabel(branchId);
        String htmlBody = buildHtmlEmail(targetDate, branchLabel, summary);
        List<String> recipients = emailService.resolveRecipients(overrideRecipients);

        double grandTotal = ((Number) totals.get("grandTotal")).doubleValue();
        double expenseTotal = ((Number) totals.getOrDefault("expenseTotal", 0.0)).doubleValue();
        double netTotal = ((Number) totals.getOrDefault("netTotal", grandTotal)).doubleValue();
        String subject = String.format(Locale.US,
                "Cierre de Caja %s (%s) — Ingresos $%.2f | Egresos $%.2f | Neto $%.2f | Friends Fitness",
                targetDate, branchLabel, grandTotal, expenseTotal, netTotal);

        CashCloseReport record = new CashCloseReport();
        record.setReportDate(targetDate);
        record.setBranchKey(branchKey);
        if (branchId != null) {
            record.setBranch(branchRepository.findById(branchId).orElse(null));
        }
        record.setRecipientEmails(String.join(", ", recipients));
        record.setTriggerSource(triggerSource != null ? triggerSource : "MANUAL");
        record.setTriggeredBy(triggeredBy != null ? triggeredBy : "sistema");
        record.setGrandTotal(grandTotal);
        record.setCashTotal(((Number) totals.get("cashTotal")).doubleValue());
        record.setTransferTotal(((Number) totals.get("transferTotal")).doubleValue());
        record.setCardTotal(((Number) totals.get("cardTotal")).doubleValue());
        record.setMembershipTotal(((Number) totals.get("membershipTotal")).doubleValue());
        record.setDailyPassTotal(((Number) totals.getOrDefault("dailyPassTotal", 0.0)).doubleValue());
        record.setDailyPassCount(((Number) totals.getOrDefault("dailyPassCount", 0)).intValue());
        record.setProductTotal(((Number) totals.get("productTotal")).doubleValue());
        record.setExpenseTotal(expenseTotal);
        record.setNetTotal(netTotal);
        record.setAttendanceCount(((Number) totals.get("attendanceCount")).intValue());
        record.setSentAt(AppTime.now());

        try {
            String messageId = emailService.sendHtmlEmail(recipients, subject, htmlBody);
            record.setStatus("SENT");
            record.setProviderMessageId(messageId);
            reportRepository.save(record);

            Map<String, Object> result = new HashMap<>();
            result.put("alreadySent", false);
            result.put("status", "SENT");
            result.put("reportDate", targetDate);
            result.put("recipients", recipients);
            result.put("grandTotal", grandTotal);
            result.put("providerMessageId", messageId);
            result.put("sentAt", record.getSentAt());
            return result;
        } catch (Exception ex) {
            record.setStatus("FAILED");
            record.setErrorMessage(ex.getMessage());
            reportRepository.save(record);
            throw new IllegalStateException(ex.getMessage(), ex);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getRecentReports() {
        return reportRepository.findTop20ByOrderBySentAtDesc().stream().map(r -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", r.getId());
            m.put("reportDate", r.getReportDate());
            m.put("branchName", r.getBranch() != null ? r.getBranch().getName() : "Todas");
            m.put("recipientEmails", r.getRecipientEmails());
            m.put("status", r.getStatus());
            m.put("triggerSource", r.getTriggerSource());
            m.put("triggeredBy", r.getTriggeredBy());
            m.put("grandTotal", r.getGrandTotal());
            m.put("cashTotal", r.getCashTotal());
            m.put("transferTotal", r.getTransferTotal());
            m.put("cardTotal", r.getCardTotal());
            m.put("membershipTotal", r.getMembershipTotal());
            m.put("dailyPassTotal", r.getDailyPassTotal() != null ? r.getDailyPassTotal() : 0.0);
            m.put("dailyPassCount", r.getDailyPassCount() != null ? r.getDailyPassCount() : 0);
            m.put("productTotal", r.getProductTotal());
            m.put("expenseTotal", r.getExpenseTotal() != null ? r.getExpenseTotal() : 0.0);
            m.put("netTotal", r.getNetTotal() != null ? r.getNetTotal() : r.getGrandTotal());
            m.put("attendanceCount", r.getAttendanceCount());
            m.put("errorMessage", r.getErrorMessage());
            m.put("sentAt", r.getSentAt());
            return m;
        }).collect(Collectors.toList());
    }

    private String resolveBranchLabel(Long branchId) {
        if (branchId == null) return "Todas las sucursales";
        return branchRepository.findById(branchId).map(Branch::getName).orElse("Sucursal #" + branchId);
    }

    @SuppressWarnings("unchecked")
    private String buildHtmlEmail(LocalDate date, String branchLabel, Map<String, Object> summary) {
        Map<String, Object> totals = (Map<String, Object>) summary.get("totals");
        List<Map<String, Object>> breakdown = (List<Map<String, Object>>) summary.get("productBreakdown");
        List<Map<String, Object>> dailyPassBreakdown = (List<Map<String, Object>>) summary.getOrDefault("dailyPassBreakdown", Collections.emptyList());
        List<Map<String, Object>> memberships = (List<Map<String, Object>>) summary.get("membershipItems");
        List<Map<String, Object>> dailyPassSales = (List<Map<String, Object>>) summary.getOrDefault("dailyPassSaleItems", Collections.emptyList());
        List<Map<String, Object>> productSales = (List<Map<String, Object>>) summary.get("productSaleItems");
        List<Map<String, Object>> expenseItems = (List<Map<String, Object>>) summary.getOrDefault("expenseItems", Collections.emptyList());
        List<Map<String, Object>> consumptionItems = (List<Map<String, Object>>) summary.getOrDefault("consumptionItems", Collections.emptyList());
        List<Map<String, Object>> equityItems = (List<Map<String, Object>>) summary.getOrDefault("equityItems", Collections.emptyList());

        String formattedDate = capitalize(date.format(LONG_DATE_FMT));
        String generatedAt = AppTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));

        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html lang=\"es\"><body style=\"margin:0;padding:16px;background:#f4f4f5;font-family:Arial,Helvetica,sans-serif;color:#18181b;\">");
        sb.append("<div style=\"max-width:680px;margin:0 auto;background:#ffffff;border-radius:12px;overflow:hidden;border:1px solid #e4e4e7;\">");

        // Header
        sb.append("<div style=\"background:#09090b;color:#ffffff;padding:22px 24px;border-bottom:4px solid #d62020;\">");
        sb.append("<div style=\"font-size:13px;text-transform:uppercase;letter-spacing:1px;color:#f87171;font-weight:bold;\">Friends Fitness • Cierre Diario de Caja</div>");
        sb.append("<div style=\"font-size:21px;font-weight:bold;margin-top:4px;\">").append(escapeHtml(formattedDate)).append("</div>");
        sb.append("<div style=\"font-size:13px;color:#a1a1aa;margin-top:4px;\">Sucursal: ").append(escapeHtml(branchLabel)).append(" • Corte generado: ").append(generatedAt).append(" (Ecuador)</div>");
        sb.append("</div>");

        sb.append("<div style=\"padding:22px 24px;\">");

        // Grand Total & Net Cash Flow Banner
        double netVal = totals.get("netTotal") instanceof Number ? ((Number) totals.get("netTotal")).doubleValue() : 0.0;
        String bannerBg = netVal < 0 ? "#450a0a" : "#052e16";
        String netColor = netVal < 0 ? "#fca5a5" : "#86efac";
        sb.append("<div style=\"background:").append(bannerBg).append(";color:#ffffff;border-radius:10px;padding:18px 20px;margin-bottom:18px;\">");
        sb.append("<div style=\"font-size:12px;text-transform:uppercase;color:").append(netColor).append(";letter-spacing:0.6px;\">Flujo Neto de Caja del Día</div>");
        sb.append("<div style=\"font-size:32px;font-weight:bold;margin-top:4px;\">").append(fmtMoney(totals.get("netTotal"))).append("</div>");
        sb.append("<div style=\"font-size:13px;color:#e4e4e7;margin-top:6px;\">Ingresos Brutos: <strong style=\"color:#86efac;\">")
                .append(fmtMoney(totals.get("grandTotal"))).append("</strong> (Membresías: ").append(fmtMoney(totals.get("membershipTotal")))
                .append(" + Pases Diarios: ").append(fmtMoney(totals.getOrDefault("dailyPassTotal", 0.0)))
                .append(" + Productos: ").append(fmtMoney(totals.get("productTotal"))).append(") &nbsp;|&nbsp; Egresos Negocio (")
                .append(totals.get("expenseCount")).append("): <strong style=\"color:#fca5a5;\">-").append(fmtMoney(totals.get("expenseTotal"))).append("</strong></div>");
        double drawsEmail = totals.get("ownerDrawsTotal") instanceof Number ? ((Number) totals.get("ownerDrawsTotal")).doubleValue() : 0.0;
        double capEmail = totals.get("ownerCapitalTotal") instanceof Number ? ((Number) totals.get("ownerCapitalTotal")).doubleValue() : 0.0;
        if (drawsEmail > 0 || capEmail > 0) {
            sb.append("<div style=\"font-size:12px;color:#ddd6fe;margin-top:4px;\">Patrimonial Propietario (no afecta utilidad): ")
                    .append("Retiros: <strong>-").append(fmtMoney(drawsEmail)).append("</strong>");
            if (capEmail > 0) {
                sb.append(" &nbsp;|&nbsp; Aportes Capital: <strong>+").append(fmtMoney(capEmail)).append("</strong>");
            }
            sb.append("</div>");
        }
        sb.append("</div>");

        // Payment Method Table (Net Cash in Drawer highlighted)
        sb.append("<table width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"border-collapse:collapse;margin-bottom:20px;\"><tr>");
        sb.append(kpiCell("Efectivo Real en Gaveta", fmtMoney(totals.get("netCashInDrawer")), "#16a34a", "#f0fdf4"));
        sb.append("<td width=\"8\"></td>");
        sb.append(kpiCell("Transferencias (Neto)", fmtMoney(totals.get("netTransferTotal")), "#2563eb", "#eff6ff"));
        sb.append("<td width=\"8\"></td>");
        sb.append(kpiCell("Tarjeta (Neto)", fmtMoney(totals.get("netCardTotal")), "#7c3aed", "#f5f3ff"));
        sb.append("<td width=\"8\"></td>");
        int dpCountEmail = ((Number) totals.getOrDefault("dailyPassCount", 0)).intValue();
        String attendanceLabel = totals.get("attendanceCount") + " socios" + (dpCountEmail > 0 ? " + " + dpCountEmail + " diarios" : "");
        sb.append(kpiCell("Asistencias Hoy", attendanceLabel, "#d62020", "#fef2f2"));
        sb.append("</tr></table>");

        // Product Breakdown
        if (!breakdown.isEmpty()) {
            sb.append("<h3 style=\"margin:0 0 8px 0;font-size:15px;border-bottom:1px solid #e4e4e7;padding-bottom:6px;\">Resumen de Productos Vendidos</h3>");
            sb.append("<table width=\"100%\" cellpadding=\"6\" cellspacing=\"0\" style=\"border-collapse:collapse;font-size:13px;margin-bottom:20px;\">");
            sb.append("<tr style=\"background:#f4f4f5;text-align:left;\"><th>Producto</th><th>Categoría</th><th style=\"text-align:center;\">Unidades</th><th style=\"text-align:right;\">Subtotal</th></tr>");
            for (Map<String, Object> b : breakdown) {
                sb.append("<tr style=\"border-bottom:1px solid #f4f4f5;\">")
                        .append("<td><strong>").append(escapeHtml(String.valueOf(b.get("productName")))).append("</strong></td>")
                        .append("<td style=\"color:#52525b;\">").append(escapeHtml(String.valueOf(b.get("category")))).append("</td>")
                        .append("<td style=\"text-align:center;\">").append(b.get("unitsSold")).append("</td>")
                        .append("<td style=\"text-align:right;font-weight:bold;color:#16a34a;\">").append(fmtMoney(b.get("totalAmount"))).append("</td>")
                        .append("</tr>");
            }
            sb.append("</table>");
        }

        // Memberships Detail
        sb.append("<h3 style=\"margin:0 0 8px 0;font-size:15px;border-bottom:1px solid #e4e4e7;padding-bottom:6px;\">Cobros de Membresías (")
                .append(totals.get("membershipCount")).append(" activos");
        int cancelledMemCount = ((Number) totals.getOrDefault("cancelledMembershipCount", 0)).intValue();
        if (cancelledMemCount > 0) {
            sb.append(", ").append(cancelledMemCount).append(" anulados");
        }
        sb.append(")</h3>");
        if (memberships.isEmpty()) {
            sb.append("<p style=\"font-size:13px;color:#71717a;margin:6px 0 18px 0;\">No hubo cobros de membresías en esta fecha.</p>");
        } else {
            sb.append("<table width=\"100%\" cellpadding=\"6\" cellspacing=\"0\" style=\"border-collapse:collapse;font-size:13px;margin-bottom:20px;\">");
            sb.append("<tr style=\"background:#f4f4f5;text-align:left;\"><th>Hora</th><th>Cliente / Plan</th><th>Pago</th><th style=\"text-align:right;\">Monto</th></tr>");
            for (Map<String, Object> m : memberships) {
                LocalDateTime dt = (LocalDateTime) m.get("dateTime");
                String timeStr = dt != null ? dt.format(TIME_FMT) : "—";
                boolean differs = Boolean.TRUE.equals(m.get("startDateDiffers"));
                boolean cancelled = Boolean.TRUE.equals(m.get("cancelled"));
                String rowStyle = cancelled ? "color:#a1a1aa;text-decoration:line-through;" : "";
                sb.append("<tr style=\"border-bottom:1px solid #f4f4f5;").append(rowStyle).append("\">")
                        .append("<td style=\"color:#52525b;white-space:nowrap;\">").append(timeStr).append("</td>")
                        .append("<td><strong>").append(escapeHtml(String.valueOf(m.get("customerName")))).append("</strong><br/>")
                        .append("<span style=\"color:#52525b;font-size:12px;\">").append(escapeHtml(String.valueOf(m.get("planName"))));
                if (differs && m.get("membershipStartDate") != null) {
                    sb.append(" (inicio plan: ").append(m.get("membershipStartDate")).append(")");
                }
                if (cancelled && m.get("cancelReason") != null && !String.valueOf(m.get("cancelReason")).isBlank()) {
                    sb.append(" — Motivo: ").append(escapeHtml(String.valueOf(m.get("cancelReason"))));
                }
                sb.append("</span></td>")
                        .append("<td>").append(cancelled ? "ANULADA" : escapeHtml(String.valueOf(m.get("paymentMethod")))).append("</td>")
                        .append("<td style=\"text-align:right;font-weight:bold;color:").append(cancelled ? "#71717a" : "#16a34a").append(";\">").append(fmtMoney(m.get("amountPaid"))).append("</td>")
                        .append("</tr>");
            }
            sb.append("</table>");
        }

        // Daily Passes Detail
        sb.append("<h3 style=\"margin:0 0 8px 0;font-size:15px;border-bottom:1px solid #e4e4e7;padding-bottom:6px;color:#0369a1;\">Pases Diarios (")
                .append(totals.getOrDefault("dailyPassCount", 0)).append(" pases • ")
                .append(fmtMoney(totals.getOrDefault("dailyPassTotal", 0.0))).append(")</h3>");
        if (dailyPassSales.isEmpty()) {
            sb.append("<p style=\"font-size:13px;color:#71717a;margin:6px 0 18px 0;\">No hubo pases diarios registrados en esta fecha.</p>");
        } else {
            if (!dailyPassBreakdown.isEmpty()) {
                sb.append("<div style=\"font-size:12px;color:#334155;margin-bottom:8px;\">");
                for (int i = 0; i < dailyPassBreakdown.size(); i++) {
                    Map<String, Object> b = dailyPassBreakdown.get(i);
                    if (i > 0) sb.append(" &nbsp;|&nbsp; ");
                    sb.append("<strong>").append(escapeHtml(String.valueOf(b.get("productName")))).append(":</strong> ")
                            .append(b.get("unitsSold")).append(" (").append(fmtMoney(b.get("totalAmount"))).append(")");
                }
                sb.append("</div>");
            }
            sb.append("<table width=\"100%\" cellpadding=\"6\" cellspacing=\"0\" style=\"border-collapse:collapse;font-size:13px;margin-bottom:20px;\">");
            sb.append("<tr style=\"background:#f0f9ff;text-align:left;\"><th>Hora</th><th>Pase</th><th>Pago</th><th style=\"text-align:right;\">Total</th></tr>");
            for (Map<String, Object> s : dailyPassSales) {
                LocalDateTime dt = (LocalDateTime) s.get("dateTime");
                String timeStr = dt != null ? dt.format(TIME_FMT) : "—";
                boolean cancelled = Boolean.TRUE.equals(s.get("cancelled"));
                String style = cancelled ? "color:#a1a1aa;text-decoration:line-through;" : "";
                sb.append("<tr style=\"border-bottom:1px solid #f4f4f5;").append(style).append("\">")
                        .append("<td style=\"white-space:nowrap;\">").append(timeStr).append("</td>")
                        .append("<td>").append(s.get("quantity")).append(" × ").append(escapeHtml(String.valueOf(s.get("productName"))));
                if (s.get("notes") != null && !String.valueOf(s.get("notes")).isBlank()) {
                    sb.append("<br/><span style=\"font-size:11px;color:#71717a;\">").append(escapeHtml(String.valueOf(s.get("notes")))).append("</span>");
                }
                sb.append("</td>")
                        .append("<td>").append(cancelled ? "ANULADA" : escapeHtml(String.valueOf(s.get("paymentMethod")))).append("</td>")
                        .append("<td style=\"text-align:right;font-weight:bold;color:").append(cancelled ? "#71717a" : "#0284c7").append(";\">").append(fmtMoney(s.get("totalAmount"))).append("</td>")
                        .append("</tr>");
            }
            sb.append("</table>");
        }

        // Product Sales Detail
        sb.append("<h3 style=\"margin:0 0 8px 0;font-size:15px;border-bottom:1px solid #e4e4e7;padding-bottom:6px;\">Detalle de Ventas de Productos (")
                .append(totals.get("productSalesCount")).append(" activas");
        int cancelledCount = ((Number) totals.get("cancelledProductSalesCount")).intValue();
        if (cancelledCount > 0) {
            sb.append(", ").append(cancelledCount).append(" anuladas");
        }
        sb.append(")</h3>");
        if (productSales.isEmpty()) {
            sb.append("<p style=\"font-size:13px;color:#71717a;margin:6px 0 0 0;\">No hubo ventas de productos en esta fecha.</p>");
        } else {
            sb.append("<table width=\"100%\" cellpadding=\"6\" cellspacing=\"0\" style=\"border-collapse:collapse;font-size:13px;\">");
            sb.append("<tr style=\"background:#f4f4f5;text-align:left;\"><th>Hora</th><th>Producto</th><th>Pago</th><th style=\"text-align:right;\">Total</th></tr>");
            for (Map<String, Object> s : productSales) {
                LocalDateTime dt = (LocalDateTime) s.get("dateTime");
                String timeStr = dt != null ? dt.format(TIME_FMT) : "—";
                boolean cancelled = Boolean.TRUE.equals(s.get("cancelled"));
                String style = cancelled ? "color:#a1a1aa;text-decoration:line-through;" : "";
                sb.append("<tr style=\"border-bottom:1px solid #f4f4f5;").append(style).append("\">")
                        .append("<td style=\"white-space:nowrap;\">").append(timeStr).append("</td>")
                        .append("<td>").append(s.get("quantity")).append(" × ").append(escapeHtml(String.valueOf(s.get("productName"))));
                if (s.get("notes") != null && !String.valueOf(s.get("notes")).isBlank()) {
                    sb.append("<br/><span style=\"font-size:11px;color:#71717a;\">").append(escapeHtml(String.valueOf(s.get("notes")))).append("</span>");
                }
                sb.append("</td>")
                        .append("<td>").append(cancelled ? "ANULADA" : escapeHtml(String.valueOf(s.get("paymentMethod")))).append("</td>")
                        .append("<td style=\"text-align:right;font-weight:bold;\">").append(fmtMoney(s.get("totalAmount"))).append("</td>")
                        .append("</tr>");
            }
            sb.append("</table>");
        }

        // Expenses Detail
        sb.append("<h3 style=\"margin:20px 0 8px 0;font-size:15px;border-bottom:1px solid #e4e4e7;padding-bottom:6px;\">Egresos y Gastos del Día (")
                .append(totals.get("expenseCount")).append(" pagados");
        int pendingExpCount = ((Number) totals.getOrDefault("pendingExpenseCount", 0)).intValue();
        if (pendingExpCount > 0) {
            sb.append(", ").append(pendingExpCount).append(" pendientes");
        }
        sb.append(")</h3>");
        if (expenseItems.isEmpty()) {
            sb.append("<p style=\"font-size:13px;color:#71717a;margin:6px 0 0 0;\">No se registraron egresos en esta fecha.</p>");
        } else {
            sb.append("<table width=\"100%\" cellpadding=\"6\" cellspacing=\"0\" style=\"border-collapse:collapse;font-size:13px;\">");
            sb.append("<tr style=\"background:#fef2f2;text-align:left;\"><th>Categoría / Detalle</th><th>Pago / Estado</th><th style=\"text-align:right;\">Monto</th></tr>");
            for (Map<String, Object> ex : expenseItems) {
                boolean cancelled = Boolean.TRUE.equals(ex.get("cancelled"));
                boolean pending = "PENDIENTE".equalsIgnoreCase(String.valueOf(ex.get("status")));
                String style = cancelled ? "color:#a1a1aa;text-decoration:line-through;" : "";
                String stateLabel = cancelled ? "ANULADO" : (pending ? "PENDIENTE" : String.valueOf(ex.get("paymentMethod")));
                sb.append("<tr style=\"border-bottom:1px solid #f4f4f5;").append(style).append("\">")
                        .append("<td><strong>").append(escapeHtml(String.valueOf(ex.get("description")))).append("</strong><br/>")
                        .append("<span style=\"font-size:11px;color:#52525b;\">").append(escapeHtml(String.valueOf(ex.get("categoryName"))));
                if (ex.get("vendorName") != null && !String.valueOf(ex.get("vendorName")).isBlank()) {
                    sb.append(" • ").append(escapeHtml(String.valueOf(ex.get("vendorName"))));
                }
                sb.append("</span></td>")
                        .append("<td>").append(escapeHtml(stateLabel)).append("</td>")
                        .append("<td style=\"text-align:right;font-weight:bold;color:").append(cancelled || pending ? "#71717a" : "#dc2626").append(";\">-")
                        .append(fmtMoney(ex.get("amount"))).append("</td>")
                        .append("</tr>");
            }
            sb.append("</table>");
        }

        // Owner Equity Movements Detail (only if any)
        if (!equityItems.isEmpty()) {
            sb.append("<h3 style=\"margin:20px 0 8px 0;font-size:15px;border-bottom:1px solid #e4e4e7;padding-bottom:6px;color:#6d28d9;\">Movimientos Patrimoniales del Propietario (No afectan ventas ni gastos operativos)</h3>");
            sb.append("<table width=\"100%\" cellpadding=\"6\" cellspacing=\"0\" style=\"border-collapse:collapse;font-size:13px;\">");
            sb.append("<tr style=\"background:#f5f3ff;text-align:left;\"><th>Tipo / Propietario</th><th>Detalle</th><th>Método</th><th style=\"text-align:right;\">Monto</th></tr>");
            for (Map<String, Object> eq : equityItems) {
                boolean cancelled = Boolean.TRUE.equals(eq.get("cancelled"));
                boolean isCap = "OWNER_CAPITAL".equalsIgnoreCase(String.valueOf(eq.get("movementType")));
                String style = cancelled ? "color:#a1a1aa;text-decoration:line-through;" : "";
                sb.append("<tr style=\"border-bottom:1px solid #f4f4f5;").append(style).append("\">")
                        .append("<td><strong>").append(isCap ? "Aporte Capital" : "Retiro Personal").append("</strong><br/><span style=\"font-size:11px;color:#52525b;\">")
                        .append(escapeHtml(String.valueOf(eq.get("ownerName")))).append("</span></td>")
                        .append("<td>").append(escapeHtml(String.valueOf(eq.get("description")))).append("</td>")
                        .append("<td>").append(cancelled ? "ANULADO" : escapeHtml(String.valueOf(eq.get("paymentMethod")))).append("</td>")
                        .append("<td style=\"text-align:right;font-weight:bold;color:").append(cancelled ? "#71717a" : (isCap ? "#16a34a" : "#7c3aed")).append(";\">")
                        .append(isCap ? "+" : "-").append(fmtMoney(eq.get("amount"))).append("</td>")
                        .append("</tr>");
            }
            sb.append("</table>");
        }

        // Internal Consumptions / Spoilage Detail (only if any)
        if (!consumptionItems.isEmpty()) {
            sb.append("<h3 style=\"margin:20px 0 8px 0;font-size:15px;border-bottom:1px solid #e4e4e7;padding-bottom:6px;\">Consumos Internos / Mermas de Inventario (")
                    .append(totals.get("consumptionUnits")).append(" unid. • Costo: ").append(fmtMoney(totals.get("consumptionCostTotal"))).append(")</h3>");
            sb.append("<table width=\"100%\" cellpadding=\"6\" cellspacing=\"0\" style=\"border-collapse:collapse;font-size:13px;\">");
            sb.append("<tr style=\"background:#f4f4f5;text-align:left;\"><th>Producto</th><th>Motivo</th><th style=\"text-align:right;\">Costo Est.</th></tr>");
            for (Map<String, Object> c : consumptionItems) {
                boolean cancelled = Boolean.TRUE.equals(c.get("cancelled"));
                String style = cancelled ? "color:#a1a1aa;text-decoration:line-through;" : "";
                sb.append("<tr style=\"border-bottom:1px solid #f4f4f5;").append(style).append("\">")
                        .append("<td>").append(c.get("quantity")).append(" × ").append(escapeHtml(String.valueOf(c.get("productName")))).append("</td>")
                        .append("<td>").append(cancelled ? "ANULADO" : escapeHtml(String.valueOf(c.get("reason")))).append("</td>")
                        .append("<td style=\"text-align:right;\">").append(fmtMoney(c.get("totalCost"))).append("</td>")
                        .append("</tr>");
            }
            sb.append("</table>");
        }

        sb.append("</div>");
        sb.append("<div style=\"background:#fafafa;padding:12px 24px;font-size:11px;color:#71717a;border-top:1px solid #e4e4e7;text-align:center;\">")
                .append("Reporte automático generado por Friends Fitness ERP • Hora Ecuador (America/Guayaquil)")
                .append("</div></div></body></html>");

        return sb.toString();
    }

    private String kpiCell(String label, String value, String accent, String bg) {
        return "<td style=\"background:" + bg + ";border-left:4px solid " + accent
                + ";border-radius:6px;padding:10px 12px;vertical-align:top;\">"
                + "<div style=\"font-size:11px;color:#52525b;\">" + escapeHtml(label) + "</div>"
                + "<div style=\"font-size:15px;font-weight:bold;color:#18181b;margin-top:3px;\">" + escapeHtml(value) + "</div>"
                + "</td>";
    }

    private String fmtMoney(Object val) {
        double d = val instanceof Number ? ((Number) val).doubleValue() : 0.0;
        return String.format(Locale.US, "$%.2f", d);
    }

    private String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
