package com.example.gymbackend.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface CashRegisterService {
    Map<String, Object> getCashSummary(LocalDate fromDate, LocalDate toDate, Long branchId);
    String renderDailyReportHtml(LocalDate reportDate, Long branchId);
    Map<String, Object> sendDailyReport(LocalDate reportDate, Long branchId, String overrideRecipients, boolean force, String triggerSource, String triggeredBy);
    List<Map<String, Object>> getRecentReports();
}
