package com.software.bpm_backend.workflow.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Colección: process_instances
 * Representa un trámite activo iniciado a partir de una política publicada.
 * El historial de tareas (taskRecords) se embebe para evitar N+1 — ARCHITECTURE §1.3.
 *
 * BE-26: El campo startedBy (email/ID del iniciador) permite validar que un cliente
 * solo pueda consultar sus propios trámites comparando con el sub del JWT.
 *
 * Regla: @Data PROHIBIDO en @Document. Usar @Getter + @Setter + @Builder.
 */
@Document(collection = "process_instances")
@Getter
@Setter
@Builder
public class ProcessInstance {

    @Id
    private String id;

    @Field("policy")
    private PolicyRef policy;

    @Field("customer")
    private CustomerRef customer;

    private InstanceStatus status;

    @Field("active_nodes")
    private List<String> activeNodes;

    @Field("parallel_active_nodes")
    private List<String> parallelActiveNodes;

    @Field("start_date")
    private Instant startDate;

    @Field("expected_end_date")
    private Instant expectedEndDate;

    @Field("end_date")
    private Instant endDate;

    @Field("task_records")
    private List<TaskRecord> taskRecords;

    @Getter
    @Setter
    @Builder
    public static class PolicyRef {
        @Field("policy_id")
        private String policyId;
        private String name;
        private Integer version;
    }

    @Getter
    @Setter
    @Builder
    public static class CustomerRef {
        @Field("user_id")
        private String userId;
        private String name;
        private String phone;
    }
}
