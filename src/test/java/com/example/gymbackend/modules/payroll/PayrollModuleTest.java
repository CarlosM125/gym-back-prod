package com.example.gymbackend.modules.payroll;

import com.example.gymbackend.modules.finance.dto.ExpenseDTO;
import com.example.gymbackend.modules.finance.service.FinanceService;
import com.example.gymbackend.modules.payroll.dto.EmployeeVacationDTO;
import com.example.gymbackend.modules.payroll.dto.PayrollAdvanceDTO;
import com.example.gymbackend.modules.payroll.dto.PayrollPaymentDTO;
import com.example.gymbackend.modules.payroll.dto.ProfessionalInvoiceDTO;
import com.example.gymbackend.modules.payroll.dto.ProfitSharingPreviewDTO;
import com.example.gymbackend.modules.payroll.dto.SettlementPreviewDTO;
import com.example.gymbackend.modules.payroll.model.Employee;
import com.example.gymbackend.modules.payroll.model.EmployeeVacation;
import com.example.gymbackend.modules.payroll.model.PayrollAdvance;
import com.example.gymbackend.modules.payroll.model.PayrollPayment;
import com.example.gymbackend.modules.payroll.model.PayrollSettings;
import com.example.gymbackend.modules.payroll.model.ProfessionalInvoice;
import com.example.gymbackend.modules.payroll.model.ProfessionalProvider;
import com.example.gymbackend.modules.payroll.repository.EmployeeLeaveRepository;
import com.example.gymbackend.modules.payroll.repository.EmployeeLoanRepository;
import com.example.gymbackend.modules.payroll.repository.EmployeeRepository;
import com.example.gymbackend.modules.payroll.repository.EmployeeVacationRepository;
import com.example.gymbackend.modules.payroll.repository.PayrollAdvanceRepository;
import com.example.gymbackend.modules.payroll.repository.PayrollPaymentRepository;
import com.example.gymbackend.modules.payroll.repository.PayrollSettingsRepository;
import com.example.gymbackend.modules.payroll.repository.ProfessionalInvoiceRepository;
import com.example.gymbackend.modules.payroll.repository.ProfessionalProviderRepository;
import com.example.gymbackend.modules.payroll.service.EcuadorPayrollCalculator;
import com.example.gymbackend.modules.payroll.service.PayrollServiceImpl;
import com.example.gymbackend.modules.payroll.service.ProfessionalServicesServiceImpl;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PayrollModuleTest {

    @Mock private EmployeeRepository employeeRepository;
    @Mock private PayrollAdvanceRepository advanceRepository;
    @Mock private EmployeeLoanRepository loanRepository;
    @Mock private PayrollPaymentRepository paymentRepository;
    @Mock private PayrollSettingsRepository settingsRepository;
    @Mock private EmployeeVacationRepository vacationRepository;
    @Mock private EmployeeLeaveRepository leaveRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private FinanceService financeService;
    @Mock private AuditLogService auditLogService;
    @Spy  private EcuadorPayrollCalculator calculator = new EcuadorPayrollCalculator();

    @Mock private ProfessionalProviderRepository providerRepository;
    @Mock private ProfessionalInvoiceRepository invoiceRepository;

    @InjectMocks
    private PayrollServiceImpl payrollService;

    private ProfessionalServicesServiceImpl professionalServicesService;

    private PayrollSettings settings2026;
    private PayrollSettings settings2027;

    @BeforeEach
    void setupSettings() {
        settings2026 = new PayrollSettings();
        settings2026.setId(1L);
        settings2026.setSbuAmount(482.0);
        settings2026.setIessPersonalRate(9.45);
        settings2026.setIessEmployerRate(11.15);
        settings2026.setIeceRate(0.50);
        settings2026.setSecapRate(0.50);
        settings2026.setReserveFundRate(8.33);
        settings2026.setProfitSharingRate(15.0);
        settings2026.setDecimo14Region("SIERRA_ORIENTE");
        settings2026.setAnnualVacationDays(15);
        settings2026.setAportaDecimos(false);
        settings2026.setAportaDecimosEffectiveDate(LocalDate.of(2027, 1, 1));
        settings2026.setDefaultIvaRate(15.0);
        settings2026.setCompanySriStatus("AGENTE_RETENCION");
        settings2026.setBasicFamilyBasket(800.0);
        settings2026.setEffectiveYear(2026);
        settings2026.setEffectiveFrom(LocalDate.of(2026, 1, 1));
        settings2026.setEffectiveTo(LocalDate.of(2026, 12, 31));

        settings2027 = new PayrollSettings();
        settings2027.setId(2L);
        settings2027.setSbuAmount(500.0);
        settings2027.setIessPersonalRate(9.45);
        settings2027.setIessEmployerRate(11.15);
        settings2027.setIeceRate(0.50);
        settings2027.setSecapRate(0.50);
        settings2027.setReserveFundRate(8.33);
        settings2027.setProfitSharingRate(15.0);
        settings2027.setDecimo14Region("SIERRA_ORIENTE");
        settings2027.setAnnualVacationDays(15);
        settings2027.setAportaDecimos(false);
        settings2027.setAportaDecimosEffectiveDate(LocalDate.of(2027, 1, 1));
        settings2027.setDefaultIvaRate(15.0);
        settings2027.setCompanySriStatus("AGENTE_RETENCION");
        settings2027.setBasicFamilyBasket(800.0);
        settings2027.setEffectiveYear(2027);
        settings2027.setEffectiveFrom(LocalDate.of(2027, 1, 1));
        settings2027.setEffectiveTo(null);

        lenient().when(settingsRepository.findAllByOrderByEffectiveFromDescEffectiveYearDescIdDesc())
                .thenReturn(List.of(settings2027, settings2026));
        lenient().when(settingsRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(settings2026));

        professionalServicesService = new ProfessionalServicesServiceImpl(
                providerRepository, invoiceRepository, employeeRepository, paymentRepository,
                branchRepository, payrollService, calculator, financeService, auditLogService);
    }

    /**
     * Criterio de Aceptación #1 — Caso 7.3 de la Especificación Legal (exacto al centavo en ambos escenarios).
     */
    @Test
    void acceptanceCase73_matchesBothScenariosToTheExactCent() {
        Employee instructor = new Employee();
        instructor.setId(100L);
        instructor.setFullName("Instructor Sierra 2027");
        instructor.setPosition("Entrenador");
        instructor.setPaymentScheme("MENSUAL");
        instructor.setBaseSalary(600.0);
        instructor.setHireDate(LocalDate.of(2025, 1, 1)); // > 1 año de servicio
        instructor.setIessAffiliated(true);
        instructor.setMonthlyizeBenefits(true);
        instructor.setReserveFundMode("ROL_MENSUAL");
        instructor.setFamilyDependentsCount(0);

        when(employeeRepository.findById(100L)).thenReturn(Optional.of(instructor));
        when(paymentRepository.save(any(PayrollPayment.class))).thenAnswer(inv -> {
            PayrollPayment p = inv.getArgument(0);
            if (p.getId() == null) p.setId(900L);
            return p;
        });
        when(financeService.registerExpense(any(ExpenseDTO.class), eq("admin")))
                .thenReturn(ExpenseDTO.builder().id(950L).build());

        // ESCENARIO 1: Sin aporte sobre décimos (APORTA_DECIMOS = false)
        settings2027.setAportaDecimos(false);
        PayrollPaymentDTO withoutAporta = payrollService.registerPayment(PayrollPaymentDTO.builder()
                .employeeId(100L)
                .periodLabel("2027-01")
                .paymentDate(LocalDate.of(2027, 1, 31))
                .baseAmount(600.0)
                .commissions(80.0)
                .supplementaryHours50(8.0)
                .nightHours(20.0)
                .autoCalculateIess(true)
                .autoCalculateMonthlyBenefits(true)
                .autoCalculateIncomeTax(true)
                .paymentMethod("TRANSFERENCIA")
                .build(), "admin");

        assertEquals(600.00, withoutAporta.getBaseAmount());
        assertEquals(30.00, withoutAporta.getSupplementary50Amount());
        assertEquals(12.50, withoutAporta.getNightSurchargeAmount());
        assertEquals(80.00, withoutAporta.getCommissions());
        assertEquals(60.18, withoutAporta.getReserveFundAmount());
        assertEquals(60.21, withoutAporta.getDecimoTerceroAmount());
        assertEquals(41.67, withoutAporta.getDecimoCuartoAmount());
        assertEquals(68.28, withoutAporta.getIessDeduction());
        assertEquals(0.00, withoutAporta.getDecimosIessPersonalDeduction());
        assertEquals(0.00, withoutAporta.getIncomeTaxDeduction());
        assertEquals(816.28, withoutAporta.getNetPaid());
        assertEquals(87.78, round2(withoutAporta.getEmployerIessContribution()
                + withoutAporta.getIeceContribution() + withoutAporta.getSecapContribution()));
        assertEquals(0.00, withoutAporta.getDecimosIessEmployerContribution());
        assertEquals(30.10, withoutAporta.getVacationProvision());
        assertEquals(1002.44, withoutAporta.getTotalEmployerCost());

        // ESCENARIO 2: Con aporte sobre décimos (APORTA_DECIMOS = true desde 2027-01-01)
        settings2027.setAportaDecimos(true);
        PayrollPaymentDTO withAporta = payrollService.registerPayment(PayrollPaymentDTO.builder()
                .employeeId(100L)
                .periodLabel("2027-01")
                .paymentDate(LocalDate.of(2027, 1, 31))
                .baseAmount(600.0)
                .commissions(80.0)
                .supplementaryHours50(8.0)
                .nightHours(20.0)
                .autoCalculateIess(true)
                .autoCalculateMonthlyBenefits(true)
                .autoCalculateIncomeTax(true)
                .paymentMethod("TRANSFERENCIA")
                .build(), "admin");

        assertEquals(68.28, withAporta.getIessDeduction());
        assertEquals(9.63, withAporta.getDecimosIessPersonalDeduction());
        assertEquals(0.00, withAporta.getIncomeTaxDeduction());
        assertEquals(806.65, withAporta.getNetPaid());
        assertEquals(87.78, round2(withAporta.getEmployerIessContribution()
                + withAporta.getIeceContribution() + withAporta.getSecapContribution()));
        assertEquals(11.36, withAporta.getDecimosIessEmployerContribution());
        assertEquals(30.10, withAporta.getVacationProvision());
        assertEquals(1013.80, withAporta.getTotalEmployerCost());
        assertTrue(Boolean.TRUE.equals(withAporta.getAportaDecimosApplied()));
    }

    /**
     * Criterio de Aceptación #12 — Casos de referencia 7.4 (Honorarios / Retenciones SRI al centavo).
     */
    @Test
    void acceptanceCase74_professionalServicesRetentionsMatchToTheExactCent() {
        // Caso 1: Entrenador persona natural CON título, subtotal $500, IVA 15% -> IVA 75, Ret IR 50, Ret IVA 75, Neto 450
        var c1 = calculator.calculateProfessionalRetentions(
                "PERSONA_NATURAL", "GENERAL", "ENTRENADOR_DEPORTISTA", true,
                new BigDecimal("500.00"), new BigDecimal("15.00"), "AGENTE_RETENCION");
        assertEquals(new BigDecimal("75.00"), c1.getIvaAmount());
        assertEquals(new BigDecimal("50.00"), c1.getRentaRetentionAmount());
        assertEquals(new BigDecimal("75.00"), c1.getIvaRetentionAmount());
        assertEquals(new BigDecimal("450.00"), c1.getNetToPay());

        // Caso 2: Entrenador persona natural SIN título, subtotal $500, IVA 15% -> IVA 75, Ret IR 50, Ret IVA 52.50, Neto 472.50
        var c2 = calculator.calculateProfessionalRetentions(
                "PERSONA_NATURAL", "GENERAL", "ENTRENADOR_DEPORTISTA", false,
                new BigDecimal("500.00"), new BigDecimal("15.00"), "AGENTE_RETENCION");
        assertEquals(new BigDecimal("75.00"), c2.getIvaAmount());
        assertEquals(new BigDecimal("50.00"), c2.getRentaRetentionAmount());
        assertEquals(new BigDecimal("52.50"), c2.getIvaRetentionAmount());
        assertEquals(new BigDecimal("472.50"), c2.getNetToPay());

        // Caso 3: Nutricionista, factura con IVA 0%, subtotal $500 -> IVA 0, Ret IR 50, Ret IVA 0, Neto 450
        var c3 = calculator.calculateProfessionalRetentions(
                "PERSONA_NATURAL", "GENERAL", "PN_INTELECTO", true,
                new BigDecimal("500.00"), BigDecimal.ZERO, "AGENTE_RETENCION");
        assertEquals(new BigDecimal("0.00"), c3.getIvaAmount());
        assertEquals(new BigDecimal("50.00"), c3.getRentaRetentionAmount());
        assertEquals(new BigDecimal("0.00"), c3.getIvaRetentionAmount());
        assertEquals(new BigDecimal("450.00"), c3.getNetToPay());

        // Extra: RIMPE Emprendedor (1% IR) y RIMPE Negocio Popular (0% IR / 0% IVA)
        var rimpeEmp = calculator.calculateProfessionalRetentions(
                "PERSONA_NATURAL", "RIMPE_EMPRENDEDOR", "PN_INTELECTO", false,
                new BigDecimal("500.00"), new BigDecimal("15.00"), "AGENTE_RETENCION");
        assertEquals(new BigDecimal("5.00"), rimpeEmp.getRentaRetentionAmount());

        var rimpePop = calculator.calculateProfessionalRetentions(
                "PERSONA_NATURAL", "RIMPE_NEGOCIO_POPULAR", "PN_MANO_OBRA", false,
                new BigDecimal("500.00"), BigDecimal.ZERO, "AGENTE_RETENCION");
        assertEquals(new BigDecimal("0.00"), rimpePop.getRentaRetentionAmount());
        assertEquals(new BigDecimal("500.00"), rimpePop.getNetToPay());
    }

    /**
     * Criterio de Aceptación #13 — Factura duplicada y pago sin conformidad del servicio bloqueados.
     */
    @Test
    void acceptanceCriterion13_duplicateInvoiceAndUnapprovedConformityAreBlocked() {
        ProfessionalProvider prov = new ProfessionalProvider();
        prov.setId(50L);
        prov.setFullName("Dra. Ana Nutrición");
        prov.setDocumentOrRuc("1710034065001");
        prov.setProviderType("PERSONA_NATURAL");
        prov.setTaxRegime("GENERAL");
        prov.setDefaultServiceConcept("PN_INTELECTO");
        prov.setHasUniversityDegree(true);

        when(providerRepository.findById(50L)).thenReturn(Optional.of(prov));
        when(invoiceRepository.existsActiveByProviderAndInvoiceNumber(50L, "001-001-0000123"))
                .thenReturn(false)
                .thenReturn(true);
        when(invoiceRepository.save(any(ProfessionalInvoice.class))).thenAnswer(inv -> {
            ProfessionalInvoice pi = inv.getArgument(0);
            if (pi.getId() == null) pi.setId(77L);
            return pi;
        });

        // 1. Register invoice without conformity
        ProfessionalInvoiceDTO created = professionalServicesService.registerInvoice(ProfessionalInvoiceDTO.builder()
                .providerId(50L)
                .invoiceNumber("001-001-0000123")
                .invoiceDate(LocalDate.of(2027, 1, 10))
                .subtotal(new BigDecimal("500.00"))
                .ivaRate(BigDecimal.ZERO)
                .serviceConformityApproved(false)
                .build(), "admin");

        assertEquals(new BigDecimal("450.00"), created.getNetToPay());
        assertEquals(LocalDate.of(2027, 1, 15), created.getRetentionDueDate()); // 5 días exactos (PRO-07)
        assertEquals("REGISTRADA", created.getPaymentStatus());

        // 2. Duplicate invoice number must be rejected (PRO-05)
        assertThrows(IllegalArgumentException.class, () -> professionalServicesService.registerInvoice(
                ProfessionalInvoiceDTO.builder()
                        .providerId(50L)
                        .invoiceNumber("001-001-0000123")
                        .subtotal(new BigDecimal("500.00"))
                        .build(), "admin"));

        // 3. Paying without service conformity must be blocked (PRO-08)
        ProfessionalInvoice stored = new ProfessionalInvoice();
        stored.setId(77L);
        stored.setProvider(prov);
        stored.setProviderName(prov.getFullName());
        stored.setProviderRuc(prov.getDocumentOrRuc());
        stored.setInvoiceNumber("001-001-0000123");
        stored.setSubtotal(new BigDecimal("500.00"));
        stored.setRentaRetentionAmount(new BigDecimal("50.00"));
        stored.setIvaRetentionAmount(BigDecimal.ZERO);
        stored.setNetToPay(new BigDecimal("450.00"));
        stored.setServiceConformityApproved(false);
        stored.setPaymentStatus("REGISTRADA");

        when(invoiceRepository.findById(77L)).thenReturn(Optional.of(stored));
        assertThrows(IllegalArgumentException.class,
                () -> professionalServicesService.payInvoice(77L, "TRANSFERENCIA", LocalDate.of(2027, 1, 12), "admin"));

        // 4. Approve conformity -> now payment succeeds and registers HONORARIOS expense
        professionalServicesService.approveConformity(77L, "gerente");
        assertTrue(Boolean.TRUE.equals(stored.getServiceConformityApproved()));
        when(financeService.registerExpense(any(ExpenseDTO.class), eq("admin")))
                .thenReturn(ExpenseDTO.builder().id(880L).build());

        ProfessionalInvoiceDTO paid = professionalServicesService.payInvoice(77L, "TRANSFERENCIA", LocalDate.of(2027, 1, 12), "admin");
        assertEquals("PAGADA", paid.getPaymentStatus());
        assertEquals(880L, paid.getLinkedExpenseId());
    }

    /**
     * Criterios #4 y #5: Fondo de reserva proporcional a mitad del mes 13 + split 2026/2027 en Décimo 14°.
     */
    @Test
    void reserveFundMidMonthProRataAndDecimo2027AccrualSplit() {
        // Hired 2026-01-16 -> 1st anniversary 2027-01-16 -> 15 of 30 days in Jan 2027 = 50% of 8.33%
        BigDecimal rfMidMonth = calculator.calculateMonthlyReserveFund(
                new BigDecimal("600.00"), new BigDecimal("8.33"),
                LocalDate.of(2026, 1, 16), LocalDate.of(2027, 1, 31), false);
        assertEquals(new BigDecimal("24.99"), rfMidMonth); // 600 * 8.33% = 49.98; 15/30 = 24.99

        // Sierra 2026-2027 Décimo 14° (2026-08-01 a 2027-07-31) split around 2027-01-01
        BigDecimal[] split = calculator.splitAccrualAroundDate(
                new BigDecimal("500.00"),
                LocalDate.of(2026, 8, 1),
                LocalDate.of(2027, 7, 31),
                LocalDate.of(2027, 1, 1));
        assertEquals(new BigDecimal("500.00"), split[0].add(split[1]));
        assertTrue(split[0].compareTo(BigDecimal.ZERO) > 0);
        assertTrue(split[1].compareTo(BigDecimal.ZERO) > 0);
    }

    /**
     * Utilidades 10%/5% + tope 24 SBU, Impuesto a la Renta 2027 y Finiquito + Bloqueo post-salida.
     */
    @Test
    void profitSharing2027IncomeTaxAndSettlementWithPostExitBlock() {
        // 1. IR 2027: salario anual $30,000, IESS $2,835 -> base imponible $27,165 (tramo 20,592-27,234: 644 + 12%)
        // Impuesto causado = 644 + (27165 - 20592)*0.12 = 1432.76; gastos $5,000 (1 carga, tope 9*800=7200) -> rebaja 18% = 900 -> IR = 532.76
        BigDecimal annualIr = calculator.calculateAnnualIncomeTax2027(
                new BigDecimal("30000.00"), new BigDecimal("2835.00"),
                1, new BigDecimal("5000.00"), new BigDecimal("800.00"));
        assertEquals(new BigDecimal("532.76"), annualIr);

        // 2. Utilidades 10% días + 5% cargas
        Employee e1 = new Employee();
        e1.setId(1L); e1.setFullName("Emp 1"); e1.setPosition("Coach"); e1.setIsActive(true);
        e1.setHireDate(LocalDate.of(2025, 1, 1)); e1.setFamilyDependentsCount(2);
        Employee e2 = new Employee();
        e2.setId(2L); e2.setFullName("Emp 2"); e2.setPosition("Recep"); e2.setIsActive(true);
        e2.setHireDate(LocalDate.of(2025, 1, 1)); e2.setFamilyDependentsCount(0);

        ProfitSharingPreviewDTO util = calculator.calculateProfitSharing(
                2026, new BigDecimal("10000.00"), List.of(e1, e2), settings2026);
        assertEquals(new BigDecimal("1500.00"), util.getTotalPool15());
        assertEquals(new BigDecimal("1000.00"), util.getRows().get(0).getPayableAmount()); // 500 (10%) + 500 (5%)
        assertEquals(new BigDecimal("500.00"), util.getRows().get(1).getPayableAmount());  // 500 (10%) + 0 (5%)

        // 3. Finiquito Despido Intempestivo (2 años completos -> 25%*2 = 0.5 sueldo desahucio + 3 sueldos despido)
        e1.setBaseSalary(600.0);
        e1.setMonthlyizeBenefits(true);
        SettlementPreviewDTO finiq = calculator.calculateSettlement(
                e1, LocalDate.of(2027, 1, 15), "DESPIDO_INTEMPESTIVO",
                new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO, settings2027);
        assertEquals(new BigDecimal("300.00"), finiq.getPendingSalaryAmount());
        assertEquals(new BigDecimal("200.00"), finiq.getUnusedVacationAmount());
        assertEquals(new BigDecimal("300.00"), finiq.getDesahucioIndemnity());
        assertEquals(new BigDecimal("1800.00"), finiq.getDespidoIndemnity());
        assertEquals(new BigDecimal("2600.00"), finiq.getNetSettlement());

        // 4. Bloqueo antifraude de rol regular tras fecha de salida
        e1.setTerminationDate(LocalDate.of(2027, 1, 15));
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(e1));
        assertThrows(IllegalArgumentException.class, () -> payrollService.registerPayment(PayrollPaymentDTO.builder()
                .employeeId(1L)
                .paymentType("ROL_REGULAR")
                .paymentDate(LocalDate.of(2027, 1, 31))
                .baseAmount(600.0)
                .build(), "admin"));
    }

    @Test
    void advanceAndPayrollPayment_deductsAdvanceWithoutDoubleCountingInFinance() {
        Employee emp = new Employee();
        emp.setId(3L);
        emp.setFullName("Carlos Entrenador");
        emp.setDocumentId("1722334455");
        emp.setPosition("Entrenador");
        emp.setBaseSalary(460.0);
        emp.setIessAffiliated(false);

        when(employeeRepository.findById(3L)).thenReturn(Optional.of(emp));
        when(financeService.registerExpense(any(ExpenseDTO.class), eq("admin")))
                .thenReturn(ExpenseDTO.builder().id(501L).build())
                .thenReturn(ExpenseDTO.builder().id(502L).build());

        when(advanceRepository.save(any(PayrollAdvance.class))).thenAnswer(inv -> {
            PayrollAdvance a = inv.getArgument(0);
            if (a.getId() == null) a.setId(11L);
            return a;
        });

        PayrollAdvanceDTO advDto = payrollService.registerAdvance(PayrollAdvanceDTO.builder()
                .employeeId(3L)
                .amount(100.0)
                .paymentMethod("EFECTIVO")
                .advanceDate(LocalDate.of(2026, 12, 15))
                .build(), "admin");

        assertEquals(11L, advDto.getId());
        assertEquals("PENDIENTE", advDto.getStatus());
        assertEquals(501L, advDto.getLinkedExpenseId());

        PayrollAdvance storedAdv = new PayrollAdvance();
        storedAdv.setId(11L);
        storedAdv.setEmployee(emp);
        storedAdv.setEmployeeName(emp.getFullName());
        storedAdv.setAmount(100.0);
        storedAdv.setStatus("PENDIENTE");
        storedAdv.setCancelled(false);

        when(advanceRepository.findByEmployeeIdAndStatusAndCancelledFalse(3L, "PENDIENTE"))
                .thenReturn(List.of(storedAdv));
        when(paymentRepository.save(any(PayrollPayment.class))).thenAnswer(inv -> {
            PayrollPayment p = inv.getArgument(0);
            if (p.getId() == null) p.setId(22L);
            return p;
        });

        PayrollPaymentDTO payDto = payrollService.registerPayment(PayrollPaymentDTO.builder()
                .employeeId(3L)
                .periodLabel("2026-12")
                .paymentDate(LocalDate.of(2026, 12, 30))
                .baseAmount(460.0)
                .commissions(40.0)
                .autoDeductPendingAdvances(true)
                .paymentMethod("TRANSFERENCIA")
                .build(), "admin");

        assertEquals(500.0, payDto.getGrossTotal());
        assertEquals(100.0, payDto.getAdvancesDeducted());
        assertEquals(400.0, payDto.getNetPaid());
        assertEquals("DESCONTADO", storedAdv.getStatus());
        assertEquals(22L, storedAdv.getDeductedInPaymentId());

        verify(financeService).registerExpense(argThat(e -> e.getAmount() == 100.0 && "PAYROLL".equals(e.getCategoryCode())), eq("admin"));
        verify(financeService).registerExpense(argThat(e -> e.getAmount() == 400.0 && "PAYROLL".equals(e.getCategoryCode())), eq("admin"));

        when(advanceRepository.findById(11L)).thenReturn(Optional.of(storedAdv));
        assertThrows(IllegalArgumentException.class, () -> payrollService.cancelAdvance(11L, "admin"));

        PayrollPayment storedPay = new PayrollPayment();
        storedPay.setId(22L);
        storedPay.setEmployee(emp);
        storedPay.setPeriodLabel("2026-12");
        storedPay.setNetPaid(400.0);
        storedPay.setLinkedExpenseId(502L);
        storedPay.setCancelled(false);

        when(paymentRepository.findById(22L)).thenReturn(Optional.of(storedPay));
        when(advanceRepository.findByDeductedInPaymentIdAndCancelledFalse(22L)).thenReturn(List.of(storedAdv));

        PayrollPaymentDTO cancelled = payrollService.cancelPayment(22L, "admin");
        assertTrue(Boolean.TRUE.equals(cancelled.getCancelled()));
        assertEquals("PENDIENTE", storedAdv.getStatus());
        assertNull(storedAdv.getDeductedInPaymentId());
        verify(financeService).cancelExpense(502L, "admin");
    }

    @Test
    void iessAffiliatedEmployee_autoCalculatesParametricIessAndMonthlyBenefits() {
        settings2026.setSbuAmount(480.0);
        settings2026.setIessPersonalRate(10.0);
        settings2026.setIessEmployerRate(12.0);
        settings2026.setReserveFundRate(8.33);

        Employee emp = new Employee();
        emp.setId(4L);
        emp.setFullName("María Recepción");
        emp.setPosition("Recepcionista");
        emp.setPaymentScheme("MENSUAL");
        emp.setBaseSalary(600.0);
        emp.setIessAffiliated(true);
        emp.setMonthlyizeBenefits(true);
        emp.setReserveFundEligible(true);

        when(employeeRepository.findById(4L)).thenReturn(Optional.of(emp));
        when(paymentRepository.save(any(PayrollPayment.class))).thenAnswer(inv -> {
            PayrollPayment p = inv.getArgument(0);
            if (p.getId() == null) p.setId(40L);
            return p;
        });
        when(financeService.registerExpense(any(ExpenseDTO.class), eq("admin")))
                .thenReturn(ExpenseDTO.builder().id(700L).build());

        PayrollPaymentDTO res = payrollService.registerPayment(PayrollPaymentDTO.builder()
                .employeeId(4L)
                .periodLabel("2026-12")
                .paymentDate(LocalDate.of(2026, 12, 30))
                .baseAmount(600.0)
                .autoCalculateIess(true)
                .autoCalculateMonthlyBenefits(true)
                .paymentMethod("TRANSFERENCIA")
                .build(), "admin");

        assertEquals(60.0, res.getIessDeduction());
        assertEquals(72.0, res.getEmployerIessContribution());
        assertEquals(10.0, res.getIessPersonalRateApplied());
        assertEquals(12.0, res.getIessEmployerRateApplied());
        assertEquals(50.0, res.getDecimoTerceroAmount());
        assertEquals(40.0, res.getDecimoCuartoAmount());
        assertEquals(49.98, res.getReserveFundAmount());
        assertEquals(739.98, res.getGrossTotal());
        assertEquals(679.98, res.getNetPaid());
    }

    @Test
    void decimoCuartoAndProfitSharing_areExemptFromIessEvenForAffiliatedStaff() {
        Employee emp = new Employee();
        emp.setId(5L);
        emp.setFullName("Luis Staff");
        emp.setPosition("Entrenador");
        emp.setIessAffiliated(true);

        when(employeeRepository.findById(5L)).thenReturn(Optional.of(emp));
        when(paymentRepository.save(any(PayrollPayment.class))).thenAnswer(inv -> {
            PayrollPayment p = inv.getArgument(0);
            if (p.getId() == null) p.setId(41L);
            return p;
        });
        when(financeService.registerExpense(any(ExpenseDTO.class), eq("admin")))
                .thenReturn(ExpenseDTO.builder().id(701L).build());

        PayrollPaymentDTO util = payrollService.registerPayment(PayrollPaymentDTO.builder()
                .employeeId(5L)
                .paymentType("UTILIDADES")
                .periodLabel("2026")
                .paymentDate(LocalDate.of(2026, 4, 15))
                .profitSharingAmount(350.0)
                .autoCalculateIess(true)
                .paymentMethod("TRANSFERENCIA")
                .build(), "admin");

        assertEquals("UTILIDADES", util.getPaymentType());
        assertEquals(0.0, util.getIessDeduction());
        assertEquals(0.0, util.getEmployerIessContribution());
        assertEquals(350.0, util.getNetPaid());
    }

    @Test
    void benefitsPreviewAndVacations_autoCalculateFromHireDateAndPreventOverlap() {
        settings2026.setSbuAmount(482.0);
        settings2026.setAnnualVacationDays(15);
        settings2026.setDecimo14Region("SIERRA_ORIENTE");

        Employee emp = new Employee();
        emp.setId(12L);
        emp.setFullName("Andrés Coach");
        emp.setPosition("Entrenador");
        emp.setPaymentScheme("MENSUAL");
        emp.setBaseSalary(600.0);
        emp.setIessAffiliated(true);
        emp.setHireDate(LocalDate.of(2024, 8, 1));

        when(employeeRepository.findById(12L)).thenReturn(Optional.of(emp));
        when(advanceRepository.findByEmployeeIdAndStatusAndCancelledFalse(12L, "PENDIENTE")).thenReturn(List.of());
        when(loanRepository.findByEmployeeIdAndStatusOrderByStartDateAsc(12L, "ACTIVO")).thenReturn(List.of());
        when(leaveRepository.findApprovedOverlappingPeriod(eq(12L), any(), any())).thenReturn(List.of());
        when(paymentRepository.findFiltered(any(), any(), eq(12L), isNull())).thenReturn(List.of());
        when(vacationRepository.sumTakenDaysForEmployee(12L)).thenReturn(10);

        var preview = payrollService.getEmployeeBenefitsPreview(12L, LocalDate.of(2026, 8, 1));
        assertEquals(24, preview.get("monthsOfService"));
        assertEquals(true, preview.get("eligibleForReserveFund"));
        assertEquals(482.0, preview.get("suggestedDecimo14"));
        assertEquals(30.0, preview.get("vacationEarnedDays"));
        assertEquals(10, preview.get("vacationTakenDays"));
        assertEquals(20.0, preview.get("vacationAvailableDays"));

        when(vacationRepository.existsOverlapping(12L, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 5)))
                .thenReturn(false)
                .thenReturn(true);
        when(vacationRepository.save(any(EmployeeVacation.class))).thenAnswer(inv -> {
            EmployeeVacation v = inv.getArgument(0);
            v.setId(80L);
            return v;
        });

        EmployeeVacationDTO created = payrollService.registerVacation(EmployeeVacationDTO.builder()
                .employeeId(12L)
                .startDate(LocalDate.of(2026, 9, 1))
                .endDate(LocalDate.of(2026, 9, 5))
                .status("APROBADA")
                .build(), "admin");

        assertEquals(5, created.getDaysCount());
        assertEquals("APROBADA", created.getStatus());

        assertThrows(IllegalArgumentException.class, () -> payrollService.registerVacation(EmployeeVacationDTO.builder()
                .employeeId(12L)
                .startDate(LocalDate.of(2026, 9, 1))
                .endDate(LocalDate.of(2026, 9, 5))
                .build(), "admin"));
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
