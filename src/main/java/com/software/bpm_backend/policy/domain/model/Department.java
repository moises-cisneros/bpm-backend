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
}
