package com.software.bpm_backend.auth.application.usecase;

import com.software.bpm_backend.auth.domain.model.RefreshToken;
import com.software.bpm_backend.auth.infrastructure.persistence.RefreshTokenRepository;
import com.software.bpm_backend.shared.security.JwtService;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Servicio de autenticación extendido para soporte de Refresh Tokens (BE-45/46).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceExtended {

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final JwtService jwtService;

    @Value("${flowgov.jwt.refresh-token-ttl}")
    private long refreshTokenTtlSeconds;

    /**
     * Genera un nuevo refresh token para el usuario (BE-44).
     */
    public String createRefreshToken(String userEmail) {
        String token = UUID.randomUUID().toString();
        
        RefreshToken refreshToken = RefreshToken.builder()
                .token(token)
                .userEmail(userEmail)
                .createdAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(refreshTokenTtlSeconds))
                .build();
                
        refreshTokenRepository.save(refreshToken);
        return token;
    }

    /**
     * Renueva el accessToken utilizando un refreshToken válido (BE-45).
     */
    public Map<String, Object> refreshToken(String requestRefreshToken) {
        RefreshToken refreshToken = refreshTokenRepository.findByToken(requestRefreshToken)
                .orElseThrow(() -> new IllegalArgumentException("Refresh token no encontrado o inválido."));
                
        if (refreshToken.isRevoked()) {
            throw new IllegalArgumentException("El refresh token ha sido revocado.");
        }
        
        if (refreshToken.getExpiresAt().isBefore(Instant.now())) {
            refreshTokenRepository.delete(refreshToken);
            throw new IllegalArgumentException("El refresh token ha expirado. Por favor, inicie sesión nuevamente.");
        }
        
        SystemUser user = userRepository.findByEmail(refreshToken.getUserEmail())
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));
                
        // Generar nuevo JWT
        Map<String, Object> extraClaims = new HashMap<>();
        extraClaims.put("userId", user.getId());
        List<String> roleNames = List.of(user.getRole().name());
        extraClaims.put("roles", roleNames);
        extraClaims.put("fullName", user.getFirstName() + " " + user.getLastName());
        if (user.getDepartment() != null) {
            extraClaims.put("departments", List.of(user.getDepartment()));
        }
        
        String newAccessToken = jwtService.generateToken(user.getEmail(), extraClaims);
        
        return Map.of(
                "token", newAccessToken,
                "email", user.getEmail(),
                "roles", roleNames,
                "fullName", user.getFirstName() + " " + user.getLastName()
        );
    }

    /**
     * Invalida el refresh token y hace logout total (BE-46).
     */
    public void logout(String requestRefreshToken) {
        refreshTokenRepository.findByToken(requestRefreshToken).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            log.info("[AUTH LOGOUT] Refresh token revocado para usuario '{}'", token.getUserEmail());
        });
    }
}
