package com.example.gymbackend.modules.payroll.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PayrollPaymentDTO {
    private Long id;
    private Long employeeId;
    private String employeeName;
    private String employeeDoc;
    private String employeePosition;
    private Long branchId;
    private String branchName;
    private String periodLabel;
    private String paymentType; // ROL_REGULAR, DECIMO_TERCERO, DECIMO_CUARTO, UTILIDADES, LIQUIDACION
    private LocalDate paymentDate;
    private LocalDateTime paymentDateTime;
    private String workflowStatus; // BORRADOR, APROBADO, PAGADO
    private String approvedBy;
    private LocalDateTime approvedAt;
    private Integer daysWorked;
    private Double baseAmount;
    private Double hoursWorked;
    private Double hourlyPay;
    private Double commissions;
    private Double bonuses;
    private Double overtimePay;
    private Double nightHours;
    private Double nightSurchargeAmount;
    private Double supplementaryHours50;
    private Double supplementary50Amount;
    private Double supplementaryHours100;
    private Double supplementary100Amount;
    private Double extraordinaryHours100;
    private Double extraordinary100Amount;
    private Double decimoTerceroAmount;
    private Double decimoCuartoAmount;
    private Double reserveFundAmount;
    private Double profitSharingAmount;
    private Double grossTotal;
    private Double advancesDeducted;
    private Double loansDeducted;
    private Double iessDeduction;
    private Double decimosIessPersonalDeduction;
    private Double incomeTaxDeduction;
    private Double employerIessContribution;
    private Double ieceContribution;
    private Double secapContribution;
    private Double decimosIessEmployerContribution;
    private Double vacationProvision;
    private Double totalEmployerCost;
    private Double iessPersonalRateApplied;
    private Double iessEmployerRateApplied;
    private Boolean aportaDecimosApplied;
    private Long settingsVersionId;
    private Double otherDeductions;
    private Double netPaid;
    private String paymentMethod;
    private Long linkedExpenseId;
    private String recordedBy;
    private String notes;
    private Boolean cancelled;

    // Request flags
    private Boolean autoDeductPendingAdvances;
    private Boolean autoDeductActiveLoans;
    private Boolean autoCalculateIess;
    private Boolean autoCalculateIncomeTax;
    private Boolean autoCalculateMonthlyBenefits;
}
