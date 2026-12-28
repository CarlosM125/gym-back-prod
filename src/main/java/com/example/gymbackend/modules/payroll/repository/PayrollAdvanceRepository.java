package com.example.gymbackend.modules.payroll.repository;

import com.example.gymbackend.modules.payroll.model.PayrollAdvance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface PayrollAdvanceRepository extends JpaRepository<PayrollAdvance, Long> {

    @Query("SELECT a FROM PayrollAdvance a LEFT JOIN FETCH a.employee LEFT JOIN FETCH a.branch " +
           "WHERE a.advanceDate >= :fromDate AND a.advanceDate <= :toDate " +
           "AND (:employeeId IS NULL OR a.employee.id = :employeeId) " +
           "AND (:status IS NULL OR a.status = :status) " +
           "ORDER BY a.advanceDate DESC, a.id DESC")
    List<PayrollAdvance> findFiltered(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("employeeId") Long employeeId,
            @Param("status") String status);

    List<PayrollAdvance> findByEmployeeIdAndStatusAndCancelledFalse(Long employeeId, String status);

    List<PayrollAdvance> findByDeductedInPaymentIdAndCancelledFalse(Long paymentId);

    @Query("SELECT a.employee.id, COUNT(a), COALESCE(SUM(a.amount), 0) " +
           "FROM PayrollAdvance a " +
           "WHERE a.cancelled = false AND a.status = 'PENDIENTE' " +
           "GROUP BY a.employee.id")
    List<Object[]> summarizePendingByEmployee();
}
