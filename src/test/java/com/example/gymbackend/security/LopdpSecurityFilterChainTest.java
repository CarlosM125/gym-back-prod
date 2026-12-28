package com.example.gymbackend.security;

import com.example.gymbackend.controller.CustomerController;
import com.example.gymbackend.exception.GlobalExceptionHandler;
import com.example.gymbackend.model.KioskDevice;
import com.example.gymbackend.model.Role;
import com.example.gymbackend.model.User;
import com.example.gymbackend.payload.dto.CustomerDTO;
import com.example.gymbackend.payload.dto.CustomerDataExportDTO;
import com.example.gymbackend.repository.KioskDeviceRepository;
import com.example.gymbackend.repository.UserRepository;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.service.CustomerService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LopdpSecurityFilterChainTest {

    private AnnotationConfigWebApplicationContext ctx;
    private MockMvc mockMvc;
    private String empToken;
    private String adminToken;
    private String disabledAdminToken;

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, CustomerController.class, GlobalExceptionHandler.class})
    static class SecurityTestConfig {
        @Bean
        JwtUtil jwtUtil() {
            return new JwtUtil("UnitTestJwtSecretKeyForFilterChain2026!", 7);
        }

        @Bean
        UserRepository userRepository() {
            UserRepository repo = Mockito.mock(UserRepository.class);
            User emp = new User();
            emp.setId(2L);
            emp.setUsername("emp");
            emp.setPasswordHash("x");
            emp.setRole(Role.EMPLOYEE);
            emp.setIsActive(true);

            User adm = new User();
            adm.setId(1L);
            adm.setUsername("admin");
            adm.setPasswordHash("x");
            adm.setRole(Role.ADMIN_GYM);
            adm.setIsActive(true);

            User disabled = new User();
            disabled.setId(9L);
            disabled.setUsername("disabled_admin");
            disabled.setPasswordHash("x");
            disabled.setRole(Role.ADMIN_TI);
            disabled.setIsActive(false);

            Mockito.when(repo.findByUsername("emp")).thenReturn(Optional.of(emp));
            Mockito.when(repo.findByUsername("admin")).thenReturn(Optional.of(adm));
            Mockito.when(repo.findByUsername("disabled_admin")).thenReturn(Optional.of(disabled));
            return repo;
        }

        @Bean
        UserDetailsServiceImpl userDetailsService(UserRepository repo) {
            return new UserDetailsServiceImpl(repo);
        }

        @Bean
        KioskDeviceRepository kioskDeviceRepository() {
            KioskDeviceRepository repo = Mockito.mock(KioskDeviceRepository.class);
            KioskDevice dev = new KioskDevice();
            dev.setId(1L);
            dev.setName("Recepcion1");
            dev.setApiKey("kiosk-key-123");
            dev.setIsActive(true);
            Mockito.when(repo.findByApiKeyAndIsActiveTrue("kiosk-key-123")).thenReturn(Optional.of(dev));
            return repo;
        }

        @Bean
        JwtAuthenticationFilter jwtAuthenticationFilter(
                JwtUtil jwtUtil, UserDetailsServiceImpl uds, KioskDeviceRepository kdr) {
            return new JwtAuthenticationFilter(jwtUtil, uds, kdr);
        }

        @Bean
        CustomerService customerService() {
            CustomerService svc = Mockito.mock(CustomerService.class);
            Mockito.when(svc.revokeBiometrics(Mockito.anyLong())).thenReturn(CustomerDTO.builder().id(1L).build());
            Mockito.when(svc.exportCustomerData(Mockito.anyLong()))
                    .thenReturn(CustomerDataExportDTO.builder().dataController("Friends Fitness").build());
            Mockito.when(svc.getInactiveBiometricsSummary(Mockito.anyInt()))
                    .thenReturn(Map.of("eligibleForPurge", 0));
            Mockito.when(svc.purgeInactiveBiometrics(Mockito.anyInt()))
                    .thenReturn(Map.of("purgedCount", 0));
            Mockito.when(svc.updateFaceDescriptor(
                            Mockito.anyLong(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
                    .thenReturn(CustomerDTO.builder().id(1L).build());
            return svc;
        }

        @Bean
        AuditLogService auditLogService() {
            AuditLogService svc = Mockito.mock(AuditLogService.class);
            Mockito.when(svc.getRecentAuditLogs()).thenReturn(List.of());
            return svc;
        }
    }

    @BeforeEach
    void setUp() {
        ctx = new AnnotationConfigWebApplicationContext();
        ctx.setServletContext(new MockServletContext());
        ctx.getEnvironment().getPropertySources().addFirst(
                new MapPropertySource("testProps", Map.of("cron.secret", "cron-secret-999")));
        ctx.register(SecurityTestConfig.class);
        ctx.refresh();

        Filter springSecurityFilterChain = ctx.getBean("springSecurityFilterChain", FilterChainProxy.class);
        mockMvc = MockMvcBuilders.webAppContextSetup(ctx)
                .addFilters(springSecurityFilterChain)
                .build();

        JwtUtil jwtUtil = ctx.getBean(JwtUtil.class);
        UserDetailsServiceImpl uds = ctx.getBean(UserDetailsServiceImpl.class);
        empToken = jwtUtil.generateToken(uds.loadUserByUsername("emp"));
        adminToken = jwtUtil.generateToken(uds.loadUserByUsername("admin"));
        disabledAdminToken = jwtUtil.generateToken(uds.loadUserByUsername("disabled_admin"));
    }

    @AfterEach
    void tearDown() {
        if (ctx != null) {
            ctx.close();
        }
    }

    @Test
    void kioskRole_isStrictlyBlockedFromLopdpAdminAndCustomerSensitiveRoutes() throws Exception {
        mockMvc.perform(get("/api/v1/customers/biometrics/inactive-summary").header("X-Kiosk-Key", "kiosk-key-123"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/customers/biometrics/purge-inactive").header("X-Kiosk-Key", "kiosk-key-123"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/customers/audit-logs").header("X-Kiosk-Key", "kiosk-key-123"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/customers/1/biometrics").header("X-Kiosk-Key", "kiosk-key-123"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/customers/1/export").header("X-Kiosk-Key", "kiosk-key-123"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/customers/1").header("X-Kiosk-Key", "kiosk-key-123"))
                .andExpect(status().isForbidden());
        // Kiosk IS allowed on face-descriptor enrollment
        mockMvc.perform(put("/api/v1/customers/1/face-descriptor")
                        .header("X-Kiosk-Key", "kiosk-key-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"faceDescriptor\":\"[0.1]\",\"biometricConsentGiven\":true}"))
                .andExpect(status().isOk());
    }

    @Test
    void employeeRole_allowedCustomerLopdpRights_blockedFromAdminAuditAndRetention() throws Exception {
        mockMvc.perform(delete("/api/v1/customers/1/biometrics").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/customers/1/export").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/customers/1").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/customers/audit-logs").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/customers/biometrics/inactive-summary").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/customers/biometrics/purge-inactive").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void cronRole_allowedOnlyBiometricPurge_andAdminAllowedAll() throws Exception {
        mockMvc.perform(post("/api/v1/customers/biometrics/purge-inactive").header("X-Cron-Secret", "cron-secret-999"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/customers/audit-logs").header("X-Cron-Secret", "cron-secret-999"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/customers/1/export").header("X-Cron-Secret", "cron-secret-999"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/customers/audit-logs").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/customers/biometrics/inactive-summary").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/customers/biometrics/purge-inactive").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void disabledUserWithValidJwt_isRejectedEverywhere() throws Exception {
        mockMvc.perform(get("/api/v1/customers/audit-logs").header("Authorization", "Bearer " + disabledAdminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/customers/1/export").header("Authorization", "Bearer " + disabledAdminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/customers/1").header("Authorization", "Bearer " + disabledAdminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/customers/biometrics/purge-inactive").header("Authorization", "Bearer " + disabledAdminToken))
                .andExpect(status().isForbidden());
    }
}
