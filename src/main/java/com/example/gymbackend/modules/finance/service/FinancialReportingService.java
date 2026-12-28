package com.example.gymbackend.modules.finance.service;

import java.time.LocalDate;
import java.util.Map;

/**
 * Servicio gerencial de Estado de Resultados (P&L), Conciliación Patrimonial y Exportación Contable SRI (Fase 4).
 */
public interface FinancialReportingService {

    Map<String, Object> getProfitAndLoss(LocalDate fromDate, LocalDate toDate, Long branchId);

    String exportSriCsv(String exportType, LocalDate fromDate, LocalDate toDate, Long branchId);
}
