package com.example.gymbackend.modules.payroll.service;

import com.example.gymbackend.modules.payroll.dto.ProfitSharingPreviewDTO;
import com.example.gymbackend.modules.payroll.dto.SettlementPreviewDTO;
import com.example.gymbackend.modules.payroll.model.Employee;
import com.example.gymbackend.modules.payroll.model.PayrollSettings;
import lombok.Builder;
import lombok.Data;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Period;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Motor puro de cálculo legal ecuatoriano en aritmética decimal exacta (BigDecimal + HALF_UP).
 * Implementa las secciones 5, 5.1, 6.6–6.11, 6.15 y 7.1–7.4 de la especificación ERP de nómina.
 */
@Component
public class EcuadorPayrollCalculator {

    public static final BigDecimal BD_ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal BD_100 = new BigDecimal("100");
    private static final BigDecimal BD_240 = new BigDecimal("240");
    private static final BigDecimal BD_30 = new BigDecimal("30");
    private static final BigDecimal BD_24 = new BigDecimal("24");
    private static final BigDecimal BD_12 = new BigDecimal("12");
    private static final BigDecimal BD_025 = new BigDecimal("0.25");
    private static final BigDecimal BD_150 = new BigDecimal("1.50");
    private static final BigDecimal BD_200 = new BigDecimal("2.00");
    private static final BigDecimal BD_018 = new BigDecimal("0.18");
    private static final BigDecimal BD_010 = new BigDecimal("0.10");
    private static final BigDecimal BD_005 = new BigDecimal("0.05");
    private static final LocalDate DEFAULT_APORTA_DECIMOS_DATE = LocalDate.of(2027, 1, 1);

    /**
     * Tabla de Impuesto a la Renta Personas Naturales Ecuador 2027 (Res. NAC-DGERCGC26-00000045, Sec. 7.2).
     * Cada fila: {fraccionBasica, excesoHasta (null = infinito), impuestoFraccionBasica, porcentajeExcedente}.
     */
    private static final BigDecimal[][] IR_TABLE_2027 = {
            {new BigDecimal("0"), new BigDecimal("12452"), new BigDecimal("0"), new BigDecimal("0")},
            {new BigDecimal("12452"), new BigDecimal("15860"), new BigDecimal("0"), new BigDecimal("5")},
            {new BigDecimal("15860"), new BigDecimal("20592"), new BigDecimal("170"), new BigDecimal("10")},
            {new BigDecimal("20592"), new BigDecimal("27234"), new BigDecimal("644"), new BigDecimal("12")},
            {new BigDecimal("27234"), new BigDecimal("35839"), new BigDecimal("1441"), new BigDecimal("15")},
            {new BigDecimal("35839"), new BigDecimal("47507"), new BigDecimal("2731"), new BigDecimal("20")},
            {new BigDecimal("47507"), new BigDecimal("63246"), new BigDecimal("5065"), new BigDecimal("25")},
            {new BigDecimal("63246"), new BigDecimal("84334"), new BigDecimal("9000"), new BigDecimal("30")},
            {new BigDecimal("84334"), new BigDecimal("112157"), new BigDecimal("15326"), new BigDecimal("35")},
            {new BigDecimal("112157"), null, new BigDecimal("25064"), new BigDecimal("37")}
    };

    public BigDecimal bd(Double value) {
        if (value == null) return BD_ZERO;
        return BigDecimal.valueOf(value);
    }

    public BigDecimal bdPositive(Double value) {
        if (value == null || value <= 0) return BD_ZERO;
        return round2(BigDecimal.valueOf(value));
    }

    public BigDecimal bdPositive(BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) return BD_ZERO;
        return round2(value);
    }

    public BigDecimal round2(BigDecimal value) {
        if (value == null) return BD_ZERO;
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Valida cédula ecuatoriana de 10 dígitos (Módulo 10).
     */
    public boolean isValidEcuadorianCedula(String documentId) {
        if (documentId == null) return false;
        String clean = documentId.replaceAll("\\D", "");
        if (clean.length() != 10) return false;
        int province = Integer.parseInt(clean.substring(0, 2));
        if ((province < 1 || province > 24) && province != 30) return false;
        int thirdDigit = clean.charAt(2) - '0';
        if (thirdDigit >= 6) return false;

        int sum = 0;
        for (int i = 0; i < 9; i++) {
            int digit = clean.charAt(i) - '0';
            int prod = (i % 2 == 0) ? digit * 2 : digit;
            if (prod >= 10) prod -= 9;
            sum += prod;
        }
        int verifier = (10 - (sum % 10)) % 10;
        return verifier == (clean.charAt(9) - '0');
    }

    /**
     * Extrae los primeros 10 dígitos (cédula base) desde cédula o RUC de persona natural para cruce PRO-13.
     */
    public String extractIdentityRoot(String docOrRuc) {
        if (docOrRuc == null) return null;
        String clean = docOrRuc.replaceAll("\\D", "");
        if (clean.length() == 13 && clean.endsWith("001")) {
            return clean.substring(0, 10);
        }
        return clean.isEmpty() ? null : clean;
    }

    @Data
    @Builder
    public static class RegularPayrollInput {
        private BigDecimal monthlySalaryReference; // para valor_hora = sueldo_mensual / 240
        private BigDecimal baseAmount;
        private Integer daysWorked;
        private BigDecimal hourlyPay;
        private BigDecimal commissions;
        private BigDecimal bonuses;
        private BigDecimal manualOvertimePay;
        private BigDecimal nightHours;
        private BigDecimal supplementaryHours50;
        private BigDecimal supplementaryHours100;
        private BigDecimal extraordinaryHours100;
        private String paymentScheme;
        private LocalDate hireDate;
        private LocalDate paymentDate;
        private boolean iessAffiliated;
        private boolean autoCalculateIess;
        private BigDecimal manualIessDeduction;
        private boolean autoCalculateMonthlyBenefits;
        private boolean reserveFundManualEligible;
        private String reserveFundMode; // ROL_MENSUAL o FONDO_IESS
        private BigDecimal overrideDecimo13;
        private BigDecimal overrideDecimo14;
        private BigDecimal overrideReserveFund;
        private boolean autoCalculateIncomeTax;
        private BigDecimal manualIncomeTax;
        private Integer familyDependentsCount;
        private BigDecimal projectedAnnualExpenses;
        private BigDecimal advancesDeducted;
        private BigDecimal loansDeducted;
        private BigDecimal otherDeductions;
    }

    @Data
    @Builder
    public static class RegularPayrollResult {
        private BigDecimal nightSurchargeAmount;
        private BigDecimal supplementary50Amount;
        private BigDecimal supplementary100Amount;
        private BigDecimal extraordinary100Amount;
        private BigDecimal totalOvertimePay;
        private BigDecimal aportableBase;
        private BigDecimal decimoTerceroAmount;
        private BigDecimal decimoCuartoAmount;
        private BigDecimal reserveFundAmount;
        private boolean reserveFundDepositedInIess;
        private BigDecimal grossTotal;
        private BigDecimal iessPersonalBase;
        private BigDecimal decimosIessPersonal;
        private BigDecimal incomeTaxDeduction;
        private BigDecimal employerIessBase;
        private BigDecimal ieceContribution;
        private BigDecimal secapContribution;
        private BigDecimal patronalPlusIeceSecap;
        private BigDecimal decimosIessEmployer;
        private BigDecimal vacationProvision;
        private BigDecimal totalEmployerCost;
        private BigDecimal netPaid;
        private boolean aportaDecimosApplied;
        private BigDecimal appliedPersonalRate;
        private BigDecimal appliedEmployerRate;
    }

    /**
     * Calcula un Rol Regular exacto al centavo (Sec. 7.1, 7.2 y 7.3).
     */
    public RegularPayrollResult calculateRegularPayroll(RegularPayrollInput in, PayrollSettings settings) {
        BigDecimal base = bdPositive(in.getBaseAmount());
        BigDecimal salaryRef = (in.getMonthlySalaryReference() != null && in.getMonthlySalaryReference().compareTo(BigDecimal.ZERO) > 0)
                ? in.getMonthlySalaryReference()
                : base;
        BigDecimal hourlyRef = salaryRef.compareTo(BigDecimal.ZERO) > 0
                ? salaryRef.divide(BD_240, 10, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        BigDecimal nightAmt = round2(bdPositive(in.getNightHours()).multiply(hourlyRef).multiply(BD_025));
        BigDecimal sup50Amt = round2(bdPositive(in.getSupplementaryHours50()).multiply(hourlyRef).multiply(BD_150));
        BigDecimal sup100Amt = round2(bdPositive(in.getSupplementaryHours100()).multiply(hourlyRef).multiply(BD_200));
        BigDecimal extra100Amt = round2(bdPositive(in.getExtraordinaryHours100()).multiply(hourlyRef).multiply(BD_200));
        BigDecimal manualOt = bdPositive(in.getManualOvertimePay());
        BigDecimal totalOvertime = round2(nightAmt.add(sup50Amt).add(sup100Amt).add(extra100Amt).add(manualOt));

        BigDecimal hourlyPay = bdPositive(in.getHourlyPay());
        BigDecimal commissions = bdPositive(in.getCommissions());
        BigDecimal bonuses = bdPositive(in.getBonuses());

        BigDecimal aportableBase = round2(base.add(hourlyPay).add(commissions).add(totalOvertime));

        // Parámetros vigentes
        BigDecimal sbu = bd(settings.getSbuAmount() != null ? settings.getSbuAmount() : 482.0);
        BigDecimal personalRate = bd(settings.getIessPersonalRate() != null ? settings.getIessPersonalRate() : 9.45);
        BigDecimal employerRate = bd(settings.getIessEmployerRate() != null ? settings.getIessEmployerRate() : 11.15);
        BigDecimal ieceRate = bd(settings.getIeceRate() != null ? settings.getIeceRate() : 0.0);
        BigDecimal secapRate = bd(settings.getSecapRate() != null ? settings.getSecapRate() : 0.0);
        BigDecimal reserveFundRate = bd(settings.getReserveFundRate() != null ? settings.getReserveFundRate() : 8.33);
        BigDecimal basicBasket = bd(settings.getBasicFamilyBasket() != null ? settings.getBasicFamilyBasket() : 800.0);

        int daysWorked = (in.getDaysWorked() != null && in.getDaysWorked() > 0) ? Math.min(30, in.getDaysWorked()) : 30;
        LocalDate payDate = in.getPaymentDate() != null ? in.getPaymentDate() : LocalDate.now();
        boolean isQuincenal = "QUINCENAL".equalsIgnoreCase(in.getPaymentScheme());

        // Beneficios mensualizados (Décimo 13°, Décimo 14°, Fondos de Reserva)
        BigDecimal decimo13 = in.getOverrideDecimo13() != null ? bdPositive(in.getOverrideDecimo13()) : BD_ZERO;
        BigDecimal decimo14 = in.getOverrideDecimo14() != null ? bdPositive(in.getOverrideDecimo14()) : BD_ZERO;
        BigDecimal reserveFund = in.getOverrideReserveFund() != null ? bdPositive(in.getOverrideReserveFund()) : BD_ZERO;

        if (in.isAutoCalculateMonthlyBenefits() && aportableBase.compareTo(BigDecimal.ZERO) > 0) {
            if (in.getOverrideDecimo13() == null) {
                decimo13 = aportableBase.divide(BD_12, 2, RoundingMode.HALF_UP);
            }
            if (in.getOverrideDecimo14() == null) {
                if (isQuincenal) {
                    decimo14 = sbu.divide(BD_24, 2, RoundingMode.HALF_UP);
                } else {
                    BigDecimal dayRatio = BigDecimal.valueOf(daysWorked).divide(BD_30, 10, RoundingMode.HALF_UP);
                    decimo14 = sbu.multiply(dayRatio).divide(BD_12, 2, RoundingMode.HALF_UP);
                }
            }
            if (in.getOverrideReserveFund() == null) {
                reserveFund = calculateMonthlyReserveFund(
                        aportableBase, reserveFundRate, in.getHireDate(), payDate, in.isReserveFundManualEligible());
            }
        }

        boolean depositInIess = "FONDO_IESS".equalsIgnoreCase(in.getReserveFundMode());
        BigDecimal reserveFundInCashRole = depositInIess ? BD_ZERO : reserveFund;

        BigDecimal grossTotal = round2(aportableBase.add(bonuses).add(decimo13).add(decimo14).add(reserveFundInCashRole));

        // Aportes IESS + IECE + SECAP + APORTA_DECIMOS (Sec. 5.1 y 7.3)
        BigDecimal iessPersonalBase = BD_ZERO;
        BigDecimal decimosIessPersonal = BD_ZERO;
        BigDecimal employerIessBase = BD_ZERO;
        BigDecimal ieceContribution = BD_ZERO;
        BigDecimal secapContribution = BD_ZERO;
        BigDecimal decimosIessEmployer = BD_ZERO;
        boolean aportaDecimosApplied = false;
        BigDecimal appliedPersonalRate = null;
        BigDecimal appliedEmployerRate = null;

        LocalDate aportaEffDate = settings.getAportaDecimosEffectiveDate() != null
                ? settings.getAportaDecimosEffectiveDate()
                : DEFAULT_APORTA_DECIMOS_DATE;
        boolean aportaDecimosEnabled = Boolean.TRUE.equals(settings.getAportaDecimos()) && !payDate.isBefore(aportaEffDate);

        if (in.isIessAffiliated() && aportableBase.compareTo(BigDecimal.ZERO) > 0) {
            appliedPersonalRate = personalRate;
            appliedEmployerRate = employerRate;

            if (in.isAutoCalculateIess()) {
                iessPersonalBase = round2(aportableBase.multiply(personalRate).divide(BD_100, 10, RoundingMode.HALF_UP));
            } else {
                iessPersonalBase = bdPositive(in.getManualIessDeduction());
            }

            employerIessBase = round2(aportableBase.multiply(employerRate).divide(BD_100, 10, RoundingMode.HALF_UP));
            ieceContribution = round2(aportableBase.multiply(ieceRate).divide(BD_100, 10, RoundingMode.HALF_UP));
            secapContribution = round2(aportableBase.multiply(secapRate).divide(BD_100, 10, RoundingMode.HALF_UP));

            BigDecimal decimosTotal = round2(decimo13.add(decimo14));
            if (aportaDecimosEnabled && decimosTotal.compareTo(BigDecimal.ZERO) > 0) {
                aportaDecimosApplied = true;
                decimosIessPersonal = round2(decimosTotal.multiply(personalRate).divide(BD_100, 10, RoundingMode.HALF_UP));
                decimosIessEmployer = round2(decimosTotal.multiply(employerRate).divide(BD_100, 10, RoundingMode.HALF_UP));
            }
        } else if (in.getManualIessDeduction() != null && in.getManualIessDeduction().compareTo(BigDecimal.ZERO) > 0) {
            iessPersonalBase = bdPositive(in.getManualIessDeduction());
        }

        BigDecimal patronalPlusIeceSecap = round2(employerIessBase.add(ieceContribution).add(secapContribution));

        // Impuesto a la Renta mensual (Sec. 6.9 y 7.2)
        BigDecimal incomeTax = BD_ZERO;
        if (in.isAutoCalculateIncomeTax() && aportableBase.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal annualizedAportable = isQuincenal ? aportableBase.multiply(BD_24) : aportableBase.multiply(BD_12);
            BigDecimal annualizedIess = isQuincenal ? iessPersonalBase.multiply(BD_24) : iessPersonalBase.multiply(BD_12);
            BigDecimal annualIr = calculateAnnualIncomeTax2027(
                    annualizedAportable,
                    annualizedIess,
                    in.getFamilyDependentsCount() != null ? in.getFamilyDependentsCount() : 0,
                    bdPositive(in.getProjectedAnnualExpenses()),
                    basicBasket);
            incomeTax = annualIr.divide(isQuincenal ? BD_24 : BD_12, 2, RoundingMode.HALF_UP);
        } else if (in.getManualIncomeTax() != null && in.getManualIncomeTax().compareTo(BigDecimal.ZERO) > 0) {
            incomeTax = bdPositive(in.getManualIncomeTax());
        }

        // Provisión mensual de vacaciones (base_aporte / 24) y costo mensual total del empleador (Caso 7.3)
        BigDecimal vacationProvision = aportableBase.compareTo(BigDecimal.ZERO) > 0
                ? aportableBase.divide(BD_24, 2, RoundingMode.HALF_UP)
                : BD_ZERO;
        BigDecimal reserveFundEmployerExtra = depositInIess ? reserveFund : BD_ZERO;
        BigDecimal totalEmployerCost = round2(
                grossTotal
                        .add(patronalPlusIeceSecap)
                        .add(decimosIessEmployer)
                        .add(vacationProvision)
                        .add(reserveFundEmployerExtra));

        BigDecimal advances = bdPositive(in.getAdvancesDeducted());
        BigDecimal loans = bdPositive(in.getLoansDeducted());
        BigDecimal otherDed = bdPositive(in.getOtherDeductions());

        BigDecimal netPaid = round2(grossTotal
                .subtract(advances)
                .subtract(loans)
                .subtract(iessPersonalBase)
                .subtract(decimosIessPersonal)
                .subtract(incomeTax)
                .subtract(otherDed));

        return RegularPayrollResult.builder()
                .nightSurchargeAmount(nightAmt)
                .supplementary50Amount(sup50Amt)
                .supplementary100Amount(sup100Amt)
                .extraordinary100Amount(extra100Amt)
                .totalOvertimePay(totalOvertime)
                .aportableBase(aportableBase)
                .decimoTerceroAmount(decimo13)
                .decimoCuartoAmount(decimo14)
                .reserveFundAmount(reserveFund)
                .reserveFundDepositedInIess(depositInIess)
                .grossTotal(grossTotal)
                .iessPersonalBase(iessPersonalBase)
                .decimosIessPersonal(decimosIessPersonal)
                .incomeTaxDeduction(incomeTax)
                .employerIessBase(employerIessBase)
                .ieceContribution(ieceContribution)
                .secapContribution(secapContribution)
                .patronalPlusIeceSecap(patronalPlusIeceSecap)
                .decimosIessEmployer(decimosIessEmployer)
                .vacationProvision(vacationProvision)
                .totalEmployerCost(totalEmployerCost)
                .netPaid(netPaid)
                .aportaDecimosApplied(aportaDecimosApplied)
                .appliedPersonalRate(appliedPersonalRate)
                .appliedEmployerRate(appliedEmployerRate)
                .build();
    }

    /**
     * Fondos de reserva (8.33%) desde el mes 13 — incluye proporcional exacto si cumple el año a mitad de mes (Criterio 4).
     */
    public BigDecimal calculateMonthlyReserveFund(
            BigDecimal aportableBase,
            BigDecimal reserveFundRate,
            LocalDate hireDate,
            LocalDate paymentDate,
            boolean manualEligible) {
        if (aportableBase == null || aportableBase.compareTo(BigDecimal.ZERO) <= 0) return BD_ZERO;
        BigDecimal fullMonth = round2(aportableBase.multiply(reserveFundRate).divide(BD_100, 10, RoundingMode.HALF_UP));
        if (hireDate == null) {
            return manualEligible ? fullMonth : BD_ZERO;
        }
        LocalDate anniversary = hireDate.plusYears(1);
        YearMonth ym = YearMonth.from(paymentDate);
        LocalDate monthStart = ym.atDay(1);
        LocalDate monthEnd = ym.atEndOfMonth();

        if (!anniversary.isAfter(monthStart)) {
            return fullMonth;
        }
        if (anniversary.isAfter(monthEnd)) {
            return manualEligible ? fullMonth : BD_ZERO;
        }
        // Cumple el año dentro del mes actual -> proporcional por días desde el aniversario
        int eligibleDays = Math.min(30, Math.max(1, 30 - anniversary.getDayOfMonth() + 1));
        return round2(aportableBase
                .multiply(reserveFundRate)
                .divide(BD_100, 10, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(eligibleDays))
                .divide(BD_30, 10, RoundingMode.HALF_UP));
    }

    /**
     * Separa un décimo acumulado cuyo período cruza el 01-01-2027 (Criterio 5 / Sec. 5.1).
     */
    public BigDecimal[] splitAccrualAroundDate(
            BigDecimal totalAmount,
            LocalDate periodEffStart,
            LocalDate periodEffEnd,
            LocalDate cutoffDate) {
        BigDecimal total = bdPositive(totalAmount);
        if (total.compareTo(BigDecimal.ZERO) <= 0 || periodEffStart == null || periodEffEnd == null || periodEffEnd.isBefore(periodEffStart)) {
            return new BigDecimal[]{BD_ZERO, BD_ZERO};
        }
        LocalDate cut = cutoffDate != null ? cutoffDate : DEFAULT_APORTA_DECIMOS_DATE;
        if (periodEffEnd.isBefore(cut)) {
            return new BigDecimal[]{total, BD_ZERO};
        }
        if (!periodEffStart.isBefore(cut)) {
            return new BigDecimal[]{BD_ZERO, total};
        }
        long totalDays = ChronoUnit.DAYS.between(periodEffStart, periodEffEnd) + 1;
        long preDays = ChronoUnit.DAYS.between(periodEffStart, cut.minusDays(1)) + 1;
        BigDecimal pre = round2(total.multiply(BigDecimal.valueOf(preDays))
                .divide(BigDecimal.valueOf(totalDays), 10, RoundingMode.HALF_UP));
        BigDecimal post = round2(total.subtract(pre));
        return new BigDecimal[]{pre, post};
    }

    /**
     * Impuesto a la Renta anual Ecuador 2027 con rebaja por cargas familiares (Sec. 6.9 y 7.2).
     */
    public BigDecimal calculateAnnualIncomeTax2027(
            BigDecimal projectedAnnualTaxableIncome,
            BigDecimal projectedAnnualIess,
            int familyDependentsCount,
            BigDecimal projectedPersonalExpenses,
            BigDecimal basicFamilyBasket) {
        BigDecimal netTaxable = bdPositive(projectedAnnualTaxableIncome).subtract(bdPositive(projectedAnnualIess));
        if (netTaxable.compareTo(BigDecimal.ZERO) <= 0) return BD_ZERO;

        BigDecimal causedTax = BD_ZERO;
        for (BigDecimal[] row : IR_TABLE_2027) {
            BigDecimal lower = row[0];
            BigDecimal upper = row[1];
            BigDecimal baseTax = row[2];
            BigDecimal pct = row[3];
            boolean inBracket = netTaxable.compareTo(lower) >= 0 && (upper == null || netTaxable.compareTo(upper) < 0);
            if (inBracket) {
                BigDecimal excess = netTaxable.subtract(lower);
                causedTax = round2(baseTax.add(excess.multiply(pct).divide(BD_100, 10, RoundingMode.HALF_UP)));
                break;
            }
        }
        if (causedTax.compareTo(BigDecimal.ZERO) <= 0) return BD_ZERO;

        int maxCanastas = switch (Math.max(0, familyDependentsCount)) {
            case 0 -> 7;
            case 1 -> 9;
            case 2 -> 11;
            case 3 -> 14;
            case 4 -> 17;
            default -> 20;
        };
        BigDecimal basket = (basicFamilyBasket != null && basicFamilyBasket.compareTo(BigDecimal.ZERO) > 0)
                ? basicFamilyBasket
                : new BigDecimal("800.00");
        BigDecimal expensesCap = basket.multiply(BigDecimal.valueOf(maxCanastas));
        BigDecimal effectiveExpenses = bdPositive(projectedPersonalExpenses).min(expensesCap);
        BigDecimal rebate = round2(effectiveExpenses.multiply(BD_018));

        BigDecimal finalTax = round2(causedTax.subtract(rebate));
        return finalTax.compareTo(BigDecimal.ZERO) > 0 ? finalTax : BD_ZERO;
    }

    /**
     * Reparto legal exacto de Utilidades (10% días trabajados + 5% cargas familiares, tope 24 SBU — Sec. 6.7 y 7.1).
     */
    public ProfitSharingPreviewDTO calculateProfitSharing(
            int fiscalYear,
            BigDecimal companyNetProfit,
            List<Employee> employees,
            PayrollSettings settings) {
        BigDecimal profit = bdPositive(companyNetProfit);
        BigDecimal sbu = bd(settings.getSbuAmount() != null ? settings.getSbuAmount() : 482.0);
        BigDecimal cap24Sbu = round2(sbu.multiply(BD_24));
        BigDecimal pool10 = round2(profit.multiply(BD_010));
        BigDecimal pool5 = round2(profit.multiply(BD_005));
        BigDecimal pool15 = round2(pool10.add(pool5));

        LocalDate yearStart = LocalDate.of(fiscalYear, 1, 1);
        LocalDate yearEnd = LocalDate.of(fiscalYear, 12, 31);

        List<Employee> eligible = new ArrayList<>();
        List<Integer> daysList = new ArrayList<>();
        List<Integer> cargasList = new ArrayList<>();
        int totalDays = 0;
        int totalWeightedCargas = 0;

        for (Employee e : employees) {
            LocalDate hire = e.getHireDate() != null ? e.getHireDate() : yearStart;
            LocalDate exit = e.getTerminationDate();
            if (hire.isAfter(yearEnd)) continue;
            if (exit != null && exit.isBefore(yearStart)) continue;

            LocalDate effStart = hire.isAfter(yearStart) ? hire : yearStart;
            LocalDate effEnd = (exit != null && exit.isBefore(yearEnd)) ? exit : yearEnd;
            int days = (int) Math.min(365, Math.max(0, ChronoUnit.DAYS.between(effStart, effEnd) + 1));
            if (days <= 0) continue;

            int cargas = e.getFamilyDependentsCount() != null ? Math.max(0, e.getFamilyDependentsCount()) : 0;
            eligible.add(e);
            daysList.add(days);
            cargasList.add(cargas);
            totalDays += days;
            totalWeightedCargas += (days * cargas);
        }

        List<ProfitSharingPreviewDTO.EmployeeProfitRow> rows = new ArrayList<>();
        for (int i = 0; i < eligible.size(); i++) {
            Employee e = eligible.get(i);
            int days = daysList.get(i);
            int cargas = cargasList.get(i);

            BigDecimal share10 = totalDays > 0
                    ? round2(pool10.multiply(BigDecimal.valueOf(days))
                            .divide(BigDecimal.valueOf(totalDays), 10, RoundingMode.HALF_UP))
                    : BD_ZERO;
            BigDecimal share5 = (totalWeightedCargas > 0 && cargas > 0)
                    ? round2(pool5.multiply(BigDecimal.valueOf((long) days * cargas))
                            .divide(BigDecimal.valueOf(totalWeightedCargas), 10, RoundingMode.HALF_UP))
                    : BD_ZERO;

            BigDecimal raw = round2(share10.add(share5));
            BigDecimal payable = raw.min(cap24Sbu);
            BigDecimal excess = round2(raw.subtract(payable));

            rows.add(ProfitSharingPreviewDTO.EmployeeProfitRow.builder()
                    .employeeId(e.getId())
                    .employeeName(e.getFullName())
                    .position(e.getPosition())
                    .isActive(Boolean.TRUE.equals(e.getIsActive()))
                    .daysWorkedInYear(days)
                    .familyDependentsCount(cargas)
                    .share10Days(share10)
                    .share5Dependents(share5)
                    .rawTotal(raw)
                    .payableAmount(payable)
                    .excessOverCap(excess)
                    .build());
        }

        return ProfitSharingPreviewDTO.builder()
                .fiscalYear(fiscalYear)
                .companyNetProfit(profit)
                .totalPool15(pool15)
                .pool10Days(pool10)
                .pool5Dependents(pool5)
                .sbuUsed(sbu)
                .legalCapPerEmployee(cap24Sbu)
                .totalEmployeeDays(totalDays)
                .totalWeightedDependents(totalWeightedCargas)
                .rows(rows)
                .build();
    }

    /**
     * Calculadora de Finiquito / Liquidación por causal (Sec. 6.11 FIN-01 a FIN-04).
     */
    public SettlementPreviewDTO calculateSettlement(
            Employee emp,
            LocalDate terminationDate,
            String causal,
            BigDecimal availableVacationDays,
            BigDecimal pendingAdvances,
            BigDecimal activeLoansBalance,
            PayrollSettings settings) {
        LocalDate exitDate = terminationDate != null ? terminationDate : LocalDate.now();
        LocalDate hireDate = emp.getHireDate() != null ? emp.getHireDate() : exitDate;
        String normCausal = causal != null ? causal.trim().toUpperCase() : "RENUNCIA_VOLUNTARIA";

        Period tenure = hireDate.isAfter(exitDate) ? Period.ZERO : Period.between(hireDate, exitDate);
        int completedYears = Math.max(0, tenure.getYears());
        int monthsOfService = Math.max(0, tenure.getYears() * 12 + tenure.getMonths());
        long totalDays = Math.max(0, ChronoUnit.DAYS.between(hireDate, exitDate));

        BigDecimal salary = bdPositive(emp.getBaseSalary());
        BigDecimal sbu = bd(settings.getSbuAmount() != null ? settings.getSbuAmount() : 482.0);

        // Sueldo pendiente del mes de salida
        int pendingDays = Math.min(30, exitDate.getDayOfMonth());
        BigDecimal pendingSalary = round2(salary.multiply(BigDecimal.valueOf(pendingDays))
                .divide(BD_30, 10, RoundingMode.HALF_UP));

        // Proporcional Décimo 13° (si NO mensualiza)
        BigDecimal propD13 = BD_ZERO;
        if (!Boolean.TRUE.equals(emp.getMonthlyizeBenefits())) {
            int d13StartYear = exitDate.getMonthValue() == 12 ? exitDate.getYear() : exitDate.getYear() - 1;
            LocalDate d13Start = LocalDate.of(d13StartYear, 12, 1);
            LocalDate effStart = hireDate.isAfter(d13Start) ? hireDate : d13Start;
            long d13Days = effStart.isAfter(exitDate) ? 0 : Math.min(365, ChronoUnit.DAYS.between(effStart, exitDate) + 1);
            propD13 = round2(salary.multiply(BigDecimal.valueOf(d13Days))
                    .divide(new BigDecimal("365"), 10, RoundingMode.HALF_UP));
        }

        // Proporcional Décimo 14° (si NO mensualiza)
        BigDecimal propD14 = BD_ZERO;
        if (!Boolean.TRUE.equals(emp.getMonthlyizeBenefits())) {
            String region = settings.getDecimo14Region() != null ? settings.getDecimo14Region() : "SIERRA_ORIENTE";
            LocalDate d14Start;
            if ("COSTA_GALAPAGOS".equalsIgnoreCase(region)) {
                int y = exitDate.getMonthValue() >= 3 ? exitDate.getYear() : exitDate.getYear() - 1;
                d14Start = LocalDate.of(y, 3, 1);
            } else {
                int y = exitDate.getMonthValue() >= 8 ? exitDate.getYear() : exitDate.getYear() - 1;
                d14Start = LocalDate.of(y, 8, 1);
            }
            LocalDate effStart = hireDate.isAfter(d14Start) ? hireDate : d14Start;
            long d14Days = effStart.isAfter(exitDate) ? 0 : Math.min(365, ChronoUnit.DAYS.between(effStart, exitDate) + 1);
            propD14 = round2(sbu.multiply(BigDecimal.valueOf(d14Days))
                    .divide(new BigDecimal("365"), 10, RoundingMode.HALF_UP));
        }

        // Vacaciones no gozadas
        BigDecimal vacDays = availableVacationDays != null && availableVacationDays.compareTo(BigDecimal.ZERO) > 0
                ? round2(availableVacationDays)
                : BD_ZERO;
        BigDecimal unusedVacAmount = round2(salary.divide(BD_30, 10, RoundingMode.HALF_UP).multiply(vacDays));

        // Bonificación por Desahucio (Art. 185: 25% de última remuneración por año completo de servicio)
        BigDecimal desahucio = BD_ZERO;
        boolean qualifiesDesahucio = "DESAHUCIO".equals(normCausal)
                || "RENUNCIA_VOLUNTARIA".equals(normCausal)
                || "ACUERDO_MUTUO".equals(normCausal)
                || "DESPIDO_INTEMPESTIVO".equals(normCausal)
                || "VISTO_BUENO_TRABAJADOR".equals(normCausal);
        if (qualifiesDesahucio && completedYears > 0) {
            desahucio = round2(salary.multiply(BD_025).multiply(BigDecimal.valueOf(completedYears)));
        }

        // Indemnización por Despido Intempestivo (Art. 188: hasta 3 años -> 3 sueldos; >3 años -> 1 sueldo por año/fracción, máx 25)
        BigDecimal despido = BD_ZERO;
        if ("DESPIDO_INTEMPESTIVO".equals(normCausal) || "VISTO_BUENO_TRABAJADOR".equals(normCausal)) {
            int multiplier;
            if (totalDays <= 365L * 3) {
                multiplier = 3;
            } else {
                int fractionYears = completedYears + ((tenure.getMonths() > 0 || tenure.getDays() > 0) ? 1 : 0);
                multiplier = Math.min(25, Math.max(3, fractionYears));
            }
            despido = round2(salary.multiply(BigDecimal.valueOf(multiplier)));
        }

        BigDecimal gross = round2(pendingSalary.add(propD13).add(propD14).add(unusedVacAmount).add(desahucio).add(despido));
        BigDecimal advDed = bdPositive(pendingAdvances);
        BigDecimal loanDed = bdPositive(activeLoansBalance);
        BigDecimal net = round2(gross.subtract(advDed).subtract(loanDed));

        String summary = switch (normCausal) {
            case "DESPIDO_INTEMPESTIVO" -> "Art. 185 (Desahucio 25%/año) + Art. 188 (Despido Intempestivo) + proporcionales.";
            case "DESAHUCIO", "RENUNCIA_VOLUNTARIA", "ACUERDO_MUTUO" -> "Art. 185 (Bonificación por desahucio 25% por año completo) + proporcionales.";
            case "PERIODO_PRUEBA" -> "Terminación dentro de período de prueba (máx. 90 días): solo proporcionales, sin indemnización.";
            case "VISTO_BUENO_EMPLEADOR" -> "Visto bueno a favor del empleador: solo proporcionales, sin indemnizaciones.";
            default -> "Liquidación proporcional según causal " + normCausal + " (validar acta en SUT).";
        };

        return SettlementPreviewDTO.builder()
                .employeeId(emp.getId())
                .employeeName(emp.getFullName())
                .position(emp.getPosition())
                .hireDate(hireDate)
                .terminationDate(exitDate)
                .causal(normCausal)
                .completedYears(completedYears)
                .monthsOfService(monthsOfService)
                .tenureLabel(completedYears + " año(s), " + tenure.getMonths() + " mes(es)")
                .lastMonthlySalary(salary)
                .pendingMonthDays(pendingDays)
                .pendingSalaryAmount(pendingSalary)
                .proportionalDecimo13(propD13)
                .proportionalDecimo14(propD14)
                .unusedVacationDays(vacDays)
                .unusedVacationAmount(unusedVacAmount)
                .desahucioIndemnity(desahucio)
                .despidoIndemnity(despido)
                .grossSettlement(gross)
                .pendingAdvancesDeduction(advDed)
                .activeLoansDeduction(loanDed)
                .netSettlement(net.compareTo(BigDecimal.ZERO) < 0 ? BD_ZERO : net)
                .legalSummary(summary)
                .build();
    }

    @Data
    @Builder
    public static class RetentionCalculationResult {
        private BigDecimal subtotal;
        private BigDecimal ivaRate;
        private BigDecimal ivaAmount;
        private BigDecimal totalInvoice;
        private BigDecimal rentaRetentionRate;
        private BigDecimal rentaRetentionAmount;
        private BigDecimal ivaRetentionRate;
        private BigDecimal ivaRetentionAmount;
        private BigDecimal netToPay;
        private boolean retentionApplicable;
    }

    /**
     * Cálculo exacto de Retención en la Fuente (IR e IVA) a Prestadores de Servicios Profesionales (Sec. 7.4).
     */
    public RetentionCalculationResult calculateProfessionalRetentions(
            String providerType,
            String taxRegime,
            String serviceConcept,
            boolean hasUniversityDegree,
            BigDecimal subtotal,
            BigDecimal ivaRate,
            String companySriStatus) {
        BigDecimal sub = bdPositive(subtotal);
        BigDecimal rateIva = ivaRate != null && ivaRate.compareTo(BigDecimal.ZERO) >= 0 ? round2(ivaRate) : new BigDecimal("15.00");
        BigDecimal ivaAmt = round2(sub.multiply(rateIva).divide(BD_100, 10, RoundingMode.HALF_UP));
        BigDecimal totalInv = round2(sub.add(ivaAmt));

        String regime = taxRegime != null ? taxRegime.trim().toUpperCase() : "GENERAL";
        String type = providerType != null ? providerType.trim().toUpperCase() : "PERSONA_NATURAL";
        String concept = serviceConcept != null ? serviceConcept.trim().toUpperCase() : "ENTRENADOR_DEPORTISTA";
        String companyStatus = companySriStatus != null ? companySriStatus.trim().toUpperCase() : "AGENTE_RETENCION";

        if ("NO_AGENTE_RETENCION".equals(companyStatus) || "RIMPE_NEGOCIO_POPULAR".equals(regime)) {
            return RetentionCalculationResult.builder()
                    .subtotal(sub)
                    .ivaRate(rateIva)
                    .ivaAmount(ivaAmt)
                    .totalInvoice(totalInv)
                    .rentaRetentionRate(BD_ZERO)
                    .rentaRetentionAmount(BD_ZERO)
                    .ivaRetentionRate(BD_ZERO)
                    .ivaRetentionAmount(BD_ZERO)
                    .netToPay(totalInv)
                    .retentionApplicable(false)
                    .build();
        }

        // 1. Retención Impuesto a la Renta (Res. NAC-DGERCGC26-00000009, Sec. 7.4)
        BigDecimal rentaRate;
        if ("RIMPE_EMPRENDEDOR".equals(regime)) {
            rentaRate = new BigDecimal("1.00");
        } else if ("SOCIEDAD".equals(type) || "SOCIEDAD_SERVICIOS".equals(concept)) {
            rentaRate = new BigDecimal("5.00");
        } else if ("PN_INTELECTO".equals(concept) || "DOCENCIA_PN".equals(concept) || "ENTRENADOR_DEPORTISTA".equals(concept)) {
            rentaRate = new BigDecimal("10.00");
        } else {
            // PN_MANO_OBRA o OTRO_SERVICIO sin porcentaje específico
            rentaRate = new BigDecimal("3.00");
        }

        // 2. Retención IVA (Res. NAC-DGERCGC20-00000061, Sec. 7.4)
        BigDecimal ivaRetRate = BD_ZERO;
        if (ivaAmt.compareTo(BigDecimal.ZERO) > 0) {
            boolean isProfessionalDegreePn = "PERSONA_NATURAL".equals(type)
                    && hasUniversityDegree
                    && ("PN_INTELECTO".equals(concept) || "DOCENCIA_PN".equals(concept) || "ENTRENADOR_DEPORTISTA".equals(concept));
            ivaRetRate = isProfessionalDegreePn ? new BigDecimal("100.00") : new BigDecimal("70.00");
        }

        BigDecimal rentaAmt = round2(sub.multiply(rentaRate).divide(BD_100, 10, RoundingMode.HALF_UP));
        BigDecimal ivaRetAmt = round2(ivaAmt.multiply(ivaRetRate).divide(BD_100, 10, RoundingMode.HALF_UP));
        BigDecimal net = round2(totalInv.subtract(rentaAmt).subtract(ivaRetAmt));

        return RetentionCalculationResult.builder()
                .subtotal(sub)
                .ivaRate(rateIva)
                .ivaAmount(ivaAmt)
                .totalInvoice(totalInv)
                .rentaRetentionRate(rentaRate)
                .rentaRetentionAmount(rentaAmt)
                .ivaRetentionRate(ivaRetRate)
                .ivaRetentionAmount(ivaRetAmt)
                .netToPay(net)
                .retentionApplicable(rentaAmt.compareTo(BigDecimal.ZERO) > 0 || ivaRetAmt.compareTo(BigDecimal.ZERO) > 0)
                .build();
    }
}
