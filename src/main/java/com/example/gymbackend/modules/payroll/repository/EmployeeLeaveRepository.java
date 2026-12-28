package com.example.gymbackend.modules.payroll.repository;

import com.example.gymbackend.modules.payroll.model.EmployeeLeave;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface EmployeeLeaveRepository extends JpaRepository<EmployeeLeave, Long> {

    @Query("SELECT l FROM EmployeeLeave l LEFT JOIN FETCH l.employee " +
           "WHERE (:employeeId IS NULL OR l.employee.id = :employeeId) " +
           "ORDER BY l.startDate DESC, l.id DESC")
    List<EmployeeLeave> findByEmployeeFilter(@Param("employeeId") Long employeeId);

    @Query("SELECT l FROM EmployeeLeave l " +
           "WHERE l.employee.id = :employeeId AND l.status = 'APROBADA' " +
           "AND l.startDate <= :monthEnd AND l.endDate >= :monthStart")
    List<EmployeeLeave> findApprovedOverlappingPeriod(
            @Param("employeeId") Long employeeId,
            @Param("monthStart") LocalDate monthStart,
            @Param("monthEnd") LocalDate monthEnd);
}
