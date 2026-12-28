package com.example.gymbackend.modules.payroll.repository;

import com.example.gymbackend.modules.payroll.model.PayrollPayment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface PayrollPaymentRepository extends JpaRepository<PayrollPayment, Long> {

    @Query("SELECT p FROM PayrollPayment p LEFT JOIN FETCH p.employee LEFT JOIN FETCH p.branch " +
           "WHERE p.paymentDate >= :fromDate AND p.paymentDate <= :toDate " +
           "AND (:employeeId IS NULL OR p.employee.id = :employeeId) " +
           "AND (:branchId IS NULL OR p.branch.id = :branchId) " +
           "ORDER BY p.paymentDate DESC, p.paymentDateTime DESC")
    List<PayrollPayment> findFiltered(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("employeeId") Long employeeId,
            @Param("branchId") Long branchId);
}
