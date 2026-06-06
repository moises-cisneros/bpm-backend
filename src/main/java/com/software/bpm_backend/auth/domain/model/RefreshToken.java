package com.software.bpm_backend.auth.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Colección: refresh_tokens
 * Almacena refresh tokens activos para soporte de invalidación en logout (BE-46).
 *
 * MEMORY-BANK §JWT con Refresh Token:
 * - El refresh token se almacena aquí (no en el JWT) para poder revocarlo en logout.
 * - TTL configurado con @Indexed(expireAfterSeconds) para limpieza automática.
 *
 * Regla: @Data PROHIBIDO en @Document. Usar @Getter + @Setter + @Builder.
 */
@Document(collection = "refresh_tokens")
@Getter
@Setter
@Builder
public class RefreshToken {

    @Id
    private String id;

    /** Token opaco (UUID o hash) almacenado en la base de datos */
    private String token;

    /** Email del usuario propietario del token */
    @Indexed
    private String userEmail;

    /** Momento de creación (UTC) */
    private Instant createdAt;

    /** Momento de expiración (UTC) — el driver MongoDB TTL limpia automáticamente */
    @Indexed(expireAfterSeconds = 0)
    private Instant expiresAt;

    /** true si fue invalidado manualmente mediante logout */
    @Builder.Default
    private boolean revoked = false;
}
