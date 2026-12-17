package com.digiyak.identity.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Spring Security 7 / Boot 4 stateless JWT security configuration.
 *
 * <p><b>Key security decisions:</b>
 * <ul>
 *   <li><b>Stateless sessions:</b> No server-side HTTP session; every request authenticates via Bearer JWT.</li>
 *   <li><b>CSRF disabled:</b> Safe for stateless Bearer-header APIs (not cookie-based auth).</li>
 *   <li><b>Public vs Protected routes:</b> Auth, guest payment links, public tracking, campus read APIs,
 *       webhooks, and Swagger UI are open; admin routes require {@code CAMPUS_ADMIN}/{@code SUPER_ADMIN}.</li>
 *   <li><b>{@code @EnableMethodSecurity}:</b> Enables {@code @PreAuthorize} annotations on controllers.</li>
 * </ul>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtAuthenticationFilter
    ) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/pay/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/deliveries/track/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/campuses", "/api/v1/campuses/**").permitAll()
                        .requestMatchers("/api/v1/dispatch/assignments/**").hasRole("RUNNER")
                        .requestMatchers("/api/v1/webhooks/**", "/api/v1/payments/mock/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/api/v1/super-admin/**").hasRole("SUPER_ADMIN")
                        .requestMatchers("/api/v1/admin/**").hasAnyRole("CAMPUS_ADMIN", "SUPER_ADMIN")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    /** BCrypt with strength 12 balances brute-force resistance against login latency. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("http://localhost:*", "https://*.digiyak.app"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
