package com.example.gymbackend.controller;

import com.example.gymbackend.exception.GlobalExceptionHandler;
import com.example.gymbackend.exception.ResourceNotFoundException;
import com.example.gymbackend.model.Branch;
import com.example.gymbackend.model.Customer;
import com.example.gymbackend.model.Membership;
import com.example.gymbackend.model.MembershipPlan;
import com.example.gymbackend.payload.dto.CustomerDTO;
import com.example.gymbackend.payload.dto.CustomerDataExportDTO;
import com.example.gymbackend.payload.dto.FaceGalleryItemDTO;
import com.example.gymbackend.payload.dto.MembershipDTO;
import com.example.gymbackend.repository.AccessLogRepository;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.repository.CustomerRepository;
import com.example.gymbackend.repository.MembershipPlanRepository;
import com.example.gymbackend.repository.MembershipRepository;
import com.example.gymbackend.repository.MembershipTransactionRepository;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.service.CloudinaryService;
import com.example.gymbackend.service.CustomerService;
import com.example.gymbackend.service.impl.AccessServiceImpl;
import com.example.gymbackend.service.impl.CustomerServiceImpl;
import com.example.gymbackend.service.impl.MembershipServiceImpl;
import com.example.gymbackend.util.AppTime;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class LopdpControllerAndEdgeCasesTest {

    @Mock private CustomerService customerService;
    @Mock private AuditLogService auditLogService;

    @Mock private CustomerRepository customerRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private MembershipRepository membershipRepository;
    @Mock private MembershipPlanRepository planRepository;
    @Mock private MembershipTransactionRepository transactionRepository;
    @Mock private AccessLogRepository accessLogRepository;
    @Mock private CloudinaryService cloudinaryService;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());

        CustomerController controller = new CustomerController(customerService, auditLogService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(objectMapper))
                .build();
    }

    @Test
    void faceDescriptorEndpoint_acceptsBooleanBiometricConsentAndPolicyVersion() throws Exception {
        CustomerDTO updated = CustomerDTO.builder()
                .id(5L)
                .fullName("Test User")
                .biometricConsentGiven(true)
                .hasFaceDescriptor(true)
                .privacyPolicyVersion("2026-04-v1")
                .build();

        when(customerService.updateFaceDescriptor(5L, "[0.1,0.2]", "https://img", true, "2026-04-v1"))
                .thenReturn(updated);

        String body = """
                {
                  "faceDescriptor": "[0.1,0.2]",
                  "profileImageUrl": "https://img",
                  "biometricConsentGiven": true,
                  "privacyPolicyVersion": "2026-04-v1"
                }
                """;

        mockMvc.perform(put("/api/v1/customers/5/face-descriptor")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.biometricConsentGiven").value(true));
    }

    @Test
    void revokeBiometricsEndpoint_returnsSuccess() throws Exception {
        CustomerDTO revoked = CustomerDTO.builder()
                .id(6L)
                .fullName("Cliente Activo")
                .biometricConsentGiven(false)
                .hasFaceDescriptor(false)
                .build();
        when(customerService.revokeBiometrics(6L)).thenReturn(revoked);

        mockMvc.perform(delete("/api/v1/customers/6/biometrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.biometricConsentGiven").value(false))
                .andExpect(jsonPath("$.data.hasFaceDescriptor").value(false));
    }

    @Test
    void exportEndpoint_returnsStructuredDataAndHandlesNotFound() throws Exception {
        CustomerDataExportDTO exportDto = CustomerDataExportDTO.builder()
                .exportedAt(AppTime.now())
                .legalBasis("LOPDP")
                .dataController("Gym Friends Fitness")
                .personalData(CustomerDataExportDTO.PersonalData.builder()
                        .id(8L).fullName("Elena Vargas").documentId("1799999999").build())
                .memberships(List.of())
                .paymentHistory(List.of())
                .attendanceLogs(List.of())
                .build();

        when(customerService.exportCustomerData(8L)).thenReturn(exportDto);
        when(customerService.exportCustomerData(999L)).thenThrow(new ResourceNotFoundException("Cliente no encontrado"));

        mockMvc.perform(get("/api/v1/customers/8/export"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.personalData.fullName").value("Elena Vargas"));

        mockMvc.perform(get("/api/v1/customers/999/export"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void purgeAndAuditEndpoints_workAnd500HidesInternalErrors() throws Exception {
        when(customerService.getInactiveBiometricsSummary(12))
                .thenReturn(Map.of("inactiveMonths", 12, "eligibleForPurge", 3));
        when(customerService.purgeInactiveBiometrics(12))
                .thenReturn(Map.of("inactiveMonths", 12, "purgedCount", 3));
        when(auditLogService.getRecentAuditLogs())
                .thenThrow(new RuntimeException("FATAL_SQL_PASSWORD_LEAK"));

        mockMvc.perform(get("/api/v1/customers/biometrics/inactive-summary?months=12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligibleForPurge").value(3));

        mockMvc.perform(post("/api/v1/customers/biometrics/purge-inactive?months=12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.purgedCount").value(3));

        mockMvc.perform(get("/api/v1/customers/audit-logs"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Ha ocurrido un error interno inesperado. Contacte al administrador."));
    }

    @Test
    void membershipServicePosCreation_recordsGeneralConsentTimestampAndDisablesBiometricsByDefault() {
        MembershipServiceImpl memService = new MembershipServiceImpl(
                membershipRepository, customerRepository, branchRepository, planRepository, transactionRepository, auditLogService);

        Branch branch = new Branch();
        branch.setId(1L);
        branch.setName("Principal");

        MembershipPlan plan = new MembershipPlan();
        plan.setId(2L);
        plan.setName("Mensual");
        plan.setDurationMonths(1);
        plan.setPriceAmount(35.0);

        when(customerRepository.findByDocumentId("1788888888")).thenReturn(Optional.empty());
        when(customerRepository.findByPinZkteco(anyInt())).thenReturn(Optional.empty());
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> {
            Customer c = inv.getArgument(0);
            c.setId(77L);
            return c;
        });
        when(branchRepository.findById(1L)).thenReturn(Optional.of(branch));
        when(planRepository.findById(2L)).thenReturn(Optional.of(plan));
        when(transactionRepository.findByCustomerId(77L)).thenReturn(List.of());
        when(membershipRepository.findByCustomerId(77L)).thenReturn(List.of());
        when(membershipRepository.save(any(Membership.class))).thenAnswer(inv -> {
            Membership m = inv.getArgument(0);
            m.setId(88L);
            return m;
        });

        MembershipDTO dto = MembershipDTO.builder()
                .documentId("1788888888")
                .customerFullName("POS Cliente")
                .branchId(1L)
                .planId(2L)
                .amountPaid(35.0)
                .paymentMethod("EFECTIVO")
                .startDate(AppTime.today())
                .consentGiven(true)
                .privacyPolicyVersion("2026-04-v1")
                .build();

        memService.createOrRenewMembership(dto);

        var captor = org.mockito.ArgumentCaptor.forClass(Customer.class);
        verify(customerRepository).save(captor.capture());
        Customer created = captor.getValue();
        assertTrue(created.getConsentGiven());
        assertNotNull(created.getConsentGivenAt());
        assertEquals("2026-04-v1", created.getPrivacyPolicyVersion());
        assertFalse(created.getBiometricConsentGiven());
        verify(auditLogService).record(eq("customers"), eq(77L), eq("INSERT"), isNull(), anyMap());
    }

    @Test
    void updateCustomer_explicitBiometricFalseRevokesExistingBiometricsAndDeletesPhoto() {
        CustomerServiceImpl custService = new CustomerServiceImpl(
                customerRepository, branchRepository, membershipRepository,
                transactionRepository, accessLogRepository, cloudinaryService, auditLogService);

        Customer existing = new Customer();
        existing.setId(90L);
        existing.setFullName("Mateo Vega");
        existing.setDocumentId("1790909090");
        existing.setBirthDate(AppTime.today().minusYears(25));
        existing.setFaceDescriptor("[0.1,0.2]");
        existing.setProfileImageUrl("https://res.cloudinary.com/demo/image/upload/v1/mateo.jpg");
        existing.setBiometricConsentGiven(true);
        existing.setBiometricConsentAt(AppTime.now().minusDays(10));

        when(customerRepository.findById(90L)).thenReturn(Optional.of(existing));
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        when(membershipRepository.findByCustomerId(90L)).thenReturn(List.of());

        CustomerDTO updateDto = CustomerDTO.builder()
                .fullName("Mateo Vega")
                .documentId("1790909090")
                .biometricConsentGiven(false)
                .build();

        custService.updateCustomer(90L, updateDto);

        verify(cloudinaryService).deleteImage("https://res.cloudinary.com/demo/image/upload/v1/mateo.jpg");
        assertNull(existing.getFaceDescriptor());
        assertNull(existing.getProfileImageUrl());
        assertFalse(existing.getBiometricConsentGiven());
        assertNull(existing.getBiometricConsentAt());
    }

    @Test
    void updateCustomer_minorBiometricActivationWithoutRepConsent_isRejected() {
        CustomerServiceImpl custService = new CustomerServiceImpl(
                customerRepository, branchRepository, membershipRepository,
                transactionRepository, accessLogRepository, cloudinaryService, auditLogService);

        Customer minor = new Customer();
        minor.setId(91L);
        minor.setFullName("Menor Edit");
        minor.setDocumentId("1791919191");
        minor.setBirthDate(AppTime.today().minusYears(16));
        minor.setLegalRepresentativeConsent(false);

        when(customerRepository.findById(91L)).thenReturn(Optional.of(minor));

        CustomerDTO updateDto = CustomerDTO.builder()
                .fullName("Menor Edit")
                .documentId("1791919191")
                .biometricConsentGiven(true)
                .faceDescriptor("[0.1,0.2]")
                .build();

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> custService.updateCustomer(91L, updateDto));
        assertTrue(ex.getMessage().contains("Art. 21 LOPDP"));
    }

    @Test
    void updateCustomer_legacyCustomerWithPhotoOnly_editingEmailDoesNotDeleteExistingPhoto() {
        CustomerServiceImpl custService = new CustomerServiceImpl(
                customerRepository, branchRepository, membershipRepository,
                transactionRepository, accessLogRepository, cloudinaryService, auditLogService);

        Customer legacy = new Customer();
        legacy.setId(92L);
        legacy.setFullName("Cliente Legado");
        legacy.setDocumentId("1792929292");
        legacy.setEmail("old@example.com");
        legacy.setProfileImageUrl("https://res.cloudinary.com/demo/image/upload/v1/legacy.jpg");
        legacy.setFaceDescriptor(null);
        legacy.setBiometricConsentGiven(false);

        when(customerRepository.findById(92L)).thenReturn(Optional.of(legacy));
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        when(membershipRepository.findByCustomerId(92L)).thenReturn(List.of());

        CustomerDTO updateDto = CustomerDTO.builder()
                .fullName("Cliente Legado")
                .documentId("1792929292")
                .email("new@example.com")
                .biometricConsentGiven(false)
                .build();

        custService.updateCustomer(92L, updateDto);

        verify(cloudinaryService, never()).deleteImage(anyString());
        assertEquals("https://res.cloudinary.com/demo/image/upload/v1/legacy.jpg", legacy.getProfileImageUrl());
        assertEquals("new@example.com", legacy.getEmail());
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateCustomer_adultEditWithBlankRepFieldsDoesNotLogFalseModifiedFields() {
        CustomerServiceImpl custService = new CustomerServiceImpl(
                customerRepository, branchRepository, membershipRepository,
                transactionRepository, accessLogRepository, cloudinaryService, auditLogService);

        Customer adult = new Customer();
        adult.setId(93L);
        adult.setFullName("Adulto Uno");
        adult.setDocumentId("1793939393");
        adult.setEmail("old@example.com");
        adult.setBirthDate(AppTime.today().minusYears(30));
        adult.setStatus("ACTIVE");
        adult.setLegalRepresentativeConsent(false);

        when(customerRepository.findById(93L)).thenReturn(Optional.of(adult));
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        when(membershipRepository.findByCustomerId(93L)).thenReturn(List.of());

        CustomerDTO dto = CustomerDTO.builder()
                .fullName("Adulto Uno")
                .documentId("1793939393")
                .email("updated@example.com")
                .legalRepresentativeName("")
                .legalRepresentativeDoc("")
                .legalRepresentativeConsent(false)
                .build();

        custService.updateCustomer(93L, dto);

        ArgumentCaptor<Map<String, Object>> auditCap = ArgumentCaptor.forClass(Map.class);
        verify(auditLogService).record(eq("customers"), eq(93L), eq("UPDATE"), isNull(), auditCap.capture());
        List<String> modified = (List<String>) auditCap.getValue().get("modifiedFields");
        assertEquals(List.of("email"), modified);
    }

    @Test
    void updateCustomer_settingMinorBirthDateOrRevokingRepOnBiometricCustomerIsRejected() {
        CustomerServiceImpl custService = new CustomerServiceImpl(
                customerRepository, branchRepository, membershipRepository,
                transactionRepository, accessLogRepository, cloudinaryService, auditLogService);

        Customer existing = new Customer();
        existing.setId(94L);
        existing.setFullName("Con Biometria");
        existing.setDocumentId("1794949494");
        existing.setStatus("ACTIVE");
        existing.setFaceDescriptor("[0.1,0.2]");
        existing.setBiometricConsentGiven(true);

        when(customerRepository.findById(94L)).thenReturn(Optional.of(existing));

        CustomerDTO makeMinorDto = CustomerDTO.builder()
                .fullName("Con Biometria")
                .documentId("1794949494")
                .birthDate(AppTime.today().minusYears(15))
                .build();

        assertThrows(IllegalArgumentException.class, () -> custService.updateCustomer(94L, makeMinorDto));
        verify(customerRepository, never()).save(any());
    }

    @Test
    void updateFaceDescriptor_blocksNullConsentOnNonConsentedCustomerAndIncompleteMinorRep() {
        CustomerServiceImpl custService = new CustomerServiceImpl(
                customerRepository, branchRepository, membershipRepository,
                transactionRepository, accessLogRepository, cloudinaryService, auditLogService);

        Customer noConsent = new Customer();
        noConsent.setId(95L);
        noConsent.setStatus("ACTIVE");
        noConsent.setBirthDate(AppTime.today().minusYears(25));
        noConsent.setBiometricConsentGiven(false);
        when(customerRepository.findById(95L)).thenReturn(Optional.of(noConsent));

        assertThrows(IllegalArgumentException.class, () ->
                custService.updateFaceDescriptor(95L, "[0.1,0.2]", null, null, "2026-04-v1"));

        Customer minorIncompleteRep = new Customer();
        minorIncompleteRep.setId(96L);
        minorIncompleteRep.setStatus("ACTIVE");
        minorIncompleteRep.setBirthDate(AppTime.today().minusYears(16));
        minorIncompleteRep.setLegalRepresentativeName("Padre");
        minorIncompleteRep.setLegalRepresentativeDoc("  ");
        minorIncompleteRep.setLegalRepresentativeConsent(true);
        when(customerRepository.findById(96L)).thenReturn(Optional.of(minorIncompleteRep));

        assertThrows(IllegalArgumentException.class, () ->
                custService.updateFaceDescriptor(96L, "[0.1,0.2]", null, true, "2026-04-v1"));
    }

    @Test
    void deletedCustomer_blocksMutationsAndDeleteIsIdempotentAndClearsPin() {
        CustomerServiceImpl custService = new CustomerServiceImpl(
                customerRepository, branchRepository, membershipRepository,
                transactionRepository, accessLogRepository, cloudinaryService, auditLogService);

        Customer active = new Customer();
        active.setId(97L);
        active.setStatus("ACTIVE");
        active.setFullName("Borrar Dos Veces");
        active.setDocumentId("1797979797");
        active.setPinZkteco(4321);

        when(customerRepository.findById(97L)).thenReturn(Optional.of(active));
        when(accessLogRepository.anonymizeByCustomerId(97L)).thenReturn(2);

        custService.deleteCustomer(97L);
        assertNull(active.getPinZkteco());
        assertEquals("DELETED", active.getStatus());

        // Second delete is idempotent (no duplicate LOPDP_DELETE audit log)
        custService.deleteCustomer(97L);
        verify(auditLogService, times(1)).record(eq("customers"), eq(97L), eq("LOPDP_DELETE"), anyMap(), anyMap());

        // Mutations on DELETED customer are blocked
        assertThrows(IllegalArgumentException.class, () -> custService.updateCustomer(97L, CustomerDTO.builder().fullName("X").build()));
        assertThrows(IllegalArgumentException.class, () -> custService.updateFaceDescriptor(97L, "[0.1]", null, true, "2026-04-v1"));
        assertThrows(IllegalArgumentException.class, () -> custService.revokeBiometrics(97L));

        // Missing customer throws ResourceNotFoundException
        when(customerRepository.findById(9999L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> custService.deleteCustomer(9999L));
    }

    @Test
    void scheduledInactiveBiometricsPurge_setsCronSecurityContextAndRestoresAfterwards() {
        CustomerServiceImpl custService = new CustomerServiceImpl(
                customerRepository, branchRepository, membershipRepository,
                transactionRepository, accessLogRepository, cloudinaryService, auditLogService);
        ReflectionTestUtils.setField(custService, "autoPurgeBiometrics", true);

        Customer stale = new Customer();
        stale.setId(98L);
        stale.setStatus("ACTIVE");
        stale.setFaceDescriptor("[0.1]");
        stale.setCreatedAt(AppTime.now().minusMonths(18));

        when(customerRepository.findAllWithBiometricOrPhoto()).thenReturn(List.of(stale));
        when(membershipRepository.findByCustomerIdIn(List.of(98L))).thenReturn(List.of());
        final Long[] capturedAuditor = new Long[1];
        doAnswer(inv -> {
            capturedAuditor[0] = com.example.gymbackend.config.AuditConfig.resolveCurrentAuditorId();
            return null;
        }).when(auditLogService).record(eq("customers"), eq(98L), eq("BIOMETRIC_PURGE"), isNull(), anyMap());

        SecurityContextHolder.clearContext();
        custService.scheduledInactiveBiometricsPurge();

        assertEquals(-3L, capturedAuditor[0]);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void accessService_getFaceGallery_omitsDocumentIdForDataMinimization() {
        AccessServiceImpl accessService = new AccessServiceImpl(
                customerRepository, membershipRepository, transactionRepository, branchRepository, accessLogRepository);

        Customer c = new Customer();
        c.setId(55L);
        c.setFullName("Cliente Kiosco");
        c.setDocumentId("1755005500");
        c.setPinZkteco(5555);
        c.setFaceDescriptor("[0.1,0.2]");
        c.setStatus("ACTIVE");

        when(customerRepository.findAllWithFaceDescriptor()).thenReturn(List.of(c));
        when(membershipRepository.findByCustomerIdIn(List.of(55L))).thenReturn(List.of());
        when(transactionRepository.findByCustomerIdIn(List.of(55L))).thenReturn(List.of());

        List<FaceGalleryItemDTO> gallery = accessService.getFaceGallery();
        assertEquals(1, gallery.size());
        assertEquals("Cliente Kiosco", gallery.get(0).getFullName());
        assertNull(gallery.get(0).getDocumentId());
    }
}
