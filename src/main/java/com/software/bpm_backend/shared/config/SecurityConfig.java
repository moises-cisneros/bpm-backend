package com.software.bpm_backend.shared.config;

import com.software.bpm_backend.shared.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Configuración de seguridad (Tarea 1 — Prioridad 0).
 *
 * - CORS estricto configurado desde application.properties
 * - CSRF deshabilitado (API stateless con JWT)
 * - Sesiones stateless (no HttpSession)
 * - JwtAuthenticationFilter antes de UsernamePasswordAuthenticationFilter
 * - ROLE_ADMIN  → acceso a /api/v1/policies/**, /api/v1/kpi/**
 * - ROLE_FUNCIONARIO → acceso a /api/v1/tasks/**
 * - POST /api/v1/auth/login → público
 *
 * AGENTS.md §2.1: inyección por constructor. No @Autowired en campos.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final UserDetailsService userDetailsService;

    @Value("${app.cors.allowed-origins}")
    private String allowedOriginsRaw;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session ->
                    session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // Preflight CORS
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                // Autenticación pública
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                // BE-54: Registro público exclusivo para clientes — sin JWT
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/register").permitAll()
                // WebSocket handshake — el JWT se valida en el interceptor de WS
                .requestMatchers("/ws/**").permitAll()
                // Políticas: requiere JWT válido (autenticación HTTP)
                .requestMatchers("/api/v1/policies/**").authenticated()
                // Endpoints de administrador
                .requestMatchers("/api/v1/kpi/**").hasRole("ADMIN")
                .requestMatchers("/api/v1/departments/**").hasRole("ADMIN")
                .requestMatchers("/api/v1/users/**").hasRole("ADMIN")
                // Proxy hacia microservicio IA — solo administradores pueden generar comandos
                .requestMatchers("/api/v1/ai/**").hasRole("ADMIN")
                // BE-25/26: El cliente puede consultar el estado de sus propios trámites
                .requestMatchers(HttpMethod.GET, "/api/v1/processes/{id}/status").hasAnyRole("ADMIN", "FUNCIONARIO", "CLIENTE")
                // Endpoints de funcionario y admin (admin también puede ver process-instances)
                .requestMatchers("/api/v1/process-instances/**").hasAnyRole("ADMIN", "FUNCIONARIO")
                .requestMatchers("/api/v1/tasks/**").hasAnyRole("ADMIN", "FUNCIONARIO")
                .requestMatchers("/api/v1/dashboard/**").hasAnyRole("ADMIN", "FUNCIONARIO")
                // Cualquier otra ruta requiere autenticación
                .anyRequest().authenticated()
            )
            .authenticationProvider(authenticationProvider())
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOriginsRaw.split(","))
            .map(String::trim)
            .filter(origin -> !origin.isBlank())
            .collect(Collectors.toList());
        config.setAllowedOriginPatterns(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of(
            "Authorization",
            "Content-Type",
            "Accept",
            "Origin",
            "X-Requested-With",
            "Cache-Control",
            "Pragma",
            "*"));
        config.setExposedHeaders(List.of("Authorization"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
