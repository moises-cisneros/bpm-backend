package com.software.bpm_backend.policy.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Colección: departments
 * Almacena los departamentos de la organización.
 * Regla: @Data PROHIBIDO en @Document. Usar @Getter + @Setter + @Builder.
 *
 * colorCode: color hexadecimal para la paleta de Drag & Drop del frontend (GoJS).
 */
@Document(collection = "departments")
@Getter
@Setter
@Builder
public class Department {

    @Id
    private String id;

    private String name;

    private String description;

    @Builder.Default
    @org.springframework.data.mongodb.core.mapping.Field("is_active")
    private Boolean isActive = true;

    /**
     * Color hex para la Swimlane en el canvas GoJS del frontend.
     * Ejemplo: "#4A90D9" (azul Medición), "#E67E22" (naranja Comercial).
     */
    private String colorCode;

    public boolean isActive() {
        return isActive != null ? isActive : true;
    }

    public void setActive(boolean active) {
        this.isActive = active;
    }
}

