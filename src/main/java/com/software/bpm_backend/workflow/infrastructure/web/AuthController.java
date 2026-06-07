package com.software.bpm_backend.workflow.infrastructure.web;

import com.software.bpm_backend.auth.application.usecase.AuthServiceExtended;
import com.software.bpm_backend.shared.security.JwtService;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller de autenticación. Endpoint público (no requiere JWT).
 * Permite obtener el JWT para las pruebas del criterio de aceptación.
 *
 * CLAUDE.md §4: request y response son DTOs separados — nunca exponer @Document.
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

    /**
     * POST /api/v1/auth/login
     * Autentica con email + password y retorna un JWT.
     */
    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(
            @Valid @RequestBody LoginRequest request) {

        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));

        String email = auth.getName();

        SystemUser user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado: " + email));

        // Claims extra embebidos en el JWT para que el filter los pueda leer
        Map<String, Object> extraClaims = new HashMap<>();
        List<String> roleNames = user.getRoles().stream().map(Enum::name).toList();
        extraClaims.put("roles", roleNames);
        extraClaims.put("fullName", user.getFullName());
        if (user.getDepartmentIds() != null && !user.getDepartmentIds().isEmpty()) {
            extraClaims.put("departmentIds", user.getDepartmentIds());
        }

        String token = jwtService.generateToken(email, extraClaims);
        
        // BE-44: Generar y retornar refresh token
        String refreshToken = authServiceExtended.createRefreshToken(email);

        return ResponseEntity.ok(Map.of(
                "token", token,
                "refreshToken", refreshToken,
                "email", email,
                "roles", roleNames,
                "fullName", user.getFullName()
        ));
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
