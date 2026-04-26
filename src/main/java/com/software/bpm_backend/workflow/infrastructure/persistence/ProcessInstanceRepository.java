package com.software.bpm_backend.workflow.infrastructure.persistence;

import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.InstanceStatus;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio para la colección 'process_instances'.
 * La autoasignación atómica usa MongoTemplate.findAndModify() en ClaimTaskUseCase,
 * no un método derivado de aquí, para garantizar atomicidad.
 *
 * findAvailableTasksByDepartmentId: filtra por el ID del departamento (ObjectId como String)
 * en lugar del nombre de texto libre, eliminando dependencia de strings frágiles.
 */
@Repository
public interface ProcessInstanceRepository extends MongoRepository<ProcessInstance, String> {

    List<ProcessInstance> findByStatus(InstanceStatus status);

    List<ProcessInstance> findByPolicyId(String policyId);

    long countByPolicyId(String policyId);

    long countByPolicyIdAndStatus(String policyId, InstanceStatus status);

    /** Busca instancias que tengan al menos un TaskRecord AVAILABLE para el departmentId dado. */
    @Query("{ 'taskRecords' : { $elemMatch : { 'status' : 'AVAILABLE', 'departmentId' : ?0 } } }")
    List<ProcessInstance> findAvailableTasksByDepartmentId(String departmentId);
}
