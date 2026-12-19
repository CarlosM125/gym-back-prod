package com.example.gymbackend.service.impl;

import com.example.gymbackend.model.*;
import com.example.gymbackend.payload.dto.*;
import com.example.gymbackend.repository.*;
import com.example.gymbackend.service.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AccessServiceImpl implements AccessService {

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("America/Guayaquil");

    private final CustomerRepository customerRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipTransactionRepository transactionRepository;
    private final BranchRepository branchRepository;
    private final AccessLogRepository accessLogRepository;

    @Override
    @Transactional
    public AccessCheckResponseDTO checkAccess(AccessCheckRequestDTO request) {
        int warningDays = (request.getWarningDays() != null && request.getWarningDays() >= 0)
                ? request.getWarningDays()
                : 5;
        String source = (request.getSource() != null && !request.getSource().isBlank())
                ? request.getSource()
                : "PC_KIOSK";

        Customer customer = findCustomer(request);
        ZoneId zone = resolveZone(customer);
        LocalDate today = LocalDate.now(zone);
        LocalDateTime now = LocalDateTime.now(zone);

        if (customer == null || "DELETED".equals(customer.getStatus())) {
            return AccessCheckResponseDTO.builder()
                    .accessStatus("NOT_FOUND")
                    .message("Cliente no encontrado en el sistema")
                    .checkedAt(now)
                    .build();
        }

        Membership latestMembership = findRelevantMembership(customer.getId());
        String planName = findLatestPlanName(customer.getId());

        String accessStatus;
        Long daysRemaining = null;
        LocalDate startDate = null;
        LocalDate endDate = null;
        String message;

        if (latestMembership == null || latestMembership.getEndDate() == null) {
            accessStatus = "NO_MEMBERSHIP";
            message = "Sin membresía activa — Acércate a recepción";
        } else {
            startDate = latestMembership.getStartDate();
            endDate = latestMembership.getEndDate();
            daysRemaining = ChronoUnit.DAYS.between(today, endDate);

            if (daysRemaining < 0) {
                accessStatus = "EXPIRED";
                long absDays = Math.abs(daysRemaining);
                message = "Membresía vencida hace " + absDays + (absDays == 1 ? " día" : " días");
            } else if (daysRemaining == 0) {
                accessStatus = "EXPIRING_SOON";
                message = "¡Atención! Tu membresía vence HOY";
            } else if (daysRemaining <= warningDays) {
                accessStatus = "EXPIRING_SOON";
                message = "¡Cerca de caducar! Te " + (daysRemaining == 1 ? "queda 1 día" : "quedan " + daysRemaining + " días");
            } else {
                accessStatus = "ACTIVE";
                message = "¡Bienvenido! Membresía vigente";
            }
        }

        // Save attendance log (deduplicated within 60 seconds for the same customer)
        boolean shouldLog = true;
        Optional<AccessLog> lastLog = accessLogRepository.findFirstByCustomerIdOrderByCheckedAtDesc(customer.getId());
        if (lastLog.isPresent() && lastLog.get().getCheckedAt() != null) {
            long secondsSinceLast = Math.abs(ChronoUnit.SECONDS.between(lastLog.get().getCheckedAt(), now));
            if (secondsSinceLast < 60) {
                shouldLog = false;
            }
        }

        if (shouldLog) {
            AccessLog log = new AccessLog();
            log.setCustomer(customer);
            Branch branch = null;
            if (request.getBranchId() != null) {
                branch = branchRepository.findById(request.getBranchId()).orElse(null);
            }
            if (branch == null) {
                branch = customer.getHomeBranch();
            }
            log.setBranch(branch);
            log.setCustomerName(customer.getFullName());
            log.setDocumentId(customer.getDocumentId());
            log.setAccessStatus(accessStatus);
            log.setDaysRemaining(daysRemaining != null ? daysRemaining.intValue() : null);
            log.setPlanName(planName);
            log.setSource(source);
            log.setConfidence(request.getConfidence());
            log.setCheckedAt(now);
            accessLogRepository.save(log);
        }

        return AccessCheckResponseDTO.builder()
                .customerId(customer.getId())
                .fullName(customer.getFullName())
                .documentId(customer.getDocumentId())
                .pinZkteco(customer.getPinZkteco())
                .profileImageUrl(customer.getProfileImageUrl())
                .homeBranchName(customer.getHomeBranch() != null ? customer.getHomeBranch().getName() : null)
                .accessStatus(accessStatus)
                .planName(planName)
                .startDate(startDate)
                .endDate(endDate)
                .daysRemaining(daysRemaining)
                .message(message)
                .checkedAt(now)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<FaceGalleryItemDTO> getFaceGallery() {
        List<Customer> enrolled = customerRepository.findAllWithFaceDescriptor();
        if (enrolled.isEmpty()) {
            return Collections.emptyList();
        }

        LocalDate today = LocalDate.now(DEFAULT_ZONE);
        List<Long> customerIds = enrolled.stream().map(Customer::getId).collect(Collectors.toList());

        Map<Long, Membership> relevantMemMap = new HashMap<>();
        List<Membership> allMems = membershipRepository.findByCustomerIdIn(customerIds);
        for (Membership m : allMems) {
            if (m.getCustomer() == null || m.getEndDate() == null) continue;
            Long cid = m.getCustomer().getId();
            Membership current = relevantMemMap.get(cid);
            boolean mActive = "ACTIVE".equals(m.getStatus());
            boolean currentActive = current != null && "ACTIVE".equals(current.getStatus());

            if (current == null) {
                relevantMemMap.put(cid, m);
            } else if (mActive && !currentActive) {
                relevantMemMap.put(cid, m);
            } else if (mActive == currentActive && m.getEndDate().isAfter(current.getEndDate())) {
                relevantMemMap.put(cid, m);
            }
        }

        Map<Long, String> planNameMap = new HashMap<>();
        Map<Long, LocalDateTime> latestTxDateMap = new HashMap<>();
        List<MembershipTransaction> allTxs = transactionRepository.findByCustomerIdIn(customerIds);
        for (MembershipTransaction tx : allTxs) {
            if (tx.getCustomer() == null || tx.getPlan() == null) continue;
            Long cid = tx.getCustomer().getId();
            LocalDateTime txDate = tx.getTransactionDate() != null ? tx.getTransactionDate() : LocalDateTime.MIN;
            LocalDateTime existingDate = latestTxDateMap.get(cid);
            if (existingDate == null || txDate.isAfter(existingDate)) {
                latestTxDateMap.put(cid, txDate);
                planNameMap.put(cid, tx.getPlan().getName());
            }
        }

        return enrolled.stream().map(c -> {
            Membership mem = relevantMemMap.get(c.getId());
            String memStatus = "NONE";
            if (mem != null && mem.getEndDate() != null) {
                memStatus = mem.getEndDate().isBefore(today) ? "EXPIRED" : "ACTIVE";
            }
            return FaceGalleryItemDTO.builder()
                    .id(c.getId())
                    .fullName(c.getFullName())
                    .documentId(c.getDocumentId())
                    .pinZkteco(c.getPinZkteco())
                    .profileImageUrl(c.getProfileImageUrl())
                    .faceDescriptor(c.getFaceDescriptor())
                    .currentPlanName(planNameMap.getOrDefault(c.getId(), "Membresía"))
                    .currentStartDate(mem != null ? mem.getStartDate() : null)
                    .currentEndDate(mem != null ? mem.getEndDate() : null)
                    .membershipStatus(memStatus)
                    .build();
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<FaceGalleryItemDTO> getPendingFaceEnrollment() {
        List<Customer> pending = customerRepository.findAllPendingFaceEnrollment();
        return pending.stream().map(c -> FaceGalleryItemDTO.builder()
                .id(c.getId())
                .fullName(c.getFullName())
                .documentId(c.getDocumentId())
                .pinZkteco(c.getPinZkteco())
                .profileImageUrl(c.getProfileImageUrl())
                .build()).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AccessLogDTO> getRecentAccessLogs() {
        return accessLogRepository.findTop20ByOrderByCheckedAtDesc().stream()
                .map(log -> AccessLogDTO.builder()
                        .id(log.getId())
                        .customerId(log.getCustomer() != null ? log.getCustomer().getId() : null)
                        .customerName(log.getCustomerName())
                        .documentId(log.getDocumentId())
                        .profileImageUrl(log.getCustomer() != null ? log.getCustomer().getProfileImageUrl() : null)
                        .accessStatus(log.getAccessStatus())
                        .daysRemaining(log.getDaysRemaining())
                        .planName(log.getPlanName())
                        .source(log.getSource())
                        .checkedAt(log.getCheckedAt())
                        .build())
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getGalleryVersion() {
        long enrolledCount = customerRepository.countWithFaceDescriptor();
        long pendingCount = customerRepository.countPendingFaceEnrollment();
        LocalDateTime maxCust = customerRepository.findMaxCustomerUpdatedAt();
        long memCount = membershipRepository.countAllMemberships();
        LocalDateTime maxMem = membershipRepository.findMaxMembershipUpdatedAt();

        String version = String.format("c:%d:%s|m:%d:%s|p:%d",
                enrolledCount,
                maxCust != null ? maxCust.toString() : "0",
                memCount,
                maxMem != null ? maxMem.toString() : "0",
                pendingCount);

        Map<String, Object> res = new HashMap<>();
        res.put("version", version);
        res.put("enrolledCount", enrolledCount);
        res.put("pendingCount", pendingCount);
        return res;
    }

    private Customer findCustomer(AccessCheckRequestDTO request) {
        if (request.getCustomerId() != null) {
            return customerRepository.findById(request.getCustomerId()).orElse(null);
        }
        if (request.getPinZkteco() != null) {
            return customerRepository.findByPinZkteco(request.getPinZkteco()).orElse(null);
        }
        if (request.getDocumentId() != null && !request.getDocumentId().isBlank()) {
            return customerRepository.findByDocumentId(request.getDocumentId().trim()).orElse(null);
        }
        return null;
    }

    private ZoneId resolveZone(Customer customer) {
        try {
            if (customer != null && customer.getHomeBranch() != null && customer.getHomeBranch().getTimezone() != null) {
                return ZoneId.of(customer.getHomeBranch().getTimezone());
            }
        } catch (Exception ignored) {}
        return DEFAULT_ZONE;
    }

    private Membership findRelevantMembership(Long customerId) {
        List<Membership> all = membershipRepository.findByCustomerId(customerId);
        if (all.isEmpty()) return null;

        Membership bestActive = all.stream()
                .filter(m -> "ACTIVE".equals(m.getStatus()) && m.getEndDate() != null)
                .max(Comparator.comparing(Membership::getEndDate))
                .orElse(null);
        if (bestActive != null) return bestActive;

        return all.stream()
                .filter(m -> m.getEndDate() != null)
                .max(Comparator.comparing(Membership::getEndDate))
                .orElse(null);
    }

    private String findLatestPlanName(Long customerId) {
        return transactionRepository.findByCustomerId(customerId).stream()
                .filter(tx -> tx.getPlan() != null && tx.getPlan().getName() != null)
                .max(Comparator.comparing(tx -> tx.getTransactionDate() != null ? tx.getTransactionDate() : LocalDateTime.MIN))
                .map(tx -> tx.getPlan().getName())
                .orElse("Membresía");
    }
}
