package com.example.gymbackend.modules.payroll.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeVacationDTO {
    private Long id;
    private Long employeeId;
    private String employeeName;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer daysCount;
    private String status; // PROGRAMADA, APROBADA, TOMADA, CANCELADA
    private String recordedBy;
    private String notes;
}
