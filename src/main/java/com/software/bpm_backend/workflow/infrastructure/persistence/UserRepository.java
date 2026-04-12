package com.software.bpm_backend.workflow.infrastructure.persistence;

import com.software.bpm_backend.workflow.domain.model.SystemUser;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repositorio para la colección 'users'.
 * Queries complejas deben ir aquí o en MongoTemplate — nunca en @Service.
 */
@Repository
public interface UserRepository extends MongoRepository<SystemUser, String> {

    Optional<SystemUser> findByEmail(String email);

    boolean existsByEmail(String email);
}
