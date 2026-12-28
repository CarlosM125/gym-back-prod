package com.example.gymbackend.modules.payroll.repository;

import com.example.gymbackend.modules.payroll.model.EmployeeLoan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EmployeeLoanRepository extends JpaRepository<EmployeeLoan, Long> {

    @Query("SELECT l FROM EmployeeLoan l LEFT JOIN FETCH l.employee LEFT JOIN FETCH l.branch " +
           "WHERE (:employeeId IS NULL OR l.employee.id = :employeeId) " +
           "AND (:status IS NULL OR l.status = :status) " +
           "ORDER BY l.startDate DESC, l.id DESC")
    List<EmployeeLoan> findFiltered(@Param("employeeId") Long employeeId, @Param("status") String status);

    List<EmployeeLoan> findByEmployeeIdAndStatusOrderByStartDateAsc(Long employeeId, String status);
}
