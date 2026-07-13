package com.software.bpm_backend.workflow.infrastructure.web;

import com.software.bpm_backend.auth.application.usecase.AuthServiceExtended;
import com.software.bpm_backend.shared.security.JwtService;
import com.software.bpm_backend.workflow.application.dto.ClientRegisterRequest;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.domain.model.UserRole;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller de autenticación. Endpoint público (no requiere JWT).
 * Permite obtener el JWT para las pruebas del criterio de aceptación.
 *
 * BE-54/55: POST /api/v1/auth/register — registro público exclusivo para
 * CLIENTE.
 *
 * CLAUDE.md §4: request y response son DTOs separados — nunca
 * exponer @Document.
 * AGENTS.md §2.1: inyección por constructor con @RequiredArgsConstructor.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

        private final AuthenticationManager authenticationManager;
        private final JwtService jwtService;
        private final UserRepository userRepository;
        private final AuthServiceExtended authServiceExtended;
        private final PasswordEncoder passwordEncoder;

        /**
         * POST /api/v1/auth/login
         * Autentica con email + password y retorna un JWT.
         */
        @SuppressWarnings("null")
        @PostMapping("/login")
        public ResponseEntity<Map<String, Object>> login(
                        @Valid @RequestBody LoginRequest request) {

                Authentication auth;
                try {
                        auth = authenticationManager.authenticate(
                                        new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));
                } catch (org.springframework.security.core.AuthenticationException e) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Credenciales incorrectas"));
                }

                String email = auth.getName();

                SystemUser user = userRepository.findByEmail(email)
                                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado: " + email));

                // Claims extra embebidos en el JWT para que el filter los pueda leer
                Map<String, Object> extraClaims = new HashMap<>();
                extraClaims.put("userId", user.getId());
                List<String> roleNames = List.of(user.getRole().name());
                extraClaims.put("roles", roleNames);
                extraClaims.put("fullName", user.getFirstName() + " " + user.getLastName());
                if (user.getDepartment() != null) {
                        extraClaims.put("departments", List.of(user.getDepartment()));
                }

                String token = jwtService.generateToken(email, extraClaims);

                // BE-44: Actualizar last_login_at en audit_metadata
                if (user.getAuditInfo() == null) {
                        user.setAuditInfo(SystemUser.AuditInfo.builder()
                                        .createdAt(Instant.now())
                                        .lastLogin(Instant.now())
                                        .build());
                } else {
                        user.getAuditInfo().setLastLogin(Instant.now());
                }
                userRepository.save(user);

                // BE-44: Generar y retornar refresh token
                String refreshToken = authServiceExtended.createRefreshToken(email);

                return ResponseEntity.ok(Map.of(
                                "token", token,
                                "refreshToken", refreshToken,
                                "email", email,
                                "roles", roleNames,
                                "fullName", user.getFirstName() + " " + user.getLastName()));
        }

        /**
         * POST /api/v1/auth/register (BE-54/55)
         * Registro público de nuevos clientes. EXCLUSIVO para rol CLIENTE.
         * Cualquier intento de registrar roles superiores es rechazado con 403.
         */
        @PostMapping("/register")
        public ResponseEntity<Map<String, Object>> register(
                        @Valid @RequestBody ClientRegisterRequest request) {

                // BE-55: Validar email único
                if (userRepository.existsByEmail(request.getEmail())) {
                        return ResponseEntity.status(HttpStatus.CONFLICT)
                                        .body(Map.of(
                                                        "error", "EMAIL_ALREADY_EXISTS",
                                                        "message",
                                                        "El correo '" + request.getEmail() + "' ya está registrado. "
                                                                        + "Por favor inicie sesión o utilice la opción de recuperar contraseña.",
                                                        "timestamp", Instant.now().toString()));
                }

                // BE-54: Crear usuario con rol CLIENTE hardcoded — no se puede escalar a
                // ADMIN/FUNCIONARIO
                String[] names = request.getFullName().split(" ", 2);
                String fName = names[0];
                String lName = names.length > 1 ? names[1] : "";
                SystemUser newClient = SystemUser.builder()
                                .email(request.getEmail())
                                .password(passwordEncoder.encode(request.getPassword()))
                                .firstName(fName)
                                .lastName(lName)
                                .role(UserRole.ROLE_CLIENTE)
                                .isActive(true)
                                .auditInfo(SystemUser.AuditInfo.builder()
                                                .createdAt(Instant.now())
                                                .build())
                                .build();

                userRepository.save(newClient);

                return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                                "message", "Cuenta creada exitosamente.",
                                "email", newClient.getEmail(),
                                "fullName", newClient.getFirstName() + " " + newClient.getLastName(),
                                "role", UserRole.ROLE_CLIENTE.name()));
        }

        /**
         * POST /api/v1/auth/refresh (BE-45)
         * Renueva el accessToken utilizando un refreshToken válido.
         */
        @PostMapping("/refresh")
        public ResponseEntity<Map<String, Object>> refresh(
                        @Valid @RequestBody RefreshRequest request) {
                Map<String, Object> response = authServiceExtended.refreshToken(request.getRefreshToken());
                return ResponseEntity.ok(response);
        }

        /**
         * POST /api/v1/auth/logout (BE-46)
         * Invalida el refresh token provisto.
         */
        @PostMapping("/logout")
        public ResponseEntity<Void> logout(
                        @Valid @RequestBody RefreshRequest request) {
                authServiceExtended.logout(request.getRefreshToken());
                return ResponseEntity.noContent().build();
        }

        // -------------------------------------------------------------------------
        // DTOs internos (solo usados en este controller)
        // -------------------------------------------------------------------------

        @Data
        public static class LoginRequest {
                @Email
                @NotBlank
                private String email;

                @NotBlank
                private String password;
        }

        @Data
        public static class RefreshRequest {
                @NotBlank
                private String refreshToken;
        }
}
