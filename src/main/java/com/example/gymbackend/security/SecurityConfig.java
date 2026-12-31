package com.example.gymbackend.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final UserDetailsServiceImpl userDetailsService;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configure(http))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/api/v1/auth/login").permitAll()
                // Kiosk device key validation & scoped facial recognition endpoints
                .requestMatchers("/api/v1/kiosk-devices/validate").hasAnyRole("KIOSK", "EMPLOYEE", "ADMIN_GYM", "ADMIN_TI")
                .requestMatchers("/api/v1/kiosk-devices/**").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                .requestMatchers("/api/v1/access/logs", "/api/v1/access/customer/**").hasAnyRole("EMPLOYEE", "ADMIN_GYM", "ADMIN_TI")
                .requestMatchers("/api/v1/access/**").hasAnyRole("KIOSK", "EMPLOYEE", "ADMIN_GYM", "ADMIN_TI")
                .requestMatchers(HttpMethod.GET, "/api/v1/customers/paged").hasAnyRole("KIOSK", "EMPLOYEE", "ADMIN_GYM", "ADMIN_TI")
                .requestMatchers(HttpMethod.PUT, "/api/v1/customers/*/face-descriptor").hasAnyRole("KIOSK", "EMPLOYEE", "ADMIN_GYM", "ADMIN_TI")
                .requestMatchers(HttpMethod.GET, "/api/v1/customers/biometrics/inactive-summary", "/api/v1/customers/audit-logs").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                .requestMatchers(HttpMethod.POST, "/api/v1/customers/biometrics/purge-inactive").hasAnyRole("CRON", "ADMIN_TI", "ADMIN_GYM")
                .requestMatchers(HttpMethod.POST, "/api/v1/users/upload-image").hasAnyRole("KIOSK", "EMPLOYEE", "ADMIN_GYM", "ADMIN_TI")
                // Products catalog mutations require Admin; viewing & selling allowed for receptionists
                .requestMatchers(HttpMethod.POST, "/api/v1/products").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                .requestMatchers(HttpMethod.PUT, "/api/v1/products/{id}").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                // Finance ERP module: categories, recurring fixed expenses, owner equity & P&L/SRI exports require Admin; daily expenses/consumptions allowed for receptionists & admins
                .requestMatchers(HttpMethod.POST, "/api/v1/finance/categories").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                .requestMatchers(HttpMethod.POST, "/api/v1/finance/recurring/**").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                .requestMatchers(HttpMethod.PUT, "/api/v1/finance/recurring/**").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                .requestMatchers("/api/v1/finance/equity/**", "/api/v1/finance/pnl/**", "/api/v1/finance/exports/**").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                .requestMatchers("/api/v1/finance/**").hasAnyRole("EMPLOYEE", "ADMIN_GYM", "ADMIN_TI")
                // Purchases, Suppliers & Kardex Inventory ERP module (Admin only)
                .requestMatchers("/api/v1/purchases/**").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                // Payroll & Employees ERP module (Admin only)
                .requestMatchers("/api/v1/payroll/**").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                // Phase 5: Local-First Operations, Backups 3-2-1, Data Warehouse ETL & Retention
                .requestMatchers(HttpMethod.POST, "/api/v1/operations/runs", "/api/v1/operations/dw/refresh").hasAnyRole("CRON", "ADMIN_TI", "ADMIN_GYM")
                .requestMatchers(HttpMethod.GET, "/api/v1/operations/dw/export-sql").hasAnyRole("CRON", "ADMIN_TI", "ADMIN_GYM")
                .requestMatchers("/api/v1/operations/**").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                // Automated & manual daily cash close email endpoints
                .requestMatchers(HttpMethod.POST, "/api/v1/cash-register/send-daily-report").hasAnyRole("CRON", "ADMIN_TI", "ADMIN_GYM")
                .requestMatchers("/api/v1/cash-register/daily-report/preview", "/api/v1/cash-register/reports").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                // All analytics endpoints & membership payment cancellations require ADMIN level
                .requestMatchers(HttpMethod.GET, "/api/v1/memberships/historical-stats").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                .requestMatchers(HttpMethod.PUT, "/api/v1/memberships/transactions/*/cancel").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
                // General authenticated ERP routes (strictly exclude ROLE_KIOSK)
                .anyRequest().hasAnyRole("EMPLOYEE", "ADMIN_GYM", "ADMIN_TI")
            )
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authenticationProvider(authenticationProvider())
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(userDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
