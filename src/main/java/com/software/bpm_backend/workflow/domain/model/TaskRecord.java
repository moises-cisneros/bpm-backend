package com.software.bpm_backend.workflow.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Field;

import java.util.ArrayList;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.software.bpm_backend.policy.domain.model.ActionType;
import com.software.bpm_backend.policy.domain.model.FormFieldSchema;

/**
 * Clase embebida dentro del documento ProcessInstance.
 * Representa el registro de una tarea individual dentro de un trámite.
 *
 * ARCHITECTURE §1.3:
 * - departmentId se copia desde el nodo Swimlane padre al crear la instancia.
 * - Esto permite queries directas sin join (el tablero de funcionario filtra por departmentId).
 * - Los ciclos iterativos crean un nuevo TaskRecord con nuevo id para preservar historial.
 */
@Getter
@Setter
@Builder
public class TaskRecord {

    /** UUID único del registro de tarea */
    private String id;

    /** Referencia al nodo del grafo de la política */
    private String nodeId;

    /** Nombre de la acción original, copiado de node.getLabel() */
    private String name;

    /** ID del departamento (ObjectId). Copiado del nodo Swimlane padre en tiempo de creación. */
    @Field("departmentId")
    private String departmentId;

    private TaskStatus status;

    /** ID del funcionario asignado. Null si aún no fue reclamado. */
    private String assigneeId;

    /** Momento en que el funcionario reclama la tarea (UTC). */
    private Instant assignedAt;

    /** Fecha límite de la tarea calculada por SLA (UTC). */
    private Instant deadline;

    /** IDs de usuarios penalizados/bloqueados para reclamar esta tarea. */
    @Builder.Default
    private List<String> blockedUserIds = new ArrayList<>();

    /** Datos del formulario completado por el funcionario */
    private Map<String, Object> formData;

    private Instant startedAt;

    private Instant completedAt;

    /** Tipo de acción de esta tarea polimórfica. Copiada del nodo Action original. */
    private ActionType actionType;

    /** Schema del formulario. Copiado del nodo Action original. */
    private List<FormFieldSchema> formSchema;
}
