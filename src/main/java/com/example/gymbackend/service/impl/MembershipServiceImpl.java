package com.example.gymbackend.service.impl;

import com.example.gymbackend.model.*;
import com.example.gymbackend.payload.dto.MembershipDTO;
import com.example.gymbackend.payload.dto.MembershipPlanDTO;
import com.example.gymbackend.repository.*;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.service.MembershipService;
import com.example.gymbackend.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MembershipServiceImpl implements MembershipService {

    private final MembershipRepository membershipRepository;
    private final CustomerRepository customerRepository;
    private final BranchRepository branchRepository;
    private final MembershipPlanRepository planRepository;
    private final MembershipTransactionRepository transactionRepository;
    private final AuditLogService auditLogService;

    @Override
    public List<MembershipPlanDTO> getAllPlans() {
        return planRepository.findAll().stream().map(this::mapPlanToDTO).collect(Collectors.toList());
    }

    @Override
    public MembershipPlanDTO createPlan(MembershipPlanDTO dto) {
        MembershipPlan plan = new MembershipPlan();
        plan.setName(dto.getName());
        plan.setDescription(dto.getDescription());
        plan.setPriceAmount(dto.getPriceAmount());
        String unit = "DAYS".equalsIgnoreCase(dto.getDurationUnit()) ? "DAYS" : "MONTHS";
        plan.setDurationUnit(unit);
        if ("DAYS".equals(unit)) {
            int days = (dto.getDurationDays() != null && dto.getDurationDays() > 0) ? dto.getDurationDays() : 30;
            plan.setDurationDays(days);
            plan.setDurationMonths(Math.max(1, (int) Math.round(days / 30.0)));
        } else {
            int months = (dto.getDurationMonths() != null && dto.getDurationMonths() > 0) ? dto.getDurationMonths() : 1;
            plan.setDurationMonths(months);
            plan.setDurationDays(months * 30);
        }
        plan.setMaxEntries(dto.getMaxEntries() != null && dto.getMaxEntries() > 0 ? dto.getMaxEntries() : null);
        plan.setIsPromotion(dto.getIsPromotion());
        plan.setIsActive(dto.getIsActive() != null ? dto.getIsActive() : true);
        return mapPlanToDTO(planRepository.save(plan));
    }

    @Override
    public MembershipPlanDTO updatePlan(Long id, MembershipPlanDTO dto) {
        MembershipPlan plan = planRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Plan not found"));
        plan.setName(dto.getName());
        plan.setDescription(dto.getDescription());
        plan.setPriceAmount(dto.getPriceAmount());
        if (dto.getDurationUnit() != null) {
            String unit = "DAYS".equalsIgnoreCase(dto.getDurationUnit()) ? "DAYS" : "MONTHS";
            plan.setDurationUnit(unit);
            if ("DAYS".equals(unit)) {
                int days = (dto.getDurationDays() != null && dto.getDurationDays() > 0) ? dto.getDurationDays() : 30;
                plan.setDurationDays(days);
                plan.setDurationMonths(Math.max(1, (int) Math.round(days / 30.0)));
            } else {
                int months = (dto.getDurationMonths() != null && dto.getDurationMonths() > 0) ? dto.getDurationMonths() : 1;
                plan.setDurationMonths(months);
                plan.setDurationDays(months * 30);
            }
        } else if (dto.getDurationMonths() != null) {
            plan.setDurationMonths(dto.getDurationMonths());
        }
        if (dto.getMaxEntries() != null) {
            plan.setMaxEntries(dto.getMaxEntries() > 0 ? dto.getMaxEntries() : null);
        }
        plan.setIsPromotion(dto.getIsPromotion());
        if (dto.getIsActive() != null) {
            plan.setIsActive(dto.getIsActive());
        }
        return mapPlanToDTO(planRepository.save(plan));
    }

    @Override
    @Transactional
    public MembershipDTO createOrRenewMembership(MembershipDTO dto) {
        Customer customer = null;
        
        if (dto.getCustomerId() != null) {
            customer = customerRepository.findById(dto.getCustomerId()).orElse(null);
        }
        
        if (customer == null && dto.getDocumentId() != null && !dto.getDocumentId().isEmpty()) {
            customer = customerRepository.findByDocumentId(dto.getDocumentId()).orElse(null);
        }
        
        if (customer == null) {
            customer = new Customer();
            customer.setFullName(dto.getCustomerFullName() != null && !dto.getCustomerFullName().isEmpty() ? dto.getCustomerFullName() : "Cliente Anónimo");
            customer.setDocumentId(dto.getDocumentId() != null && !dto.getDocumentId().isEmpty() ? dto.getDocumentId() : null);
            boolean generalConsent = Boolean.TRUE.equals(dto.getConsentGiven());
            customer.setConsentGiven(generalConsent);
            if (generalConsent) {
                customer.setConsentGivenAt(AppTime.now());
                String ver = (dto.getPrivacyPolicyVersion() != null && !dto.getPrivacyPolicyVersion().isBlank())
                        ? dto.getPrivacyPolicyVersion().trim()
                        : CustomerServiceImpl.DEFAULT_PRIVACY_POLICY_VERSION;
                customer.setPrivacyPolicyVersion(ver.length() <= 20 ? ver : ver.substring(0, 20));
            }
            customer.setBiometricConsentGiven(false);
            java.util.Random random = new java.util.Random();
            int pin;
            do {
                pin = 1000 + random.nextInt(9000);
            } while (customerRepository.findByPinZkteco(pin).isPresent());
            customer.setPinZkteco(pin);
            customer = customerRepository.save(customer);

            Map<String, Object> auditData = new java.util.LinkedHashMap<>();
            auditData.put("source", "POS");
            auditData.put("consentGiven", customer.getConsentGiven());
            auditData.put("biometricConsentGiven", false);
            auditData.put("privacyPolicyVersion", customer.getPrivacyPolicyVersion());
            auditLogService.record("customers", customer.getId(), "INSERT", null, auditData);
        } else if (Boolean.TRUE.equals(dto.getConsentGiven()) && customer.getConsentGivenAt() == null) {
            customer.setConsentGiven(true);
            customer.setConsentGivenAt(AppTime.now());
            String ver = (dto.getPrivacyPolicyVersion() != null && !dto.getPrivacyPolicyVersion().isBlank())
                    ? dto.getPrivacyPolicyVersion().trim()
                    : CustomerServiceImpl.DEFAULT_PRIVACY_POLICY_VERSION;
            customer.setPrivacyPolicyVersion(ver.length() <= 20 ? ver : ver.substring(0, 20));
            customer = customerRepository.save(customer);
        }

        Branch branch = null;
        if (dto.getBranchId() != null) {
            branch = branchRepository.findById(dto.getBranchId()).orElse(null);
        }

        MembershipPlan plan = null;
        if (dto.getPlanId() != null) {
            plan = planRepository.findById(dto.getPlanId()).orElse(null);
        }
        
        LocalDate today = AppTime.today();
        LocalDate txDate = dto.getStartDate() != null ? dto.getStartDate() : today;
        LocalDate endDate = calculateEndDate(txDate, plan);
        double finalAmount = dto.getAmountPaid() != null ? dto.getAmountPaid() : (plan != null ? plan.getPriceAmount() : 0.0);
        String paymentMethod = (dto.getPaymentMethod() != null && !dto.getPaymentMethod().isBlank())
                ? dto.getPaymentMethod().trim().toUpperCase()
                : "EFECTIVO";

        // Validar renovación de membresías vigentes: no permitir solapamiento antes de su fecha de finalización
        List<Membership> existing = customer.getId() != null
                ? membershipRepository.findByCustomerId(customer.getId())
                : java.util.Collections.emptyList();

        Membership currentActive = existing.stream()
                .filter(m -> "ACTIVE".equals(m.getStatus()) && m.getEndDate() != null)
                .filter(m -> {
                    boolean dateStillActive = m.getEndDate().isAfter(today);
                    int used = m.getEntriesUsed() != null ? m.getEntriesUsed() : 0;
                    boolean entriesExhausted = m.getMaxEntries() != null && used >= m.getMaxEntries();
                    return dateStillActive && !entriesExhausted;
                })
                .max(java.util.Comparator.comparing(Membership::getEndDate))
                .orElse(null);

        if (currentActive != null && txDate.isBefore(currentActive.getEndDate())) {
            throw new IllegalArgumentException(
                    "Este cliente tiene una membresía activa vigente hasta el " + currentActive.getEndDate()
                            + ". No puedes renovar en una fecha anterior; para renovar anticipadamente usa una fecha igual o posterior al "
                            + currentActive.getEndDate() + ".");
        }

        // Prevenir duplicados exactos (Idempotencia por doble clic en el mismo día)
        if (customer.getId() != null) {
            final MembershipPlan finalPlan = plan;
            boolean duplicateExists = transactionRepository.findByCustomerId(customer.getId()).stream()
                    .filter(t -> !Boolean.TRUE.equals(t.getCancelled()))
                    .anyMatch(t ->
                        t.getTransactionDate() != null &&
                        t.getTransactionDate().toLocalDate().equals(txDate) &&
                        (t.getPlan() != null && finalPlan != null && t.getPlan().getId().equals(finalPlan.getId())) &&
                        Math.abs(t.getAmountPaid() - finalAmount) < 0.01
                    );

            if (duplicateExists) {
                Membership active = existing.stream()
                        .filter(m -> "ACTIVE".equals(m.getStatus()))
                        .findFirst().orElse(null);
                if (active != null) return mapToDTO(active);
            }
        }

        // Si renueva anticipadamente un plan por cupos con ingresos pendientes, trasladar cupos restantes
        int carryOverEntries = 0;
        if (currentActive != null && currentActive.getMaxEntries() != null) {
            int used = currentActive.getEntriesUsed() != null ? currentActive.getEntriesUsed() : 0;
            carryOverEntries = Math.max(0, currentActive.getMaxEntries() - used);
        }

        // Cancel existing active memberships
        for (Membership m : existing) {
            if ("ACTIVE".equals(m.getStatus())) {
                m.setStatus("CANCELLED");
                membershipRepository.save(m);
            }
        }

        Integer newMaxEntries = (plan != null && plan.getMaxEntries() != null)
                ? plan.getMaxEntries() + carryOverEntries
                : null;

        Membership newMembership = new Membership();
        newMembership.setCustomer(customer);
        newMembership.setBranch(branch);
        newMembership.setPlan(plan);
        newMembership.setStartDate(txDate);
        newMembership.setEndDate(endDate);
        newMembership.setMaxEntries(newMaxEntries);
        newMembership.setEntriesUsed(0);
        newMembership.setStatus("ACTIVE");
        Membership saved = membershipRepository.save(newMembership);

        // Immutable financial transaction record (use real Ecuador time when date is today)
        MembershipTransaction tx = new MembershipTransaction();
        tx.setCustomer(customer);
        tx.setBranch(branch);
        tx.setPlan(plan);
        tx.setAmountPaid(finalAmount);
        tx.setPaymentMethod(paymentMethod);
        tx.setRecordedBy(resolveCurrentUsername());
        tx.setTransactionDate(txDate.equals(today) ? AppTime.now() : txDate.atTime(12, 0));
        transactionRepository.save(tx);

        return mapToDTO(saved);
    }

    @Override
    @Transactional
    public MembershipDTO updateActiveMembershipStartDate(Long customerId, LocalDate newStartDate) {
        Membership activeMembership = membershipRepository.findByCustomerId(customerId).stream()
                .filter(m -> "ACTIVE".equals(m.getStatus()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No active membership found for customer"));

        MembershipPlan plan = activeMembership.getPlan();
        if (plan == null) {
            MembershipTransaction tx = transactionRepository.findByCustomerId(customerId).stream()
                    .filter(t -> !Boolean.TRUE.equals(t.getCancelled()))
                    .max((t1, t2) -> t1.getTransactionDate().compareTo(t2.getTransactionDate()))
                    .orElse(null);
            if (tx != null) plan = tx.getPlan();
        }

        activeMembership.setStartDate(newStartDate);
        activeMembership.setEndDate(calculateEndDate(newStartDate, plan));

        return mapToDTO(membershipRepository.save(activeMembership));
    }

    @Override
    public List<MembershipDTO> getExpiringToday() {
        return membershipRepository.findMembershipsExpiringToday(AppTime.today())
                .stream().map(this::mapToDTO).collect(Collectors.toList());
    }

    @Override
    public List<MembershipDTO> getExpiringBetween(LocalDate from, LocalDate to) {
        return membershipRepository.findMembershipsExpiringBetween(from, to)
                .stream().map(this::mapToDTO).collect(Collectors.toList());
    }

    @Override
    public List<Map<String, Object>> getFinancialStatsByYear(int year) {
        List<Object[]> rawData = transactionRepository.findFinancialStatsByYear(year);
        return rawData.stream().map(row -> {
            Map<String, Object> map = new HashMap<>();
            map.put("month", mapMonthName(((Number) row[0]).intValue()));
            map.put("revenue", ((Number) row[1]).doubleValue());
            map.put("signups", ((Number) row[2]).intValue());
            return map;
        }).collect(Collectors.toList());
    }

    @Override
    public com.example.gymbackend.payload.dto.DashboardStatsDTO getDashboardStats(
            LocalDate startDate,
            LocalDate endDate,
            Long branchId,
            Long planId,
            String status) {
        
        LocalDate today = AppTime.today();
        
        // Filtrado de clientes activos usando query nativa u optimizada
        long activeCustomers = membershipRepository.countActiveCustomers(
                status != null && !status.isEmpty() ? status : null,
                today,
                branchId
        );

        // Filtrado de transacciones
        java.time.LocalDateTime startDateTime = startDate != null ? startDate.atStartOfDay() : null;
        java.time.LocalDateTime endDateTime = endDate != null ? endDate.atTime(23, 59, 59) : null;
        List<MembershipTransaction> filteredTransactions = transactionRepository.findFilteredTransactions(
                branchId, planId, startDateTime, endDateTime
        );

        double totalRevenue = filteredTransactions.stream()
                .mapToDouble(MembershipTransaction::getAmountPaid)
                .sum();
                
        // Agrupar ingresos por plan
        Map<String, Double> revenueByPlanMap = new HashMap<>();
        Map<String, java.util.Set<Long>> clientsByPlanMap = new HashMap<>();
        
        for (MembershipTransaction t : filteredTransactions) {
            if (t.getPlan() != null) {
                String planName = t.getPlan().getName();
                revenueByPlanMap.put(planName, revenueByPlanMap.getOrDefault(planName, 0.0) + t.getAmountPaid());
                
                clientsByPlanMap.putIfAbsent(planName, new java.util.HashSet<>());
                if (t.getCustomer() != null) {
                    clientsByPlanMap.get(planName).add(t.getCustomer().getId());
                }
            }
        }
        
        final double finalTotal = totalRevenue;
        List<com.example.gymbackend.payload.dto.PlanDistributionDTO> planDistribution = revenueByPlanMap.entrySet().stream()
                .map(entry -> {
                    String name = entry.getKey();
                    double revenue = entry.getValue();
                    int clients = clientsByPlanMap.get(name).size();
                    String percentage = finalTotal > 0 ? String.format(java.util.Locale.US, "%.1f%%", (revenue / finalTotal) * 100) : "0.0%";
                    return new com.example.gymbackend.payload.dto.PlanDistributionDTO(name, clients, revenue, percentage);
                })
                .sorted((a, b) -> Double.compare(b.getRevenue(), a.getRevenue()))
                .collect(Collectors.toList());
        
        // Histórico por meses (usamos las transacciones filtradas para armar el chart data)
        // Agruparemos por mes del año actual (o del año de la transacción).
        // Para simplificar, agruparemos `historicalStats` usando el mes de `transactionDate`.
        Map<Integer, Double> revenueByMonth = new HashMap<>();
        Map<Integer, java.util.Set<Long>> signupsByMonth = new HashMap<>();
        
        int currentYear = today.getYear();
        for (MembershipTransaction t : filteredTransactions) {
            // Solo tomar transacciones del año en curso a menos que el filtro de fecha sea distinto, pero mantendremos la vista de 12 meses.
            if (t.getTransactionDate().getYear() == currentYear) {
                int month = t.getTransactionDate().getMonthValue();
                revenueByMonth.put(month, revenueByMonth.getOrDefault(month, 0.0) + t.getAmountPaid());
                
                signupsByMonth.putIfAbsent(month, new java.util.HashSet<>());
                if (t.getCustomer() != null) {
                    signupsByMonth.get(month).add(t.getCustomer().getId());
                }
            }
        }
        
        List<Map<String, Object>> historicalStats = new java.util.ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            Map<String, Object> monthData = new HashMap<>();
            monthData.put("month", mapMonthName(i));
            monthData.put("revenue", revenueByMonth.getOrDefault(i, 0.0));
            monthData.put("signups", signupsByMonth.containsKey(i) ? signupsByMonth.get(i).size() : 0);
            historicalStats.add(monthData);
        }

        double monthlyRevenue = revenueByMonth.getOrDefault(today.getMonthValue(), 0.0);
        
        long totalUniqueCustomers = filteredTransactions.stream()
                .filter(t -> t.getCustomer() != null)
                .map(t -> t.getCustomer().getId())
                .distinct()
                .count();
                
        double averagePerCustomer = totalUniqueCustomers > 0 ? totalRevenue / totalUniqueCustomers : 0;
        
        // 1. Top 10 Clientes por Ingresos
        Map<com.example.gymbackend.model.Customer, Double> customerRevenueMap = new HashMap<>();
        Map<com.example.gymbackend.model.Customer, String> customerPlanMap = new HashMap<>();
        Map<com.example.gymbackend.model.Customer, LocalDateTime> customerFirstTxMap = new HashMap<>();

        for (MembershipTransaction t : filteredTransactions) {
            if (t.getCustomer() != null) {
                com.example.gymbackend.model.Customer c = t.getCustomer();
                customerRevenueMap.put(c, customerRevenueMap.getOrDefault(c, 0.0) + t.getAmountPaid());
                if (t.getPlan() != null) {
                    customerPlanMap.put(c, t.getPlan().getName());
                }
                if (!customerFirstTxMap.containsKey(c) || t.getTransactionDate().isBefore(customerFirstTxMap.get(c))) {
                    customerFirstTxMap.put(c, t.getTransactionDate());
                }
            }
        }

        List<com.example.gymbackend.payload.dto.TopCustomerDTO> topCustomers = customerRevenueMap.entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .limit(10)
                .map(entry -> {
                    com.example.gymbackend.model.Customer c = entry.getKey();
                    String joinedDate = customerFirstTxMap.containsKey(c) ? customerFirstTxMap.get(c).toLocalDate().toString() : "N/A";
                    return new com.example.gymbackend.payload.dto.TopCustomerDTO(
                            c.getFullName(),
                            entry.getValue(),
                            customerPlanMap.getOrDefault(c, "N/A"),
                            joinedDate
                    );
                })
                .collect(Collectors.toList());

        // 2. Análisis de Membresías (Agrupar memberships por plan y status)
        List<Membership> allMemberships = membershipRepository.findAll();
        Map<String, com.example.gymbackend.payload.dto.MembershipAnalysisDTO> analysisMap = new HashMap<>();
        for (MembershipPlan p : planRepository.findAll()) {
            analysisMap.put(p.getName(), new com.example.gymbackend.payload.dto.MembershipAnalysisDTO(p.getName(), 0, 0, 0));
        }

        for (Membership m : allMemberships) {
            // Find plan name via transaction, since Membership doesn't store plan directly
            // For simplicity, we just look at the customer's last transaction
            MembershipTransaction lastTx = transactionRepository.findByCustomerId(m.getCustomer().getId()).stream()
                    .filter(t -> !Boolean.TRUE.equals(t.getCancelled()))
                    .max((t1, t2) -> t1.getTransactionDate().compareTo(t2.getTransactionDate()))
                    .orElse(null);
            
            String pName = "Plan Genérico";
            if (lastTx != null && lastTx.getPlan() != null) {
                pName = lastTx.getPlan().getName();
            }

            com.example.gymbackend.payload.dto.MembershipAnalysisDTO dto = analysisMap.computeIfAbsent(pName, 
                    k -> new com.example.gymbackend.payload.dto.MembershipAnalysisDTO(k, 0, 0, 0));

            if ("ACTIVE".equalsIgnoreCase(m.getStatus()) && m.getEndDate() != null && m.getEndDate().isAfter(today)) {
                dto.setActiveCount(dto.getActiveCount() + 1);
            } else if ("CANCELLED".equalsIgnoreCase(m.getStatus())) {
                dto.setCancelledCount(dto.getCancelledCount() + 1);
            } else {
                dto.setExpiredCount(dto.getExpiredCount() + 1);
            }
        }
        List<com.example.gymbackend.payload.dto.MembershipAnalysisDTO> membershipAnalysis = new java.util.ArrayList<>(analysisMap.values());

        // 3. Métricas Clave (Calculadas en base a datos reales)
        List<Map<String, Object>> renewalRate = new java.util.ArrayList<>();
        List<Map<String, Object>> nonRenewalRate = new java.util.ArrayList<>();
        List<Map<String, Object>> newSignupsRate = new java.util.ArrayList<>();

        Map<Integer, Integer> newSignupsByMonthMap = new HashMap<>();
        Map<Integer, Integer> renewalsByMonthMap = new HashMap<>();
        Map<Integer, Integer> expirationsByMonthMap = new HashMap<>();

        for (MembershipTransaction t : filteredTransactions) {
            if (t.getTransactionDate().getYear() == currentYear && t.getCustomer() != null) {
                int month = t.getTransactionDate().getMonthValue();
                com.example.gymbackend.model.Customer c = t.getCustomer();
                LocalDateTime firstTx = customerFirstTxMap.get(c);
                if (firstTx != null && firstTx.getMonthValue() == month && firstTx.getYear() == currentYear) {
                    newSignupsByMonthMap.put(month, newSignupsByMonthMap.getOrDefault(month, 0) + 1);
                } else {
                    renewalsByMonthMap.put(month, renewalsByMonthMap.getOrDefault(month, 0) + 1);
                }
            }
        }

        for (Membership m : allMemberships) {
            if (m.getEndDate() != null && m.getEndDate().getYear() == currentYear && !"CANCELLED".equalsIgnoreCase(m.getStatus())) {
                int month = m.getEndDate().getMonthValue();
                expirationsByMonthMap.put(month, expirationsByMonthMap.getOrDefault(month, 0) + 1);
            }
        }

        for (int i = 1; i <= 12; i++) {
            int renewals = renewalsByMonthMap.getOrDefault(i, 0);
            int expirations = expirationsByMonthMap.getOrDefault(i, 0);
            int nuevos = newSignupsByMonthMap.getOrDefault(i, 0);

            double totalEndings = renewals + expirations;
            double renRate = totalEndings > 0 ? (renewals / totalEndings) * 100.0 : 0.0;
            double nonRenRate = totalEndings > 0 ? (expirations / totalEndings) * 100.0 : 0.0;

            Map<String, Object> ren = new HashMap<>();
            ren.put("month", mapMonthName(i));
            ren.put("rate", renRate);
            renewalRate.add(ren);

            Map<String, Object> nonRen = new HashMap<>();
            nonRen.put("month", mapMonthName(i));
            nonRen.put("rate", nonRenRate);
            nonRenewalRate.add(nonRen);

            Map<String, Object> newS = new HashMap<>();
            newS.put("month", mapMonthName(i));
            newS.put("rate", nuevos); // Para nuevos, mandamos el conteo real
            newSignupsRate.add(newS);
        }

        com.example.gymbackend.payload.dto.KeyMetricsDTO keyMetrics = new com.example.gymbackend.payload.dto.KeyMetricsDTO(renewalRate, nonRenewalRate, newSignupsRate);

        return com.example.gymbackend.payload.dto.DashboardStatsDTO.builder()
                .activeCustomers(activeCustomers)
                .totalRevenue(totalRevenue)
                .averageRevenuePerCustomer(averagePerCustomer)
                .monthlyRevenue(monthlyRevenue)
                .planDistribution(planDistribution)
                .historicalStats(historicalStats)
                .topCustomers(topCustomers)
                .keyMetrics(keyMetrics)
                .membershipAnalysis(membershipAnalysis)
                .build();
    }

    private String mapMonthName(int month) {
        String[] months = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
        return (month >= 1 && month <= 12) ? months[month - 1] : "Unknown";
    }

    private LocalDate calculateEndDate(LocalDate startDate, MembershipPlan plan) {
        if (plan == null) {
            return startDate.plusMonths(1);
        }
        String unit = resolveEffectiveDurationUnit(plan);
        if ("DAYS".equals(unit)) {
            int days = (plan.getDurationDays() != null && plan.getDurationDays() > 0) ? plan.getDurationDays() : 30;
            return startDate.plusDays(days);
        }
        int months = resolveEffectiveDurationMonths(plan);
        return startDate.plusMonths(months);
    }

    private String resolveEffectiveDurationUnit(MembershipPlan plan) {
        if ("DAYS".equalsIgnoreCase(plan.getDurationUnit())) {
            return "DAYS";
        }
        if ("MONTHS".equalsIgnoreCase(plan.getDurationUnit())) {
            return "MONTHS";
        }
        // Legacy rows (duration_unit NULL): infer cleanly from duration_months / duration_days
        if (plan.getDurationMonths() != null && plan.getDurationMonths() > 0) {
            return "MONTHS";
        }
        if (plan.getDurationDays() != null && plan.getDurationDays() > 0 && plan.getDurationDays() % 30 != 0) {
            return "DAYS";
        }
        return "MONTHS";
    }

    private int resolveEffectiveDurationMonths(MembershipPlan plan) {
        if (plan.getDurationMonths() != null && plan.getDurationMonths() > 0) {
            return plan.getDurationMonths();
        }
        if (plan.getDurationDays() != null && plan.getDurationDays() > 0) {
            return Math.max(1, (int) Math.round(plan.getDurationDays() / 30.0));
        }
        return 1;
    }

    private String resolveCurrentUsername() {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
                return auth.getName();
            }
        } catch (Exception ignored) {}
        return "sistema";
    }

    private MembershipDTO mapToDTO(Membership m) {
        Integer maxEntries = m.getMaxEntries();
        Integer entriesUsed = m.getEntriesUsed() != null ? m.getEntriesUsed() : 0;
        Integer entriesRemaining = maxEntries != null ? Math.max(0, maxEntries - entriesUsed) : null;
        String planName = null;
        try {
            if (m.getPlan() != null) planName = m.getPlan().getName();
        } catch (Exception ignored) {}

        return MembershipDTO.builder()
                .id(m.getId())
                .customerId(m.getCustomer() != null ? m.getCustomer().getId() : null)
                .branchId(m.getBranch() != null ? m.getBranch().getId() : null)
                .planId(m.getPlan() != null ? m.getPlan().getId() : null)
                .planName(planName)
                .startDate(m.getStartDate())
                .endDate(m.getEndDate())
                .maxEntries(maxEntries)
                .entriesUsed(entriesUsed)
                .entriesRemaining(entriesRemaining)
                .status(m.getStatus())
                .customerFullName(m.getCustomer() != null ? m.getCustomer().getFullName() : null)
                .documentId(m.getCustomer() != null ? m.getCustomer().getDocumentId() : null)
                .profileImageUrl(m.getCustomer() != null ? m.getCustomer().getProfileImageUrl() : null)
                .build();
    }

    private MembershipPlanDTO mapPlanToDTO(MembershipPlan plan) {
        String unit = resolveEffectiveDurationUnit(plan);
        Integer effectiveDays = (plan.getDurationDays() != null && plan.getDurationDays() > 0)
                ? plan.getDurationDays()
                : resolveEffectiveDurationMonths(plan) * 30;
        Integer effectiveMonths = resolveEffectiveDurationMonths(plan);
        return MembershipPlanDTO.builder()
                .id(plan.getId())
                .name(plan.getName())
                .description(plan.getDescription())
                .priceAmount(plan.getPriceAmount())
                .durationMonths(effectiveMonths)
                .durationDays(effectiveDays)
                .durationUnit(unit)
                .maxEntries(plan.getMaxEntries())
                .isPromotion(plan.getIsPromotion())
                .isActive(plan.getIsActive() != null ? plan.getIsActive() : true)
                .build();
    }

    @Override
    public List<com.example.gymbackend.payload.dto.CustomerHistoryDTO> getCustomerHistory(Long customerId) {
        return transactionRepository.findByCustomerId(customerId).stream()
                .sorted((t1, t2) -> t2.getTransactionDate().compareTo(t1.getTransactionDate()))
                .map(this::mapHistoryToDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public com.example.gymbackend.payload.dto.CustomerHistoryDTO cancelTransaction(Long transactionId, String reason) {
        MembershipTransaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Cobro de membresía no encontrado"));

        if (Boolean.TRUE.equals(tx.getCancelled())) {
            return mapHistoryToDTO(tx);
        }

        String trimmedReason = (reason != null) ? reason.trim() : "";
        if (trimmedReason.isBlank()) {
            throw new IllegalArgumentException("Debes indicar un motivo para anular el cobro de membresía.");
        }
        if (trimmedReason.length() > 300) {
            trimmedReason = trimmedReason.substring(0, 300);
        }

        String actor = resolveCurrentUsername();
        tx.setCancelled(true);
        tx.setCancelReason(trimmedReason);
        tx.setCancelledBy(actor);
        tx.setCancelledAt(AppTime.now());
        MembershipTransaction saved = transactionRepository.save(tx);

        Map<String, Object> auditOld = new java.util.LinkedHashMap<>();
        auditOld.put("cancelled", false);
        auditOld.put("amountPaid", saved.getAmountPaid());
        auditOld.put("paymentMethod", saved.getPaymentMethod());

        Map<String, Object> auditNew = new java.util.LinkedHashMap<>();
        auditNew.put("cancelled", true);
        auditNew.put("cancelReason", trimmedReason);
        auditNew.put("cancelledBy", actor);
        auditLogService.record("membership_transactions", saved.getId(), "CANCEL", auditOld, auditNew);

        return mapHistoryToDTO(saved);
    }

    private com.example.gymbackend.payload.dto.CustomerHistoryDTO mapHistoryToDTO(MembershipTransaction t) {
        return com.example.gymbackend.payload.dto.CustomerHistoryDTO.builder()
                .transactionId(t.getId())
                .transactionDate(t.getTransactionDate())
                .planName(t.getPlan() != null ? t.getPlan().getName() : "N/A")
                .amountPaid(t.getAmountPaid())
                .paymentMethod(t.getPaymentMethod() != null ? t.getPaymentMethod() : "EFECTIVO")
                .recordedBy(t.getRecordedBy())
                .branchName(t.getBranch() != null ? t.getBranch().getName() : "N/A")
                .cancelled(Boolean.TRUE.equals(t.getCancelled()))
                .cancelReason(t.getCancelReason())
                .cancelledBy(t.getCancelledBy())
                .cancelledAt(t.getCancelledAt())
                .build();
    }
}
