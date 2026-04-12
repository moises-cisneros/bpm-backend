package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.workflow.application.dto.CompleteTaskResponse;
import com.software.bpm_backend.workflow.domain.exception.TaskNotFoundException;
import com.software.bpm_backend.workflow.domain.exception.TaskNotInProgressException;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import com.software.bpm_backend.workflow.domain.statemachine.WorkflowStateMachine;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;

/**
 * Caso de uso: Completar una tarea en estado IN_PROGRESS.
 *
 * Flujo (ARCHITECTURE §3.1):
 * 1. Verificar que la tarea existe y está en estado IN_PROGRESS.
 * 2. Delegar a WorkflowStateMachine.completeTask() que:
 *    - Marca la tarea como COMPLETED
 *    - Evalúa condiciones de edges salientes
 *    - Libera siguientes tareas → emite WebSocket
 *    - Cierra la instancia si todas las tareas están COMPLETED/SKIPPED
 * 3. Devolver CompleteTaskResponse con los estados finales.
 *
 * AGENTS.md §2.1: inyección por constructor con @RequiredArgsConstructor.
 * AGENTS.md §2.5: query de verificación con MongoTemplate.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CompleteTaskUseCase {

    private final MongoTemplate mongoTemplate;
    private final ProcessInstanceRepository instanceRepository;
    private final WorkflowStateMachine workflowStateMachine;

    /**
     * Completa una tarea y avanza el flujo de trabajo.
     *
     * @param taskId   UUID del TaskRecord a completar
     * @param formData Datos del formulario enviados por el funcionario
     * @return CompleteTaskResponse con los estados resultantes
     */
    public CompleteTaskResponse execute(String taskId, Map<String, Object> formData) {
        // 1. Buscar la ProcessInstance que contiene este TaskRecord
        Query query = new Query(
                Criteria.where("taskRecords.id").is(taskId));

        ProcessInstance instance = mongoTemplate.findOne(query, ProcessInstance.class);

        if (instance == null) {
            throw new TaskNotFoundException(taskId);
        }

        // 2. Verificar que el TaskRecord está en estado IN_PROGRESS
        Optional<TaskRecord> taskRecord = instance.getTaskRecords().stream()
                .filter(r -> r.getId().equals(taskId))
                .findFirst();

        // findOne garantiza que existe, pero stream puede fallar si el id no coincide
        TaskRecord task = taskRecord.orElseThrow(() -> new TaskNotFoundException(taskId));

        if (task.getStatus() != TaskStatus.IN_PROGRESS) {
            throw new TaskNotInProgressException(taskId, task.getStatus().name());
        }

        // 3. Delegar a WorkflowStateMachine — aquí ocurre toda la lógica de §3.1
        workflowStateMachine.completeTask(instance.getId(), taskId, formData);

        // 4. Releer la instancia actualizada para obtener el instanceStatus final
        ProcessInstance updated = instanceRepository.findById(instance.getId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Instancia no encontrada tras completar: " + instance.getId()));

        log.info("Tarea {} completada en instancia {}. instanceStatus={}",
                taskId, instance.getId(), updated.getStatus());

        return CompleteTaskResponse.builder()
                .instanceId(updated.getId())
                .taskId(taskId)
                .taskStatus(TaskStatus.COMPLETED.name())
                .instanceStatus(updated.getStatus().name())
                .message("Tarea completada. El flujo ha avanzado.")
                .build();
    }
}
