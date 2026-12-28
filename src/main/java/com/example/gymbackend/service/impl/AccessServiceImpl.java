package com.example.gymbackend.service.impl;

import com.example.gymbackend.model.*;
import com.example.gymbackend.payload.dto.*;
import com.example.gymbackend.repository.*;
import com.example.gymbackend.service.AccessService;
import com.example.gymbackend.util.AppTime;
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
        int warningEntries = (request.getWarningEntries() != null && request.getWarningEntries() >= 0)
                ? request.getWarningEntries()
                : 3;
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
        String planName = resolvePlanName(latestMembership, customer.getId());

        String accessStatus;
        Long daysRemaining = null;
        LocalDate startDate = null;
        LocalDate endDate = null;
        Integer maxEntries = null;
        Integer entriesUsed = null;
        Integer entriesRemaining = null;
        boolean entryCounted = false;
        boolean alreadyEnteredToday = false;
        String message;

        if (latestMembership == null || latestMembership.getEndDate() == null) {
            accessStatus = "NO_MEMBERSHIP";
            message = "Sin membresía activa — Acércate a recepción";
        } else {
            startDate = latestMembership.getStartDate();
            endDate = latestMembership.getEndDate();
            daysRemaining = ChronoUnit.DAYS.between(today, endDate);
            maxEntries = latestMembership.getMaxEntries();
            int currentUsed = latestMembership.getEntriesUsed() != null ? latestMembership.getEntriesUsed() : 0;
            alreadyEnteredToday = accessLogRepository.existsByMembershipIdAndAccessDateAndEntryCountedTrue(
                    latestMembership.getId(), today);

            if (daysRemaining <= 0) {
                accessStatus = "EXPIRED";
                entriesUsed = currentUsed;
                entriesRemaining = maxEntries != null ? Math.max(0, maxEntries - currentUsed) : null;
                if (daysRemaining == 0) {
                    message = "¡Tu membresía vence hoy! — Debes renovar hoy para entrenar";
                } else {
                    long absDays = Math.abs(daysRemaining);
                    message = absDays == 1
                            ? "Membresía vencida — Venció ayer"
                            : "Membresía vencida hace " + absDays + " días";
                }
            } else if (maxEntries != null && currentUsed >= maxEntries && !alreadyEnteredToday) {
                accessStatus = "NO_ENTRIES";
                entriesUsed = currentUsed;
                entriesRemaining = 0;
                message = String.format("Cupos agotados (ya usaste %d de %d ingresos) — Renueva en recepción", currentUsed, maxEntries);
            } else {
                // Valid membership! Count max 1 entry per calendar day
                if (!alreadyEnteredToday) {
                    currentUsed += 1;
                    latestMembership.setEntriesUsed(currentUsed);
                    membershipRepository.save(latestMembership);
                    entryCounted = true;
                }
                entriesUsed = currentUsed;
                entriesRemaining = maxEntries != null ? Math.max(0, maxEntries - currentUsed) : null;

                boolean lowDays = daysRemaining <= warningDays;
                boolean lowEntries = entriesRemaining != null && entriesRemaining <= warningEntries;

                if (lowDays || lowEntries) {
                    accessStatus = "EXPIRING_SOON";
                    if (entriesRemaining != null && entriesRemaining == 0) {
                        message = String.format("¡Hoy es tu último ingreso! (%d/%d usados) — Renueva para tu próxima visita", currentUsed, maxEntries);
                    } else if (lowEntries && !lowDays) {
                        message = entriesRemaining == 1
                                ? "¡Pocos ingresos! Después de hoy te queda 1 ingreso más"
                                : "¡Pocos ingresos! Después de hoy te quedan " + entriesRemaining + " ingresos";
                    } else if (daysRemaining == 1) {
                        message = "¡Hoy es tu último día de entrenamiento! — Tu pago vence mañana";
                    } else if (lowEntries) {
                        message = String.format("¡Cerca de caducar! Tu pago es en %d días y te %s",
                                daysRemaining,
                                entriesRemaining == 1 ? "queda 1 ingreso más" : "quedan " + entriesRemaining + " ingresos");
                    } else {
                        message = "¡Cerca de caducar! Tu membresía vence en " + daysRemaining + " días";
                    }
                } else {
                    accessStatus = "ACTIVE";
                    message = alreadyEnteredToday
                            ? "¡Bienvenido de nuevo! (Ingreso de hoy ya contabilizado)"
                            : "¡Bienvenido! Membresía vigente";
                }
            }
        }

        // Save attendance log (always save if entryCounted=true; deduplicate repeat non-counted scans within 60s)
        boolean shouldLog = entryCounted;
        if (!shouldLog) {
            shouldLog = true;
            Optional<AccessLog> lastLog = accessLogRepository.findFirstByCustomerIdOrderByCheckedAtDesc(customer.getId());
            if (lastLog.isPresent() && lastLog.get().getCheckedAt() != null) {
                long secondsSinceLast = Math.abs(ChronoUnit.SECONDS.between(lastLog.get().getCheckedAt(), now));
                if (secondsSinceLast < 60) {
                    shouldLog = false;
                }
            }
        }

        if (shouldLog) {
            AccessLog log = new AccessLog();
            log.setCustomer(customer);
            log.setMembership(latestMembership);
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
            log.setMaxEntries(maxEntries);
            log.setEntriesRemaining(entriesRemaining);
            log.setEntryCounted(entryCounted);
            log.setAccessDate(today);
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
                .maxEntries(maxEntries)
                .entriesUsed(entriesUsed)
                .entriesRemaining(entriesRemaining)
                .entryCounted(entryCounted)
                .alreadyEnteredToday(alreadyEnteredToday)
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

        LocalDate today = AppTime.today();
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
            Integer maxEntries = null;
            Integer entriesUsed = null;
            Integer entriesRemaining = null;
            String pName = planNameMap.getOrDefault(c.getId(), "Membresía");

            if (mem != null && mem.getEndDate() != null) {
                if (mem.getPlan() != null && mem.getPlan().getName() != null) {
                    pName = mem.getPlan().getName();
                }
                maxEntries = mem.getMaxEntries();
                entriesUsed = mem.getEntriesUsed() != null ? mem.getEntriesUsed() : 0;
                entriesRemaining = maxEntries != null ? Math.max(0, maxEntries - entriesUsed) : null;

                if (!mem.getEndDate().isAfter(today)) {
                    memStatus = "EXPIRED";
                } else if (maxEntries != null && entriesUsed >= maxEntries) {
                    memStatus = "NO_ENTRIES";
                } else {
                    memStatus = "ACTIVE";
                }
            }
            // LOPDP Art. 10 (data minimization): omit documentId from bulk kiosk face gallery response
            return FaceGalleryItemDTO.builder()
                    .id(c.getId())
                    .fullName(c.getFullName())
                    .pinZkteco(c.getPinZkteco())
                    .profileImageUrl(c.getProfileImageUrl())
                    .faceDescriptor(c.getFaceDescriptor())
                    .currentPlanName(pName)
                    .currentStartDate(mem != null ? mem.getStartDate() : null)
                    .currentEndDate(mem != null ? mem.getEndDate() : null)
                    .maxEntries(maxEntries)
                    .entriesUsed(entriesUsed)
                    .entriesRemaining(entriesRemaining)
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
                .map(this::toLogDTO)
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

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getAccessLogsReport(LocalDate fromDate, LocalDate toDate, Long branchId, String search) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today();
        LocalDate end = toDate != null ? toDate : start;

        List<AccessLog> logs = accessLogRepository.findFilteredLogs(
                start.atStartOfDay(),
                end.atTime(23, 59, 59),
                branchId,
                search != null ? search.trim() : null
        );

        List<AccessLogDTO> dtoList = logs.stream().map(this::toLogDTO).collect(Collectors.toList());

        long countedEntries = logs.stream()
                .filter(l -> Boolean.TRUE.equals(l.getEntryCounted()))
                .count();
        long deniedEntries = logs.stream()
                .filter(l -> "EXPIRED".equals(l.getAccessStatus())
                        || "NO_ENTRIES".equals(l.getAccessStatus())
                        || "NO_MEMBERSHIP".equals(l.getAccessStatus()))
                .count();
        long uniqueCustomers = logs.stream()
                .filter(l -> l.getCustomer() != null)
                .map(l -> l.getCustomer().getId())
                .distinct()
                .count();

        Map<String, Object> summary = new HashMap<>();
        summary.put("totalScans", logs.size());
        summary.put("countedEntries", countedEntries);
        summary.put("uniqueCustomers", uniqueCustomers);
        summary.put("deniedEntries", deniedEntries);

        Map<String, Object> result = new HashMap<>();
        result.put("summary", summary);
        result.put("logs", dtoList);
        result.put("fromDate", start);
        result.put("toDate", end);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AccessLogDTO> getCustomerAccessLogs(Long customerId) {
        return accessLogRepository.findByCustomerIdOrderByCheckedAtDesc(customerId).stream()
                .map(this::toLogDTO)
                .collect(Collectors.toList());
    }

    private AccessLogDTO toLogDTO(AccessLog log) {
        return AccessLogDTO.builder()
                .id(log.getId())
                .customerId(log.getCustomer() != null ? log.getCustomer().getId() : null)
                .customerName(log.getCustomerName())
                .documentId(log.getDocumentId())
                .profileImageUrl(log.getCustomer() != null ? log.getCustomer().getProfileImageUrl() : null)
                .branchName(log.getBranch() != null ? log.getBranch().getName() : null)
                .accessStatus(log.getAccessStatus())
                .daysRemaining(log.getDaysRemaining())
                .maxEntries(log.getMaxEntries())
                .entriesRemaining(log.getEntriesRemaining())
                .entryCounted(log.getEntryCounted() != null ? log.getEntryCounted() : true)
                .accessDate(log.getAccessDate() != null ? log.getAccessDate() : (log.getCheckedAt() != null ? log.getCheckedAt().toLocalDate() : null))
                .planName(log.getPlanName())
                .source(log.getSource())
                .checkedAt(log.getCheckedAt())
                .build();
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
        if (customer != null && customer.getHomeBranch() != null) {
            return AppTime.resolveZone(customer.getHomeBranch().getTimezone());
        }
        return AppTime.DEFAULT_ZONE;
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

    private String resolvePlanName(Membership membership, Long customerId) {
        if (membership != null && membership.getPlan() != null && membership.getPlan().getName() != null) {
            return membership.getPlan().getName();
        }
        return transactionRepository.findByCustomerId(customerId).stream()
                .filter(tx -> tx.getPlan() != null && tx.getPlan().getName() != null)
                .max(Comparator.comparing(tx -> tx.getTransactionDate() != null ? tx.getTransactionDate() : LocalDateTime.MIN))
                .map(tx -> tx.getPlan().getName())
                .orElse("Membresía");
    }
}
