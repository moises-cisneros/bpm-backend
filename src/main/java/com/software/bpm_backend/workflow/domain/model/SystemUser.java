package com.software.bpm_backend.workflow.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.util.List;

/**
 * Colección: users
 * Almacena los usuarios del sistema (admins y funcionarios).
 * La contraseña se almacena como hash BCrypt.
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

    /** Hash BCrypt de la contraseña */
    private String password;

    private String fullName;

    private List<UserRole> roles;

    /**
     * IDs de los departamentos a los que pertenece el funcionario (ObjectIds de MongoDB).
     * Vacío para admins (acceso global).
     * Reemplaza a departmentName para garantizar integridad referencial por ID.
     */
    @Field("departmentIds")
    private List<String> departmentIds;
}
