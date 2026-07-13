package com.software.bpm_backend.workflow.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Colección: users
 * Almacena los usuarios del sistema (admins, funcionarios y clientes).
 * La contraseña se almacena como hash BCrypt.
 *
 * ARCHITECTURE §3.5:
 * - Soft Delete (is_active: false) — NUNCA deleteOne(). Preserva integridad histórica.
 * - audit_metadata: created_at y last_login_at para trazabilidad.
 * Regla: @Data PROHIBIDO en @Document. Usar @Getter + @Setter + @Builder.
 */
@Document(collection = "users")
@Getter
@Setter
@Builder
public class SystemUser {

    @Id
    private String id;

    private String email;

    /** Hash BCrypt de la contraseña. NUNCA retornar en DTO. */
    private String password;

    private String firstName;
    private String lastName;

    private String phone;

    private UserRole role;

    /**
     * Extended Reference Pattern (ADR-009, BE-49)
     * Referencia al departamento con su nombre para evitar joins.
     */
    @Field("department")
    private DepartmentRef department;

    /**
     * Flag de Soft Delete (BE-49, ADR-009).
     * false = desactivado; nunca eliminar físicamente un usuario.
     * Los usuarios inactivos no pueden loguearse ni asignárseles nuevas tareas.
     */
    @Builder.Default
    private Boolean isActive = true;

    /**
     * Motivo de desactivación ingresado por el Administrador (BE-50).
     * Nulo si el usuario está activo.
     */
    private String deactivationReason;

    /**
     * Timestamp UTC de desactivación (BE-50).
     */
    private Instant deactivatedAt;

    /**
     * Metadata de auditoría: creación y último login (BE-49).
     */
    private AuditInfo auditInfo;

    @Builder.Default
    private List<LifecycleEvent> lifecycleEvents = new ArrayList<>();

    /**
     * Sub-documento de metadata de auditoría embebido en users.
     */
    @Getter
    @Setter
    @Builder
    public static class AuditInfo {
        private Instant createdAt;
        private Instant lastLogin;
    }

    @Getter
    @Setter
    @Builder
    public static class DepartmentRef {
        private String deptId;
        private String name;
    }

    @Getter
    @Setter
    @Builder
    public static class LifecycleEvent {
        private String eventType;
        private Instant timestamp;
        private String previousValue;
        private String newValue;
        private String performedBy;
    }

    public boolean isActive() {
        return isActive != null ? isActive : true;
    }

    public void setActive(boolean active) {
        this.isActive = active;
    }
}
