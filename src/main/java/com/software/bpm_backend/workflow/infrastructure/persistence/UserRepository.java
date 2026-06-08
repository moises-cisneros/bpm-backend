package com.software.bpm_backend.workflow.infrastructure.persistence;

import com.software.bpm_backend.workflow.domain.model.SystemUser;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repositorio para la colección 'users'.
 * Queries complejas deben ir aquí o en MongoTemplate — nunca en @Service.
 *
 * ARCHITECTURE §3.5 / BE-51: Los métodos de asignación deben excluir is_active=false.
 */
@Repository
public interface UserRepository extends MongoRepository<SystemUser, String> {

    Optional<SystemUser> findByEmail(String email);

    boolean existsByEmail(String email);

    /** BE-51: Para lookups en asignaciones — solo usuarios activos. */
    Optional<SystemUser> findByIdAndIsActiveTrue(String id);

    /** BE-51: Listar solo funcionarios activos para asignación de tareas. */
    List<SystemUser> findAllByIsActiveTrue();

    /** BE-51: Para asignaciones por departamento, excluir inactivos. */
    @org.springframework.data.mongodb.repository.Query("{ 'departments.dept_id': ?0, 'is_active': true }")
    List<SystemUser> findActiveUsersByDepartmentId(String departmentId);
}
