package com.software.bpm_backend.auth.infrastructure.persistence;

import com.software.bpm_backend.auth.domain.model.RefreshToken;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repositorio para la colección 'refresh_tokens' (BE-45/46).
 * Permite invalidar tokens individuales o todos los de un usuario (logout).
 */
@Repository
public interface RefreshTokenRepository extends MongoRepository<RefreshToken, String> {

    Optional<RefreshToken> findByToken(String token);

    /** Elimina todos los refresh tokens de un usuario (logout total) */
    void deleteByUserEmail(String userEmail);

    /** Revoca todos los tokens activos de un usuario */
    long countByUserEmailAndRevokedFalse(String userEmail);
}
