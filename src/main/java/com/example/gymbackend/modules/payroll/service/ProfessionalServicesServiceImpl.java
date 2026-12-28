package com.example.gymbackend.modules.payroll.service;

import com.example.gymbackend.exception.ResourceNotFoundException;
import com.example.gymbackend.model.Branch;
import com.example.gymbackend.modules.finance.dto.ExpenseDTO;
import com.example.gymbackend.modules.finance.service.FinanceService;
import com.example.gymbackend.modules.payroll.dto.ProfessionalInvoiceDTO;
import com.example.gymbackend.modules.payroll.dto.ProfessionalProviderDTO;
import com.example.gymbackend.modules.payroll.model.Employee;
import com.example.gymbackend.modules.payroll.model.PayrollPayment;
import com.example.gymbackend.modules.payroll.model.PayrollSettings;
import com.example.gymbackend.modules.payroll.model.ProfessionalInvoice;
import com.example.gymbackend.modules.payroll.model.ProfessionalProvider;
import com.example.gymbackend.modules.payroll.repository.EmployeeRepository;
import com.example.gymbackend.modules.payroll.repository.PayrollPaymentRepository;
import com.example.gymbackend.modules.payroll.repository.ProfessionalInvoiceRepository;
import com.example.gymbackend.modules.payroll.repository.ProfessionalProviderRepository;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProfessionalServicesServiceImpl implements ProfessionalServicesService {

    private static final Set<String> ALLOWED_PROVIDER_TYPES = Set.of("PERSONA_NATURAL", "SOCIEDAD");
    private static final Set<String> ALLOWED_TAX_REGIMES = Set.of("GENERAL", "RIMPE_EMPRENDEDOR", "RIMPE_NEGOCIO_POPULAR");
    private static final Set<String> ALLOWED_CONCEPTS = Set.of(
            "ENTRENADOR_DEPORTISTA", "PN_INTELECTO", "DOCENCIA_PN", "PN_MANO_OBRA", "SOCIEDAD_SERVICIOS", "OTRO_SERVICIO");
    private static final Set<String> ALLOWED_RATE_TYPES = Set.of("POR_CLASE", "POR_HORA", "VALOR_FIJO", "POR_CLIENTE");
    private static final Set<String> ALLOWED_METHODS = Set.of("TRANSFERENCIA", "EFECTIVO", "TARJETA");

    private final ProfessionalProviderRepository providerRepository;
    private final ProfessionalInvoiceRepository invoiceRepository;
    private final EmployeeRepository employeeRepository;
    private final PayrollPaymentRepository paymentRepository;
    private final BranchRepository branchRepository;
    private final PayrollServiceImpl payrollServiceImpl;
    private final EcuadorPayrollCalculator calculator;
    private final FinanceService financeService;
    private final AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public List<ProfessionalProviderDTO> getProviders(boolean includeInactive) {
        Set<String> employeeIdentityRoots = loadActiveEmployeeIdentityRoots();
        return providerRepository.findAllWithBranch().stream()
                .filter(p -> includeInactive || !Boolean.FALSE.equals(p.getIsActive()))
                .map(p -> toProviderDTO(p, employeeIdentityRoots))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ProfessionalProviderDTO createProvider(ProfessionalProviderDTO dto) {
        if (dto.getFullName() == null || dto.getFullName().isBlank()) {
            throw new IllegalArgumentException("El nombre o razón social del prestador es obligatorio.");
        }
        if (dto.getDocumentOrRuc() == null || dto.getDocumentOrRuc().isBlank()) {
            throw new IllegalArgumentException("El RUC o cédula del prestador es obligatorio.");
        }

        ProfessionalProvider p = new ProfessionalProvider();
        applyProviderFields(p, dto);
        p.setIsActive(dto.getIsActive() == null || dto.getIsActive());

        ProfessionalProvider saved = providerRepository.save(p);
        auditLogService.record("payroll_professional_providers", saved.getId(), "PROVIDER_CREATE", null,
                Map.of("fullName", saved.getFullName(), "ruc", saved.getDocumentOrRuc(), "taxRegime", saved.getTaxRegime()));
        return toProviderDTO(saved, loadActiveEmployeeIdentityRoots());
    }

    @Override
    @Transactional
    public ProfessionalProviderDTO updateProvider(Long id, ProfessionalProviderDTO dto) {
        ProfessionalProvider p = providerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Prestador de servicios no encontrado: " + id));
        applyProviderFields(p, dto);
        if (dto.getIsActive() != null) {
            p.setIsActive(dto.getIsActive());
        }
        ProfessionalProvider saved = providerRepository.save(p);
        auditLogService.record("payroll_professional_providers", saved.getId(), "PROVIDER_UPDATE", null,
                Map.of("fullName", saved.getFullName(), "taxRegime", saved.getTaxRegime(), "isActive", saved.getIsActive()));
        return toProviderDTO(saved, loadActiveEmployeeIdentityRoots());
    }

    private void applyProviderFields(ProfessionalProvider p, ProfessionalProviderDTO dto) {
        if (dto.getFullName() != null && !dto.getFullName().isBlank()) p.setFullName(dto.getFullName().trim());
        if (dto.getDocumentOrRuc() != null && !dto.getDocumentOrRuc().isBlank()) p.setDocumentOrRuc(dto.getDocumentOrRuc().trim());
        if (dto.getProviderType() != null && !dto.getProviderType().isBlank()) {
            String t = dto.getProviderType().trim().toUpperCase();
            p.setProviderType(ALLOWED_PROVIDER_TYPES.contains(t) ? t : "PERSONA_NATURAL");
        }
        if (dto.getTaxRegime() != null && !dto.getTaxRegime().isBlank()) {
            String r = dto.getTaxRegime().trim().toUpperCase();
            p.setTaxRegime(ALLOWED_TAX_REGIMES.contains(r) ? r : "GENERAL");
        }
        if (dto.getDefaultServiceConcept() != null && !dto.getDefaultServiceConcept().isBlank()) {
            String c = dto.getDefaultServiceConcept().trim().toUpperCase();
            p.setDefaultServiceConcept(ALLOWED_CONCEPTS.contains(c) ? c : "ENTRENADOR_DEPORTISTA");
        }
        if (dto.getHasUniversityDegree() != null) p.setHasUniversityDegree(dto.getHasUniversityDegree());
        if (dto.getAccountingRequired() != null) p.setAccountingRequired(dto.getAccountingRequired());
        if (dto.getSpecialty() != null) p.setSpecialty(blankToNull(dto.getSpecialty()));
        if (dto.getContractReference() != null) p.setContractReference(blankToNull(dto.getContractReference()));
        if (dto.getContractRateType() != null && !dto.getContractRateType().isBlank()) {
            String rt = dto.getContractRateType().trim().toUpperCase();
            p.setContractRateType(ALLOWED_RATE_TYPES.contains(rt) ? rt : "POR_CLASE");
        }
        if (dto.getContractRateAmount() != null) p.setContractRateAmount(calculator.round2(dto.getContractRateAmount()));
        if (dto.getPhone() != null) p.setPhone(blankToNull(dto.getPhone()));
        if (dto.getEmail() != null) p.setEmail(blankToNull(dto.getEmail()));
        if (dto.getBankAccountInfo() != null) p.setBankAccountInfo(blankToNull(dto.getBankAccountInfo()));
        if (dto.getBranchId() != null) p.setBranch(branchRepository.findById(dto.getBranchId()).orElse(null));
        if (dto.getHasFixedSchedule() != null) p.setHasFixedSchedule(dto.getHasFixedSchedule());
        if (dto.getHasExclusivity() != null) p.setHasExclusivity(dto.getHasExclusivity());
        if (dto.getIdenticalMonthlyPay() != null) p.setIdenticalMonthlyPay(dto.getIdenticalMonthlyPay());
        if (dto.getPermanentRole() != null) p.setPermanentRole(dto.getPermanentRole());
        if (dto.getRiskReviewNotes() != null) {
            p.setRiskReviewNotes(blankToNull(dto.getRiskReviewNotes()));
            p.setLastRiskReviewDate(AppTime.today());
        }
        if (dto.getNotes() != null) p.setNotes(blankToNull(dto.getNotes()));
    }

    // =========================================================================
    // PROFESSIONAL INVOICES + SRI RETENTIONS (Sec. 6.15 & 7.4)
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public List<ProfessionalInvoiceDTO> getInvoices(LocalDate fromDate, LocalDate toDate, Long providerId) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today().withDayOfMonth(1);
        LocalDate end = toDate != null ? toDate : AppTime.today();
        return invoiceRepository.findFiltered(start, end, providerId).stream()
                .map(this::toInvoiceDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ProfessionalInvoiceDTO previewInvoice(ProfessionalInvoiceDTO dto) {
        if (dto.getProviderId() == null) {
            throw new IllegalArgumentException("Selecciona un prestador de servicios.");
        }
        ProfessionalProvider provider = providerRepository.findById(dto.getProviderId())
                .orElseThrow(() -> new ResourceNotFoundException("Prestador no encontrado: " + dto.getProviderId()));
        LocalDate invDate = dto.getInvoiceDate() != null ? dto.getInvoiceDate() : AppTime.today();
        PayrollSettings settings = payrollServiceImpl.resolveSettingsEntityForDate(invDate);

        String concept = (dto.getServiceConcept() != null && !dto.getServiceConcept().isBlank())
                ? dto.getServiceConcept().trim().toUpperCase()
                : provider.getDefaultServiceConcept();
        BigDecimal ivaRate = dto.getIvaRate() != null
                ? dto.getIvaRate()
                : ("RIMPE_NEGOCIO_POPULAR".equalsIgnoreCase(provider.getTaxRegime())
                        ? EcuadorPayrollCalculator.BD_ZERO
                        : BigDecimal.valueOf(settings.getDefaultIvaRate() != null ? settings.getDefaultIvaRate() : 15.0));

        EcuadorPayrollCalculator.RetentionCalculationResult calc = calculator.calculateProfessionalRetentions(
                provider.getProviderType(),
                provider.getTaxRegime(),
                concept,
                Boolean.TRUE.equals(provider.getHasUniversityDegree()),
                dto.getSubtotal(),
                ivaRate,
                settings.getCompanySriStatus());

        return ProfessionalInvoiceDTO.builder()
                .providerId(provider.getId())
                .providerName(provider.getFullName())
                .providerRuc(provider.getDocumentOrRuc())
                .invoiceDate(invDate)
                .serviceConcept(concept)
                .subtotal(calc.getSubtotal())
                .ivaRate(calc.getIvaRate())
                .ivaAmount(calc.getIvaAmount())
                .totalInvoice(calc.getTotalInvoice())
                .rentaRetentionRate(calc.getRentaRetentionRate())
                .rentaRetentionAmount(calc.getRentaRetentionAmount())
                .ivaRetentionRate(calc.getIvaRetentionRate())
                .ivaRetentionAmount(calc.getIvaRetentionAmount())
                .netToPay(calc.getNetToPay())
                .retentionStatus(calc.isRetentionApplicable() ? "PENDIENTE" : "NO_APLICA")
                .retentionDueDate(calc.isRetentionApplicable() ? invDate.plusDays(5) : null)
                .build();
    }

    @Override
    @Transactional
    public ProfessionalInvoiceDTO registerInvoice(ProfessionalInvoiceDTO dto, String recordedBy) {
        if (dto.getProviderId() == null) {
            throw new IllegalArgumentException("Selecciona un prestador de servicios.");
        }
        if (dto.getInvoiceNumber() == null || dto.getInvoiceNumber().isBlank()) {
            throw new IllegalArgumentException("El número de factura es obligatorio.");
        }
        if (dto.getSubtotal() == null || dto.getSubtotal().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El subtotal de la factura debe ser mayor a 0.");
        }
        ProfessionalProvider provider = providerRepository.findById(dto.getProviderId())
                .orElseThrow(() -> new ResourceNotFoundException("Prestador no encontrado: " + dto.getProviderId()));

        // PRO-05 & Criterio 13: Bloqueo estricto de facturas duplicadas por número o clave de acceso SRI
        if (invoiceRepository.existsActiveByProviderAndInvoiceNumber(provider.getId(), dto.getInvoiceNumber())) {
            throw new IllegalArgumentException(
                    "Factura duplicada: ya existe una factura activa #" + dto.getInvoiceNumber().trim()
                            + " registrada para " + provider.getFullName() + ".");
        }
        if (dto.getSriAccessKey() != null && !dto.getSriAccessKey().isBlank()
                && invoiceRepository.existsActiveBySriAccessKey(dto.getSriAccessKey())) {
            throw new IllegalArgumentException(
                    "Factura duplicada: la clave de acceso SRI ya fue registrada previamente.");
        }

        LocalDate invDate = dto.getInvoiceDate() != null ? dto.getInvoiceDate() : AppTime.today();
        PayrollSettings settings = payrollServiceImpl.resolveSettingsEntityForDate(invDate);
        Branch branch = dto.getBranchId() != null
                ? branchRepository.findById(dto.getBranchId()).orElse(provider.getBranch())
                : provider.getBranch();

        String concept = (dto.getServiceConcept() != null && ALLOWED_CONCEPTS.contains(dto.getServiceConcept().trim().toUpperCase()))
                ? dto.getServiceConcept().trim().toUpperCase()
                : provider.getDefaultServiceConcept();
        BigDecimal ivaRate = dto.getIvaRate() != null
                ? dto.getIvaRate()
                : ("RIMPE_NEGOCIO_POPULAR".equalsIgnoreCase(provider.getTaxRegime())
                        ? EcuadorPayrollCalculator.BD_ZERO
                        : BigDecimal.valueOf(settings.getDefaultIvaRate() != null ? settings.getDefaultIvaRate() : 15.0));

        EcuadorPayrollCalculator.RetentionCalculationResult calc = calculator.calculateProfessionalRetentions(
                provider.getProviderType(),
                provider.getTaxRegime(),
                concept,
                Boolean.TRUE.equals(provider.getHasUniversityDegree()),
                dto.getSubtotal(),
                ivaRate,
                settings.getCompanySriStatus());

        String user = (recordedBy != null && !recordedBy.isBlank()) ? recordedBy : "sistema";
        boolean conformityApproved = Boolean.TRUE.equals(dto.getServiceConformityApproved());

        ProfessionalInvoice inv = new ProfessionalInvoice();
        inv.setProvider(provider);
        inv.setProviderName(provider.getFullName());
        inv.setProviderRuc(provider.getDocumentOrRuc());
        inv.setBranch(branch);
        inv.setInvoiceNumber(dto.getInvoiceNumber().trim());
        inv.setSriAccessKey(blankToNull(dto.getSriAccessKey()));
        inv.setInvoiceDate(invDate);
        inv.setServicePeriod(dto.getServicePeriod() != null && !dto.getServicePeriod().isBlank()
                ? dto.getServicePeriod().trim() : YearMonth.from(invDate).toString());
        inv.setServiceDescription(dto.getServiceDescription() != null && !dto.getServiceDescription().isBlank()
                ? dto.getServiceDescription().trim()
                : "Servicios profesionales (" + (provider.getSpecialty() != null ? provider.getSpecialty() : "Honorarios") + ")");
        inv.setSessionsOrHours(dto.getSessionsOrHours());
        inv.setServiceConcept(concept);
        inv.setSubtotal(calc.getSubtotal());
        inv.setIvaRate(calc.getIvaRate());
        inv.setIvaAmount(calc.getIvaAmount());
        inv.setTotalInvoice(calc.getTotalInvoice());
        inv.setRentaRetentionRate(calc.getRentaRetentionRate());
        inv.setRentaRetentionAmount(calc.getRentaRetentionAmount());
        inv.setIvaRetentionRate(calc.getIvaRetentionRate());
        inv.setIvaRetentionAmount(calc.getIvaRetentionAmount());
        inv.setNetToPay(calc.getNetToPay());
        inv.setRetentionStatus(calc.isRetentionApplicable() ? "PENDIENTE" : "NO_APLICA");
        inv.setRetentionDueDate(calc.isRetentionApplicable() ? invDate.plusDays(5) : null);
        inv.setServiceConformityApproved(conformityApproved);
        if (conformityApproved) {
            inv.setServiceConformityBy(user);
            inv.setServiceConformityAt(AppTime.now());
        }
        inv.setPaymentStatus(conformityApproved ? "CONFORMIDAD_OK" : "REGISTRADA");
        inv.setPaymentMethod(normalizeMethod(dto.getPaymentMethod()));
        inv.setRecordedBy(user);
        inv.setNotes(blankToNull(dto.getNotes()));

        ProfessionalInvoice saved = invoiceRepository.save(inv);

        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("providerId", provider.getId());
        auditMeta.put("invoiceNumber", saved.getInvoiceNumber());
        auditMeta.put("subtotal", saved.getSubtotal());
        auditMeta.put("rentaRetention", saved.getRentaRetentionAmount());
        auditMeta.put("ivaRetention", saved.getIvaRetentionAmount());
        auditMeta.put("netToPay", saved.getNetToPay());
        auditLogService.record("payroll_professional_invoices", saved.getId(), "HONORARIOS_INVOICE_CREATE", null, auditMeta);

        return toInvoiceDTO(saved);
    }

    @Override
    @Transactional
    public ProfessionalInvoiceDTO approveConformity(Long invoiceId, String approvedBy) {
        ProfessionalInvoice inv = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Factura de honorarios no encontrada: " + invoiceId));
        if ("ANULADA".equalsIgnoreCase(inv.getPaymentStatus())) {
            throw new IllegalArgumentException("No se puede dar conformidad a una factura anulada.");
        }
        String user = (approvedBy != null && !approvedBy.isBlank()) ? approvedBy : "sistema";
        inv.setServiceConformityApproved(true);
        inv.setServiceConformityBy(user);
        inv.setServiceConformityAt(AppTime.now());
        if ("REGISTRADA".equalsIgnoreCase(inv.getPaymentStatus())) {
            inv.setPaymentStatus("CONFORMIDAD_OK");
        }
        ProfessionalInvoice saved = invoiceRepository.save(inv);
        auditLogService.record("payroll_professional_invoices", saved.getId(), "HONORARIOS_CONFORMITY", null,
                Map.of("approvedBy", user, "invoiceNumber", saved.getInvoiceNumber()));
        return toInvoiceDTO(saved);
    }

    @Override
    @Transactional
    public ProfessionalInvoiceDTO markRetentionIssued(Long invoiceId, String retentionNumber, LocalDate issuedDate, String performedBy) {
        ProfessionalInvoice inv = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Factura de honorarios no encontrada: " + invoiceId));
        if ("ANULADA".equalsIgnoreCase(inv.getPaymentStatus())) {
            throw new IllegalArgumentException("No se puede emitir retención para una factura anulada.");
        }
        if (retentionNumber == null || retentionNumber.isBlank()) {
            throw new IllegalArgumentException("Ingresa el número de comprobante de retención SRI.");
        }
        inv.setRetentionNumber(retentionNumber.trim());
        inv.setRetentionStatus("EMITIDA");
        inv.setRetentionIssuedDate(issuedDate != null ? issuedDate : AppTime.today());
        ProfessionalInvoice saved = invoiceRepository.save(inv);

        auditLogService.record("payroll_professional_invoices", saved.getId(), "HONORARIOS_RETENTION_ISSUED", null,
                Map.of("retentionNumber", saved.getRetentionNumber(), "performedBy", performedBy != null ? performedBy : "sistema"));
        return toInvoiceDTO(saved);
    }

    @Override
    @Transactional
    public ProfessionalInvoiceDTO payInvoice(Long invoiceId, String paymentMethod, LocalDate paymentDate, String performedBy) {
        ProfessionalInvoice inv = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Factura de honorarios no encontrada: " + invoiceId));
        if ("ANULADA".equalsIgnoreCase(inv.getPaymentStatus())) {
            throw new IllegalArgumentException("No se puede pagar una factura anulada.");
        }
        if ("PAGADA".equalsIgnoreCase(inv.getPaymentStatus())) {
            return toInvoiceDTO(inv);
        }
        // PRO-08 & Criterio 13: Bloqueo obligatorio sin conformidad del servicio
        if (!Boolean.TRUE.equals(inv.getServiceConformityApproved())) {
            throw new IllegalArgumentException(
                    "Bloqueo de control (PRO-08): no se puede pagar la factura #" + inv.getInvoiceNumber()
                            + " sin aprobar primero la conformidad del servicio.");
        }

        LocalDate payDate = paymentDate != null ? paymentDate : AppTime.today();
        String method = normalizeMethod(paymentMethod != null ? paymentMethod : inv.getPaymentMethod());
        String user = (performedBy != null && !performedBy.isBlank()) ? performedBy : "sistema";

        ExpenseDTO expense = financeService.registerExpense(ExpenseDTO.builder()
                .expenseDate(payDate)
                .branchId(inv.getBranch() != null ? inv.getBranch().getId() : null)
                .categoryCode("HONORARIOS")
                .categoryName("Servicios Profesionales / Honorarios")
                .description(String.format("Honorarios Fact. %s: %s (Ret. IR $%.2f / IVA $%.2f)",
                        inv.getInvoiceNumber(), inv.getProviderName(),
                        inv.getRentaRetentionAmount().doubleValue(), inv.getIvaRetentionAmount().doubleValue()))
                .vendorName(inv.getProviderName())
                .invoiceNumber(inv.getInvoiceNumber())
                .amount(inv.getNetToPay().doubleValue())
                .paymentMethod(method)
                .status("PAGADO")
                .notes(inv.getNotes())
                .build(), user);

        inv.setPaymentStatus("PAGADA");
        inv.setPaymentDate(payDate);
        inv.setPaymentMethod(method);
        inv.setLinkedExpenseId(expense.getId());
        ProfessionalInvoice saved = invoiceRepository.save(inv);

        auditLogService.record("payroll_professional_invoices", saved.getId(), "HONORARIOS_PAY", null,
                Map.of("netToPay", saved.getNetToPay(), "linkedExpenseId", expense.getId(), "performedBy", user));
        return toInvoiceDTO(saved);
    }

    @Override
    @Transactional
    public ProfessionalInvoiceDTO cancelInvoice(Long invoiceId, String performedBy) {
        ProfessionalInvoice inv = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Factura de honorarios no encontrada: " + invoiceId));
        if ("ANULADA".equalsIgnoreCase(inv.getPaymentStatus())) {
            return toInvoiceDTO(inv);
        }
        inv.setPaymentStatus("ANULADA");
        if (!"NO_APLICA".equalsIgnoreCase(inv.getRetentionStatus())) {
            inv.setRetentionStatus("ANULADA");
        }
        ProfessionalInvoice saved = invoiceRepository.save(inv);
        if (saved.getLinkedExpenseId() != null) {
            financeService.cancelExpense(saved.getLinkedExpenseId(), performedBy);
        }
        auditLogService.record("payroll_professional_invoices", saved.getId(), "HONORARIOS_CANCEL", null,
                Map.of("invoiceNumber", saved.getInvoiceNumber(), "performedBy", performedBy != null ? performedBy : "sistema"));
        return toInvoiceDTO(saved);
    }

    // =========================================================================
    // COMPLIANCE ALERTS & LEGAL OBLIGATIONS CALENDAR (Sec. 12 & 8.4)
    // =========================================================================

    @Override
    @Transactional
    public List<Map<String, Object>> getComplianceAlerts(LocalDate asOfDate) {
        LocalDate today = asOfDate != null ? asOfDate : AppTime.today();
        PayrollSettings settings = payrollServiceImpl.resolveSettingsEntityForDate(today);
        List<Map<String, Object>> alerts = new ArrayList<>();

        // 1. Retenciones SRI de honorarios pendientes o vencidas (plazo 5 días — PRO-07)
        for (ProfessionalInvoice inv : invoiceRepository.findPendingRetentions()) {
            LocalDate due = inv.getRetentionDueDate() != null ? inv.getRetentionDueDate() : inv.getInvoiceDate().plusDays(5);
            long daysLeft = ChronoUnit.DAYS.between(today, due);
            String severity = daysLeft < 0 ? "CRITICAL" : (daysLeft <= 2 ? "WARNING" : "INFO");
            String msg = daysLeft < 0
                    ? String.format("Retención VENCIDA hace %d día(s): Fact. %s de %s (IR $%.2f / IVA $%.2f).",
                            Math.abs(daysLeft), inv.getInvoiceNumber(), inv.getProviderName(),
                            inv.getRentaRetentionAmount().doubleValue(), inv.getIvaRetentionAmount().doubleValue())
                    : String.format("Emitir retención SRI en %d día(s) (hasta %s): Fact. %s de %s.",
                            daysLeft, due, inv.getInvoiceNumber(), inv.getProviderName());
            alerts.add(buildAlert("PRO-07", severity, "Retención SRI pendiente (5 días)", msg, due));
        }

        // 2. Doble rol empleado + prestador (PRO-13) y riesgo de dependencia laboral alto (PRO-12)
        Set<String> empRoots = loadActiveEmployeeIdentityRoots();
        for (ProfessionalProvider p : providerRepository.findAllWithBranch()) {
            if (Boolean.FALSE.equals(p.getIsActive())) continue;
            String root = calculator.extractIdentityRoot(p.getDocumentOrRuc());
            if (root != null && empRoots.contains(root)) {
                alerts.add(buildAlert("PRO-13", "CRITICAL", "Alerta Doble Rol (Empleado + Prestador)",
                        p.getFullName() + " (" + p.getDocumentOrRuc() + ") figura en nómina de dependencia y también como prestador por honorarios.",
                        today));
            }
            if ("ALTO".equals(computeDependencyRisk(p))) {
                alerts.add(buildAlert("PRO-12", "WARNING", "Riesgo alto de relación de dependencia encubierta",
                        p.getFullName() + " cumple 3 o más indicadores de subordinación (horario fijo, exclusividad, pago fijo o función permanente). Revisar con asesor legal.",
                        today));
            }
        }

        // 3. Cuentas bancarias duplicadas entre empleados activos (Antifraude 8.4)
        Map<String, List<Employee>> byBank = employeeRepository.findAllWithBranch().stream()
                .filter(e -> !Boolean.FALSE.equals(e.getIsActive()))
                .filter(e -> e.getBankAccountInfo() != null && !e.getBankAccountInfo().isBlank())
                .collect(Collectors.groupingBy(e -> e.getBankAccountInfo().trim().toLowerCase()));
        byBank.forEach((acct, list) -> {
            if (list.size() > 1) {
                String names = list.stream().map(Employee::getFullName).collect(Collectors.joining(", "));
                alerts.add(buildAlert("AUD-BANK", "CRITICAL", "Cuenta bancaria repetida en nómina",
                        "Misma cuenta bancaria asignada a varios empleados activos: " + names + ".", today));
            }
        });

        // 4. Roles en borrador o aprobados pendientes de pago
        List<PayrollPayment> recentPayments = paymentRepository.findFiltered(today.minusDays(45), today.plusDays(15), null, null);
        long pendingRoles = recentPayments.stream()
                .filter(p -> !Boolean.TRUE.equals(p.getCancelled()))
                .filter(p -> "BORRADOR".equalsIgnoreCase(p.getWorkflowStatus()) || "APROBADO".equalsIgnoreCase(p.getWorkflowStatus()))
                .count();
        if (pendingRoles > 0) {
            alerts.add(buildAlert("NOM-WF", "INFO", "Roles de pago pendientes de cierre",
                    "Tienes " + pendingRoles + " rol(es) en estado BORRADOR o APROBADO pendientes de marcar como PAGADO.", today));
        }

        // 5. Calendario legal Ecuador (Sec. 12) — hitos próximos dentro de 35 días
        // Planilla IESS: día 15 de cada mes
        LocalDate iessDue = today.getDayOfMonth() <= 15
                ? today.withDayOfMonth(15)
                : today.plusMonths(1).withDayOfMonth(15);
        long iessDays = ChronoUnit.DAYS.between(today, iessDue);
        if (iessDays <= 10) {
            alerts.add(buildAlert("IESS-15", iessDays <= 3 ? "WARNING" : "INFO",
                    "Pago Planilla IESS mensual",
                    "Vence el " + iessDue + " (en " + iessDays + " días). Conciliar aporte personal, patronal, IECE y SECAP.",
                    iessDue));
        }

        int year = today.getYear();
        addCalendarMilestoneIfUpcoming(alerts, today, "SRI-RDEP", "Proyección Gastos Personales, Form. 107 y Anexo RDEP",
                LocalDate.of(year, 1, 31), 35, "Recoger proyecciones de gastos personales y preparar RDEP/Form. 107.");
        if ("COSTA_GALAPAGOS".equalsIgnoreCase(settings.getDecimo14Region())) {
            addCalendarMilestoneIfUpcoming(alerts, today, "BEN-D14", "Pago Décimo Cuarto (Costa / Galápagos)",
                    LocalDate.of(year, 3, 15), 35, "Plazo legal hasta el 15 de marzo (SBU vigente $" + settings.getSbuAmount() + ").");
        } else {
            addCalendarMilestoneIfUpcoming(alerts, today, "BEN-D14", "Pago Décimo Cuarto (Sierra / Oriente)",
                    LocalDate.of(year, 8, 15), 35, "Plazo legal hasta el 15 de agosto (SBU vigente $" + settings.getSbuAmount() + ").");
        }
        addCalendarMilestoneIfUpcoming(alerts, today, "BEN-UTIL", "Pago de Utilidades (10% días + 5% cargas)",
                LocalDate.of(year, 4, 15), 35, "Plazo legal hasta el 15 de abril (tope 24 SBU por trabajador).");
        addCalendarMilestoneIfUpcoming(alerts, today, "BEN-D13", "Pago Décimo Tercero (Bono Navideño)",
                LocalDate.of(year, 12, 24), 35, "Plazo legal hasta el 24 de diciembre (1/12 de ingresos gravados dic–nov).");

        // Ordenar por severidad (CRITICAL -> WARNING -> INFO) y fecha
        Map<String, Integer> rank = Map.of("CRITICAL", 0, "WARNING", 1, "INFO", 2);
        alerts.sort(Comparator.comparingInt((Map<String, Object> a) -> rank.getOrDefault((String) a.get("severity"), 3))
                .thenComparing(a -> String.valueOf(a.get("dueDate"))));
        return alerts;
    }

    private void addCalendarMilestoneIfUpcoming(
            List<Map<String, Object>> alerts,
            LocalDate today,
            String code,
            String title,
            LocalDate milestoneDate,
            int windowDays,
            String detail) {
        LocalDate target = milestoneDate.isBefore(today) ? milestoneDate.plusYears(1) : milestoneDate;
        long days = ChronoUnit.DAYS.between(today, target);
        if (days >= 0 && days <= windowDays) {
            alerts.add(buildAlert(code, days <= 7 ? "WARNING" : "INFO", title,
                    detail + " Faltan " + days + " día(s).", target));
        }
    }

    private Map<String, Object> buildAlert(String code, String severity, String title, String message, LocalDate dueDate) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("severity", severity);
        m.put("title", title);
        m.put("message", message);
        m.put("dueDate", dueDate != null ? dueDate.toString() : null);
        return m;
    }

    private Set<String> loadActiveEmployeeIdentityRoots() {
        return employeeRepository.findAllWithBranch().stream()
                .filter(e -> !Boolean.FALSE.equals(e.getIsActive()))
                .map(e -> calculator.extractIdentityRoot(e.getDocumentId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private String computeDependencyRisk(ProfessionalProvider p) {
        int score = 0;
        if (Boolean.TRUE.equals(p.getHasFixedSchedule())) score++;
        if (Boolean.TRUE.equals(p.getHasExclusivity())) score++;
        if (Boolean.TRUE.equals(p.getIdenticalMonthlyPay())) score++;
        if (Boolean.TRUE.equals(p.getPermanentRole())) score++;
        if (score >= 3) return "ALTO";
        if (score == 2) return "MEDIO";
        return "BAJO";
    }

    private String normalizeMethod(String method) {
        if (method == null || method.isBlank()) return "TRANSFERENCIA";
        String m = method.trim().toUpperCase();
        return ALLOWED_METHODS.contains(m) ? m : "TRANSFERENCIA";
    }

    private String blankToNull(String value) {
        return (value != null && !value.isBlank()) ? value.trim() : null;
    }

    private ProfessionalProviderDTO toProviderDTO(ProfessionalProvider p, Set<String> employeeRoots) {
        String root = calculator.extractIdentityRoot(p.getDocumentOrRuc());
        boolean dualRole = root != null && employeeRoots.contains(root);
        return ProfessionalProviderDTO.builder()
                .id(p.getId())
                .fullName(p.getFullName())
                .documentOrRuc(p.getDocumentOrRuc())
                .providerType(p.getProviderType())
                .taxRegime(p.getTaxRegime())
                .defaultServiceConcept(p.getDefaultServiceConcept())
                .hasUniversityDegree(Boolean.TRUE.equals(p.getHasUniversityDegree()))
                .accountingRequired(Boolean.TRUE.equals(p.getAccountingRequired()))
                .specialty(p.getSpecialty())
                .contractReference(p.getContractReference())
                .contractRateType(p.getContractRateType())
                .contractRateAmount(p.getContractRateAmount())
                .phone(p.getPhone())
                .email(p.getEmail())
                .bankAccountInfo(p.getBankAccountInfo())
                .branchId(p.getBranch() != null ? p.getBranch().getId() : null)
                .branchName(p.getBranch() != null ? p.getBranch().getName() : null)
                .hasFixedSchedule(Boolean.TRUE.equals(p.getHasFixedSchedule()))
                .hasExclusivity(Boolean.TRUE.equals(p.getHasExclusivity()))
                .identicalMonthlyPay(Boolean.TRUE.equals(p.getIdenticalMonthlyPay()))
                .permanentRole(Boolean.TRUE.equals(p.getPermanentRole()))
                .dependencyRiskLevel(computeDependencyRisk(p))
                .dualRoleAlert(dualRole)
                .riskReviewNotes(p.getRiskReviewNotes())
                .lastRiskReviewDate(p.getLastRiskReviewDate())
                .notes(p.getNotes())
                .isActive(Boolean.TRUE.equals(p.getIsActive()))
                .build();
    }

    private ProfessionalInvoiceDTO toInvoiceDTO(ProfessionalInvoice i) {
        boolean overdue = "PENDIENTE".equalsIgnoreCase(i.getRetentionStatus())
                && i.getRetentionDueDate() != null
                && AppTime.today().isAfter(i.getRetentionDueDate());
        return ProfessionalInvoiceDTO.builder()
                .id(i.getId())
                .providerId(i.getProvider() != null ? i.getProvider().getId() : null)
                .providerName(i.getProviderName())
                .providerRuc(i.getProviderRuc())
                .branchId(i.getBranch() != null ? i.getBranch().getId() : null)
                .branchName(i.getBranch() != null ? i.getBranch().getName() : null)
                .invoiceNumber(i.getInvoiceNumber())
                .sriAccessKey(i.getSriAccessKey())
                .invoiceDate(i.getInvoiceDate())
                .servicePeriod(i.getServicePeriod())
                .serviceDescription(i.getServiceDescription())
                .sessionsOrHours(i.getSessionsOrHours())
                .serviceConcept(i.getServiceConcept())
                .subtotal(i.getSubtotal())
                .ivaRate(i.getIvaRate())
                .ivaAmount(i.getIvaAmount())
                .totalInvoice(i.getTotalInvoice())
                .rentaRetentionRate(i.getRentaRetentionRate())
                .rentaRetentionAmount(i.getRentaRetentionAmount())
                .ivaRetentionRate(i.getIvaRetentionRate())
                .ivaRetentionAmount(i.getIvaRetentionAmount())
                .netToPay(i.getNetToPay())
                .retentionNumber(i.getRetentionNumber())
                .retentionStatus(i.getRetentionStatus())
                .retentionDueDate(i.getRetentionDueDate())
                .retentionIssuedDate(i.getRetentionIssuedDate())
                .retentionOverdue(overdue)
                .serviceConformityApproved(Boolean.TRUE.equals(i.getServiceConformityApproved()))
                .serviceConformityBy(i.getServiceConformityBy())
                .serviceConformityAt(i.getServiceConformityAt())
                .paymentStatus(i.getPaymentStatus())
                .paymentDate(i.getPaymentDate())
                .paymentMethod(i.getPaymentMethod())
                .linkedExpenseId(i.getLinkedExpenseId())
                .recordedBy(i.getRecordedBy())
                .notes(i.getNotes())
                .build();
    }
}
