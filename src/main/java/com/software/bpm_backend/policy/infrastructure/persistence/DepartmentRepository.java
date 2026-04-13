package com.software.bpm_backend.policy.infrastructure.persistence;

import com.software.bpm_backend.policy.domain.model.Department;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repositorio para la colección 'departments'.
 * Queries complejas deben ir aquí o en MongoTemplate — nunca en @Service.
 */
@Repository
public interface DepartmentRepository extends MongoRepository<Department, String> {

    boolean existsByName(String name);

    Optional<Department> findByName(String name);
}
