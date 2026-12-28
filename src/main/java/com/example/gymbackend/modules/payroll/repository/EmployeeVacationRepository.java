package com.example.gymbackend.modules.payroll.repository;

import com.example.gymbackend.modules.payroll.model.EmployeeVacation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface EmployeeVacationRepository extends JpaRepository<EmployeeVacation, Long> {

    @Query("SELECT v FROM EmployeeVacation v LEFT JOIN FETCH v.employee " +
           "WHERE (:employeeId IS NULL OR v.employee.id = :employeeId) " +
           "ORDER BY v.startDate DESC, v.id DESC")
    List<EmployeeVacation> findByEmployeeFilter(@Param("employeeId") Long employeeId);

    @Query("SELECT v.employee.id, COALESCE(SUM(v.daysCount), 0) " +
           "FROM EmployeeVacation v " +
           "WHERE v.status <> 'CANCELADA' " +
           "GROUP BY v.employee.id")
    List<Object[]> sumTakenDaysByEmployee();

    @Query("SELECT COALESCE(SUM(v.daysCount), 0) " +
           "FROM EmployeeVacation v " +
           "WHERE v.employee.id = :employeeId AND v.status <> 'CANCELADA'")
    Integer sumTakenDaysForEmployee(@Param("employeeId") Long employeeId);

    @Query("SELECT COUNT(v) > 0 FROM EmployeeVacation v " +
           "WHERE v.employee.id = :employeeId AND v.status <> 'CANCELADA' " +
           "AND v.startDate <= :endDate AND v.endDate >= :startDate")
    boolean existsOverlapping(
            @Param("employeeId") Long employeeId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);
}
