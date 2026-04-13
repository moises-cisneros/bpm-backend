package com.software.bpm_backend.workflow.infrastructure.persistence;

import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.InstanceStatus;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio para la colección 'process_instances'.
 * La autoasignación atómica usa MongoTemplate.findAndModify() en ClaimTaskUseCase,
 * no un método derivado de aquí, para garantizar atomicidad.
 */
@Repository
public interface ProcessInstanceRepository extends MongoRepository<ProcessInstance, String> {

    List<ProcessInstance> findByStatus(InstanceStatus status);

    List<ProcessInstance> findByPolicyId(String policyId);

    long countByPolicyId(String policyId);

    long countByPolicyIdAndStatus(String policyId, InstanceStatus status);
}
