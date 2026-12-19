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
                .requestMatchers("/api/v1/access/**").hasAnyRole("KIOSK", "EMPLOYEE", "ADMIN_GYM", "ADMIN_TI")
                .requestMatchers(HttpMethod.GET, "/api/v1/customers/paged").hasAnyRole("KIOSK", "EMPLOYEE", "ADMIN_GYM", "ADMIN_TI")
                .requestMatchers(HttpMethod.PUT, "/api/v1/customers/*/face-descriptor").hasAnyRole("KIOSK", "EMPLOYEE", "ADMIN_GYM", "ADMIN_TI")
                .requestMatchers(HttpMethod.POST, "/api/v1/users/upload-image").hasAnyRole("KIOSK", "EMPLOYEE", "ADMIN_GYM", "ADMIN_TI")
                // All analytics endpoints require ADMIN level
                .requestMatchers(HttpMethod.GET, "/api/v1/memberships/historical-stats").hasAnyRole("ADMIN_TI", "ADMIN_GYM")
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
