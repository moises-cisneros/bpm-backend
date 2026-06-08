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

    @Field("task_id")
    private String id;

    @Field("node_id")
    private String nodeId;

    private String name;

    @Field("department")
    private DepartmentRef department;

    private TaskStatus status;

    @Field("assignee_id")
    private String assigneeId;

    @Field("assigned_at")
    private Instant assignedAt;

    @Field("due_date")
    private Instant deadline;

    @Builder.Default
    @Field("blocked_user_ids")
    private List<String> blockedUserIds = new ArrayList<>();

    @Field("form_data")
    private Map<String, Object> formData;

    @Field("started_at")
    private Instant startedAt;

    @Field("completed_at")
    private Instant completedAt;

    @Field("action_type")
    private ActionType actionType;

    @Field("form_schema")
    private List<FormFieldSchema> formSchema;

    @Getter
    @Setter
    @Builder
    public static class DepartmentRef {
        @Field("dept_id")
        private String deptId;
        private String name;
    }
}
