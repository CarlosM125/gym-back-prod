package com.example.gymbackend.modules.payroll.service;

import com.example.gymbackend.exception.ResourceNotFoundException;
import com.example.gymbackend.model.Branch;
import com.example.gymbackend.modules.finance.dto.ExpenseDTO;
import com.example.gymbackend.modules.finance.service.FinanceService;
import com.example.gymbackend.modules.payroll.dto.EmployeeDTO;
import com.example.gymbackend.modules.payroll.dto.EmployeeLeaveDTO;
import com.example.gymbackend.modules.payroll.dto.EmployeeLoanDTO;
import com.example.gymbackend.modules.payroll.dto.EmployeeVacationDTO;
import com.example.gymbackend.modules.payroll.dto.PayrollAdvanceDTO;
import com.example.gymbackend.modules.payroll.dto.PayrollPaymentDTO;
import com.example.gymbackend.modules.payroll.dto.PayrollSettingsDTO;
import com.example.gymbackend.modules.payroll.dto.ProfitSharingPreviewDTO;
import com.example.gymbackend.modules.payroll.dto.SettlementPreviewDTO;
import com.example.gymbackend.modules.payroll.model.Employee;
import com.example.gymbackend.modules.payroll.model.EmployeeLeave;
import com.example.gymbackend.modules.payroll.model.EmployeeLoan;
import com.example.gymbackend.modules.payroll.model.EmployeeVacation;
import com.example.gymbackend.modules.payroll.model.PayrollAdvance;
import com.example.gymbackend.modules.payroll.model.PayrollPayment;
import com.example.gymbackend.modules.payroll.model.PayrollSettings;
import com.example.gymbackend.modules.payroll.repository.EmployeeLeaveRepository;
import com.example.gymbackend.modules.payroll.repository.EmployeeLoanRepository;
import com.example.gymbackend.modules.payroll.repository.EmployeeRepository;
import com.example.gymbackend.modules.payroll.repository.EmployeeVacationRepository;
import com.example.gymbackend.modules.payroll.repository.PayrollAdvanceRepository;
import com.example.gymbackend.modules.payroll.repository.PayrollPaymentRepository;
import com.example.gymbackend.modules.payroll.repository.PayrollSettingsRepository;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PayrollServiceImpl implements PayrollService {

    private static final Set<String> ALLOWED_METHODS = Set.of("EFECTIVO", "TRANSFERENCIA", "TARJETA");
    private static final Set<String> ALLOWED_SCHEMES = Set.of("MENSUAL", "QUINCENAL", "POR_HORA", "COMISION", "MIXTO");
    private static final Set<String> ALLOWED_PAYMENT_TYPES = Set.of(
            "ROL_REGULAR", "DECIMO_TERCERO", "DECIMO_CUARTO", "UTILIDADES", "LIQUIDACION");
    private static final Set<String> ALLOWED_VACATION_STATUSES = Set.of(
            "PROGRAMADA", "APROBADA", "TOMADA", "CANCELADA");
    private static final Set<String> ALLOWED_LEAVE_TYPES = Set.of(
            "ENFERMEDAD_EMPLEADOR", "ENFERMEDAD_IESS", "MATERNIDAD", "PATERNIDAD",
            "LACTANCIA", "CALAMIDAD_DOMESTICA", "PERMISO_CON_SUELDO", "PERMISO_SIN_SUELDO");
    private static final Set<String> ALLOWED_LEAVE_STATUSES = Set.of(
            "SOLICITADA", "APROBADA", "RECHAZADA", "CANCELADA");
    private static final Set<String> ALLOWED_LOAN_TYPES = Set.of(
            "PRESTAMO_EMPRESA", "QUIROGRAFARIO_IESS", "HIPOTECARIO_IESS", "RETENCION_JUDICIAL");
    private static final Set<String> ALLOWED_WORKFLOW_STATUSES = Set.of("BORRADOR", "APROBADO", "PAGADO");
    private static final Set<String> ALLOWED_CONTRACT_TYPES = Set.of(
            "INDEFINIDO", "JORNADA_PARCIAL", "PRUEBA", "TEMPORADA", "EVENTUAL");

    private final EmployeeRepository employeeRepository;
    private final PayrollAdvanceRepository advanceRepository;
    private final EmployeeLoanRepository loanRepository;
    private final PayrollPaymentRepository paymentRepository;
    private final PayrollSettingsRepository settingsRepository;
    private final EmployeeVacationRepository vacationRepository;
    private final EmployeeLeaveRepository leaveRepository;
    private final BranchRepository branchRepository;
    private final FinanceService financeService;
    private final AuditLogService auditLogService;
    private final EcuadorPayrollCalculator calculator;

    // =========================================================================
    // VERSIONED LEGAL SETTINGS (Principio 4.1)
    // =========================================================================

    @Override
    @Transactional
    public PayrollSettingsDTO getSettings() {
        return toSettingsDTO(resolveSettingsEntityForDate(AppTime.today()));
    }

    @Override
    @Transactional
    public PayrollSettingsDTO getSettingsForDate(LocalDate date) {
        return toSettingsDTO(resolveSettingsEntityForDate(date != null ? date : AppTime.today()));
    }

    @Override
    @Transactional
    public List<PayrollSettingsDTO> getSettingsVersions() {
        List<PayrollSettings> all = settingsRepository.findAllByOrderByEffectiveFromDescEffectiveYearDescIdDesc();
        if (all.isEmpty()) {
            all = List.of(createDefaultSettingsEntity());
        }
        return all.stream().map(this::toSettingsDTO).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public PayrollSettingsDTO updateSettings(PayrollSettingsDTO dto) {
        return saveSettingsVersion(dto, dto.getApprovedBy());
    }

    @Override
    @Transactional
    public PayrollSettingsDTO saveSettingsVersion(PayrollSettingsDTO dto, String approvedBy) {
        PayrollSettings target;
        boolean creatingNewVersion = false;

        if (dto.getId() != null) {
            target = settingsRepository.findById(dto.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Versión de parámetros no encontrada: " + dto.getId()));
        } else if (dto.getEffectiveFrom() != null) {
            // Versionado explícito por fecha de vigencia (Principio 4.1)
            List<PayrollSettings> existing = settingsRepository.findAllByOrderByEffectiveFromDescEffectiveYearDescIdDesc();
            Optional<PayrollSettings> sameStart = existing.stream()
                    .filter(s -> dto.getEffectiveFrom().equals(s.getEffectiveFrom()))
                    .findFirst();
            if (sameStart.isPresent()) {
                target = sameStart.get();
            } else {
                target = new PayrollSettings();
                creatingNewVersion = true;
                // Cerrar vigencia abierta anterior si su inicio es anterior a la nueva vigencia
                for (PayrollSettings prev : existing) {
                    LocalDate prevStart = prev.getEffectiveFrom() != null
                            ? prev.getEffectiveFrom()
                            : LocalDate.of(prev.getEffectiveYear() != null ? prev.getEffectiveYear() : 2026, 1, 1);
                    if (prev.getEffectiveTo() == null && prevStart.isBefore(dto.getEffectiveFrom())) {
                        prev.setEffectiveTo(dto.getEffectiveFrom().minusDays(1));
                        settingsRepository.save(prev);
                    }
                }
            }
        } else {
            target = resolveSettingsEntityForDate(AppTime.today());
        }

        if (dto.getSbuAmount() != null && dto.getSbuAmount() > 0) {
            target.setSbuAmount(round2(dto.getSbuAmount()));
        }
        if (dto.getIessPersonalRate() != null && dto.getIessPersonalRate() >= 0 && dto.getIessPersonalRate() <= 50) {
            target.setIessPersonalRate(round2(dto.getIessPersonalRate()));
        }
        if (dto.getIessEmployerRate() != null && dto.getIessEmployerRate() >= 0 && dto.getIessEmployerRate() <= 50) {
            target.setIessEmployerRate(round2(dto.getIessEmployerRate()));
        }
        if (dto.getIeceRate() != null && dto.getIeceRate() >= 0 && dto.getIeceRate() <= 10) {
            target.setIeceRate(round2(dto.getIeceRate()));
        } else if (target.getIeceRate() == null) {
            target.setIeceRate(0.50);
        }
        if (dto.getSecapRate() != null && dto.getSecapRate() >= 0 && dto.getSecapRate() <= 10) {
            target.setSecapRate(round2(dto.getSecapRate()));
        } else if (target.getSecapRate() == null) {
            target.setSecapRate(0.50);
        }
        if (dto.getReserveFundRate() != null && dto.getReserveFundRate() >= 0 && dto.getReserveFundRate() <= 30) {
            target.setReserveFundRate(round2(dto.getReserveFundRate()));
        }
        if (dto.getProfitSharingRate() != null && dto.getProfitSharingRate() >= 0 && dto.getProfitSharingRate() <= 50) {
            target.setProfitSharingRate(round2(dto.getProfitSharingRate()));
        }
        if (dto.getDecimo14Region() != null && !dto.getDecimo14Region().isBlank()) {
            String reg = dto.getDecimo14Region().trim().toUpperCase();
            target.setDecimo14Region("COSTA_GALAPAGOS".equals(reg) ? "COSTA_GALAPAGOS" : "SIERRA_ORIENTE");
        }
        if (dto.getAnnualVacationDays() != null && dto.getAnnualVacationDays() >= 1 && dto.getAnnualVacationDays() <= 60) {
            target.setAnnualVacationDays(dto.getAnnualVacationDays());
        }
        if (dto.getAportaDecimos() != null) {
            target.setAportaDecimos(dto.getAportaDecimos());
        }
        if (dto.getAportaDecimosEffectiveDate() != null) {
            target.setAportaDecimosEffectiveDate(dto.getAportaDecimosEffectiveDate());
        } else if (target.getAportaDecimosEffectiveDate() == null) {
            target.setAportaDecimosEffectiveDate(LocalDate.of(2027, 1, 1));
        }
        if (dto.getDefaultIvaRate() != null && dto.getDefaultIvaRate() >= 0 && dto.getDefaultIvaRate() <= 30) {
            target.setDefaultIvaRate(round2(dto.getDefaultIvaRate()));
        } else if (target.getDefaultIvaRate() == null) {
            target.setDefaultIvaRate(15.0);
        }
        if (dto.getCompanySriStatus() != null && !dto.getCompanySriStatus().isBlank()) {
            String s = dto.getCompanySriStatus().trim().toUpperCase();
            target.setCompanySriStatus(Set.of("AGENTE_RETENCION", "CONTRIBUYENTE_ESPECIAL", "NO_AGENTE_RETENCION").contains(s)
                    ? s : "AGENTE_RETENCION");
        }
        if (dto.getBasicFamilyBasket() != null && dto.getBasicFamilyBasket() > 0) {
            target.setBasicFamilyBasket(round2(dto.getBasicFamilyBasket()));
        } else if (target.getBasicFamilyBasket() == null) {
            target.setBasicFamilyBasket(800.0);
        }
        if (dto.getEffectiveFrom() != null) {
            target.setEffectiveFrom(dto.getEffectiveFrom());
            target.setEffectiveYear(dto.getEffectiveFrom().getYear());
        } else if (dto.getEffectiveYear() != null && dto.getEffectiveYear() >= 2020) {
            target.setEffectiveYear(dto.getEffectiveYear());
            if (target.getEffectiveFrom() == null) {
                target.setEffectiveFrom(LocalDate.of(dto.getEffectiveYear(), 1, 1));
            }
        }
        if (dto.getEffectiveTo() != null) {
            target.setEffectiveTo(dto.getEffectiveTo());
        }
        if (dto.getLegalReference() != null) {
            target.setLegalReference(blankToNull(dto.getLegalReference()));
        }
        if (approvedBy != null && !approvedBy.isBlank()) {
            target.setApprovedBy(approvedBy.trim());
        }
        if (dto.getNotes() != null) {
            target.setNotes(blankToNull(dto.getNotes()));
        }

        PayrollSettings saved = settingsRepository.save(target);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("versionId", saved.getId());
        auditMeta.put("newVersion", creatingNewVersion);
        auditMeta.put("effectiveFrom", saved.getEffectiveFrom() != null ? saved.getEffectiveFrom().toString() : null);
        auditMeta.put("sbuAmount", saved.getSbuAmount());
        auditMeta.put("iessPersonalRate", saved.getIessPersonalRate());
        auditMeta.put("iessEmployerRate", saved.getIessEmployerRate());
        auditMeta.put("ieceRate", saved.getIeceRate());
        auditMeta.put("secapRate", saved.getSecapRate());
        auditMeta.put("aportaDecimos", saved.getAportaDecimos());
        auditMeta.put("companySriStatus", saved.getCompanySriStatus());
        auditLogService.record("payroll_settings", saved.getId(), "PAYROLL_SETTINGS_UPDATE", null, auditMeta);

        return toSettingsDTO(saved);
    }

    public PayrollSettings resolveSettingsEntityForDate(LocalDate refDate) {
        LocalDate target = refDate != null ? refDate : AppTime.today();
        List<PayrollSettings> all = settingsRepository.findAllByOrderByEffectiveFromDescEffectiveYearDescIdDesc();
        if (all == null || all.isEmpty()) {
            return settingsRepository.findFirstByOrderByIdAsc().orElseGet(this::createDefaultSettingsEntity);
        }
        for (PayrollSettings s : all) {
            LocalDate from = s.getEffectiveFrom() != null
                    ? s.getEffectiveFrom()
                    : LocalDate.of(s.getEffectiveYear() != null ? s.getEffectiveYear() : 2026, 1, 1);
            LocalDate to = s.getEffectiveTo();
            boolean afterOrEqStart = !target.isBefore(from);
            boolean beforeOrEqEnd = (to == null || !target.isAfter(to));
            if (afterOrEqStart && beforeOrEqEnd) {
                return s;
            }
        }
        return all.get(0);
    }

    private PayrollSettings createDefaultSettingsEntity() {
        int currentYear = AppTime.today().getYear();
        PayrollSettings defaults = new PayrollSettings();
        defaults.setSbuAmount(currentYear >= 2027 ? 500.0 : 482.0);
        defaults.setIessPersonalRate(9.45);
        defaults.setIessEmployerRate(11.15);
        defaults.setIeceRate(0.50);
        defaults.setSecapRate(0.50);
        defaults.setReserveFundRate(8.33);
        defaults.setProfitSharingRate(15.0);
        defaults.setDecimo14Region("SIERRA_ORIENTE");
        defaults.setAnnualVacationDays(15);
        defaults.setAportaDecimos(false);
        defaults.setAportaDecimosEffectiveDate(LocalDate.of(2027, 1, 1));
        defaults.setDefaultIvaRate(15.0);
        defaults.setCompanySriStatus("AGENTE_RETENCION");
        defaults.setBasicFamilyBasket(800.0);
        defaults.setEffectiveYear(currentYear);
        defaults.setEffectiveFrom(LocalDate.of(currentYear, 1, 1));
        defaults.setLegalReference(currentYear >= 2027 ? "Decreto Ejecutivo 538 (SBU 2027)" : "Acuerdo MDT SBU 2026");
        defaults.setNotes("Parámetros legales Ecuador versionados por vigencia");
        return settingsRepository.save(defaults);
    }

    // =========================================================================
    // EMPLOYEES
    // =========================================================================

    @Override
    @Transactional
    public List<EmployeeDTO> getEmployees(boolean includeInactive) {
        PayrollSettings settings = resolveSettingsEntityForDate(AppTime.today());
        LocalDate today = AppTime.today();

        Map<Long, double[]> pendingMap = new HashMap<>();
        for (Object[] row : advanceRepository.summarizePendingByEmployee()) {
            Long empId = ((Number) row[0]).longValue();
            pendingMap.put(empId, new double[]{((Number) row[1]).doubleValue(), ((Number) row[2]).doubleValue()});
        }

        Map<Long, Integer> takenVacMap = new HashMap<>();
        for (Object[] row : vacationRepository.sumTakenDaysByEmployee()) {
            takenVacMap.put(((Number) row[0]).longValue(), ((Number) row[1]).intValue());
        }

        Map<Long, BigDecimal[]> loanStatsMap = new HashMap<>();
        for (EmployeeLoan loan : loanRepository.findFiltered(null, "ACTIVO")) {
            Long empId = loan.getEmployee().getId();
            BigDecimal[] cur = loanStatsMap.getOrDefault(empId, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            BigDecimal rem = loan.getRemainingBalance() != null ? loan.getRemainingBalance() : BigDecimal.ZERO;
            BigDecimal inst = loan.getInstallmentAmount() != null ? loan.getInstallmentAmount().min(rem) : BigDecimal.ZERO;
            loanStatsMap.put(empId, new BigDecimal[]{cur[0].add(rem), cur[1].add(inst)});
        }

        List<Employee> allEmployees = employeeRepository.findAllWithBranch();
        // Control antifraude 8.4: detectar cuentas bancarias repetidas entre empleados activos
        Map<String, Long> bankAccountCounts = allEmployees.stream()
                .filter(e -> !Boolean.FALSE.equals(e.getIsActive()))
                .filter(e -> e.getBankAccountInfo() != null && !e.getBankAccountInfo().isBlank())
                .collect(Collectors.groupingBy(e -> e.getBankAccountInfo().trim().toLowerCase(), Collectors.counting()));

        int baseVacDays = settings.getAnnualVacationDays() != null ? settings.getAnnualVacationDays() : 15;

        return allEmployees.stream()
                .filter(e -> includeInactive || !Boolean.FALSE.equals(e.getIsActive()))
                .map(e -> {
                    EmployeeDTO dto = toEmployeeDTO(e);
                    double[] stats = pendingMap.get(e.getId());
                    dto.setPendingAdvancesCount(stats != null ? (int) stats[0] : 0);
                    dto.setPendingAdvancesTotal(stats != null ? round2(stats[1]) : 0.0);

                    BigDecimal[] loanStats = loanStatsMap.get(e.getId());
                    dto.setActiveLoansBalance(loanStats != null ? calculator.round2(loanStats[0]).doubleValue() : 0.0);
                    dto.setMonthlyLoanInstallment(loanStats != null ? calculator.round2(loanStats[1]).doubleValue() : 0.0);

                    LocalDate hire = e.getHireDate() != null ? e.getHireDate() : today;
                    LocalDate refEnd = (e.getTerminationDate() != null && e.getTerminationDate().isBefore(today))
                            ? e.getTerminationDate() : today;
                    int months = calculateMonthsOfService(hire, refEnd);
                    double earnedVac = calculateEarnedVacationDays(hire, refEnd, baseVacDays);
                    int takenVac = takenVacMap.getOrDefault(e.getId(), 0);

                    dto.setMonthsOfService(months);
                    dto.setTenureLabel(formatTenure(hire, refEnd));
                    dto.setVacationEarnedDays(earnedVac);
                    dto.setVacationTakenDays(takenVac);
                    dto.setVacationAvailableDays(round2(earnedVac - takenVac));
                    if (ChronoUnit.DAYS.between(hire, refEnd) >= 365) {
                        dto.setReserveFundEligible(true);
                    }
                    dto.setCedulaValid(e.getDocumentId() == null || e.getDocumentId().isBlank()
                            || calculator.isValidEcuadorianCedula(e.getDocumentId()));
                    boolean dupBank = e.getBankAccountInfo() != null && !e.getBankAccountInfo().isBlank()
                            && bankAccountCounts.getOrDefault(e.getBankAccountInfo().trim().toLowerCase(), 0L) > 1L;
                    dto.setDuplicateBankAccountAlert(dupBank);
                    return dto;
                })
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public EmployeeDTO createEmployee(EmployeeDTO dto) {
        if (dto.getFullName() == null || dto.getFullName().isBlank()) {
            throw new IllegalArgumentException("El nombre completo del colaborador es obligatorio.");
        }
        Employee e = new Employee();
        e.setFullName(dto.getFullName().trim());
        e.setDocumentId(blankToNull(dto.getDocumentId()));
        e.setPosition(dto.getPosition() != null && !dto.getPosition().isBlank() ? dto.getPosition().trim() : "Recepcionista");
        e.setPhone(blankToNull(dto.getPhone()));
        e.setEmail(blankToNull(dto.getEmail()));
        e.setBranch(dto.getBranchId() != null ? branchRepository.findById(dto.getBranchId()).orElse(null) : null);
        e.setLinkedUserId(dto.getLinkedUserId());
        e.setPaymentScheme(normalizeScheme(dto.getPaymentScheme()));
        e.setContractType(normalizeContractType(dto.getContractType()));
        e.setBaseSalary(dto.getBaseSalary() != null && dto.getBaseSalary() >= 0 ? round2(dto.getBaseSalary()) : 0.0);
        e.setHourlyRate(dto.getHourlyRate() != null && dto.getHourlyRate() >= 0 ? round2(dto.getHourlyRate()) : null);
        e.setIessAffiliated(Boolean.TRUE.equals(dto.getIessAffiliated()));
        e.setMonthlyizeBenefits(Boolean.TRUE.equals(dto.getMonthlyizeBenefits()));
        e.setReserveFundEligible(Boolean.TRUE.equals(dto.getReserveFundEligible()));
        e.setReserveFundMode("FONDO_IESS".equalsIgnoreCase(dto.getReserveFundMode()) ? "FONDO_IESS" : "ROL_MENSUAL");
        e.setFamilyDependentsCount(dto.getFamilyDependentsCount() != null && dto.getFamilyDependentsCount() >= 0
                ? dto.getFamilyDependentsCount() : 0);
        e.setProjectedAnnualExpenses(dto.getProjectedAnnualExpenses() != null && dto.getProjectedAnnualExpenses() >= 0
                ? round2(dto.getProjectedAnnualExpenses()) : 0.0);
        e.setHireDate(dto.getHireDate() != null ? dto.getHireDate() : AppTime.today());
        e.setEmergencyContact(blankToNull(dto.getEmergencyContact()));
        e.setBankAccountInfo(blankToNull(dto.getBankAccountInfo()));
        e.setNotes(blankToNull(dto.getNotes()));
        e.setIsActive(dto.getIsActive() == null || dto.getIsActive());

        EmployeeDTO saved = toEmployeeDTO(employeeRepository.save(e));
        saved.setPendingAdvancesCount(0);
        saved.setPendingAdvancesTotal(0.0);
        saved.setActiveLoansBalance(0.0);
        saved.setMonthlyLoanInstallment(0.0);
        saved.setCedulaValid(e.getDocumentId() == null || calculator.isValidEcuadorianCedula(e.getDocumentId()));
        return saved;
    }

    @Override
    @Transactional
    public EmployeeDTO updateEmployee(Long id, EmployeeDTO dto) {
        Employee e = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Colaborador no encontrado: " + id));
        if (dto.getFullName() != null && !dto.getFullName().isBlank()) e.setFullName(dto.getFullName().trim());
        if (dto.getDocumentId() != null) e.setDocumentId(blankToNull(dto.getDocumentId()));
        if (dto.getPosition() != null && !dto.getPosition().isBlank()) e.setPosition(dto.getPosition().trim());
        if (dto.getPhone() != null) e.setPhone(blankToNull(dto.getPhone()));
        if (dto.getEmail() != null) e.setEmail(blankToNull(dto.getEmail()));
        if (dto.getBranchId() != null) e.setBranch(branchRepository.findById(dto.getBranchId()).orElse(null));
        if (dto.getPaymentScheme() != null && !dto.getPaymentScheme().isBlank()) {
            e.setPaymentScheme(normalizeScheme(dto.getPaymentScheme()));
        }
        if (dto.getContractType() != null && !dto.getContractType().isBlank()) {
            e.setContractType(normalizeContractType(dto.getContractType()));
        }
        if (dto.getBaseSalary() != null && dto.getBaseSalary() >= 0) e.setBaseSalary(round2(dto.getBaseSalary()));
        if (dto.getHourlyRate() != null && dto.getHourlyRate() >= 0) e.setHourlyRate(round2(dto.getHourlyRate()));
        if (dto.getIessAffiliated() != null) e.setIessAffiliated(dto.getIessAffiliated());
        if (dto.getMonthlyizeBenefits() != null) e.setMonthlyizeBenefits(dto.getMonthlyizeBenefits());
        if (dto.getReserveFundEligible() != null) e.setReserveFundEligible(dto.getReserveFundEligible());
        if (dto.getReserveFundMode() != null && !dto.getReserveFundMode().isBlank()) {
            e.setReserveFundMode("FONDO_IESS".equalsIgnoreCase(dto.getReserveFundMode()) ? "FONDO_IESS" : "ROL_MENSUAL");
        }
        if (dto.getFamilyDependentsCount() != null && dto.getFamilyDependentsCount() >= 0) {
            e.setFamilyDependentsCount(dto.getFamilyDependentsCount());
        }
        if (dto.getProjectedAnnualExpenses() != null && dto.getProjectedAnnualExpenses() >= 0) {
            e.setProjectedAnnualExpenses(round2(dto.getProjectedAnnualExpenses()));
        }
        if (dto.getHireDate() != null) e.setHireDate(dto.getHireDate());
        if (dto.getTerminationDate() != null) e.setTerminationDate(dto.getTerminationDate());
        if (dto.getTerminationReason() != null) e.setTerminationReason(blankToNull(dto.getTerminationReason()));
        if (dto.getEmergencyContact() != null) e.setEmergencyContact(blankToNull(dto.getEmergencyContact()));
        if (dto.getBankAccountInfo() != null) e.setBankAccountInfo(blankToNull(dto.getBankAccountInfo()));
        if (dto.getNotes() != null) e.setNotes(blankToNull(dto.getNotes()));
        if (dto.getIsActive() != null) {
            e.setIsActive(dto.getIsActive());
            if (Boolean.TRUE.equals(dto.getIsActive())) {
                e.setTerminationDate(null);
                e.setTerminationReason(null);
            }
        }

        return toEmployeeDTO(employeeRepository.save(e));
    }

    // =========================================================================
    // ADVANCES
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public List<PayrollAdvanceDTO> getAdvances(LocalDate fromDate, LocalDate toDate, Long employeeId, String status) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();
        String normStatus = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status))
                ? status.trim().toUpperCase()
                : null;
        return advanceRepository.findFiltered(start, end, employeeId, normStatus).stream()
                .map(this::toAdvanceDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public PayrollAdvanceDTO registerAdvance(PayrollAdvanceDTO dto, String recordedBy) {
        if (dto.getEmployeeId() == null) {
            throw new IllegalArgumentException("Selecciona un colaborador para registrar el adelanto.");
        }
        if (dto.getAmount() == null || dto.getAmount() <= 0) {
            throw new IllegalArgumentException("El monto del adelanto debe ser mayor a 0.");
        }

        Employee emp = employeeRepository.findById(dto.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Colaborador no encontrado: " + dto.getEmployeeId()));
        Branch branch = dto.getBranchId() != null
                ? branchRepository.findById(dto.getBranchId()).orElse(emp.getBranch())
                : emp.getBranch();

        LocalDate advDate = dto.getAdvanceDate() != null ? dto.getAdvanceDate() : AppTime.today();
        String method = normalizeMethod(dto.getPaymentMethod());
        double amount = round2(dto.getAmount());
        String user = (recordedBy != null && !recordedBy.isBlank()) ? recordedBy : "sistema";

        ExpenseDTO linkedExpense = financeService.registerExpense(ExpenseDTO.builder()
                .expenseDate(advDate)
                .branchId(branch != null ? branch.getId() : null)
                .categoryCode("PAYROLL")
                .categoryName("Nómina y Pagos de Personal")
                .description("Adelanto sueldo: " + emp.getFullName())
                .vendorName(emp.getFullName())
                .amount(amount)
                .paymentMethod(method)
                .status("PAGADO")
                .notes(blankToNull(dto.getNotes()))
                .build(), user);

        PayrollAdvance adv = new PayrollAdvance();
        adv.setEmployee(emp);
        adv.setEmployeeName(emp.getFullName());
        adv.setBranch(branch);
        adv.setAdvanceDate(advDate);
        adv.setAmount(amount);
        adv.setPaymentMethod(method);
        adv.setStatus("PENDIENTE");
        adv.setLinkedExpenseId(linkedExpense.getId());
        adv.setRecordedBy(user);
        adv.setNotes(blankToNull(dto.getNotes()));
        adv.setCancelled(false);

        PayrollAdvance saved = advanceRepository.save(adv);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("employeeId", emp.getId());
        auditMeta.put("amount", amount);
        auditMeta.put("paymentMethod", method);
        auditMeta.put("linkedExpenseId", linkedExpense.getId());
        auditLogService.record("payroll_advances", saved.getId(), "ADVANCE_CREATE", null, auditMeta);

        return toAdvanceDTO(saved);
    }

    @Override
    @Transactional
    public PayrollAdvanceDTO cancelAdvance(Long id, String performedBy) {
        PayrollAdvance adv = advanceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Adelanto no encontrado: " + id));
        if (Boolean.TRUE.equals(adv.getCancelled())) {
            return toAdvanceDTO(adv);
        }
        if ("DESCONTADO".equalsIgnoreCase(adv.getStatus())) {
            throw new IllegalArgumentException(
                    "Este adelanto ya fue descontado en un rol de pago (#" + adv.getDeductedInPaymentId() + "). Anula primero el rol de pago.");
        }

        adv.setCancelled(true);
        PayrollAdvance saved = advanceRepository.save(adv);

        if (saved.getLinkedExpenseId() != null) {
            financeService.cancelExpense(saved.getLinkedExpenseId(), performedBy);
        }

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("amount", saved.getAmount());
        auditMeta.put("performedBy", performedBy);
        auditLogService.record("payroll_advances", saved.getId(), "ADVANCE_CANCEL", null, auditMeta);

        return toAdvanceDTO(saved);
    }

    // =========================================================================
    // INSTALLMENT LOANS, IESS LOANS & JUDICIAL RETENTIONS (Sec. 6.8 & 6.10)
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public List<EmployeeLoanDTO> getLoans(Long employeeId, String status) {
        String normStatus = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status))
                ? status.trim().toUpperCase() : null;
        return loanRepository.findFiltered(employeeId, normStatus).stream()
                .map(this::toLoanDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public EmployeeLoanDTO registerLoan(EmployeeLoanDTO dto, String recordedBy) {
        if (dto.getEmployeeId() == null) {
            throw new IllegalArgumentException("Selecciona un colaborador para registrar el préstamo o retención.");
        }
        if (dto.getTotalAmount() == null || dto.getTotalAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto total debe ser mayor a 0.");
        }
        int installments = (dto.getInstallmentsTotal() != null && dto.getInstallmentsTotal() > 0)
                ? dto.getInstallmentsTotal() : 1;

        Employee emp = employeeRepository.findById(dto.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Colaborador no encontrado: " + dto.getEmployeeId()));
        Branch branch = dto.getBranchId() != null
                ? branchRepository.findById(dto.getBranchId()).orElse(emp.getBranch())
                : emp.getBranch();

        String loanType = (dto.getLoanType() != null && ALLOWED_LOAN_TYPES.contains(dto.getLoanType().trim().toUpperCase()))
                ? dto.getLoanType().trim().toUpperCase()
                : "PRESTAMO_EMPRESA";
        LocalDate startDate = dto.getStartDate() != null ? dto.getStartDate() : AppTime.today();
        BigDecimal total = calculator.round2(dto.getTotalAmount());
        BigDecimal installment = (dto.getInstallmentAmount() != null && dto.getInstallmentAmount().compareTo(BigDecimal.ZERO) > 0)
                ? calculator.round2(dto.getInstallmentAmount())
                : total.divide(BigDecimal.valueOf(installments), 2, RoundingMode.HALF_UP);
        String method = normalizeMethod(dto.getPaymentMethod());
        String user = (recordedBy != null && !recordedBy.isBlank()) ? recordedBy : "sistema";

        Long linkedExpenseId = null;
        // Solo los préstamos entregados por el gimnasio generan egreso inmediato en caja/banco
        if ("PRESTAMO_EMPRESA".equals(loanType)) {
            ExpenseDTO exp = financeService.registerExpense(ExpenseDTO.builder()
                    .expenseDate(startDate)
                    .branchId(branch != null ? branch.getId() : null)
                    .categoryCode("PAYROLL")
                    .categoryName("Nómina y Pagos de Personal")
                    .description("Préstamo en cuotas (" + installments + "x): " + emp.getFullName())
                    .vendorName(emp.getFullName())
                    .amount(total.doubleValue())
                    .paymentMethod(method)
                    .status("PAGADO")
                    .notes(blankToNull(dto.getNotes()))
                    .build(), user);
            linkedExpenseId = exp.getId();
        }

        EmployeeLoan loan = new EmployeeLoan();
        loan.setEmployee(emp);
        loan.setEmployeeName(emp.getFullName());
        loan.setBranch(branch);
        loan.setLoanType(loanType);
        loan.setStartDate(startDate);
        loan.setTotalAmount(total);
        loan.setInstallmentsTotal(installments);
        loan.setInstallmentsPaid(0);
        loan.setInstallmentAmount(installment);
        loan.setRemainingBalance(total);
        loan.setPaymentMethod(method);
        loan.setReferenceDocument(blankToNull(dto.getReferenceDocument()));
        loan.setStatus("ACTIVO");
        loan.setLinkedExpenseId(linkedExpenseId);
        loan.setRecordedBy(user);
        loan.setNotes(blankToNull(dto.getNotes()));

        EmployeeLoan saved = loanRepository.save(loan);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("employeeId", emp.getId());
        auditMeta.put("loanType", loanType);
        auditMeta.put("totalAmount", total);
        auditMeta.put("installmentsTotal", installments);
        auditLogService.record("payroll_employee_loans", saved.getId(), "LOAN_CREATE", null, auditMeta);

        return toLoanDTO(saved);
    }

    @Override
    @Transactional
    public EmployeeLoanDTO cancelLoan(Long id, String performedBy) {
        EmployeeLoan loan = loanRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Préstamo no encontrado: " + id));
        if ("ANULADO".equalsIgnoreCase(loan.getStatus())) {
            return toLoanDTO(loan);
        }
        if (loan.getInstallmentsPaid() != null && loan.getInstallmentsPaid() > 0) {
            throw new IllegalArgumentException("No se puede anular un préstamo que ya tiene cuotas descontadas en nómina.");
        }
        loan.setStatus("ANULADO");
        loan.setRemainingBalance(EcuadorPayrollCalculator.BD_ZERO);
        EmployeeLoan saved = loanRepository.save(loan);

        if (saved.getLinkedExpenseId() != null) {
            financeService.cancelExpense(saved.getLinkedExpenseId(), performedBy);
        }
        auditLogService.record("payroll_employee_loans", saved.getId(), "LOAN_CANCEL", null,
                Map.of("performedBy", performedBy != null ? performedBy : "sistema"));
        return toLoanDTO(saved);
    }

    // =========================================================================
    // PAYROLL PAYMENTS & WORKFLOW (BigDecimal Engine + Sec. 7.3 + Sec. 8.3)
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public List<PayrollPaymentDTO> getPayments(LocalDate fromDate, LocalDate toDate, Long employeeId, Long branchId) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();
        return paymentRepository.findFiltered(start, end, employeeId, branchId).stream()
                .map(this::toPaymentDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public PayrollPaymentDTO registerPayment(PayrollPaymentDTO dto, String recordedBy) {
        if (dto.getEmployeeId() == null) {
            throw new IllegalArgumentException("Selecciona un colaborador para registrar el pago de nómina.");
        }
        Employee emp = employeeRepository.findById(dto.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Colaborador no encontrado: " + dto.getEmployeeId()));
        Branch branch = dto.getBranchId() != null
                ? branchRepository.findById(dto.getBranchId()).orElse(emp.getBranch())
                : emp.getBranch();

        LocalDate today = AppTime.today();
        LocalDate payDate = dto.getPaymentDate() != null ? dto.getPaymentDate() : today;
        String paymentType = normalizePaymentType(dto.getPaymentType());
        boolean isRegular = "ROL_REGULAR".equals(paymentType);

        // Control antifraude 8.4: bloquear pagos de rol regular posteriores a la fecha de salida
        if (isRegular && emp.getTerminationDate() != null && payDate.isAfter(emp.getTerminationDate())) {
            throw new IllegalArgumentException(
                    "Bloqueo antifraude: no se puede emitir rol regular posterior a la fecha de salida ("
                            + emp.getTerminationDate() + ") del colaborador.");
        }

        PayrollSettings settings = resolveSettingsEntityForDate(payDate);
        String workflowStatus = normalizeWorkflowStatus(dto.getWorkflowStatus());
        boolean executeCashAndLocks = "PAGADO".equals(workflowStatus);

        List<PayrollAdvance> pendingAdvances = Collections.emptyList();
        BigDecimal advancesDeducted = calculator.bdPositive(dto.getAdvancesDeducted());
        if (Boolean.TRUE.equals(dto.getAutoDeductPendingAdvances())) {
            pendingAdvances = advanceRepository.findByEmployeeIdAndStatusAndCancelledFalse(emp.getId(), "PENDIENTE");
            advancesDeducted = calculator.round2(pendingAdvances.stream()
                    .map(a -> calculator.bdPositive(a.getAmount()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
        }

        List<EmployeeLoan> activeLoans = Collections.emptyList();
        BigDecimal loansDeducted = calculator.bdPositive(dto.getLoansDeducted());
        if (isRegular && Boolean.TRUE.equals(dto.getAutoDeductActiveLoans())) {
            activeLoans = loanRepository.findByEmployeeIdAndStatusOrderByStartDateAsc(emp.getId(), "ACTIVO");
            loansDeducted = calculator.round2(activeLoans.stream()
                    .map(l -> l.getInstallmentAmount().min(l.getRemainingBalance()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
        }

        PayrollPayment payment = new PayrollPayment();
        payment.setEmployee(emp);
        payment.setEmployeeName(emp.getFullName());
        payment.setEmployeeDoc(emp.getDocumentId());
        payment.setEmployeePosition(emp.getPosition());
        payment.setBranch(branch);
        String period = (dto.getPeriodLabel() != null && !dto.getPeriodLabel().isBlank())
                ? dto.getPeriodLabel().trim()
                : YearMonth.from(payDate).toString();
        payment.setPeriodLabel(period);
        payment.setPaymentType(paymentType);
        payment.setPaymentDate(payDate);
        payment.setPaymentDateTime(payDate.equals(today) ? AppTime.now() : payDate.atTime(12, 0));
        payment.setWorkflowStatus(workflowStatus);
        payment.setSettingsVersionId(settings.getId());

        if (isRegular) {
            BigDecimal hoursWorked = dto.getHoursWorked() != null && dto.getHoursWorked() > 0
                    ? calculator.round2(BigDecimal.valueOf(dto.getHoursWorked())) : null;
            BigDecimal hourlyPay = calculator.bdPositive(dto.getHourlyPay());
            if (hourlyPay.compareTo(BigDecimal.ZERO) == 0 && hoursWorked != null
                    && emp.getHourlyRate() != null && emp.getHourlyRate() > 0) {
                hourlyPay = calculator.round2(hoursWorked.multiply(BigDecimal.valueOf(emp.getHourlyRate())));
            }

            boolean autoBenefits = Boolean.TRUE.equals(dto.getAutoCalculateMonthlyBenefits())
                    || (dto.getAutoCalculateMonthlyBenefits() == null && Boolean.TRUE.equals(emp.getMonthlyizeBenefits()));
            boolean useAutoIess = !Boolean.FALSE.equals(dto.getAutoCalculateIess()) && dto.getIessDeduction() == null
                    || Boolean.TRUE.equals(dto.getAutoCalculateIess());
            boolean useAutoIr = Boolean.TRUE.equals(dto.getAutoCalculateIncomeTax())
                    || (dto.getAutoCalculateIncomeTax() == null && Boolean.TRUE.equals(emp.getIessAffiliated())
                        && dto.getIncomeTaxDeduction() == null);

            EcuadorPayrollCalculator.RegularPayrollInput calcInput = EcuadorPayrollCalculator.RegularPayrollInput.builder()
                    .monthlySalaryReference(emp.getBaseSalary() != null && emp.getBaseSalary() > 0
                            ? BigDecimal.valueOf(emp.getBaseSalary())
                            : calculator.bdPositive(dto.getBaseAmount()))
                    .baseAmount(calculator.bdPositive(dto.getBaseAmount()))
                    .daysWorked(dto.getDaysWorked() != null ? dto.getDaysWorked() : 30)
                    .hourlyPay(hourlyPay)
                    .commissions(calculator.bdPositive(dto.getCommissions()))
                    .bonuses(calculator.bdPositive(dto.getBonuses()))
                    .manualOvertimePay(calculator.bdPositive(dto.getOvertimePay()))
                    .nightHours(calculator.bdPositive(dto.getNightHours()))
                    .supplementaryHours50(calculator.bdPositive(dto.getSupplementaryHours50()))
                    .supplementaryHours100(calculator.bdPositive(dto.getSupplementaryHours100()))
                    .extraordinaryHours100(calculator.bdPositive(dto.getExtraordinaryHours100()))
                    .paymentScheme(emp.getPaymentScheme())
                    .hireDate(emp.getHireDate())
                    .paymentDate(payDate)
                    .iessAffiliated(Boolean.TRUE.equals(emp.getIessAffiliated()))
                    .autoCalculateIess(useAutoIess)
                    .manualIessDeduction(dto.getIessDeduction() != null ? BigDecimal.valueOf(dto.getIessDeduction()) : null)
                    .autoCalculateMonthlyBenefits(autoBenefits)
                    .reserveFundManualEligible(Boolean.TRUE.equals(emp.getReserveFundEligible()))
                    .reserveFundMode(emp.getReserveFundMode())
                    .overrideDecimo13(dto.getDecimoTerceroAmount() != null ? BigDecimal.valueOf(dto.getDecimoTerceroAmount()) : null)
                    .overrideDecimo14(dto.getDecimoCuartoAmount() != null ? BigDecimal.valueOf(dto.getDecimoCuartoAmount()) : null)
                    .overrideReserveFund(dto.getReserveFundAmount() != null ? BigDecimal.valueOf(dto.getReserveFundAmount()) : null)
                    .autoCalculateIncomeTax(useAutoIr)
                    .manualIncomeTax(dto.getIncomeTaxDeduction() != null ? BigDecimal.valueOf(dto.getIncomeTaxDeduction()) : null)
                    .familyDependentsCount(emp.getFamilyDependentsCount())
                    .projectedAnnualExpenses(calculator.bdPositive(emp.getProjectedAnnualExpenses()))
                    .advancesDeducted(advancesDeducted)
                    .loansDeducted(loansDeducted)
                    .otherDeductions(calculator.bdPositive(dto.getOtherDeductions()))
                    .build();

            EcuadorPayrollCalculator.RegularPayrollResult res = calculator.calculateRegularPayroll(calcInput, settings);

            if (res.getGrossTotal().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("El total de ingresos del rol de pago debe ser mayor a 0.");
            }
            if (res.getNetPaid().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException(
                        String.format(Locale.US, "Los descuentos superan el ingreso bruto ($%.2f).",
                                res.getGrossTotal().doubleValue()));
            }

            payment.setDaysWorked(dto.getDaysWorked() != null ? dto.getDaysWorked() : 30);
            payment.setBaseAmount(calculator.bdPositive(dto.getBaseAmount()).doubleValue());
            payment.setHoursWorked(hoursWorked != null ? hoursWorked.doubleValue() : null);
            payment.setHourlyPay(hourlyPay.doubleValue());
            payment.setCommissions(calculator.bdPositive(dto.getCommissions()).doubleValue());
            payment.setBonuses(calculator.bdPositive(dto.getBonuses()).doubleValue());
            payment.setNightHours(calculator.bdPositive(dto.getNightHours()).doubleValue());
            payment.setNightSurchargeAmount(res.getNightSurchargeAmount().doubleValue());
            payment.setSupplementaryHours50(calculator.bdPositive(dto.getSupplementaryHours50()).doubleValue());
            payment.setSupplementary50Amount(res.getSupplementary50Amount().doubleValue());
            payment.setSupplementaryHours100(calculator.bdPositive(dto.getSupplementaryHours100()).doubleValue());
            payment.setSupplementary100Amount(res.getSupplementary100Amount().doubleValue());
            payment.setExtraordinaryHours100(calculator.bdPositive(dto.getExtraordinaryHours100()).doubleValue());
            payment.setExtraordinary100Amount(res.getExtraordinary100Amount().doubleValue());
            payment.setOvertimePay(res.getTotalOvertimePay().doubleValue());
            payment.setDecimoTerceroAmount(res.getDecimoTerceroAmount().doubleValue());
            payment.setDecimoCuartoAmount(res.getDecimoCuartoAmount().doubleValue());
            payment.setReserveFundAmount(res.getReserveFundAmount().doubleValue());
            payment.setProfitSharingAmount(0.0);
            payment.setGrossTotal(res.getGrossTotal().doubleValue());
            payment.setAdvancesDeducted(advancesDeducted.doubleValue());
            payment.setLoansDeducted(loansDeducted.doubleValue());
            payment.setIessDeduction(res.getIessPersonalBase().doubleValue());
            payment.setDecimosIessPersonalDeduction(res.getDecimosIessPersonal().doubleValue());
            payment.setIncomeTaxDeduction(res.getIncomeTaxDeduction().doubleValue());
            payment.setEmployerIessContribution(res.getEmployerIessBase().doubleValue());
            payment.setIeceContribution(res.getIeceContribution().doubleValue());
            payment.setSecapContribution(res.getSecapContribution().doubleValue());
            payment.setDecimosIessEmployerContribution(res.getDecimosIessEmployer().doubleValue());
            payment.setVacationProvision(res.getVacationProvision().doubleValue());
            payment.setTotalEmployerCost(res.getTotalEmployerCost().doubleValue());
            payment.setIessPersonalRateApplied(res.getAppliedPersonalRate() != null ? res.getAppliedPersonalRate().doubleValue() : null);
            payment.setIessEmployerRateApplied(res.getAppliedEmployerRate() != null ? res.getAppliedEmployerRate().doubleValue() : null);
            payment.setAportaDecimosApplied(res.isAportaDecimosApplied());
            payment.setOtherDeductions(calculator.bdPositive(dto.getOtherDeductions()).doubleValue());
            payment.setNetPaid(res.getNetPaid().doubleValue());
        } else {
            // DECIMO_TERCERO, DECIMO_CUARTO, UTILIDADES, LIQUIDACION
            BigDecimal base = calculator.bdPositive(dto.getBaseAmount());
            BigDecimal d13 = calculator.bdPositive(dto.getDecimoTerceroAmount());
            BigDecimal d14 = calculator.bdPositive(dto.getDecimoCuartoAmount());
            BigDecimal rf = calculator.bdPositive(dto.getReserveFundAmount());
            BigDecimal util = calculator.bdPositive(dto.getProfitSharingAmount());
            BigDecimal bonuses = calculator.bdPositive(dto.getBonuses());
            BigDecimal otherDed = calculator.bdPositive(dto.getOtherDeductions());

            BigDecimal gross = calculator.round2(base.add(d13).add(d14).add(rf).add(util).add(bonuses));
            if (gross.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("El monto del pago debe ser mayor a 0.");
            }

            // Sec. 5.1: si APORTA_DECIMOS está activo y es DECIMO_TERCERO o DECIMO_CUARTO >= fecha vigencia
            BigDecimal decIessPersonal = EcuadorPayrollCalculator.BD_ZERO;
            BigDecimal decIessEmployer = EcuadorPayrollCalculator.BD_ZERO;
            boolean aportaApplied = false;
            LocalDate aportaEff = settings.getAportaDecimosEffectiveDate() != null
                    ? settings.getAportaDecimosEffectiveDate() : LocalDate.of(2027, 1, 1);
            if (("DECIMO_TERCERO".equals(paymentType) || "DECIMO_CUARTO".equals(paymentType))
                    && Boolean.TRUE.equals(emp.getIessAffiliated())
                    && Boolean.TRUE.equals(settings.getAportaDecimos())
                    && !payDate.isBefore(aportaEff)) {
                BigDecimal decBase = "DECIMO_TERCERO".equals(paymentType) ? d13 : d14;
                BigDecimal pRate = BigDecimal.valueOf(settings.getIessPersonalRate());
                BigDecimal eRate = BigDecimal.valueOf(settings.getIessEmployerRate());
                decIessPersonal = calculator.round2(decBase.multiply(pRate).divide(new BigDecimal("100"), 10, RoundingMode.HALF_UP));
                decIessEmployer = calculator.round2(decBase.multiply(eRate).divide(new BigDecimal("100"), 10, RoundingMode.HALF_UP));
                aportaApplied = true;
            }

            BigDecimal net = calculator.round2(gross.subtract(advancesDeducted).subtract(loansDeducted)
                    .subtract(decIessPersonal).subtract(otherDed));
            if (net.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("Los descuentos superan el monto bruto del pago.");
            }

            payment.setDaysWorked(0);
            payment.setBaseAmount(base.doubleValue());
            payment.setHourlyPay(0.0);
            payment.setCommissions(0.0);
            payment.setBonuses(bonuses.doubleValue());
            payment.setOvertimePay(0.0);
            payment.setDecimoTerceroAmount(d13.doubleValue());
            payment.setDecimoCuartoAmount(d14.doubleValue());
            payment.setReserveFundAmount(rf.doubleValue());
            payment.setProfitSharingAmount(util.doubleValue());
            payment.setGrossTotal(gross.doubleValue());
            payment.setAdvancesDeducted(advancesDeducted.doubleValue());
            payment.setLoansDeducted(loansDeducted.doubleValue());
            payment.setIessDeduction(0.0);
            payment.setDecimosIessPersonalDeduction(decIessPersonal.doubleValue());
            payment.setIncomeTaxDeduction(0.0);
            payment.setEmployerIessContribution(0.0);
            payment.setIeceContribution(0.0);
            payment.setSecapContribution(0.0);
            payment.setDecimosIessEmployerContribution(decIessEmployer.doubleValue());
            payment.setVacationProvision(0.0);
            payment.setTotalEmployerCost(calculator.round2(gross.add(decIessEmployer)).doubleValue());
            payment.setAportaDecimosApplied(aportaApplied);
            payment.setOtherDeductions(otherDed.doubleValue());
            payment.setNetPaid(net.doubleValue());
        }

        String method = normalizeMethod(dto.getPaymentMethod());
        String user = (recordedBy != null && !recordedBy.isBlank()) ? recordedBy : "sistema";
        payment.setPaymentMethod(method);
        payment.setRecordedBy(user);
        payment.setNotes(blankToNull(dto.getNotes()));
        payment.setCancelled(false);
        if (executeCashAndLocks) {
            payment.setApprovedBy(user);
            payment.setApprovedAt(AppTime.now());
        }

        PayrollPayment saved = paymentRepository.save(payment);

        if (executeCashAndLocks) {
            finalizePaymentDisbursement(saved, pendingAdvances, activeLoans, user);
            saved = paymentRepository.save(saved);
        }

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("employeeId", emp.getId());
        auditMeta.put("period", period);
        auditMeta.put("workflowStatus", saved.getWorkflowStatus());
        auditMeta.put("grossTotal", saved.getGrossTotal());
        auditMeta.put("netPaid", saved.getNetPaid());
        auditMeta.put("totalEmployerCost", saved.getTotalEmployerCost());
        auditMeta.put("linkedExpenseId", saved.getLinkedExpenseId());
        auditLogService.record("payroll_payments", saved.getId(), "PAYROLL_PAY", null, auditMeta);

        return toPaymentDTO(saved);
    }

    @Override
    @Transactional
    public PayrollPaymentDTO approvePayment(Long id, String approvedBy) {
        PayrollPayment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Rol de pago no encontrado: " + id));
        if (Boolean.TRUE.equals(payment.getCancelled())) {
            throw new IllegalArgumentException("No se puede aprobar un rol anulado.");
        }
        if ("PAGADO".equalsIgnoreCase(payment.getWorkflowStatus())) {
            return toPaymentDTO(payment);
        }
        String user = (approvedBy != null && !approvedBy.isBlank()) ? approvedBy : "sistema";
        payment.setWorkflowStatus("APROBADO");
        payment.setApprovedBy(user);
        payment.setApprovedAt(AppTime.now());
        PayrollPayment saved = paymentRepository.save(payment);

        auditLogService.record("payroll_payments", saved.getId(), "PAYROLL_APPROVE", null,
                Map.of("approvedBy", user, "period", saved.getPeriodLabel(), "netPaid", saved.getNetPaid()));
        return toPaymentDTO(saved);
    }

    @Override
    @Transactional
    public PayrollPaymentDTO markPaymentPaid(Long id, String paymentMethod, LocalDate paymentDate, String performedBy) {
        PayrollPayment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Rol de pago no encontrado: " + id));
        if (Boolean.TRUE.equals(payment.getCancelled())) {
            throw new IllegalArgumentException("No se puede pagar un rol anulado.");
        }
        if ("PAGADO".equalsIgnoreCase(payment.getWorkflowStatus())) {
            return toPaymentDTO(payment);
        }
        String user = (performedBy != null && !performedBy.isBlank()) ? performedBy : "sistema";
        if (paymentMethod != null && !paymentMethod.isBlank()) {
            payment.setPaymentMethod(normalizeMethod(paymentMethod));
        }
        if (paymentDate != null) {
            payment.setPaymentDate(paymentDate);
        }
        if (payment.getApprovedBy() == null) {
            payment.setApprovedBy(user);
            payment.setApprovedAt(AppTime.now());
        }
        payment.setWorkflowStatus("PAGADO");

        List<PayrollAdvance> pendingAdvances = (payment.getAdvancesDeducted() != null && payment.getAdvancesDeducted() > 0)
                ? advanceRepository.findByEmployeeIdAndStatusAndCancelledFalse(payment.getEmployee().getId(), "PENDIENTE")
                : Collections.emptyList();
        List<EmployeeLoan> activeLoans = (payment.getLoansDeducted() != null && payment.getLoansDeducted() > 0)
                ? loanRepository.findByEmployeeIdAndStatusOrderByStartDateAsc(payment.getEmployee().getId(), "ACTIVO")
                : Collections.emptyList();

        finalizePaymentDisbursement(payment, pendingAdvances, activeLoans, user);
        PayrollPayment saved = paymentRepository.save(payment);

        auditLogService.record("payroll_payments", saved.getId(), "PAYROLL_MARK_PAID", null,
                Map.of("performedBy", user, "linkedExpenseId", saved.getLinkedExpenseId(), "netPaid", saved.getNetPaid()));
        return toPaymentDTO(saved);
    }

    private void finalizePaymentDisbursement(
            PayrollPayment payment,
            List<PayrollAdvance> pendingAdvances,
            List<EmployeeLoan> activeLoans,
            String user) {
        for (PayrollAdvance adv : pendingAdvances) {
            adv.setStatus("DESCONTADO");
            adv.setDeductedInPaymentId(payment.getId());
            advanceRepository.save(adv);
        }
        for (EmployeeLoan loan : activeLoans) {
            BigDecimal deduction = loan.getInstallmentAmount().min(loan.getRemainingBalance());
            BigDecimal newRem = calculator.round2(loan.getRemainingBalance().subtract(deduction));
            loan.setInstallmentsPaid((loan.getInstallmentsPaid() != null ? loan.getInstallmentsPaid() : 0) + 1);
            loan.setRemainingBalance(newRem.compareTo(BigDecimal.ZERO) < 0 ? EcuadorPayrollCalculator.BD_ZERO : newRem);
            if (loan.getRemainingBalance().compareTo(BigDecimal.ZERO) == 0) {
                loan.setStatus("PAGADO");
            }
            loanRepository.save(loan);
        }
        if (payment.getNetPaid() != null && payment.getNetPaid() > 0 && payment.getLinkedExpenseId() == null) {
            String typeLabel = switch (payment.getPaymentType()) {
                case "DECIMO_TERCERO" -> "Décimo 13°";
                case "DECIMO_CUARTO" -> "Décimo 14°";
                case "UTILIDADES" -> "Utilidades";
                case "LIQUIDACION" -> "Liquidación / Finiquito";
                default -> "Rol de pago";
            };
            String desc = String.format("%s %s: %s (%s)", typeLabel, payment.getPeriodLabel(),
                    payment.getEmployeeName(), payment.getEmployeePosition());
            ExpenseDTO linkedExpense = financeService.registerExpense(ExpenseDTO.builder()
                    .expenseDate(payment.getPaymentDate())
                    .branchId(payment.getBranch() != null ? payment.getBranch().getId() : null)
                    .categoryCode("PAYROLL")
                    .categoryName("Nómina y Pagos de Personal")
                    .description(desc)
                    .vendorName(payment.getEmployeeName())
                    .amount(payment.getNetPaid())
                    .paymentMethod(payment.getPaymentMethod())
                    .status("PAGADO")
                    .notes(payment.getNotes())
                    .build(), user);
            payment.setLinkedExpenseId(linkedExpense.getId());
        }
    }

    @Override
    @Transactional
    public PayrollPaymentDTO cancelPayment(Long id, String performedBy) {
        PayrollPayment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Rol de pago no encontrado: " + id));
        if (Boolean.TRUE.equals(payment.getCancelled())) {
            return toPaymentDTO(payment);
        }

        payment.setCancelled(true);
        PayrollPayment saved = paymentRepository.save(payment);

        List<PayrollAdvance> deductedAdvances = advanceRepository.findByDeductedInPaymentIdAndCancelledFalse(saved.getId());
        for (PayrollAdvance adv : deductedAdvances) {
            adv.setStatus("PENDIENTE");
            adv.setDeductedInPaymentId(null);
            advanceRepository.save(adv);
        }

        if (saved.getLinkedExpenseId() != null) {
            financeService.cancelExpense(saved.getLinkedExpenseId(), performedBy);
        }

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("period", saved.getPeriodLabel());
        auditMeta.put("netPaid", saved.getNetPaid());
        auditMeta.put("restoredAdvances", deductedAdvances.size());
        auditMeta.put("performedBy", performedBy);
        auditLogService.record("payroll_payments", saved.getId(), "PAYROLL_CANCEL", null, auditMeta);

        return toPaymentDTO(saved);
    }

    // =========================================================================
    // BENEFITS PREVIEW (with 2027 Accrual Split, IR 2027, Unpaid Leaves & Active Loans)
    // =========================================================================

    @Override
    @Transactional
    public Map<String, Object> getEmployeeBenefitsPreview(Long employeeId, LocalDate asOfDate) {
        Employee emp = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Colaborador no encontrado: " + employeeId));
        LocalDate refDate = asOfDate != null ? asOfDate : AppTime.today();
        PayrollSettings settings = resolveSettingsEntityForDate(refDate);
        LocalDate hireDate = emp.getHireDate() != null ? emp.getHireDate() : refDate;

        long totalDaysService = Math.max(0, ChronoUnit.DAYS.between(hireDate, refDate));
        int monthsService = calculateMonthsOfService(hireDate, refDate);
        int yearsService = monthsService / 12;
        boolean eligibleReserveFund = totalDaysService >= 365 || Boolean.TRUE.equals(emp.getReserveFundEligible());

        // Permisos sin sueldo aprobados en el mes de referencia -> sugiere daysWorked exacto
        YearMonth refYm = YearMonth.from(refDate);
        List<EmployeeLeave> monthLeaves = leaveRepository.findApprovedOverlappingPeriod(
                emp.getId(), refYm.atDay(1), refYm.atEndOfMonth());
        int unpaidLeaveDays = 0;
        for (EmployeeLeave lv : monthLeaves) {
            if (Boolean.TRUE.equals(lv.getAffectsPay())) {
                LocalDate ovStart = lv.getStartDate().isBefore(refYm.atDay(1)) ? refYm.atDay(1) : lv.getStartDate();
                LocalDate ovEnd = lv.getEndDate().isAfter(refYm.atEndOfMonth()) ? refYm.atEndOfMonth() : lv.getEndDate();
                if (!ovEnd.isBefore(ovStart)) {
                    unpaidLeaveDays += (int) ChronoUnit.DAYS.between(ovStart, ovEnd) + 1;
                }
            }
        }
        int suggestedDaysWorked = Math.max(0, 30 - Math.min(30, unpaidLeaveDays));

        BigDecimal baseSalary = calculator.bdPositive(emp.getBaseSalary());
        BigDecimal suggestedRegularBase;
        if ("QUINCENAL".equalsIgnoreCase(emp.getPaymentScheme())) {
            suggestedRegularBase = baseSalary.divide(new BigDecimal("2"), 2, RoundingMode.HALF_UP);
        } else if (suggestedDaysWorked < 30) {
            suggestedRegularBase = calculator.round2(baseSalary.multiply(BigDecimal.valueOf(suggestedDaysWorked))
                    .divide(new BigDecimal("30"), 10, RoundingMode.HALF_UP));
        } else {
            suggestedRegularBase = baseSalary;
        }

        // Pending advances & active loans
        List<PayrollAdvance> pendingAdvances = advanceRepository.findByEmployeeIdAndStatusAndCancelledFalse(emp.getId(), "PENDIENTE");
        BigDecimal pendingAdvancesTotal = calculator.round2(pendingAdvances.stream()
                .map(a -> calculator.bdPositive(a.getAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add));

        List<EmployeeLoan> activeLoans = loanRepository.findByEmployeeIdAndStatusOrderByStartDateAsc(emp.getId(), "ACTIVO");
        BigDecimal activeLoansBalance = calculator.round2(activeLoans.stream()
                .map(EmployeeLoan::getRemainingBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal monthlyLoanInstallment = calculator.round2(activeLoans.stream()
                .map(l -> l.getInstallmentAmount().min(l.getRemainingBalance()))
                .reduce(BigDecimal.ZERO, BigDecimal::add));

        // Impuesto a la renta mensual proyectado 2027
        BigDecimal estIessPersonal = Boolean.TRUE.equals(emp.getIessAffiliated())
                ? calculator.round2(baseSalary.multiply(BigDecimal.valueOf(settings.getIessPersonalRate()))
                        .divide(new BigDecimal("100"), 10, RoundingMode.HALF_UP))
                : EcuadorPayrollCalculator.BD_ZERO;
        BigDecimal annualIr = calculator.calculateAnnualIncomeTax2027(
                baseSalary.multiply(new BigDecimal("12")),
                estIessPersonal.multiply(new BigDecimal("12")),
                emp.getFamilyDependentsCount() != null ? emp.getFamilyDependentsCount() : 0,
                calculator.bdPositive(emp.getProjectedAnnualExpenses()),
                BigDecimal.valueOf(settings.getBasicFamilyBasket() != null ? settings.getBasicFamilyBasket() : 800.0));
        BigDecimal suggestedMonthlyIr = annualIr.divide(new BigDecimal("12"), 2, RoundingMode.HALF_UP);

        // Décimo 13° legal period (Dec 1 prev year -> Nov 30) + corte 01-01-2027 (Sec. 5.1)
        LocalDate cutoff2027 = settings.getAportaDecimosEffectiveDate() != null
                ? settings.getAportaDecimosEffectiveDate() : LocalDate.of(2027, 1, 1);

        int d13EndYear = refDate.getYear();
        LocalDate d13Start = LocalDate.of(d13EndYear - 1, 12, 1);
        LocalDate d13End = LocalDate.of(d13EndYear, 11, 30);
        LocalDate d13EffStart = hireDate.isAfter(d13Start) ? hireDate : d13Start;
        LocalDate d13EffEnd = refDate.isBefore(d13End) ? refDate : d13End;
        long d13Days = d13EffEnd.isBefore(d13EffStart) ? 0 : Math.min(365, ChronoUnit.DAYS.between(d13EffStart, d13EffEnd) + 1);
        double d13Months = (d13EffStart.equals(d13Start) && !refDate.isBefore(d13End))
                ? 12.0 : Math.min(12.0, round2(d13Days / 30.4375));

        List<PayrollPayment> periodPayments = paymentRepository.findFiltered(d13Start, d13End, emp.getId(), null);
        BigDecimal recordedAportableSum = calculator.round2(periodPayments.stream()
                .filter(p -> !Boolean.TRUE.equals(p.getCancelled()))
                .filter(p -> "ROL_REGULAR".equalsIgnoreCase(p.getPaymentType()) || p.getPaymentType() == null)
                .map(p -> calculator.bdPositive(p.getBaseAmount()).add(calculator.bdPositive(p.getHourlyPay()))
                        .add(calculator.bdPositive(p.getCommissions())).add(calculator.bdPositive(p.getOvertimePay())))
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal projectedDecimo13 = calculator.round2(baseSalary.multiply(BigDecimal.valueOf(d13Months))
                .divide(new BigDecimal("12"), 10, RoundingMode.HALF_UP));
        BigDecimal suggestedDecimo13 = recordedAportableSum.compareTo(BigDecimal.ZERO) > 0
                ? recordedAportableSum.divide(new BigDecimal("12"), 2, RoundingMode.HALF_UP)
                : projectedDecimo13;
        BigDecimal[] d13Split = calculator.splitAccrualAroundDate(suggestedDecimo13, d13EffStart, d13EffEnd, cutoff2027);

        // Décimo 14° legal period + corte 01-01-2027 (Criterio 5)
        String region = settings.getDecimo14Region() != null ? settings.getDecimo14Region() : "SIERRA_ORIENTE";
        LocalDate d14Start;
        LocalDate d14End;
        if ("COSTA_GALAPAGOS".equalsIgnoreCase(region)) {
            int endYear = refDate.getMonthValue() <= 3 ? refDate.getYear() : refDate.getYear() + 1;
            d14Start = LocalDate.of(endYear - 1, 3, 1);
            d14End = YearMonth.of(endYear, 2).atEndOfMonth();
        } else {
            int endYear = refDate.getMonthValue() <= 8 ? refDate.getYear() : refDate.getYear() + 1;
            d14Start = LocalDate.of(endYear - 1, 8, 1);
            d14End = LocalDate.of(endYear, 7, 31);
        }
        LocalDate d14EffStart = hireDate.isAfter(d14Start) ? hireDate : d14Start;
        LocalDate d14EffEnd = refDate.isBefore(d14End) ? refDate : d14End;
        long d14Days = d14EffEnd.isBefore(d14EffStart) ? 0 : Math.min(365, ChronoUnit.DAYS.between(d14EffStart, d14EffEnd) + 1);
        double d14Months = (d14EffStart.equals(d14Start) && !refDate.isBefore(d14End))
                ? 12.0 : Math.min(12.0, round2(d14Days / 30.4375));
        BigDecimal sbu = BigDecimal.valueOf(settings.getSbuAmount() != null ? settings.getSbuAmount() : 482.0);
        BigDecimal suggestedDecimo14 = (d14Days >= 360)
                ? calculator.round2(sbu)
                : calculator.round2(sbu.multiply(BigDecimal.valueOf(d14Days)).divide(new BigDecimal("365"), 10, RoundingMode.HALF_UP));
        BigDecimal[] d14Split = calculator.splitAccrualAroundDate(suggestedDecimo14, d14EffStart, d14EffEnd, cutoff2027);

        // Vacations balance
        int baseVacDays = settings.getAnnualVacationDays() != null ? settings.getAnnualVacationDays() : 15;
        double vacEarned = calculateEarnedVacationDays(hireDate, refDate, baseVacDays);
        int vacTaken = Optional.ofNullable(vacationRepository.sumTakenDaysForEmployee(emp.getId())).orElse(0);
        int annualEntitlement = baseVacDays + Math.min(15, Math.max(0, yearsService - 5));

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("employeeId", emp.getId());
        res.put("employeeName", emp.getFullName());
        res.put("hireDate", hireDate);
        res.put("asOfDate", refDate);
        res.put("settingsVersionId", settings.getId());
        res.put("sbuApplied", settings.getSbuAmount());
        res.put("aportaDecimosActive", Boolean.TRUE.equals(settings.getAportaDecimos()) && !refDate.isBefore(cutoff2027));
        res.put("monthsOfService", monthsService);
        res.put("yearsOfService", yearsService);
        res.put("tenureLabel", formatTenure(hireDate, refDate));
        res.put("baseSalary", baseSalary.doubleValue());
        res.put("suggestedDaysWorked", suggestedDaysWorked);
        res.put("unpaidLeaveDaysInMonth", unpaidLeaveDays);
        res.put("suggestedRegularBase", suggestedRegularBase.doubleValue());
        res.put("hourlyReference240", baseSalary.divide(new BigDecimal("240"), 4, RoundingMode.HALF_UP).doubleValue());
        res.put("iessAffiliated", Boolean.TRUE.equals(emp.getIessAffiliated()));
        res.put("monthlyizeBenefits", Boolean.TRUE.equals(emp.getMonthlyizeBenefits()));
        res.put("eligibleForReserveFund", eligibleReserveFund);
        res.put("reserveFundMode", emp.getReserveFundMode() != null ? emp.getReserveFundMode() : "ROL_MENSUAL");
        res.put("familyDependentsCount", emp.getFamilyDependentsCount() != null ? emp.getFamilyDependentsCount() : 0);
        res.put("projectedAnnualExpenses", emp.getProjectedAnnualExpenses() != null ? emp.getProjectedAnnualExpenses() : 0.0);
        res.put("suggestedAnnualIncomeTax", annualIr.doubleValue());
        res.put("suggestedMonthlyIncomeTax", suggestedMonthlyIr.doubleValue());
        res.put("pendingAdvancesTotal", pendingAdvancesTotal.doubleValue());
        res.put("pendingAdvancesCount", pendingAdvances.size());
        res.put("activeLoansBalance", activeLoansBalance.doubleValue());
        res.put("activeLoansCount", activeLoans.size());
        res.put("monthlyLoanInstallment", monthlyLoanInstallment.doubleValue());
        res.put("decimo13PeriodLabel", d13Start + " a " + d13End);
        res.put("decimo13DaysWorked", d13Days);
        res.put("decimo13MonthsWorked", d13Months);
        res.put("decimo13RecordedBaseSum", recordedAportableSum.doubleValue());
        res.put("projectedDecimo13", projectedDecimo13.doubleValue());
        res.put("suggestedDecimo13", suggestedDecimo13.doubleValue());
        res.put("decimo13PreCutoffAmount", d13Split[0].doubleValue());
        res.put("decimo13PostCutoffAmount", d13Split[1].doubleValue());
        res.put("decimo13Basis", recordedAportableSum.compareTo(BigDecimal.ZERO) > 0 ? "ROLES_REGISTRADOS" : "PROYECCION_SUELDO_BASE");
        res.put("decimo14Region", region);
        res.put("decimo14PeriodLabel", d14Start + " a " + d14End);
        res.put("decimo14DaysWorked", d14Days);
        res.put("decimo14MonthsWorked", d14Months);
        res.put("suggestedDecimo14", suggestedDecimo14.doubleValue());
        res.put("decimo14PreCutoffAmount", d14Split[0].doubleValue());
        res.put("decimo14PostCutoffAmount", d14Split[1].doubleValue());
        res.put("vacationAnnualEntitlement", annualEntitlement);
        res.put("vacationEarnedDays", vacEarned);
        res.put("vacationTakenDays", vacTaken);
        res.put("vacationAvailableDays", round2(vacEarned - vacTaken));
        return res;
    }

    // =========================================================================
    // VACATIONS (Art. 69)
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public List<EmployeeVacationDTO> getVacations(Long employeeId) {
        return vacationRepository.findByEmployeeFilter(employeeId).stream()
                .map(this::toVacationDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public EmployeeVacationDTO registerVacation(EmployeeVacationDTO dto, String recordedBy) {
        if (dto.getEmployeeId() == null) {
            throw new IllegalArgumentException("Selecciona un colaborador.");
        }
        if (dto.getStartDate() == null || dto.getEndDate() == null) {
            throw new IllegalArgumentException("Las fechas de inicio y fin son obligatorias.");
        }
        if (dto.getEndDate().isBefore(dto.getStartDate())) {
            throw new IllegalArgumentException("La fecha de fin no puede ser anterior a la fecha de inicio.");
        }
        Employee emp = employeeRepository.findById(dto.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Colaborador no encontrado: " + dto.getEmployeeId()));

        if (vacationRepository.existsOverlapping(emp.getId(), dto.getStartDate(), dto.getEndDate())) {
            throw new IllegalArgumentException("El colaborador ya tiene vacaciones registradas que se cruzan con esas fechas.");
        }

        int daysCount = (int) ChronoUnit.DAYS.between(dto.getStartDate(), dto.getEndDate()) + 1;
        String status = (dto.getStatus() != null && ALLOWED_VACATION_STATUSES.contains(dto.getStatus().trim().toUpperCase()))
                ? dto.getStatus().trim().toUpperCase()
                : "APROBADA";

        EmployeeVacation vac = new EmployeeVacation();
        vac.setEmployee(emp);
        vac.setEmployeeName(emp.getFullName());
        vac.setStartDate(dto.getStartDate());
        vac.setEndDate(dto.getEndDate());
        vac.setDaysCount(daysCount);
        vac.setStatus(status);
        vac.setRecordedBy(recordedBy != null && !recordedBy.isBlank() ? recordedBy : "sistema");
        vac.setNotes(blankToNull(dto.getNotes()));

        EmployeeVacation saved = vacationRepository.save(vac);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("employeeId", emp.getId());
        auditMeta.put("startDate", saved.getStartDate().toString());
        auditMeta.put("endDate", saved.getEndDate().toString());
        auditMeta.put("daysCount", daysCount);
        auditMeta.put("status", status);
        auditLogService.record("employee_vacations", saved.getId(), "VACATION_CREATE", null, auditMeta);

        return toVacationDTO(saved);
    }

    @Override
    @Transactional
    public EmployeeVacationDTO updateVacationStatus(Long id, String status, String performedBy) {
        EmployeeVacation vac = vacationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Registro de vacaciones no encontrado: " + id));
        String norm = status != null ? status.trim().toUpperCase() : "";
        if (!ALLOWED_VACATION_STATUSES.contains(norm)) {
            throw new IllegalArgumentException("Estado de vacaciones no válido: " + status);
        }
        vac.setStatus(norm);
        EmployeeVacation saved = vacationRepository.save(vac);

        auditLogService.record("employee_vacations", saved.getId(), "VACATION_STATUS", null,
                Map.of("status", norm, "performedBy", performedBy != null ? performedBy : "sistema"));
        return toVacationDTO(saved);
    }

    // =========================================================================
    // LEAVES & PERMISSIONS (Sec. 6.5 PER-02 a PER-05)
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public List<EmployeeLeaveDTO> getLeaves(Long employeeId) {
        return leaveRepository.findByEmployeeFilter(employeeId).stream()
                .map(this::toLeaveDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public EmployeeLeaveDTO registerLeave(EmployeeLeaveDTO dto, String recordedBy) {
        if (dto.getEmployeeId() == null) {
            throw new IllegalArgumentException("Selecciona un colaborador.");
        }
        if (dto.getStartDate() == null || dto.getEndDate() == null || dto.getEndDate().isBefore(dto.getStartDate())) {
            throw new IllegalArgumentException("Rango de fechas inválido para el permiso o licencia.");
        }
        Employee emp = employeeRepository.findById(dto.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Colaborador no encontrado: " + dto.getEmployeeId()));

        String leaveType = (dto.getLeaveType() != null && ALLOWED_LEAVE_TYPES.contains(dto.getLeaveType().trim().toUpperCase()))
                ? dto.getLeaveType().trim().toUpperCase()
                : "PERMISO_CON_SUELDO";
        int daysCount = (int) ChronoUnit.DAYS.between(dto.getStartDate(), dto.getEndDate()) + 1;

        boolean defaultAffectsPay = "PERMISO_SIN_SUELDO".equals(leaveType) || "ENFERMEDAD_IESS".equals(leaveType);
        BigDecimal defaultEmployerPct = switch (leaveType) {
            case "PERMISO_SIN_SUELDO", "ENFERMEDAD_IESS" -> EcuadorPayrollCalculator.BD_ZERO;
            case "ENFERMEDAD_EMPLEADOR" -> new BigDecimal("50.00");
            case "MATERNIDAD" -> new BigDecimal("25.00");
            default -> new BigDecimal("100.00");
        };

        String status = (dto.getStatus() != null && ALLOWED_LEAVE_STATUSES.contains(dto.getStatus().trim().toUpperCase()))
                ? dto.getStatus().trim().toUpperCase()
                : "APROBADA";
        String user = (recordedBy != null && !recordedBy.isBlank()) ? recordedBy : "sistema";

        EmployeeLeave leave = new EmployeeLeave();
        leave.setEmployee(emp);
        leave.setEmployeeName(emp.getFullName());
        leave.setLeaveType(leaveType);
        leave.setStartDate(dto.getStartDate());
        leave.setEndDate(dto.getEndDate());
        leave.setDaysCount(daysCount);
        leave.setAffectsPay(dto.getAffectsPay() != null ? dto.getAffectsPay() : defaultAffectsPay);
        leave.setEmployerPayPercentage(dto.getEmployerPayPercentage() != null ? dto.getEmployerPayPercentage() : defaultEmployerPct);
        leave.setStatus(status);
        leave.setSupportDocument(blankToNull(dto.getSupportDocument()));
        leave.setRecordedBy(user);
        if ("APROBADA".equals(status)) {
            leave.setApprovedBy(user);
        }
        leave.setNotes(blankToNull(dto.getNotes()));

        EmployeeLeave saved = leaveRepository.save(leave);
        auditLogService.record("payroll_employee_leaves", saved.getId(), "LEAVE_CREATE", null,
                Map.of("employeeId", emp.getId(), "leaveType", leaveType, "daysCount", daysCount, "affectsPay", saved.getAffectsPay()));
        return toLeaveDTO(saved);
    }

    @Override
    @Transactional
    public EmployeeLeaveDTO updateLeaveStatus(Long id, String status, String performedBy) {
        EmployeeLeave leave = leaveRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Permiso o licencia no encontrado: " + id));
        String norm = status != null ? status.trim().toUpperCase() : "";
        if (!ALLOWED_LEAVE_STATUSES.contains(norm)) {
            throw new IllegalArgumentException("Estado de permiso inválido: " + status);
        }
        leave.setStatus(norm);
        if ("APROBADA".equals(norm)) {
            leave.setApprovedBy(performedBy != null ? performedBy : "sistema");
        }
        EmployeeLeave saved = leaveRepository.save(leave);
        auditLogService.record("payroll_employee_leaves", saved.getId(), "LEAVE_STATUS", null,
                Map.of("status", norm, "performedBy", performedBy != null ? performedBy : "sistema"));
        return toLeaveDTO(saved);
    }

    // =========================================================================
    // EXACT PROFIT SHARING (10% DAYS + 5% DEPENDENTS, CAP 24 SBU)
    // =========================================================================

    @Override
    @Transactional
    public ProfitSharingPreviewDTO previewProfitSharing(int fiscalYear, BigDecimal companyNetProfit) {
        PayrollSettings settings = resolveSettingsEntityForDate(LocalDate.of(fiscalYear, 12, 31));
        List<Employee> all = employeeRepository.findAllWithBranch();
        return calculator.calculateProfitSharing(fiscalYear, companyNetProfit, all, settings);
    }

    // =========================================================================
    // SETTLEMENT / FINIQUITO BY CAUSAL (Sec. 6.11)
    // =========================================================================

    @Override
    @Transactional
    public SettlementPreviewDTO previewSettlement(Long employeeId, LocalDate terminationDate, String causal) {
        Employee emp = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Colaborador no encontrado: " + employeeId));
        LocalDate exitDate = terminationDate != null ? terminationDate : AppTime.today();
        PayrollSettings settings = resolveSettingsEntityForDate(exitDate);

        int baseVacDays = settings.getAnnualVacationDays() != null ? settings.getAnnualVacationDays() : 15;
        LocalDate hire = emp.getHireDate() != null ? emp.getHireDate() : exitDate;
        double earnedVac = calculateEarnedVacationDays(hire, exitDate, baseVacDays);
        int takenVac = Optional.ofNullable(vacationRepository.sumTakenDaysForEmployee(emp.getId())).orElse(0);
        BigDecimal availableVac = BigDecimal.valueOf(Math.max(0.0, round2(earnedVac - takenVac)));

        BigDecimal pendingAdvances = advanceRepository.findByEmployeeIdAndStatusAndCancelledFalse(emp.getId(), "PENDIENTE")
                .stream().map(a -> calculator.bdPositive(a.getAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal activeLoans = loanRepository.findByEmployeeIdAndStatusOrderByStartDateAsc(emp.getId(), "ACTIVO")
                .stream().map(EmployeeLoan::getRemainingBalance).reduce(BigDecimal.ZERO, BigDecimal::add);

        return calculator.calculateSettlement(emp, exitDate, causal, availableVac, pendingAdvances, activeLoans, settings);
    }

    @Override
    @Transactional
    public PayrollPaymentDTO executeSettlement(SettlementPreviewDTO request, String recordedBy) {
        if (request.getEmployeeId() == null) {
            throw new IllegalArgumentException("Selecciona un colaborador para liquidar.");
        }
        Employee emp = employeeRepository.findById(request.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Colaborador no encontrado: " + request.getEmployeeId()));
        LocalDate exitDate = request.getTerminationDate() != null ? request.getTerminationDate() : AppTime.today();
        String causal = request.getCausal() != null ? request.getCausal().trim().toUpperCase() : "RENUNCIA_VOLUNTARIA";

        SettlementPreviewDTO calc = previewSettlement(emp.getId(), exitDate, causal);

        // Registrar comprobante de LIQUIDACION
        BigDecimal indemnitiesAndVac = calc.getUnusedVacationAmount()
                .add(calc.getDesahucioIndemnity())
                .add(calc.getDespidoIndemnity());

        PayrollPaymentDTO paymentReq = PayrollPaymentDTO.builder()
                .employeeId(emp.getId())
                .branchId(emp.getBranch() != null ? emp.getBranch().getId() : null)
                .paymentType("LIQUIDACION")
                .periodLabel("FINIQ-" + exitDate.toString().substring(0, 7))
                .paymentDate(exitDate)
                .workflowStatus("PAGADO")
                .baseAmount(calc.getPendingSalaryAmount().doubleValue())
                .decimoTerceroAmount(calc.getProportionalDecimo13().doubleValue())
                .decimoCuartoAmount(calc.getProportionalDecimo14().doubleValue())
                .bonuses(indemnitiesAndVac.doubleValue())
                .autoDeductPendingAdvances(calc.getPendingAdvancesDeduction().compareTo(BigDecimal.ZERO) > 0)
                .loansDeducted(calc.getActiveLoansDeduction().doubleValue())
                .paymentMethod(request.getPaymentMethod() != null ? request.getPaymentMethod() : "TRANSFERENCIA")
                .notes("Finiquito causal " + causal + (request.getNotes() != null && !request.getNotes().isBlank() ? " — " + request.getNotes() : ""))
                .build();

        PayrollPaymentDTO paid = registerPayment(paymentReq, recordedBy);

        // Liquidar saldos de préstamos activos
        for (EmployeeLoan loan : loanRepository.findByEmployeeIdAndStatusOrderByStartDateAsc(emp.getId(), "ACTIVO")) {
            loan.setRemainingBalance(EcuadorPayrollCalculator.BD_ZERO);
            loan.setStatus("PAGADO");
            loanRepository.save(loan);
        }

        // Marcar colaborador inactivo con fecha de salida (bloquea pagos posteriores)
        emp.setIsActive(false);
        emp.setTerminationDate(exitDate);
        emp.setTerminationReason(causal);
        employeeRepository.save(emp);

        auditLogService.record("employees", emp.getId(), "EMPLOYEE_SETTLEMENT", null,
                Map.of("terminationDate", exitDate.toString(), "causal", causal,
                        "netSettlement", paid.getNetPaid(), "paymentId", paid.getId()));
        return paid;
    }

    // =========================================================================
    // SUMMARY
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getPayrollSummary(LocalDate fromDate, LocalDate toDate, Long branchId) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();

        List<PayrollPayment> payments = paymentRepository.findFiltered(start, end, null, branchId);
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalNetPaid = BigDecimal.ZERO;
        BigDecimal totalAdvancesDeducted = BigDecimal.ZERO;
        BigDecimal totalLoansDeducted = BigDecimal.ZERO;
        BigDecimal totalEmployeeIess = BigDecimal.ZERO;
        BigDecimal totalEmployerIess = BigDecimal.ZERO;
        BigDecimal totalIncomeTax = BigDecimal.ZERO;
        BigDecimal totalLegalBenefits = BigDecimal.ZERO;
        BigDecimal totalEmployerCost = BigDecimal.ZERO;
        int paymentCount = 0;
        int draftCount = 0;

        for (PayrollPayment p : payments) {
            if (Boolean.TRUE.equals(p.getCancelled())) continue;
            if (!"PAGADO".equalsIgnoreCase(p.getWorkflowStatus()) && p.getWorkflowStatus() != null) {
                draftCount++;
                continue;
            }
            totalGross = totalGross.add(calculator.bdPositive(p.getGrossTotal()));
            totalNetPaid = totalNetPaid.add(calculator.bdPositive(p.getNetPaid()));
            totalAdvancesDeducted = totalAdvancesDeducted.add(calculator.bdPositive(p.getAdvancesDeducted()));
            totalLoansDeducted = totalLoansDeducted.add(calculator.bdPositive(p.getLoansDeducted()));
            totalEmployeeIess = totalEmployeeIess.add(calculator.bdPositive(p.getIessDeduction()))
                    .add(calculator.bdPositive(p.getDecimosIessPersonalDeduction()));
            BigDecimal empPat = calculator.bdPositive(p.getEmployerIessContribution())
                    .add(calculator.bdPositive(p.getIeceContribution()))
                    .add(calculator.bdPositive(p.getSecapContribution()))
                    .add(calculator.bdPositive(p.getDecimosIessEmployerContribution()));
            totalEmployerIess = totalEmployerIess.add(empPat);
            totalIncomeTax = totalIncomeTax.add(calculator.bdPositive(p.getIncomeTaxDeduction()));
            totalLegalBenefits = totalLegalBenefits
                    .add(calculator.bdPositive(p.getDecimoTerceroAmount()))
                    .add(calculator.bdPositive(p.getDecimoCuartoAmount()))
                    .add(calculator.bdPositive(p.getReserveFundAmount()))
                    .add(calculator.bdPositive(p.getProfitSharingAmount()));
            BigDecimal rowCost = p.getTotalEmployerCost() != null && p.getTotalEmployerCost() > 0
                    ? BigDecimal.valueOf(p.getTotalEmployerCost())
                    : calculator.bdPositive(p.getGrossTotal()).add(empPat);
            totalEmployerCost = totalEmployerCost.add(rowCost);
            paymentCount++;
        }

        double pendingAdvancesTotal = 0;
        int pendingAdvancesCount = 0;
        for (Object[] row : advanceRepository.summarizePendingByEmployee()) {
            pendingAdvancesCount += ((Number) row[1]).intValue();
            pendingAdvancesTotal += ((Number) row[2]).doubleValue();
        }

        long activeEmployees = employeeRepository.findAllWithBranch().stream()
                .filter(e -> !Boolean.FALSE.equals(e.getIsActive()))
                .count();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("fromDate", start);
        res.put("toDate", end);
        res.put("activeEmployees", activeEmployees);
        res.put("paymentCount", paymentCount);
        res.put("draftOrPendingCount", draftCount);
        res.put("totalGross", calculator.round2(totalGross).doubleValue());
        res.put("totalNetPaid", calculator.round2(totalNetPaid).doubleValue());
        res.put("totalAdvancesDeducted", calculator.round2(totalAdvancesDeducted).doubleValue());
        res.put("totalLoansDeducted", calculator.round2(totalLoansDeducted).doubleValue());
        res.put("totalEmployeeIess", calculator.round2(totalEmployeeIess).doubleValue());
        res.put("totalEmployerIess", calculator.round2(totalEmployerIess).doubleValue());
        res.put("totalIessPayable", calculator.round2(totalEmployeeIess.add(totalEmployerIess)).doubleValue());
        res.put("totalIncomeTax", calculator.round2(totalIncomeTax).doubleValue());
        res.put("totalLegalBenefits", calculator.round2(totalLegalBenefits).doubleValue());
        res.put("totalEmployerCost", calculator.round2(totalEmployerCost).doubleValue());
        res.put("pendingAdvancesTotal", round2(pendingAdvancesTotal));
        res.put("pendingAdvancesCount", pendingAdvancesCount);
        return res;
    }

    // =========================================================================
    // HELPERS & MAPPERS
    // =========================================================================

    private int calculateMonthsOfService(LocalDate hireDate, LocalDate asOfDate) {
        if (hireDate == null || asOfDate == null || hireDate.isAfter(asOfDate)) return 0;
        Period p = Period.between(hireDate, asOfDate);
        return Math.max(0, p.getYears() * 12 + p.getMonths());
    }

    private String formatTenure(LocalDate hireDate, LocalDate asOfDate) {
        if (hireDate == null || asOfDate == null || hireDate.isAfter(asOfDate)) return "Recién ingresado";
        Period p = Period.between(hireDate, asOfDate);
        if (p.getYears() == 0 && p.getMonths() == 0) {
            return p.getDays() <= 1 ? "Menos de 1 mes" : p.getDays() + " días";
        }
        List<String> parts = new ArrayList<>();
        if (p.getYears() > 0) parts.add(p.getYears() + (p.getYears() == 1 ? " año" : " años"));
        if (p.getMonths() > 0) parts.add(p.getMonths() + (p.getMonths() == 1 ? " mes" : " meses"));
        return String.join(", ", parts);
    }

    private double calculateEarnedVacationDays(LocalDate hireDate, LocalDate asOfDate, int baseAnnualDays) {
        if (hireDate == null || asOfDate == null || hireDate.isAfter(asOfDate)) return 0.0;
        long totalDays = ChronoUnit.DAYS.between(hireDate, asOfDate);
        int fullYears = (int) (totalDays / 365L);
        long remainderDays = totalDays % 365L;

        double earned = 0.0;
        for (int year = 1; year <= fullYears; year++) {
            int extra = Math.min(15, Math.max(0, year - 5));
            earned += (baseAnnualDays + extra);
        }
        int currentYearExtra = Math.min(15, Math.max(0, (fullYears + 1) - 5));
        earned += (baseAnnualDays + currentYearExtra) * (remainderDays / 365.0);
        return round2(earned);
    }

    private String normalizeMethod(String method) {
        if (method == null || method.isBlank()) return "TRANSFERENCIA";
        String m = method.trim().toUpperCase();
        return ALLOWED_METHODS.contains(m) ? m : "TRANSFERENCIA";
    }

    private String normalizeScheme(String scheme) {
        if (scheme == null || scheme.isBlank()) return "MENSUAL";
        String s = scheme.trim().toUpperCase();
        return ALLOWED_SCHEMES.contains(s) ? s : "MENSUAL";
    }

    private String normalizeContractType(String ct) {
        if (ct == null || ct.isBlank()) return "INDEFINIDO";
        String c = ct.trim().toUpperCase();
        return ALLOWED_CONTRACT_TYPES.contains(c) ? c : "INDEFINIDO";
    }

    private String normalizePaymentType(String type) {
        if (type == null || type.isBlank()) return "ROL_REGULAR";
        String t = type.trim().toUpperCase();
        return ALLOWED_PAYMENT_TYPES.contains(t) ? t : "ROL_REGULAR";
    }

    private String normalizeWorkflowStatus(String status) {
        if (status == null || status.isBlank()) return "PAGADO";
        String s = status.trim().toUpperCase();
        return ALLOWED_WORKFLOW_STATUSES.contains(s) ? s : "PAGADO";
    }

    private String blankToNull(String value) {
        return (value != null && !value.isBlank()) ? value.trim() : null;
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private PayrollSettingsDTO toSettingsDTO(PayrollSettings s) {
        return PayrollSettingsDTO.builder()
                .id(s.getId())
                .sbuAmount(s.getSbuAmount())
                .iessPersonalRate(s.getIessPersonalRate())
                .iessEmployerRate(s.getIessEmployerRate())
                .ieceRate(s.getIeceRate() != null ? s.getIeceRate() : 0.50)
                .secapRate(s.getSecapRate() != null ? s.getSecapRate() : 0.50)
                .reserveFundRate(s.getReserveFundRate())
                .profitSharingRate(s.getProfitSharingRate())
                .decimo14Region(s.getDecimo14Region() != null ? s.getDecimo14Region() : "SIERRA_ORIENTE")
                .annualVacationDays(s.getAnnualVacationDays() != null ? s.getAnnualVacationDays() : 15)
                .aportaDecimos(Boolean.TRUE.equals(s.getAportaDecimos()))
                .aportaDecimosEffectiveDate(s.getAportaDecimosEffectiveDate() != null
                        ? s.getAportaDecimosEffectiveDate() : LocalDate.of(2027, 1, 1))
                .defaultIvaRate(s.getDefaultIvaRate() != null ? s.getDefaultIvaRate() : 15.0)
                .companySriStatus(s.getCompanySriStatus() != null ? s.getCompanySriStatus() : "AGENTE_RETENCION")
                .basicFamilyBasket(s.getBasicFamilyBasket() != null ? s.getBasicFamilyBasket() : 800.0)
                .effectiveYear(s.getEffectiveYear())
                .effectiveFrom(s.getEffectiveFrom() != null
                        ? s.getEffectiveFrom() : LocalDate.of(s.getEffectiveYear() != null ? s.getEffectiveYear() : 2026, 1, 1))
                .effectiveTo(s.getEffectiveTo())
                .legalReference(s.getLegalReference())
                .approvedBy(s.getApprovedBy())
                .notes(s.getNotes())
                .build();
    }

    private EmployeeDTO toEmployeeDTO(Employee e) {
        return EmployeeDTO.builder()
                .id(e.getId())
                .fullName(e.getFullName())
                .documentId(e.getDocumentId())
                .position(e.getPosition())
                .phone(e.getPhone())
                .email(e.getEmail())
                .branchId(e.getBranch() != null ? e.getBranch().getId() : null)
                .branchName(e.getBranch() != null ? e.getBranch().getName() : null)
                .linkedUserId(e.getLinkedUserId())
                .paymentScheme(e.getPaymentScheme())
                .contractType(e.getContractType() != null ? e.getContractType() : "INDEFINIDO")
                .baseSalary(e.getBaseSalary())
                .hourlyRate(e.getHourlyRate())
                .iessAffiliated(Boolean.TRUE.equals(e.getIessAffiliated()))
                .monthlyizeBenefits(Boolean.TRUE.equals(e.getMonthlyizeBenefits()))
                .reserveFundEligible(Boolean.TRUE.equals(e.getReserveFundEligible()))
                .reserveFundMode(e.getReserveFundMode() != null ? e.getReserveFundMode() : "ROL_MENSUAL")
                .familyDependentsCount(e.getFamilyDependentsCount() != null ? e.getFamilyDependentsCount() : 0)
                .projectedAnnualExpenses(e.getProjectedAnnualExpenses() != null ? e.getProjectedAnnualExpenses() : 0.0)
                .hireDate(e.getHireDate())
                .terminationDate(e.getTerminationDate())
                .terminationReason(e.getTerminationReason())
                .emergencyContact(e.getEmergencyContact())
                .bankAccountInfo(e.getBankAccountInfo())
                .notes(e.getNotes())
                .isActive(Boolean.TRUE.equals(e.getIsActive()))
                .build();
    }

    private PayrollAdvanceDTO toAdvanceDTO(PayrollAdvance a) {
        return PayrollAdvanceDTO.builder()
                .id(a.getId())
                .employeeId(a.getEmployee() != null ? a.getEmployee().getId() : null)
                .employeeName(a.getEmployeeName())
                .branchId(a.getBranch() != null ? a.getBranch().getId() : null)
                .branchName(a.getBranch() != null ? a.getBranch().getName() : null)
                .advanceDate(a.getAdvanceDate())
                .amount(a.getAmount())
                .paymentMethod(a.getPaymentMethod())
                .status(a.getStatus())
                .deductedInPaymentId(a.getDeductedInPaymentId())
                .linkedExpenseId(a.getLinkedExpenseId())
                .recordedBy(a.getRecordedBy())
                .notes(a.getNotes())
                .cancelled(Boolean.TRUE.equals(a.getCancelled()))
                .build();
    }

    private EmployeeLoanDTO toLoanDTO(EmployeeLoan l) {
        return EmployeeLoanDTO.builder()
                .id(l.getId())
                .employeeId(l.getEmployee() != null ? l.getEmployee().getId() : null)
                .employeeName(l.getEmployeeName())
                .branchId(l.getBranch() != null ? l.getBranch().getId() : null)
                .branchName(l.getBranch() != null ? l.getBranch().getName() : null)
                .loanType(l.getLoanType())
                .startDate(l.getStartDate())
                .totalAmount(l.getTotalAmount())
                .installmentsTotal(l.getInstallmentsTotal())
                .installmentsPaid(l.getInstallmentsPaid())
                .installmentAmount(l.getInstallmentAmount())
                .remainingBalance(l.getRemainingBalance())
                .paymentMethod(l.getPaymentMethod())
                .referenceDocument(l.getReferenceDocument())
                .status(l.getStatus())
                .linkedExpenseId(l.getLinkedExpenseId())
                .recordedBy(l.getRecordedBy())
                .notes(l.getNotes())
                .build();
    }

    private EmployeeVacationDTO toVacationDTO(EmployeeVacation v) {
        return EmployeeVacationDTO.builder()
                .id(v.getId())
                .employeeId(v.getEmployee() != null ? v.getEmployee().getId() : null)
                .employeeName(v.getEmployeeName())
                .startDate(v.getStartDate())
                .endDate(v.getEndDate())
                .daysCount(v.getDaysCount())
                .status(v.getStatus())
                .recordedBy(v.getRecordedBy())
                .notes(v.getNotes())
                .build();
    }

    private EmployeeLeaveDTO toLeaveDTO(EmployeeLeave l) {
        return EmployeeLeaveDTO.builder()
                .id(l.getId())
                .employeeId(l.getEmployee() != null ? l.getEmployee().getId() : null)
                .employeeName(l.getEmployeeName())
                .leaveType(l.getLeaveType())
                .startDate(l.getStartDate())
                .endDate(l.getEndDate())
                .daysCount(l.getDaysCount())
                .affectsPay(Boolean.TRUE.equals(l.getAffectsPay()))
                .employerPayPercentage(l.getEmployerPayPercentage())
                .status(l.getStatus())
                .supportDocument(l.getSupportDocument())
                .recordedBy(l.getRecordedBy())
                .approvedBy(l.getApprovedBy())
                .notes(l.getNotes())
                .build();
    }

    private PayrollPaymentDTO toPaymentDTO(PayrollPayment p) {
        return PayrollPaymentDTO.builder()
                .id(p.getId())
                .employeeId(p.getEmployee() != null ? p.getEmployee().getId() : null)
                .employeeName(p.getEmployeeName())
                .employeeDoc(p.getEmployeeDoc())
                .employeePosition(p.getEmployeePosition())
                .branchId(p.getBranch() != null ? p.getBranch().getId() : null)
                .branchName(p.getBranch() != null ? p.getBranch().getName() : null)
                .periodLabel(p.getPeriodLabel())
                .paymentType(p.getPaymentType() != null ? p.getPaymentType() : "ROL_REGULAR")
                .paymentDate(p.getPaymentDate())
                .paymentDateTime(p.getPaymentDateTime())
                .workflowStatus(p.getWorkflowStatus() != null ? p.getWorkflowStatus() : "PAGADO")
                .approvedBy(p.getApprovedBy())
                .approvedAt(p.getApprovedAt())
                .daysWorked(p.getDaysWorked() != null ? p.getDaysWorked() : 30)
                .baseAmount(p.getBaseAmount())
                .hoursWorked(p.getHoursWorked())
                .hourlyPay(p.getHourlyPay())
                .commissions(p.getCommissions())
                .bonuses(p.getBonuses())
                .overtimePay(p.getOvertimePay())
                .nightHours(p.getNightHours() != null ? p.getNightHours() : 0.0)
                .nightSurchargeAmount(p.getNightSurchargeAmount() != null ? p.getNightSurchargeAmount() : 0.0)
                .supplementaryHours50(p.getSupplementaryHours50() != null ? p.getSupplementaryHours50() : 0.0)
                .supplementary50Amount(p.getSupplementary50Amount() != null ? p.getSupplementary50Amount() : 0.0)
                .supplementaryHours100(p.getSupplementaryHours100() != null ? p.getSupplementaryHours100() : 0.0)
                .supplementary100Amount(p.getSupplementary100Amount() != null ? p.getSupplementary100Amount() : 0.0)
                .extraordinaryHours100(p.getExtraordinaryHours100() != null ? p.getExtraordinaryHours100() : 0.0)
                .extraordinary100Amount(p.getExtraordinary100Amount() != null ? p.getExtraordinary100Amount() : 0.0)
                .decimoTerceroAmount(p.getDecimoTerceroAmount() != null ? p.getDecimoTerceroAmount() : 0.0)
                .decimoCuartoAmount(p.getDecimoCuartoAmount() != null ? p.getDecimoCuartoAmount() : 0.0)
                .reserveFundAmount(p.getReserveFundAmount() != null ? p.getReserveFundAmount() : 0.0)
                .profitSharingAmount(p.getProfitSharingAmount() != null ? p.getProfitSharingAmount() : 0.0)
                .grossTotal(p.getGrossTotal())
                .advancesDeducted(p.getAdvancesDeducted())
                .loansDeducted(p.getLoansDeducted() != null ? p.getLoansDeducted() : 0.0)
                .iessDeduction(p.getIessDeduction())
                .decimosIessPersonalDeduction(p.getDecimosIessPersonalDeduction() != null ? p.getDecimosIessPersonalDeduction() : 0.0)
                .incomeTaxDeduction(p.getIncomeTaxDeduction() != null ? p.getIncomeTaxDeduction() : 0.0)
                .employerIessContribution(p.getEmployerIessContribution() != null ? p.getEmployerIessContribution() : 0.0)
                .ieceContribution(p.getIeceContribution() != null ? p.getIeceContribution() : 0.0)
                .secapContribution(p.getSecapContribution() != null ? p.getSecapContribution() : 0.0)
                .decimosIessEmployerContribution(p.getDecimosIessEmployerContribution() != null ? p.getDecimosIessEmployerContribution() : 0.0)
                .vacationProvision(p.getVacationProvision() != null ? p.getVacationProvision() : 0.0)
                .totalEmployerCost(p.getTotalEmployerCost() != null ? p.getTotalEmployerCost() : 0.0)
                .iessPersonalRateApplied(p.getIessPersonalRateApplied())
                .iessEmployerRateApplied(p.getIessEmployerRateApplied())
                .aportaDecimosApplied(Boolean.TRUE.equals(p.getAportaDecimosApplied()))
                .settingsVersionId(p.getSettingsVersionId())
                .otherDeductions(p.getOtherDeductions())
                .netPaid(p.getNetPaid())
                .paymentMethod(p.getPaymentMethod())
                .linkedExpenseId(p.getLinkedExpenseId())
                .recordedBy(p.getRecordedBy())
                .notes(p.getNotes())
                .cancelled(Boolean.TRUE.equals(p.getCancelled()))
                .build();
    }
}
