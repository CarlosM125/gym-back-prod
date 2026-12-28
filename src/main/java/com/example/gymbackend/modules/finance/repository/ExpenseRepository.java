package com.example.gymbackend.modules.finance.repository;

import com.example.gymbackend.modules.finance.model.Expense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    @Query("SELECT e FROM Expense e LEFT JOIN FETCH e.branch LEFT JOIN FETCH e.category " +
           "WHERE e.expenseDate >= :fromDate AND e.expenseDate <= :toDate " +
           "AND (:branchId IS NULL OR e.branch.id = :branchId) " +
           "AND (:categoryId IS NULL OR e.category.id = :categoryId) " +
           "AND (:status IS NULL OR e.status = :status) " +
           "ORDER BY e.expenseDate DESC, e.expenseDateTime DESC")
    List<Expense> findFiltered(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("branchId") Long branchId,
            @Param("categoryId") Long categoryId,
            @Param("status") String status);

    @Query("SELECT e FROM Expense e LEFT JOIN FETCH e.branch LEFT JOIN FETCH e.category " +
           "WHERE e.expenseDate >= :fromDate AND e.expenseDate <= :toDate " +
           "AND (:branchId IS NULL OR e.branch.id = :branchId) " +
           "ORDER BY e.expenseDateTime DESC")
    List<Expense> findForCashRegister(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("branchId") Long branchId);

    @Query("SELECT e.categoryName, COUNT(e), COALESCE(SUM(e.amount), 0) " +
           "FROM Expense e " +
           "WHERE e.cancelled = false AND e.status = 'PAGADO' " +
           "AND e.expenseDate >= :fromDate AND e.expenseDate <= :toDate " +
           "AND (:branchId IS NULL OR e.branch.id = :branchId) " +
           "GROUP BY e.categoryName " +
           "ORDER BY SUM(e.amount) DESC")
    List<Object[]> sumPaidByCategory(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("branchId") Long branchId);

    Optional<Expense> findFirstByRecurringExpenseIdAndBillingPeriodAndCancelledFalse(
            Long recurringExpenseId, String billingPeriod);
}
