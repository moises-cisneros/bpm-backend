package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.workflow.application.dto.ClaimTaskResponse;
import com.software.bpm_backend.workflow.domain.exception.TaskAlreadyClaimedException;
import com.software.bpm_backend.workflow.domain.exception.TaskNotFoundException;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * Caso de uso: Auto-asignación atómica de una tarea (Tarea 5).
 *
 * ARCHITECTURE §3.4 — La validación es atómica usando findAndModify de MongoDB:
 * 1. La tarea sigue en AVAILABLE (no tomada por otro funcionario en paralelo).
 * 2. El departmentId del reclamante coincide con el de la tarea.
 *
 * Si la tarea ya fue tomada → lanza TaskAlreadyClaimedException → HTTP 409 Conflict.
 *
 * AGENTS.md §2.1: inyección por constructor con @RequiredArgsConstructor.
 * AGENTS.md §2.5: query compleja con MongoTemplate — no dentro de @Service derivado.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ClaimTaskUseCase {

    private final MongoTemplate mongoTemplate;

    /**
     * Reclama atómicamente la tarea identificada por taskId para el usuario assigneeId
     * del departamento departmentId.
     *
     * @param taskId         ID del TaskRecord embebido
     * @param assigneeId     Email/ID del funcionario que reclama
     * @param departmentId   Departamento del funcionario (extraído del JWT)
     * @return ClaimTaskResponse con los datos de la tarea reclamada
     */
    public ClaimTaskResponse execute(String taskId, String assigneeId, String departmentId) {
        /*
         * Operación findAndModify atómica:
         * Filtro:  taskRecords donde id==taskId AND status==AVAILABLE AND departmentId==deptId
         * Update:  SET taskRecords.$.status = IN_PROGRESS
         *          SET taskRecords.$.assigneeId = assigneeId
         *          SET taskRecords.$.startedAt  = now
         * Retorna: el documento DESPUÉS de la modificación (returnNew=true)
         *
         * Si ningún documento coincide, significa que otro funcionario ya lo tomó → 409.
         */
        Query query = new Query(
                Criteria.where("taskRecords")
                        .elemMatch(
                                Criteria.where("id").is(taskId)
                                        .and("status").is(TaskStatus.AVAILABLE.name())
                                        .and("departmentId").is(departmentId)
                                        .and("blockedUserIds").nin(List.of(assigneeId))
                        )
        );

        Update update = new Update()
                .set("taskRecords.$.status", TaskStatus.IN_PROGRESS.name())
                .set("taskRecords.$.assigneeId", assigneeId)
                .set("taskRecords.$.assignedAt", Instant.now())
                .set("taskRecords.$.startedAt", Instant.now());

        FindAndModifyOptions options = FindAndModifyOptions.options().returnNew(true);

        ProcessInstance updated = mongoTemplate.findAndModify(
                query, update, options, ProcessInstance.class);

        if (updated == null) {
            // No se encontró documento: la tarea no existe o ya fue reclamada
            // Verificar si la tarea existe pero no está AVAILABLE
            Query existsQuery = new Query(
                    Criteria.where("taskRecords.id").is(taskId));

            boolean taskExists = mongoTemplate.exists(existsQuery, ProcessInstance.class);

            if (!taskExists) {
                throw new TaskNotFoundException(taskId);
            }

            throw new TaskAlreadyClaimedException(taskId);
        }

        // Extraer el TaskRecord actualizado del documento
        TaskRecord claimed = updated.getTaskRecords().stream()
                .filter(r -> r.getId().equals(taskId))
                .findFirst()
                .orElseThrow(() -> new TaskNotFoundException(taskId));

        log.info("Tarea {} reclamada por {} en departamento ID '{}'.",
                taskId, assigneeId, departmentId);

        return ClaimTaskResponse.builder()
                .instanceId(updated.getId())
                .taskId(claimed.getId())
                .assigneeId(claimed.getAssigneeId())
                .departmentId(claimed.getDepartment().getDeptId())
                .status(claimed.getStatus().name())
                .message("Tarea reclamada exitosamente.")
                .build();
    }
}
