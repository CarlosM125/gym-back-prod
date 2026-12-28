package com.example.gymbackend.config;

import com.example.gymbackend.security.CustomUserDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

@Configuration
public class AuditConfig {

    public static Long resolveCurrentAuditorId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return -1L; // System/anonymous operations
        }
        Object principal = auth.getPrincipal();
        if (principal instanceof CustomUserDetails customUser && customUser.getUserId() != null) {
            return customUser.getUserId();
        }
        if (principal instanceof String s) {
            if (s.startsWith("kiosk:")) {
                return -2L; // Dedicated kiosk device
            }
            if (s.startsWith("cron:")) {
                return -3L; // Automated scheduled job
            }
        }
        return 0L;
    }

    @Bean
    public AuditorAware<Long> auditorProvider() {
        return () -> Optional.of(resolveCurrentAuditorId());
    }
}
