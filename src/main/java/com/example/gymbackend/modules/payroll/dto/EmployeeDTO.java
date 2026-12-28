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
public class EmployeeDTO {
    private Long id;
    private String fullName;
    private String documentId;
    private String position;
    private String phone;
    private String email;
    private Long branchId;
    private String branchName;
    private Long linkedUserId;
    private String paymentScheme;
    private Double baseSalary;
    private Double hourlyRate;
    private Boolean iessAffiliated;
    private Boolean monthlyizeBenefits;
    private Boolean reserveFundEligible;
    private LocalDate hireDate;
    private LocalDate terminationDate;
    private String terminationReason;
    private String contractType;
    private Integer familyDependentsCount;
    private Double projectedAnnualExpenses;
    private String reserveFundMode;
    private String emergencyContact;
    private String bankAccountInfo;
    private String notes;
    private Boolean isActive;

    // Enriched live balances, tenure & compliance flags
    private Double pendingAdvancesTotal;
    private Integer pendingAdvancesCount;
    private Double activeLoansBalance;
    private Double monthlyLoanInstallment;
    private Integer monthsOfService;
    private String tenureLabel;
    private Double vacationEarnedDays;
    private Integer vacationTakenDays;
    private Double vacationAvailableDays;
    private Boolean cedulaValid;
    private Boolean duplicateBankAccountAlert;
}
