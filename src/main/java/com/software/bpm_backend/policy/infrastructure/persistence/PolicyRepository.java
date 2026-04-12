package com.software.bpm_backend.policy.infrastructure.persistence;

import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.domain.model.PolicyStatus;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio para la colección 'policies'.
 * Queries complejas deben ir aquí o en MongoTemplate — nunca en @Service.
 */
@Repository
public interface PolicyRepository extends MongoRepository<Policy, String> {

    List<Policy> findByStatus(PolicyStatus status);

    List<Policy> findByHostAdminId(String hostAdminId);
}
