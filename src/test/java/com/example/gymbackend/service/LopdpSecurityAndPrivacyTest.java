package com.example.gymbackend.service;

import com.example.gymbackend.config.AuditConfig;
import com.example.gymbackend.controller.MembershipController;
import com.example.gymbackend.exception.GlobalExceptionHandler;
import com.example.gymbackend.exception.ResourceNotFoundException;
import com.example.gymbackend.service.MembershipService;
import com.example.gymbackend.model.SystemAuditLog;
import com.example.gymbackend.payload.response.ApiResponse;
import com.example.gymbackend.repository.SystemAuditLogRepository;
import com.example.gymbackend.repository.UserRepository;
import com.example.gymbackend.security.CustomUserDetails;
import com.example.gymbackend.security.JwtUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LopdpSecurityAndPrivacyTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void marketingPrompt_containsOnlyAggregatedMetricsAndZeroPii() {
        MarketingAgentService agent = new MarketingAgentService(null, null, null, null, null);
        String prompt = agent.buildPrompt("2026-04-15", 120, 95, 8, 8.4, 12, 3450.50, 410, "Membresía Mensual");

        assertTrue(prompt.contains("120"));
        assertTrue(prompt.contains("95"));
        assertTrue(prompt.contains("8 (8.4%"));
        assertTrue(prompt.contains("$3450.50"));
        assertFalse(prompt.contains("(clientes:"));
    }

    @Test
    void cloudinaryService_handlesBlankUrlGracefullyWithoutCrashing() {
        CloudinaryService svc = new CloudinaryService("");
        assertFalse(svc.isConfigured());
        assertDoesNotThrow(() -> svc.deleteImage("https://res.cloudinary.com/demo/image/upload/v1/test.jpg"));
        assertThrows(IllegalStateException.class, () -> svc.uploadImage(null));
    }

    @Test
    void cloudinaryExtractPublicId_handlesStandardVersionedAndFolderUrls() {
        assertEquals("abc123", CloudinaryService.extractPublicId("https://res.cloudinary.com/demo/image/upload/v1700000000/abc123.jpg"));
        assertEquals("gym/profiles/abc123", CloudinaryService.extractPublicId("https://res.cloudinary.com/demo/image/upload/v1700000000/gym/profiles/abc123.webp?foo=bar"));
        assertEquals("plain_id", CloudinaryService.extractPublicId("https://res.cloudinary.com/demo/image/upload/plain_id.png"));
        assertNull(CloudinaryService.extractPublicId(""));
    }

    @Test
    void jwtUtil_worksWithBlankSecretFallbackAndExplicitSecret() {
        JwtUtil ephemeralJwt = new JwtUtil("", 7);
        User user = new User("admin", "pass", List.of(new SimpleGrantedAuthority("ROLE_ADMIN_TI")));
        String token = ephemeralJwt.generateToken(user);
        assertEquals("admin", ephemeralJwt.extractUsername(token));
        assertTrue(ephemeralJwt.validateToken(token, user));

        JwtUtil configuredJwt = new JwtUtil("ProductionRenderEnvSecretKeyForTest123!", 7);
        String token2 = configuredJwt.generateToken(user);
        assertTrue(configuredJwt.validateToken(token2, user));
        // Token signed with ephemeral key must NOT validate with configured key
        assertThrows(Exception.class, () -> configuredJwt.extractUsername(token));
    }

    @Test
    void auditConfig_resolvesRealUserIdKioskCronAndAnonymous() {
        SecurityContextHolder.clearContext();
        assertEquals(-1L, AuditConfig.resolveCurrentAuditorId());

        CustomUserDetails details = new CustomUserDetails(
                42L, "recepcion1", "hash", true, List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities()));
        assertEquals(42L, AuditConfig.resolveCurrentAuditorId());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("kiosk:RecepcionPC", null, List.of(new SimpleGrantedAuthority("ROLE_KIOSK"))));
        assertEquals(-2L, AuditConfig.resolveCurrentAuditorId());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("cron:scheduler", null, List.of(new SimpleGrantedAuthority("ROLE_CRON"))));
        assertEquals(-3L, AuditConfig.resolveCurrentAuditorId());
    }

    @Test
    void auditLogService_enforcesProdColumnLengthsAndValidJson() {
        SystemAuditLogRepository auditRepo = mock(SystemAuditLogRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        AuditLogService auditService = new AuditLogService(auditRepo, userRepo, new ObjectMapper());

        CustomUserDetails details = new CustomUserDetails(
                7L, "admin", "hash", true, List.of(new SimpleGrantedAuthority("ROLE_ADMIN_TI")));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities()));

        auditService.record(
                "customers",
                123L,
                "ACTION_LONGER_THAN_TWENTY_CHARS_SHOULD_TRUNCATE",
                Map.of("hadBiometrics", true),
                Map.of("status", "DELETED")
        );

        ArgumentCaptor<SystemAuditLog> cap = ArgumentCaptor.forClass(SystemAuditLog.class);
        verify(auditRepo).save(cap.capture());
        SystemAuditLog saved = cap.getValue();

        assertEquals(7L, saved.getPerformedBy());
        assertEquals(20, saved.getAction().length());
        assertEquals("{\"hadBiometrics\":true}", saved.getOldData());
        assertEquals("{\"status\":\"DELETED\"}", saved.getNewData());
    }

    @Test
    void globalExceptionHandler_neverLeaksInternalExceptionMessageOn500() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ResponseEntity<ApiResponse<Object>> res500 = handler.handleException(
                new RuntimeException("ERROR: relation \"customers\" violates constraint secret_sql_detail"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res500.getStatusCode());
        assertNotNull(res500.getBody());
        assertFalse(res500.getBody().getMessage().contains("secret_sql_detail"));
        assertFalse(res500.getBody().getMessage().contains("customers"));

        ResponseEntity<ApiResponse<Object>> res401 = handler.handleAuthenticationException(new BadCredentialsException("bad"));
        assertEquals(HttpStatus.UNAUTHORIZED, res401.getStatusCode());

        ResponseEntity<ApiResponse<Object>> res403 = handler.handleAccessDeniedException(new AccessDeniedException("denied"));
        assertEquals(HttpStatus.FORBIDDEN, res403.getStatusCode());

        ResponseEntity<ApiResponse<Object>> res404 = handler.handleResourceNotFoundException(new ResourceNotFoundException("not found"));
        assertEquals(HttpStatus.NOT_FOUND, res404.getStatusCode());

        ResponseEntity<ApiResponse<Object>> res400Date = handler.handleBadRequestExceptions(
                new java.time.format.DateTimeParseException("Text '' could not be parsed at index 0", "", 0), null);
        assertEquals(HttpStatus.BAD_REQUEST, res400Date.getStatusCode());
    }

    @Test
    void membershipController_blankOrInvalidStartDate_throwsIllegalArgumentForClean400() {
        MembershipService membershipService = mock(MembershipService.class);
        MembershipController controller = new MembershipController(membershipService);

        assertThrows(IllegalArgumentException.class,
                () -> controller.updateActiveMembershipStartDate(1L, Map.of("startDate", "")));
        assertThrows(IllegalArgumentException.class,
                () -> controller.updateActiveMembershipStartDate(1L, Map.of("startDate", "not-a-date")));
        verifyNoInteractions(membershipService);
    }
}
