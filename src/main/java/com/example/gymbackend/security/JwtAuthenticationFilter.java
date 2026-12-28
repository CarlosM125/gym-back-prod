package com.example.gymbackend.security;

import com.example.gymbackend.model.KioskDevice;
import com.example.gymbackend.repository.KioskDeviceRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("America/Guayaquil");

    private final JwtUtil jwtUtil;
    private final UserDetailsService userDetailsService;
    private final KioskDeviceRepository kioskDeviceRepository;

    @Value("${cron.secret:}")
    private String cronSecret;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {

        final String authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            final String jwt = authHeader.substring(7);
            try {
                final String username = jwtUtil.extractUsername(jwt);
                if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                    UserDetails userDetails = this.userDetailsService.loadUserByUsername(username);
                    if (userDetails.isEnabled() && jwtUtil.validateToken(jwt, userDetails)) {
                        UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                                userDetails, null, userDetails.getAuthorities()
                        );
                        authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authToken);
                    }
                }
            } catch (Exception e) {
                // Invalid or expired JWT — allow fallback to X-Kiosk-Key if present
            }
        }

        // Fallback: authenticate dedicated Kiosk PC / biometric device via persistent X-Kiosk-Key
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            final String kioskKey = request.getHeader("X-Kiosk-Key");
            if (kioskKey != null && !kioskKey.isBlank()) {
                try {
                    Optional<KioskDevice> deviceOpt = kioskDeviceRepository.findByApiKeyAndIsActiveTrue(kioskKey.trim());
                    if (deviceOpt.isPresent()) {
                        KioskDevice device = deviceOpt.get();
                        UsernamePasswordAuthenticationToken kioskAuth = new UsernamePasswordAuthenticationToken(
                                "kiosk:" + device.getName(),
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_KIOSK"))
                        );
                        kioskAuth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(kioskAuth);

                        // Update lastUsedAt at most once every 10 minutes to minimize DB writes
                        LocalDateTime now = LocalDateTime.now(DEFAULT_ZONE);
                        if (device.getLastUsedAt() == null ||
                                Math.abs(ChronoUnit.MINUTES.between(device.getLastUsedAt(), now)) >= 10) {
                            device.setLastUsedAt(now);
                            kioskDeviceRepository.save(device);
                        }
                    }
                } catch (Exception ignored) {
                    // Invalid kiosk key
                }
            }
        }

        // Fallback 2: authenticate automated scheduled jobs (e.g. Cloudflare Workers Cron) via X-Cron-Secret
        if (SecurityContextHolder.getContext().getAuthentication() == null
                && cronSecret != null && !cronSecret.isBlank()) {
            final String incomingCronSecret = request.getHeader("X-Cron-Secret");
            if (incomingCronSecret != null && !incomingCronSecret.isBlank()
                    && MessageDigest.isEqual(
                            incomingCronSecret.trim().getBytes(StandardCharsets.UTF_8),
                            cronSecret.trim().getBytes(StandardCharsets.UTF_8))) {
                UsernamePasswordAuthenticationToken cronAuth = new UsernamePasswordAuthenticationToken(
                        "cron:scheduler",
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_CRON"))
                );
                cronAuth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(cronAuth);
            }
        }

        filterChain.doFilter(request, response);
    }
}
