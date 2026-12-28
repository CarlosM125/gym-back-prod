package com.example.gymbackend.service.impl;

import com.example.gymbackend.exception.ResourceNotFoundException;
import com.example.gymbackend.model.AccessLog;
import com.example.gymbackend.model.Branch;
import com.example.gymbackend.model.Customer;
import com.example.gymbackend.model.Membership;
import com.example.gymbackend.model.MembershipPlan;
import com.example.gymbackend.model.MembershipTransaction;
import com.example.gymbackend.payload.dto.CustomerDTO;
import com.example.gymbackend.payload.dto.CustomerDataExportDTO;
import com.example.gymbackend.repository.AccessLogRepository;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.repository.CustomerRepository;
import com.example.gymbackend.repository.MembershipRepository;
import com.example.gymbackend.repository.MembershipTransactionRepository;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.service.CloudinaryService;
import com.example.gymbackend.util.AppTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LopdpCustomerServiceTest {

    @Mock private CustomerRepository customerRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private MembershipRepository membershipRepository;
    @Mock private MembershipTransactionRepository transactionRepository;
    @Mock private AccessLogRepository accessLogRepository;
    @Mock private CloudinaryService cloudinaryService;
    @Mock private AuditLogService auditLogService;

    private CustomerServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CustomerServiceImpl(
                customerRepository,
                branchRepository,
                membershipRepository,
                transactionRepository,
                accessLogRepository,
                cloudinaryService,
                auditLogService
        );
    }

    @Test
    void registerCustomer_whenBiometricOptOut_ignoresFaceDescriptorAndPhoto() {
        when(customerRepository.findByDocumentId("1712345678")).thenReturn(Optional.empty());
        when(customerRepository.findByPinZkteco(anyInt())).thenReturn(Optional.empty());
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> {
            Customer c = inv.getArgument(0);
            c.setId(10L);
            return c;
        });
        when(membershipRepository.findByCustomerId(10L)).thenReturn(List.of());

        CustomerDTO dto = CustomerDTO.builder()
                .fullName("Ana Pérez")
                .documentId("1712345678")
                .birthDate(AppTime.today().minusYears(25))
                .consentGiven(true)
                .biometricConsentGiven(false)
                .faceDescriptor("[0.1,0.2,0.3]")
                .profileImageUrl("https://res.cloudinary.com/demo/image/upload/v1/face.jpg")
                .privacyPolicyVersion("2026-04-v1")
                .build();

        CustomerDTO result = service.registerCustomer(dto);

        ArgumentCaptor<Customer> captor = ArgumentCaptor.forClass(Customer.class);
        verify(customerRepository).save(captor.capture());
        Customer saved = captor.getValue();

        assertTrue(saved.getConsentGiven());
        assertNotNull(saved.getConsentGivenAt());
        assertEquals("2026-04-v1", saved.getPrivacyPolicyVersion());
        assertFalse(saved.getBiometricConsentGiven());
        assertNull(saved.getBiometricConsentAt());
        assertNull(saved.getFaceDescriptor());
        assertNull(saved.getProfileImageUrl());
        assertFalse(result.getHasFaceDescriptor());

        verify(auditLogService).record(eq("customers"), eq(10L), eq("INSERT"), isNull(), anyMap());
    }

    @Test
    void registerCustomer_whenBiometricConsentGiven_persistsBiometricsAndTimestamps() {
        when(customerRepository.findByDocumentId("1722222222")).thenReturn(Optional.empty());
        when(customerRepository.findByPinZkteco(anyInt())).thenReturn(Optional.empty());
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> {
            Customer c = inv.getArgument(0);
            c.setId(11L);
            return c;
        });
        when(membershipRepository.findByCustomerId(11L)).thenReturn(List.of());

        CustomerDTO dto = CustomerDTO.builder()
                .fullName("Carlos Ruiz")
                .documentId("1722222222")
                .birthDate(AppTime.today().minusYears(18)) // Exact 18th birthday -> adult
                .consentGiven(true)
                .biometricConsentGiven(true)
                .faceDescriptor("[0.5,0.6]")
                .profileImageUrl("https://res.cloudinary.com/demo/image/upload/v1/carlos.jpg")
                .build();

        CustomerDTO result = service.registerCustomer(dto);

        assertTrue(result.getConsentGiven());
        assertTrue(result.getBiometricConsentGiven());
        assertNotNull(result.getBiometricConsentAt());
        assertTrue(result.getHasFaceDescriptor());
        assertEquals(CustomerServiceImpl.DEFAULT_PRIVACY_POLICY_VERSION, result.getPrivacyPolicyVersion());
    }

    @Test
    void registerCustomer_minorWithoutLegalRepresentative_isRejected() {
        when(customerRepository.findByDocumentId("1733333333")).thenReturn(Optional.empty());

        CustomerDTO minorDto = CustomerDTO.builder()
                .fullName("Joven Menor")
                .documentId("1733333333")
                .birthDate(AppTime.today().minusYears(16))
                .consentGiven(true)
                .biometricConsentGiven(false)
                .build();

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.registerCustomer(minorDto));
        assertTrue(ex.getMessage().contains("representante legal"));
        verify(customerRepository, never()).save(any());
    }

    @Test
    void registerCustomer_minorWithLegalRepresentative_succeeds() {
        when(customerRepository.findByDocumentId("1733333334")).thenReturn(Optional.empty());
        when(customerRepository.findByPinZkteco(anyInt())).thenReturn(Optional.empty());
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> {
            Customer c = inv.getArgument(0);
            c.setId(12L);
            return c;
        });
        when(membershipRepository.findByCustomerId(12L)).thenReturn(List.of());

        CustomerDTO minorDto = CustomerDTO.builder()
                .fullName("Joven Autorizado")
                .documentId("1733333334")
                .birthDate(AppTime.today().minusYears(14))
                .consentGiven(true)
                .biometricConsentGiven(false)
                .legalRepresentativeName("María Representante")
                .legalRepresentativeDoc("1700000001")
                .legalRepresentativeConsent(true)
                .build();

        CustomerDTO res = service.registerCustomer(minorDto);
        assertEquals("María Representante", res.getLegalRepresentativeName());
        assertEquals("1700000001", res.getLegalRepresentativeDoc());
        assertTrue(res.getLegalRepresentativeConsent());
    }

    @Test
    void registerCustomer_futureBirthDate_isRejected() {
        when(customerRepository.findByDocumentId("1744444444")).thenReturn(Optional.empty());

        CustomerDTO dto = CustomerDTO.builder()
                .fullName("Futuro")
                .documentId("1744444444")
                .birthDate(AppTime.today().plusDays(1))
                .consentGiven(true)
                .build();

        assertThrows(IllegalArgumentException.class, () -> service.registerCustomer(dto));
    }

    @Test
    void updateFaceDescriptor_blocksMinorWithoutRepresentativeConsent() {
        Customer minor = new Customer();
        minor.setId(20L);
        minor.setFullName("Menor Sin Rep");
        minor.setBirthDate(AppTime.today().minusYears(15));
        minor.setLegalRepresentativeConsent(false);

        when(customerRepository.findById(20L)).thenReturn(Optional.of(minor));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                service.updateFaceDescriptor(20L, "[0.1,0.2]", null, true, "2026-04-v1"));
        assertTrue(ex.getMessage().contains("Art. 21 LOPDP"));
        verify(customerRepository, never()).save(any());
    }

    @Test
    void updateFaceDescriptor_blocksExplicitBiometricFalse() {
        Customer adult = new Customer();
        adult.setId(21L);
        adult.setBirthDate(AppTime.today().minusYears(30));
        when(customerRepository.findById(21L)).thenReturn(Optional.of(adult));

        assertThrows(IllegalArgumentException.class, () ->
                service.updateFaceDescriptor(21L, "[0.1,0.2]", null, false, "2026-04-v1"));
        verify(customerRepository, never()).save(any());
    }

    @Test
    void revokeBiometrics_clearsFaceAndPhotoWhilePreservingCustomer() {
        Customer c = new Customer();
        c.setId(30L);
        c.setFullName("Luis Gómez");
        c.setDocumentId("1755555555");
        c.setStatus("ACTIVE");
        c.setFaceDescriptor("[0.1,0.2]");
        c.setProfileImageUrl("https://res.cloudinary.com/demo/image/upload/v123/luis.jpg");
        c.setBiometricConsentGiven(true);
        c.setBiometricConsentAt(AppTime.now().minusDays(5));

        when(customerRepository.findById(30L)).thenReturn(Optional.of(c));
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        when(membershipRepository.findByCustomerId(30L)).thenReturn(List.of());

        CustomerDTO res = service.revokeBiometrics(30L);

        verify(cloudinaryService).deleteImage("https://res.cloudinary.com/demo/image/upload/v123/luis.jpg");
        assertEquals("ACTIVE", c.getStatus());
        assertEquals("Luis Gómez", c.getFullName());
        assertEquals("1755555555", c.getDocumentId());
        assertNull(c.getFaceDescriptor());
        assertNull(c.getProfileImageUrl());
        assertFalse(c.getBiometricConsentGiven());
        assertNull(c.getBiometricConsentAt());
        assertFalse(res.getHasFaceDescriptor());
        verify(auditLogService).record(eq("customers"), eq(30L), eq("BIOMETRIC_REVOKE"), anyMap(), anyMap());
    }

    @Test
    void deleteCustomer_anonymizesCustomerBirthDateDeletedAtAndAccessLogs() {
        Customer c = new Customer();
        c.setId(40L);
        c.setFullName("Sofía Mora");
        c.setDocumentId("1766666666");
        c.setEmail("sofia@example.com");
        c.setPhone("0991234567");
        c.setBirthDate(LocalDate.of(1995, 6, 15));
        c.setProfileImageUrl("https://res.cloudinary.com/demo/image/upload/v123/sofia.jpg");
        c.setFaceDescriptor("[0.9,0.8]");
        c.setBiometricConsentGiven(true);
        c.setBiometricConsentAt(AppTime.now());
        c.setLegalRepresentativeName("Rep Name");
        c.setLegalRepresentativeDoc("1700009999");
        c.setLegalRepresentativeConsent(true);

        when(customerRepository.findById(40L)).thenReturn(Optional.of(c));
        when(accessLogRepository.anonymizeByCustomerId(40L)).thenReturn(7);

        service.deleteCustomer(40L);

        assertEquals("DELETED", c.getStatus());
        assertEquals("Usuario Eliminado", c.getFullName());
        assertNotEquals("1766666666", c.getDocumentId());
        assertNull(c.getEmail());
        assertNull(c.getPhone());
        assertNull(c.getBirthDate());
        assertNull(c.getProfileImageUrl());
        assertNull(c.getFaceDescriptor());
        assertFalse(c.getBiometricConsentGiven());
        assertNull(c.getBiometricConsentAt());
        assertNull(c.getLegalRepresentativeName());
        assertNull(c.getLegalRepresentativeDoc());
        assertFalse(c.getLegalRepresentativeConsent());
        assertNotNull(c.getDeletedAt());

        verify(cloudinaryService).deleteImage("https://res.cloudinary.com/demo/image/upload/v123/sofia.jpg");
        verify(accessLogRepository).anonymizeByCustomerId(40L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> oldCap = ArgumentCaptor.forClass(Map.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> newCap = ArgumentCaptor.forClass(Map.class);
        verify(auditLogService).record(eq("customers"), eq(40L), eq("LOPDP_DELETE"), oldCap.capture(), newCap.capture());

        // Ensure no deleted PII leaks into audit log metadata
        String serializedAudit = oldCap.getValue().toString() + newCap.getValue().toString();
        assertFalse(serializedAudit.contains("Sofía"));
        assertFalse(serializedAudit.contains("1766666666"));
        assertFalse(serializedAudit.contains("sofia@example.com"));
        assertEquals(7, newCap.getValue().get("anonymizedAccessLogs"));
    }

    @Test
    void exportCustomerData_returnsPortablePackageAndLogsAudit() {
        Branch branch = new Branch();
        branch.setId(1L);
        branch.setName("Sede Norte");

        Customer c = new Customer();
        c.setId(50L);
        c.setFullName("Diego Torres");
        c.setDocumentId("1777777777");
        c.setEmail("diego@example.com");
        c.setBirthDate(LocalDate.of(1992, 3, 20));
        c.setStatus("ACTIVE");
        c.setHomeBranch(branch);
        c.setConsentGiven(true);
        c.setConsentGivenAt(AppTime.now().minusMonths(2));
        c.setBiometricConsentGiven(true);
        c.setPrivacyPolicyVersion("2026-04-v1");
        c.setFaceDescriptor("[0.1,0.2]");

        MembershipPlan plan = new MembershipPlan();
        plan.setName("Mensual");

        Membership mem = new Membership();
        mem.setId(100L);
        mem.setCustomer(c);
        mem.setBranch(branch);
        mem.setPlan(plan);
        mem.setStartDate(AppTime.today().minusDays(10));
        mem.setEndDate(AppTime.today().plusDays(20));
        mem.setStatus("ACTIVE");

        MembershipTransaction tx = new MembershipTransaction();
        tx.setId(200L);
        tx.setCustomer(c);
        tx.setBranch(branch);
        tx.setPlan(plan);
        tx.setAmountPaid(35.0);
        tx.setPaymentMethod("EFECTIVO");
        tx.setTransactionDate(AppTime.now().minusDays(10));

        AccessLog logEntry = new AccessLog();
        logEntry.setId(300L);
        logEntry.setCustomer(c);
        logEntry.setBranch(branch);
        logEntry.setAccessStatus("ACTIVE");
        logEntry.setSource("PC_KIOSK");
        logEntry.setEntryCounted(true);
        logEntry.setAccessDate(AppTime.today());
        logEntry.setCheckedAt(AppTime.now());

        when(customerRepository.findById(50L)).thenReturn(Optional.of(c));
        when(membershipRepository.findByCustomerId(50L)).thenReturn(List.of(mem));
        when(transactionRepository.findByCustomerId(50L)).thenReturn(List.of(tx));
        when(accessLogRepository.findByCustomerIdOrderByCheckedAtDesc(50L)).thenReturn(List.of(logEntry));

        CustomerDataExportDTO export = service.exportCustomerData(50L);

        assertNotNull(export.getExportedAt());
        assertEquals("Diego Torres", export.getPersonalData().getFullName());
        assertEquals("1777777777", export.getPersonalData().getDocumentId());
        assertTrue(export.getConsents().getHasFacialBiometricTemplate());
        assertEquals(1, export.getMemberships().size());
        assertEquals(1, export.getPaymentHistory().size());
        assertEquals(1, export.getAttendanceLogs().size());
        verify(auditLogService).record(eq("customers"), eq(50L), eq("LOPDP_EXPORT"), isNull(), anyMap());
    }

    @Test
    void exportCustomerData_missingCustomer_throwsNotFound() {
        when(customerRepository.findById(999L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.exportCustomerData(999L));
    }

    @Test
    void purgeInactiveBiometrics_purgesOnlyInactiveOverCutoffAndPreservesRecentAndNewCustomers() {
        LocalDate today = AppTime.today();

        // A: expired 14 months ago -> MUST BE PURGED
        Customer oldExpired = new Customer();
        oldExpired.setId(1L);
        oldExpired.setStatus("ACTIVE");
        oldExpired.setFaceDescriptor("[0.1]");
        oldExpired.setProfileImageUrl("https://res.cloudinary.com/demo/image/upload/v1/old.jpg");
        oldExpired.setBiometricConsentGiven(true);

        Membership oldMem = new Membership();
        oldMem.setCustomer(oldExpired);
        oldMem.setEndDate(today.minusMonths(14));

        // B: expired 3 months ago -> MUST NOT BE PURGED
        Customer recentExpired = new Customer();
        recentExpired.setId(2L);
        recentExpired.setStatus("ACTIVE");
        recentExpired.setFaceDescriptor("[0.2]");
        recentExpired.setProfileImageUrl("https://res.cloudinary.com/demo/image/upload/v1/recent.jpg");
        recentExpired.setBiometricConsentGiven(true);

        Membership recentMem = new Membership();
        recentMem.setCustomer(recentExpired);
        recentMem.setEndDate(today.minusMonths(3));

        // C: brand-new customer with no membership yet -> MUST NOT BE PURGED
        Customer brandNew = new Customer();
        brandNew.setId(3L);
        brandNew.setStatus("ACTIVE");
        brandNew.setFaceDescriptor("[0.3]");
        brandNew.setCreatedAt(LocalDateTime.now());

        // D: no membership and created 15 months ago -> MUST BE PURGED
        Customer staleNoMem = new Customer();
        staleNoMem.setId(4L);
        staleNoMem.setStatus("ACTIVE");
        staleNoMem.setFaceDescriptor("[0.4]");
        staleNoMem.setCreatedAt(today.minusMonths(15).atStartOfDay());

        when(customerRepository.findAllWithBiometricOrPhoto())
                .thenReturn(List.of(oldExpired, recentExpired, brandNew, staleNoMem));
        when(membershipRepository.findByCustomerIdIn(List.of(1L, 2L, 3L, 4L)))
                .thenReturn(List.of(oldMem, recentMem));

        Map<String, Object> summary = service.getInactiveBiometricsSummary(12);
        assertEquals(4, summary.get("totalWithBiometricsOrPhoto"));
        assertEquals(2, summary.get("eligibleForPurge"));

        Map<String, Object> purgeResult = service.purgeInactiveBiometrics(12);
        assertEquals(2, purgeResult.get("purgedCount"));

        assertNull(oldExpired.getFaceDescriptor());
        assertNull(oldExpired.getProfileImageUrl());
        assertFalse(oldExpired.getBiometricConsentGiven());
        assertEquals("ACTIVE", oldExpired.getStatus());

        assertNull(staleNoMem.getFaceDescriptor());

        assertNotNull(recentExpired.getFaceDescriptor());
        assertNotNull(brandNew.getFaceDescriptor());

        verify(cloudinaryService, times(1)).deleteImage("https://res.cloudinary.com/demo/image/upload/v1/old.jpg");
        verify(auditLogService, times(2)).record(eq("customers"), anyLong(), eq("BIOMETRIC_PURGE"), isNull(), anyMap());
    }
}
