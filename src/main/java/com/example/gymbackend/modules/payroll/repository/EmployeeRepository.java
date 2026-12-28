package com.example.gymbackend.modules.payroll.repository;

import com.example.gymbackend.modules.payroll.model.Employee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    @Query("SELECT e FROM Employee e LEFT JOIN FETCH e.branch ORDER BY e.fullName ASC")
    List<Employee> findAllWithBranch();
}
