package com.example.gymbackend.modules.payroll.service;

import com.example.gymbackend.modules.payroll.dto.EmployeeDTO;
import com.example.gymbackend.modules.payroll.dto.EmployeeLeaveDTO;
import com.example.gymbackend.modules.payroll.dto.EmployeeLoanDTO;
import com.example.gymbackend.modules.payroll.dto.EmployeeVacationDTO;
import com.example.gymbackend.modules.payroll.dto.PayrollAdvanceDTO;
import com.example.gymbackend.modules.payroll.dto.PayrollPaymentDTO;
import com.example.gymbackend.modules.payroll.dto.PayrollSettingsDTO;
import com.example.gymbackend.modules.payroll.dto.ProfitSharingPreviewDTO;
import com.example.gymbackend.modules.payroll.dto.SettlementPreviewDTO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface PayrollService {

    // Employees
    List<EmployeeDTO> getEmployees(boolean includeInactive);
    EmployeeDTO createEmployee(EmployeeDTO dto);
    EmployeeDTO updateEmployee(Long id, EmployeeDTO dto);

    // Advances
    List<PayrollAdvanceDTO> getAdvances(LocalDate fromDate, LocalDate toDate, Long employeeId, String status);
    PayrollAdvanceDTO registerAdvance(PayrollAdvanceDTO dto, String recordedBy);
    PayrollAdvanceDTO cancelAdvance(Long id, String performedBy);

    // Installment Loans, IESS Loans & Judicial Retentions (Sec. 6.8 y 6.10)
    List<EmployeeLoanDTO> getLoans(Long employeeId, String status);
    EmployeeLoanDTO registerLoan(EmployeeLoanDTO dto, String recordedBy);
    EmployeeLoanDTO cancelLoan(Long id, String performedBy);

    // Payroll payments & Workflow (BORRADOR -> APROBADO -> PAGADO)
    List<PayrollPaymentDTO> getPayments(LocalDate fromDate, LocalDate toDate, Long employeeId, Long branchId);
    PayrollPaymentDTO registerPayment(PayrollPaymentDTO dto, String recordedBy);
    PayrollPaymentDTO approvePayment(Long id, String approvedBy);
    PayrollPaymentDTO markPaymentPaid(Long id, String paymentMethod, LocalDate paymentDate, String performedBy);
    PayrollPaymentDTO cancelPayment(Long id, String performedBy);

    // Versioned Legal parameters (Principio 4.1)
    PayrollSettingsDTO getSettings();
    PayrollSettingsDTO getSettingsForDate(LocalDate date);
    List<PayrollSettingsDTO> getSettingsVersions();
    PayrollSettingsDTO updateSettings(PayrollSettingsDTO dto);
    PayrollSettingsDTO saveSettingsVersion(PayrollSettingsDTO dto, String approvedBy);

    // Auto-calculation preview (tenure, décimos with 2027 split, IR 2027, unpaid leaves, active loans, vacations)
    Map<String, Object> getEmployeeBenefitsPreview(Long employeeId, LocalDate asOfDate);

    // Vacations (Art. 69)
    List<EmployeeVacationDTO> getVacations(Long employeeId);
    EmployeeVacationDTO registerVacation(EmployeeVacationDTO dto, String recordedBy);
    EmployeeVacationDTO updateVacationStatus(Long id, String status, String performedBy);

    // Leaves & Permissions (Sec. 6.5)
    List<EmployeeLeaveDTO> getLeaves(Long employeeId);
    EmployeeLeaveDTO registerLeave(EmployeeLeaveDTO dto, String recordedBy);
    EmployeeLeaveDTO updateLeaveStatus(Long id, String status, String performedBy);

    // Exact Profit Sharing 10%/5% + 24 SBU cap (Sec. 6.7 & 7.1)
    ProfitSharingPreviewDTO previewProfitSharing(int fiscalYear, BigDecimal companyNetProfit);

    // Settlement / Finiquito calculator & execution (Sec. 6.11)
    SettlementPreviewDTO previewSettlement(Long employeeId, LocalDate terminationDate, String causal);
    PayrollPaymentDTO executeSettlement(SettlementPreviewDTO request, String recordedBy);

    // Summary
    Map<String, Object> getPayrollSummary(LocalDate fromDate, LocalDate toDate, Long branchId);
}
