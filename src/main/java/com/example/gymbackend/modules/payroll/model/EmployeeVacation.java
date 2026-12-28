package com.example.gymbackend.modules.payroll.model;

import com.example.gymbackend.model.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "employee_vacations", indexes = {
    @Index(name = "idx_emp_vacations_emp_dates", columnList = "employee_id, start_date, end_date")
})
@Getter
@Setter
public class EmployeeVacation extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "employee_name", nullable = false, length = 150)
    private String employeeName;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /**
     * Días calendario tomados (endDate - startDate + 1).
     */
    @Column(name = "days_count", nullable = false)
    private Integer daysCount;

    /**
     * PROGRAMADA, APROBADA, TOMADA, CANCELADA
     */
    @Column(nullable = false, length = 20)
    private String status = "APROBADA";

    @Column(name = "recorded_by", length = 100)
    private String recordedBy;

    @Column(length = 300)
    private String notes;
}
