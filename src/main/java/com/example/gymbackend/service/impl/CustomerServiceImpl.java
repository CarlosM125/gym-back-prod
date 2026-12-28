package com.example.gymbackend.service.impl;

import com.example.gymbackend.exception.ResourceNotFoundException;
import com.example.gymbackend.model.AccessLog;
import com.example.gymbackend.model.Branch;
import com.example.gymbackend.model.Customer;
import com.example.gymbackend.model.Membership;
import com.example.gymbackend.model.MembershipTransaction;
import com.example.gymbackend.payload.dto.CustomerDTO;
import com.example.gymbackend.payload.dto.CustomerDataExportDTO;
import com.example.gymbackend.payload.dto.CustomerHistoryDTO;
import com.example.gymbackend.repository.AccessLogRepository;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.repository.CustomerRepository;
import com.example.gymbackend.repository.MembershipRepository;
import com.example.gymbackend.repository.MembershipTransactionRepository;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.service.CloudinaryService;
import com.example.gymbackend.service.CustomerService;
import com.example.gymbackend.util.AppTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerServiceImpl implements CustomerService {

    public static final String DEFAULT_PRIVACY_POLICY_VERSION = "2026-04-v1";

    private final CustomerRepository customerRepository;
    private final BranchRepository branchRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipTransactionRepository transactionRepository;
    private final AccessLogRepository accessLogRepository;
    private final CloudinaryService cloudinaryService;
    private final AuditLogService auditLogService;

    @Value("${lopdp.privacy-policy-version:2026-04-v1}")
    private String configuredPolicyVersion = DEFAULT_PRIVACY_POLICY_VERSION;

    @Value("${lopdp.biometric-retention-months:12}")
    private int configuredRetentionMonths = 12;

    @Value("${lopdp.auto-purge-biometrics:false}")
    private boolean autoPurgeBiometrics = false;

    @Override
    @Transactional
    public CustomerDTO registerCustomer(CustomerDTO dto) {
        if (dto.getDocumentId() != null && customerRepository.findByDocumentId(dto.getDocumentId()).isPresent()) {
            throw new IllegalArgumentException("Document ID already registered");
        }

        LocalDate today = AppTime.today();
        if (dto.getBirthDate() != null && dto.getBirthDate().isAfter(today)) {
            throw new IllegalArgumentException("La fecha de nacimiento no puede ser una fecha futura.");
        }

        boolean minor = isMinor(dto.getBirthDate(), today);
        if (minor && !hasValidLegalRepresentative(
                dto.getLegalRepresentativeName(),
                dto.getLegalRepresentativeDoc(),
                dto.getLegalRepresentativeConsent())) {
            throw new IllegalArgumentException(
                    "Para registrar a un menor de edad se requiere nombre, cédula y autorización expresa del representante legal (Art. 21 LOPDP).");
        }

        LocalDateTime now = AppTime.now();
        String policyVersion = resolvePolicyVersion(dto.getPrivacyPolicyVersion());

        Customer customer = new Customer();
        customer.setFullName(dto.getFullName());
        customer.setDocumentId(dto.getDocumentId());
        customer.setEmail(dto.getEmail());
        customer.setPhone(dto.getPhone());
        customer.setBirthDate(dto.getBirthDate());
        customer.setStatus("ACTIVE");

        boolean generalConsent = Boolean.TRUE.equals(dto.getConsentGiven());
        customer.setConsentGiven(generalConsent);
        if (generalConsent) {
            customer.setConsentGivenAt(now);
            customer.setPrivacyPolicyVersion(policyVersion);
        }

        if (minor) {
            customer.setLegalRepresentativeName(dto.getLegalRepresentativeName().trim());
            customer.setLegalRepresentativeDoc(dto.getLegalRepresentativeDoc().trim());
            customer.setLegalRepresentativeConsent(true);
        } else {
            customer.setLegalRepresentativeName(
                    dto.getLegalRepresentativeName() != null && !dto.getLegalRepresentativeName().isBlank()
                            ? dto.getLegalRepresentativeName().trim() : null);
            customer.setLegalRepresentativeDoc(
                    dto.getLegalRepresentativeDoc() != null && !dto.getLegalRepresentativeDoc().isBlank()
                            ? dto.getLegalRepresentativeDoc().trim() : null);
            customer.setLegalRepresentativeConsent(Boolean.TRUE.equals(dto.getLegalRepresentativeConsent()));
        }

        // LOPDP Art. 8, 25, 26: Separate optional biometric consent
        if (Boolean.FALSE.equals(dto.getBiometricConsentGiven())) {
            // Explicit opt-out: never store facial descriptor
            customer.setBiometricConsentGiven(false);
            customer.setBiometricConsentAt(null);
            customer.setFaceDescriptor(null);
            customer.setProfileImageUrl(null);
        } else if (Boolean.TRUE.equals(dto.getBiometricConsentGiven())) {
            customer.setBiometricConsentGiven(true);
            customer.setBiometricConsentAt(now);
            if (customer.getPrivacyPolicyVersion() == null) {
                customer.setPrivacyPolicyVersion(policyVersion);
            }
            customer.setProfileImageUrl(dto.getProfileImageUrl());
            if (dto.getFaceDescriptor() != null && !dto.getFaceDescriptor().isBlank()) {
                customer.setFaceDescriptor(dto.getFaceDescriptor());
            }
        } else {
            // Legacy caller compatibility (biometricConsentGiven omitted): only store if general consent was given
            customer.setProfileImageUrl(dto.getProfileImageUrl());
            if (generalConsent && dto.getFaceDescriptor() != null && !dto.getFaceDescriptor().isBlank()) {
                customer.setFaceDescriptor(dto.getFaceDescriptor());
                customer.setBiometricConsentGiven(true);
                customer.setBiometricConsentAt(now);
            } else {
                customer.setBiometricConsentGiven(false);
                customer.setBiometricConsentAt(null);
            }
        }

        if (dto.getPinZkteco() == null) {
            customer.setPinZkteco(generateUniquePin());
        } else {
            customer.setPinZkteco(dto.getPinZkteco());
        }

        if (dto.getHomeBranchId() != null) {
            Branch branch = branchRepository.findById(dto.getHomeBranchId())
                    .orElseThrow(() -> new IllegalArgumentException("Branch not found"));
            customer.setHomeBranch(branch);
        }

        Customer saved = customerRepository.save(customer);

        Map<String, Object> auditData = new LinkedHashMap<>();
        auditData.put("consentGiven", saved.getConsentGiven());
        auditData.put("biometricConsentGiven", saved.getBiometricConsentGiven());
        auditData.put("hasFaceDescriptor", saved.getFaceDescriptor() != null && !saved.getFaceDescriptor().isBlank());
        auditData.put("privacyPolicyVersion", saved.getPrivacyPolicyVersion());
        auditData.put("isMinor", minor);
        auditLogService.record("customers", saved.getId(), "INSERT", null, auditData);

        return mapToDTO(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CustomerDTO> getAllCustomers() {
        List<Customer> allCustomers = customerRepository.findAll().stream()
                .filter(c -> !"DELETED".equals(c.getStatus()))
                .collect(Collectors.toList());

        List<Long> customerIds = allCustomers.stream().map(Customer::getId).collect(Collectors.toList());

        // Evita el error de IN clause vacio
        Map<Long, Membership> activeMemMap = new HashMap<>();
        if (!customerIds.isEmpty()) {
            List<Membership> activeMemberships = membershipRepository.findByCustomerIdIn(customerIds).stream()
                    .filter(m -> "ACTIVE".equals(m.getStatus()))
                    .collect(Collectors.toList());

            for (Membership m : activeMemberships) {
                if (m.getCustomer() != null) {
                    Long cid = m.getCustomer().getId();
                    if (!activeMemMap.containsKey(cid) ||
                            (m.getEndDate() != null && activeMemMap.get(cid).getEndDate() != null &&
                                    m.getEndDate().isAfter(activeMemMap.get(cid).getEndDate()))) {
                        activeMemMap.put(cid, m);
                    }
                }
            }
        }

        return allCustomers.stream()
                .map(c -> mapToDTOWithMem(c, activeMemMap.get(c.getId())))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<CustomerDTO> getCustomersPaged(String search, String filterStatus, org.springframework.data.domain.Pageable pageable) {
        org.springframework.data.domain.Page<Customer> page =
                customerRepository.searchCustomers(search != null ? search.trim() : null, filterStatus, AppTime.today(), pageable);

        List<Long> customerIds = page.getContent().stream().map(Customer::getId).collect(Collectors.toList());
        Map<Long, Membership> activeMemMap = new HashMap<>();
        if (!customerIds.isEmpty()) {
            List<Membership> activeMemberships = membershipRepository.findByCustomerIdIn(customerIds).stream()
                    .filter(m -> "ACTIVE".equals(m.getStatus()))
                    .collect(Collectors.toList());
            for (Membership m : activeMemberships) {
                if (m.getCustomer() != null) {
                    Long cid = m.getCustomer().getId();
                    if (!activeMemMap.containsKey(cid) ||
                            (m.getEndDate() != null && activeMemMap.get(cid).getEndDate() != null &&
                                    m.getEndDate().isAfter(activeMemMap.get(cid).getEndDate()))) {
                        activeMemMap.put(cid, m);
                    }
                }
            }
        }

        return page.map(c -> mapToDTOWithMem(c, activeMemMap.get(c.getId())));
    }

    @Override
    public CustomerDTO getCustomerByDocumentId(String documentId) {
        Customer customer = customerRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con documento: " + documentId));
        return mapToDTO(customer);
    }

    @Override
    @Transactional
    public CustomerDTO updateCustomer(Long id, CustomerDTO dto) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado: " + id));

        if ("DELETED".equals(customer.getStatus())) {
            throw new IllegalArgumentException("No se puede modificar un cliente eliminado/anonimizado (Art. 15 LOPDP).");
        }

        LocalDate today = AppTime.today();
        if (dto.getBirthDate() != null && dto.getBirthDate().isAfter(today)) {
            throw new IllegalArgumentException("La fecha de nacimiento no puede ser una fecha futura.");
        }

        LocalDate previousBirthDate = customer.getBirthDate();
        List<String> modifiedFields = new ArrayList<>();

        if (dto.getDocumentId() != null && !dto.getDocumentId().equals(customer.getDocumentId())) {
            if (customerRepository.findByDocumentId(dto.getDocumentId()).isPresent()) {
                throw new IllegalArgumentException("Document ID already registered to another customer");
            }
            customer.setDocumentId(dto.getDocumentId());
            modifiedFields.add("documentId");
        }

        if (dto.getFullName() != null && !dto.getFullName().isEmpty() && !dto.getFullName().equals(customer.getFullName())) {
            customer.setFullName(dto.getFullName());
            modifiedFields.add("fullName");
        }
        if (dto.getEmail() != null && !dto.getEmail().equals(customer.getEmail())) {
            customer.setEmail(dto.getEmail());
            modifiedFields.add("email");
        }
        if (dto.getBirthDate() != null && !dto.getBirthDate().equals(customer.getBirthDate())) {
            customer.setBirthDate(dto.getBirthDate());
            modifiedFields.add("birthDate");
        }
        if (dto.getPhone() != null && !dto.getPhone().equals(customer.getPhone())) {
            customer.setPhone(dto.getPhone());
            modifiedFields.add("phone");
        }

        // Legal representative updates (Art. 21 LOPDP) — record audit diff only on real changes
        if (dto.getLegalRepresentativeName() != null) {
            String normalizedRepName = dto.getLegalRepresentativeName().isBlank() ? null : dto.getLegalRepresentativeName().trim();
            if (!Objects.equals(normalizedRepName, customer.getLegalRepresentativeName())) {
                customer.setLegalRepresentativeName(normalizedRepName);
                modifiedFields.add("legalRepresentativeName");
            }
        }
        if (dto.getLegalRepresentativeDoc() != null) {
            String normalizedRepDoc = dto.getLegalRepresentativeDoc().isBlank() ? null : dto.getLegalRepresentativeDoc().trim();
            if (!Objects.equals(normalizedRepDoc, customer.getLegalRepresentativeDoc())) {
                customer.setLegalRepresentativeDoc(normalizedRepDoc);
                modifiedFields.add("legalRepresentativeDoc");
            }
        }
        if (dto.getLegalRepresentativeConsent() != null) {
            boolean nextRepConsent = Boolean.TRUE.equals(dto.getLegalRepresentativeConsent());
            boolean currentRepConsent = Boolean.TRUE.equals(customer.getLegalRepresentativeConsent());
            if (nextRepConsent != currentRepConsent) {
                customer.setLegalRepresentativeConsent(nextRepConsent);
                modifiedFields.add("legalRepresentativeConsent");
            }
        }

        boolean minor = isMinor(customer.getBirthDate(), today);
        boolean birthDateChangedToMinor = minor && dto.getBirthDate() != null && !dto.getBirthDate().equals(previousBirthDate);
        boolean wantsBiometricChange = Boolean.TRUE.equals(dto.getBiometricConsentGiven())
                || (dto.getFaceDescriptor() != null && !dto.getFaceDescriptor().isBlank());
        boolean willHaveBiometrics = !Boolean.FALSE.equals(dto.getBiometricConsentGiven())
                && (wantsBiometricChange
                    || Boolean.TRUE.equals(customer.getBiometricConsentGiven())
                    || (customer.getFaceDescriptor() != null && !customer.getFaceDescriptor().isBlank()));

        if (minor && (willHaveBiometrics || birthDateChangedToMinor) && !hasValidLegalRepresentative(customer)) {
            throw new IllegalArgumentException(
                    "No se permite registrar ni mantener datos biométricos (o fecha de nacimiento de menor) sin datos y autorización del representante legal (Art. 21 LOPDP).");
        }

        if (Boolean.TRUE.equals(dto.getConsentGiven()) && customer.getConsentGivenAt() == null) {
            customer.setConsentGiven(true);
            customer.setConsentGivenAt(AppTime.now());
            customer.setPrivacyPolicyVersion(resolvePolicyVersion(dto.getPrivacyPolicyVersion()));
            modifiedFields.add("consentGiven");
        }

        if (Boolean.FALSE.equals(dto.getBiometricConsentGiven())) {
            boolean hadActiveBiometrics = Boolean.TRUE.equals(customer.getBiometricConsentGiven())
                    || (customer.getFaceDescriptor() != null && !customer.getFaceDescriptor().isBlank());
            if (hadActiveBiometrics) {
                if (customer.getProfileImageUrl() != null && customer.getProfileImageUrl().contains("cloudinary.com")) {
                    cloudinaryService.deleteImage(customer.getProfileImageUrl());
                }
                customer.setProfileImageUrl(null);
                customer.setFaceDescriptor(null);
                customer.setBiometricConsentGiven(false);
                customer.setBiometricConsentAt(null);
                modifiedFields.add("biometricRevoked");
            }
        } else {
            if (dto.getProfileImageUrl() != null && !dto.getProfileImageUrl().isEmpty()
                    && !dto.getProfileImageUrl().equals(customer.getProfileImageUrl())) {
                if (customer.getProfileImageUrl() != null && customer.getProfileImageUrl().contains("cloudinary.com")) {
                    cloudinaryService.deleteImage(customer.getProfileImageUrl());
                }
                customer.setProfileImageUrl(dto.getProfileImageUrl());
                modifiedFields.add("profileImageUrl");
            }
            if (dto.getFaceDescriptor() != null && !dto.getFaceDescriptor().isBlank()) {
                customer.setFaceDescriptor(dto.getFaceDescriptor());
                customer.setBiometricConsentGiven(true);
                if (customer.getBiometricConsentAt() == null) {
                    customer.setBiometricConsentAt(AppTime.now());
                }
                if (customer.getPrivacyPolicyVersion() == null) {
                    customer.setPrivacyPolicyVersion(resolvePolicyVersion(dto.getPrivacyPolicyVersion()));
                }
                modifiedFields.add("faceDescriptor");
            } else if (Boolean.TRUE.equals(dto.getBiometricConsentGiven()) && !Boolean.TRUE.equals(customer.getBiometricConsentGiven())) {
                customer.setBiometricConsentGiven(true);
                customer.setBiometricConsentAt(AppTime.now());
                if (customer.getPrivacyPolicyVersion() == null) {
                    customer.setPrivacyPolicyVersion(resolvePolicyVersion(dto.getPrivacyPolicyVersion()));
                }
                modifiedFields.add("biometricConsentGiven");
            }
        }

        Customer saved = customerRepository.save(customer);

        Map<String, Object> auditData = new LinkedHashMap<>();
        auditData.put("modifiedFields", modifiedFields);
        auditData.put("biometricConsentGiven", saved.getBiometricConsentGiven());
        auditData.put("hasFaceDescriptor", saved.getFaceDescriptor() != null && !saved.getFaceDescriptor().isBlank());
        auditLogService.record("customers", saved.getId(), "UPDATE", null, auditData);

        return mapToDTO(saved);
    }

    @Override
    @Transactional
    public CustomerDTO updateFaceDescriptor(Long id, String faceDescriptor, String profileImageUrl) {
        return updateFaceDescriptor(id, faceDescriptor, profileImageUrl, null, null);
    }

    @Override
    @Transactional
    public CustomerDTO updateFaceDescriptor(Long id, String faceDescriptor, String profileImageUrl,
                                            Boolean biometricConsentGiven, String privacyPolicyVersion) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + id));

        if ("DELETED".equals(customer.getStatus())) {
            throw new IllegalArgumentException("No se puede registrar biometría facial a un cliente eliminado (Art. 15 LOPDP).");
        }

        // LOPDP Art. 8 & 25: Require explicit biometric consent (either passed in request or previously recorded)
        boolean hasExplicitConsent = Boolean.TRUE.equals(biometricConsentGiven)
                || (biometricConsentGiven == null && Boolean.TRUE.equals(customer.getBiometricConsentGiven()));
        if (!hasExplicitConsent) {
            throw new IllegalArgumentException(
                    "Se requiere autorización biométrica expresa del cliente para registrar reconocimiento facial (Art. 25 LOPDP).");
        }

        if (isMinor(customer.getBirthDate(), AppTime.today()) && !hasValidLegalRepresentative(customer)) {
            throw new IllegalArgumentException(
                    "No se puede registrar biometría facial de un menor de edad sin datos y autorización del representante legal (Art. 21 LOPDP).");
        }

        if (faceDescriptor != null && !faceDescriptor.isBlank()) {
            customer.setFaceDescriptor(faceDescriptor);
            customer.setBiometricConsentGiven(true);
            customer.setBiometricConsentAt(AppTime.now());
            if (customer.getPrivacyPolicyVersion() == null || (privacyPolicyVersion != null && !privacyPolicyVersion.isBlank())) {
                customer.setPrivacyPolicyVersion(resolvePolicyVersion(privacyPolicyVersion));
            }
        }
        if (profileImageUrl != null && !profileImageUrl.isBlank() && !profileImageUrl.equals(customer.getProfileImageUrl())) {
            if (customer.getProfileImageUrl() != null && customer.getProfileImageUrl().contains("cloudinary.com")) {
                cloudinaryService.deleteImage(customer.getProfileImageUrl());
            }
            customer.setProfileImageUrl(profileImageUrl);
        }

        Customer saved = customerRepository.save(customer);

        Map<String, Object> auditData = new LinkedHashMap<>();
        auditData.put("biometricConsentGiven", saved.getBiometricConsentGiven());
        auditData.put("biometricConsentAt", saved.getBiometricConsentAt() != null ? saved.getBiometricConsentAt().toString() : null);
        auditData.put("privacyPolicyVersion", saved.getPrivacyPolicyVersion());
        auditLogService.record("customers", saved.getId(), "BIOMETRIC_ENROLL", null, auditData);

        return mapToDTO(saved);
    }

    @Override
    @Transactional
    public CustomerDTO revokeBiometrics(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado: " + id));

        if ("DELETED".equals(customer.getStatus())) {
            throw new IllegalArgumentException("El cliente ya se encuentra eliminado y anonimizado.");
        }

        boolean hadDescriptor = customer.getFaceDescriptor() != null && !customer.getFaceDescriptor().isBlank();
        boolean hadPhoto = customer.getProfileImageUrl() != null && !customer.getProfileImageUrl().isBlank();

        if (customer.getProfileImageUrl() != null && customer.getProfileImageUrl().contains("cloudinary.com")) {
            cloudinaryService.deleteImage(customer.getProfileImageUrl());
        }

        customer.setFaceDescriptor(null);
        customer.setProfileImageUrl(null);
        customer.setBiometricConsentGiven(false);
        customer.setBiometricConsentAt(null);

        Customer saved = customerRepository.save(customer);

        Map<String, Object> oldMeta = new LinkedHashMap<>();
        oldMeta.put("hadFaceDescriptor", hadDescriptor);
        oldMeta.put("hadProfilePhoto", hadPhoto);

        Map<String, Object> newMeta = new LinkedHashMap<>();
        newMeta.put("biometricConsentGiven", false);
        newMeta.put("revokedAt", AppTime.now().toString());
        auditLogService.record("customers", saved.getId(), "BIOMETRIC_REVOKE", oldMeta, newMeta);

        return mapToDTO(saved);
    }

    @Override
    @Transactional
    public void deleteCustomer(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado: " + id));

        if ("DELETED".equals(customer.getStatus())) {
            // Idempotent safeguard: ensure historical access logs are anonymized without duplicate audit noise
            accessLogRepository.anonymizeByCustomerId(id);
            return;
        }

        boolean hadDescriptor = customer.getFaceDescriptor() != null && !customer.getFaceDescriptor().isBlank();
        boolean hadPhoto = customer.getProfileImageUrl() != null && !customer.getProfileImageUrl().isBlank();
        boolean hadBirthDate = customer.getBirthDate() != null;

        LocalDateTime deletedAt = AppTime.now();

        customer.setStatus("DELETED");
        customer.setFullName("Usuario Eliminado");
        customer.setDocumentId(UUID.randomUUID().toString()); // Liberar cédula original
        customer.setPinZkteco(null); // Liberar PIN biométrico
        customer.setEmail(null);
        customer.setPhone(null);
        customer.setBirthDate(null);
        customer.setBiometricConsentGiven(false);
        customer.setBiometricConsentAt(null);
        customer.setLegalRepresentativeName(null);
        customer.setLegalRepresentativeDoc(null);
        customer.setLegalRepresentativeConsent(false);
        customer.setDeletedAt(deletedAt);

        if (customer.getProfileImageUrl() != null && customer.getProfileImageUrl().contains("cloudinary.com")) {
            cloudinaryService.deleteImage(customer.getProfileImageUrl());
        }
        customer.setProfileImageUrl(null);
        customer.setFaceDescriptor(null);

        customerRepository.save(customer);

        // LOPDP Art. 15: Anonymize plain-text PII copied into historical access logs
        int anonymizedAccessLogs = accessLogRepository.anonymizeByCustomerId(id);

        Map<String, Object> oldMeta = new LinkedHashMap<>();
        oldMeta.put("hadFaceDescriptor", hadDescriptor);
        oldMeta.put("hadProfilePhoto", hadPhoto);
        oldMeta.put("hadBirthDate", hadBirthDate);

        Map<String, Object> newMeta = new LinkedHashMap<>();
        newMeta.put("status", "DELETED");
        newMeta.put("deletedAt", deletedAt.toString());
        newMeta.put("anonymizedAccessLogs", anonymizedAccessLogs);
        auditLogService.record("customers", id, "LOPDP_DELETE", oldMeta, newMeta);
    }

    @Override
    @Transactional
    public CustomerDataExportDTO exportCustomerData(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado: " + id));

        List<Membership> memberships = membershipRepository.findByCustomerId(id).stream()
                .sorted(Comparator.comparing(
                        m -> m.getStartDate() != null ? m.getStartDate() : LocalDate.MIN,
                        Comparator.reverseOrder()))
                .collect(Collectors.toList());

        List<MembershipTransaction> transactions = transactionRepository.findByCustomerId(id).stream()
                .sorted(Comparator.comparing(
                        t -> t.getTransactionDate() != null ? t.getTransactionDate() : LocalDateTime.MIN,
                        Comparator.reverseOrder()))
                .collect(Collectors.toList());

        List<AccessLog> accessLogs = accessLogRepository.findByCustomerIdOrderByCheckedAtDesc(id);

        List<CustomerDataExportDTO.MembershipRecord> membershipRecords = memberships.stream()
                .map(m -> CustomerDataExportDTO.MembershipRecord.builder()
                        .id(m.getId())
                        .planName(m.getPlan() != null ? m.getPlan().getName() : null)
                        .branchName(m.getBranch() != null ? m.getBranch().getName() : null)
                        .startDate(m.getStartDate())
                        .endDate(m.getEndDate())
                        .status(m.getStatus())
                        .maxEntries(m.getMaxEntries())
                        .entriesUsed(m.getEntriesUsed())
                        .build())
                .collect(Collectors.toList());

        List<CustomerHistoryDTO> paymentRecords = transactions.stream()
                .map(t -> CustomerHistoryDTO.builder()
                        .transactionId(t.getId())
                        .transactionDate(t.getTransactionDate())
                        .planName(t.getPlan() != null ? t.getPlan().getName() : "N/A")
                        .amountPaid(t.getAmountPaid())
                        .paymentMethod(t.getPaymentMethod() != null ? t.getPaymentMethod() : "EFECTIVO")
                        .recordedBy(t.getRecordedBy())
                        .branchName(t.getBranch() != null ? t.getBranch().getName() : "N/A")
                        .build())
                .collect(Collectors.toList());

        List<CustomerDataExportDTO.AttendanceRecord> attendanceRecords = accessLogs.stream()
                .map(a -> CustomerDataExportDTO.AttendanceRecord.builder()
                        .checkedAt(a.getCheckedAt())
                        .accessDate(a.getAccessDate())
                        .branchName(a.getBranch() != null ? a.getBranch().getName() : null)
                        .planName(a.getPlanName())
                        .accessStatus(a.getAccessStatus())
                        .source(a.getSource())
                        .entryCounted(a.getEntryCounted())
                        .build())
                .collect(Collectors.toList());

        CustomerDataExportDTO.LegalRepresentativeData repData = null;
        if (customer.getLegalRepresentativeName() != null
                || customer.getLegalRepresentativeDoc() != null
                || Boolean.TRUE.equals(customer.getLegalRepresentativeConsent())) {
            repData = CustomerDataExportDTO.LegalRepresentativeData.builder()
                    .fullName(customer.getLegalRepresentativeName())
                    .documentId(customer.getLegalRepresentativeDoc())
                    .consentGiven(customer.getLegalRepresentativeConsent())
                    .build();
        }

        LocalDateTime exportedAt = AppTime.now();
        CustomerDataExportDTO exportDTO = CustomerDataExportDTO.builder()
                .exportedAt(exportedAt)
                .legalBasis("Exportación de datos personales — Derechos de Acceso y Portabilidad (Art. 13 y 17 LOPDP Ecuador)")
                .dataController("Gym Friends Fitness")
                .personalData(CustomerDataExportDTO.PersonalData.builder()
                        .id(customer.getId())
                        .fullName(customer.getFullName())
                        .documentId(customer.getDocumentId())
                        .email(customer.getEmail())
                        .phone(customer.getPhone())
                        .birthDate(customer.getBirthDate())
                        .status(customer.getStatus())
                        .homeBranchName(customer.getHomeBranch() != null ? customer.getHomeBranch().getName() : null)
                        .createdAt(customer.getCreatedAt())
                        .updatedAt(customer.getUpdatedAt())
                        .build())
                .consents(CustomerDataExportDTO.ConsentData.builder()
                        .generalConsentGiven(customer.getConsentGiven())
                        .generalConsentGivenAt(customer.getConsentGivenAt())
                        .biometricConsentGiven(customer.getBiometricConsentGiven())
                        .biometricConsentGivenAt(customer.getBiometricConsentAt())
                        .privacyPolicyVersion(customer.getPrivacyPolicyVersion())
                        .hasFacialBiometricTemplate(customer.getFaceDescriptor() != null && !customer.getFaceDescriptor().isBlank())
                        .hasProfilePhoto(customer.getProfileImageUrl() != null && !customer.getProfileImageUrl().isBlank())
                        .build())
                .legalRepresentative(repData)
                .memberships(membershipRecords)
                .paymentHistory(paymentRecords)
                .attendanceLogs(attendanceRecords)
                .build();

        Map<String, Object> auditData = new LinkedHashMap<>();
        auditData.put("exportedAt", exportedAt.toString());
        auditData.put("membershipsCount", membershipRecords.size());
        auditData.put("paymentsCount", paymentRecords.size());
        auditData.put("attendanceCount", attendanceRecords.size());
        auditLogService.record("customers", id, "LOPDP_EXPORT", null, auditData);

        return exportDTO;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getInactiveBiometricsSummary(int inactiveMonths) {
        int safeMonths = inactiveMonths > 0 ? inactiveMonths : Math.max(1, configuredRetentionMonths);
        LocalDate cutoffDate = AppTime.today().minusMonths(safeMonths);
        List<Customer> candidates = customerRepository.findAllWithBiometricOrPhoto();
        List<Customer> eligible = findCustomersEligibleForBiometricPurge(candidates, cutoffDate);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("inactiveMonths", safeMonths);
        summary.put("cutoffDate", cutoffDate.toString());
        summary.put("totalWithBiometricsOrPhoto", candidates.size());
        summary.put("eligibleForPurge", eligible.size());
        return summary;
    }

    @Override
    @Transactional
    public Map<String, Object> purgeInactiveBiometrics(int inactiveMonths) {
        int safeMonths = inactiveMonths > 0 ? inactiveMonths : Math.max(1, configuredRetentionMonths);
        LocalDate cutoffDate = AppTime.today().minusMonths(safeMonths);
        List<Customer> candidates = customerRepository.findAllWithBiometricOrPhoto();
        List<Customer> eligible = findCustomersEligibleForBiometricPurge(candidates, cutoffDate);

        int purgedCount = 0;
        for (Customer customer : eligible) {
            if (customer.getProfileImageUrl() != null && customer.getProfileImageUrl().contains("cloudinary.com")) {
                cloudinaryService.deleteImage(customer.getProfileImageUrl());
            }
            customer.setFaceDescriptor(null);
            customer.setProfileImageUrl(null);
            customer.setBiometricConsentGiven(false);
            customer.setBiometricConsentAt(null);
            customerRepository.save(customer);
            purgedCount++;

            Map<String, Object> auditData = new LinkedHashMap<>();
            auditData.put("reason", "INACTIVE_RETENTION_LIMIT");
            auditData.put("inactiveMonths", safeMonths);
            auditData.put("cutoffDate", cutoffDate.toString());
            auditLogService.record("customers", customer.getId(), "BIOMETRIC_PURGE", null, auditData);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("inactiveMonths", safeMonths);
        result.put("cutoffDate", cutoffDate.toString());
        result.put("totalChecked", candidates.size());
        result.put("purgedCount", purgedCount);
        return result;
    }

    /**
     * Optional monthly retention job (disabled by default via lopdp.auto-purge-biometrics=false
     * so production data is never purged unexpectedly without explicit administrator opt-in).
     */
    @Scheduled(cron = "0 0 3 1 * *", zone = "America/Guayaquil")
    @Transactional
    public void scheduledInactiveBiometricsPurge() {
        if (!autoPurgeBiometrics) {
            return;
        }
        Authentication previousAuth = SecurityContextHolder.getContext().getAuthentication();
        try {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                            "cron:biometric-retention",
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_CRON"))
                    ));
            Map<String, Object> res = purgeInactiveBiometrics(configuredRetentionMonths);
            log.info("LOPDP scheduled biometric purge completed: {}", res);
        } finally {
            if (previousAuth != null) {
                SecurityContextHolder.getContext().setAuthentication(previousAuth);
            } else {
                SecurityContextHolder.clearContext();
            }
        }
    }

    private List<Customer> findCustomersEligibleForBiometricPurge(List<Customer> candidates, LocalDate cutoffDate) {
        if (candidates.isEmpty()) {
            return List.of();
        }
        List<Long> ids = candidates.stream().map(Customer::getId).collect(Collectors.toList());
        Map<Long, LocalDate> latestEndDateMap = new HashMap<>();
        for (Membership m : membershipRepository.findByCustomerIdIn(ids)) {
            if (m.getCustomer() == null || m.getEndDate() == null) continue;
            Long cid = m.getCustomer().getId();
            LocalDate existing = latestEndDateMap.get(cid);
            if (existing == null || m.getEndDate().isAfter(existing)) {
                latestEndDateMap.put(cid, m.getEndDate());
            }
        }

        List<Customer> eligible = new ArrayList<>();
        for (Customer c : candidates) {
            LocalDate latestEnd = latestEndDateMap.get(c.getId());
            if (latestEnd != null) {
                if (latestEnd.isBefore(cutoffDate)) {
                    eligible.add(c);
                }
            } else if (c.getCreatedAt() != null && c.getCreatedAt().toLocalDate().isBefore(cutoffDate)) {
                eligible.add(c);
            }
        }
        return eligible;
    }

    static boolean isMinor(LocalDate birthDate, LocalDate referenceDate) {
        if (birthDate == null) return false;
        return Period.between(birthDate, referenceDate).getYears() < 18;
    }

    private static boolean hasValidLegalRepresentative(Customer customer) {
        return hasValidLegalRepresentative(
                customer.getLegalRepresentativeName(),
                customer.getLegalRepresentativeDoc(),
                customer.getLegalRepresentativeConsent());
    }

    private static boolean hasValidLegalRepresentative(String name, String doc, Boolean consent) {
        return name != null && !name.isBlank()
                && doc != null && !doc.isBlank()
                && Boolean.TRUE.equals(consent);
    }

    private String resolvePolicyVersion(String requestedVersion) {
        if (requestedVersion != null && !requestedVersion.isBlank()) {
            String trimmed = requestedVersion.trim();
            return trimmed.length() <= 20 ? trimmed : trimmed.substring(0, 20);
        }
        return (configuredPolicyVersion != null && !configuredPolicyVersion.isBlank())
                ? configuredPolicyVersion
                : DEFAULT_PRIVACY_POLICY_VERSION;
    }

    private Integer generateUniquePin() {
        Random random = new Random();
        int pin;
        do {
            pin = 1000 + random.nextInt(9000);
        } while (customerRepository.findByPinZkteco(pin).isPresent());
        return pin;
    }

    private CustomerDTO mapToDTO(Customer c) {
        Membership activeMem = null;
        try {
            activeMem = membershipRepository.findByCustomerId(c.getId()).stream()
                    .filter(m -> "ACTIVE".equals(m.getStatus()))
                    .findFirst().orElse(null);
        } catch (Exception ignored) {}

        return mapToDTOWithMem(c, activeMem);
    }

    private CustomerDTO mapToDTOWithMem(Customer c, Membership activeMem) {
        CustomerDTO.CustomerDTOBuilder builder = CustomerDTO.builder()
                .id(c.getId())
                .fullName(c.getFullName())
                .documentId(c.getDocumentId())
                .email(c.getEmail())
                .phone(c.getPhone())
                .pinZkteco(c.getPinZkteco())
                .profileImageUrl(c.getProfileImageUrl())
                .hasFaceDescriptor(c.getFaceDescriptor() != null && !c.getFaceDescriptor().isBlank())
                .status(c.getStatus())
                .birthDate(c.getBirthDate())
                .consentGiven(c.getConsentGiven())
                .consentGivenAt(c.getConsentGivenAt())
                .biometricConsentGiven(c.getBiometricConsentGiven())
                .biometricConsentAt(c.getBiometricConsentAt())
                .privacyPolicyVersion(c.getPrivacyPolicyVersion())
                .legalRepresentativeName(c.getLegalRepresentativeName())
                .legalRepresentativeDoc(c.getLegalRepresentativeDoc())
                .legalRepresentativeConsent(c.getLegalRepresentativeConsent())
                .homeBranchId(c.getHomeBranch() != null ? c.getHomeBranch().getId() : null)
                .homeBranchName(c.getHomeBranch() != null ? c.getHomeBranch().getName() : null)
                .createdAt(c.getCreatedAt());

        if (activeMem != null) {
            LocalDate today = AppTime.today();
            // Fecha de corte (endDate) es el día que debe pagar/renovar: vigente mientras today < endDate
            boolean dateExpired = activeMem.getEndDate() != null && !activeMem.getEndDate().isAfter(today);
            Integer maxEntries = activeMem.getMaxEntries();
            Integer entriesUsed = activeMem.getEntriesUsed() != null ? activeMem.getEntriesUsed() : 0;
            Integer entriesRemaining = maxEntries != null ? Math.max(0, maxEntries - entriesUsed) : null;
            boolean entriesExhausted = maxEntries != null && entriesUsed >= maxEntries;

            builder.currentStartDate(activeMem.getStartDate());
            builder.currentEndDate(activeMem.getEndDate());
            builder.currentMaxEntries(maxEntries);
            builder.currentEntriesUsed(entriesUsed);
            builder.currentEntriesRemaining(entriesRemaining);

            String planName = "Plan Base";
            try {
                if (activeMem.getPlan() != null && activeMem.getPlan().getName() != null) {
                    planName = activeMem.getPlan().getName();
                }
            } catch (Exception ignored) {}
            builder.currentPlanName(planName);

            if (dateExpired || entriesExhausted) {
                builder.membershipStatus("EXPIRED");
            } else {
                builder.membershipStatus("ACTIVE");
            }
        }

        return builder.build();
    }
}
