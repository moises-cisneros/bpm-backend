package com.software.bpm_backend.workflow.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;
import java.util.List;

/**
 * Colección: process_instances
 * Representa un trámite activo iniciado a partir de una política publicada.
 * El historial de tareas (taskRecords) se embebe para evitar N+1 — ARCHITECTURE
 * §1.3.
 *
 * BE-26: El campo startedBy (email/ID del iniciador) permite validar que un
 * cliente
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

    @Field("documents")
    private List<DocumentRecord> documents;

    @Getter
    @Setter
    @Builder
    public static class DocumentRecord {
        private String id;
        @Field("file_name")
        private String fileName;
        @Field("s3_url")
        private String s3Url;
        @Field("uploaded_by")
        private String uploadedBy;
        @Field("uploaded_at")
        private Instant uploadedAt;
    }

    @Getter
    @Setter
    @Builder
    public static class PolicyRef {
        @Field("policy_id")
        private String policyId;
        @Field("policy_group_id")
        private String policyGroupId;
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
