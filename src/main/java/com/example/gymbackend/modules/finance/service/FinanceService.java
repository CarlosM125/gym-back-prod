package com.example.gymbackend.modules.finance.service;

import com.example.gymbackend.modules.finance.dto.ExpenseCategoryDTO;
import com.example.gymbackend.modules.finance.dto.ExpenseDTO;
import com.example.gymbackend.modules.finance.dto.OwnerEquityMovementDTO;
import com.example.gymbackend.modules.finance.dto.ProductConsumptionDTO;
import com.example.gymbackend.modules.finance.dto.RecurringExpenseDTO;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Frontera pública del módulo Finance (Monolito Modular).
 * Los futuros módulos (Purchases, Payroll) registran egresos únicamente a través de este servicio.
 */
public interface FinanceService {

    // Categories
    List<ExpenseCategoryDTO> getCategories(boolean includeInactive);
    ExpenseCategoryDTO createCategory(ExpenseCategoryDTO dto);

    // Expenses
    List<ExpenseDTO> getExpenses(LocalDate fromDate, LocalDate toDate, Long branchId, Long categoryId, String status);
    ExpenseDTO registerExpense(ExpenseDTO dto, String recordedBy);
    ExpenseDTO markExpensePaid(Long id, String paymentMethod, LocalDate paidDate, String invoiceNumber, String performedBy);
    ExpenseDTO cancelExpense(Long id, String performedBy);
    Map<String, Object> getExpenseSummary(LocalDate fromDate, LocalDate toDate, Long branchId);

    // Recurring fixed expenses (renta, internet, luz, agua...)
    List<RecurringExpenseDTO> getRecurringExpenses(String billingPeriod);
    RecurringExpenseDTO createRecurringExpense(RecurringExpenseDTO dto);
    RecurringExpenseDTO updateRecurringExpense(Long id, RecurringExpenseDTO dto);
    Map<String, Object> generateRecurringExpensesForPeriod(String billingPeriod, String recordedBy);

    // Product internal consumptions / courtesies / spoilage
    List<ProductConsumptionDTO> getConsumptions(LocalDate fromDate, LocalDate toDate, Long branchId);
    ProductConsumptionDTO registerConsumption(ProductConsumptionDTO dto, String recordedBy);
    ProductConsumptionDTO cancelConsumption(Long id, String performedBy);

    // Owner Equity movements (Retiros personales del propietario & Aportes de capital - Grupo EQUITY)
    List<OwnerEquityMovementDTO> getEquityMovements(LocalDate fromDate, LocalDate toDate, Long branchId, String movementType);
    OwnerEquityMovementDTO registerEquityMovement(OwnerEquityMovementDTO dto, String recordedBy);
    OwnerEquityMovementDTO cancelEquityMovement(Long id, String performedBy);
    Map<String, Object> getEquitySummary(LocalDate fromDate, LocalDate toDate, Long branchId);
}
