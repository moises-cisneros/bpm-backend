package com.software.bpm_backend.policy.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/**
 * DTO de respuesta para GET /api/v1/departments.
 * Proyección del documento Department expuesta al frontend para la
 * paleta de Drag & Drop (Swimlanes en GoJS).
 *
 * CLAUDE.md §4: Los DTOs de respuesta son clases separadas de los @Document.
 * Nunca exponer el documento Department directamente en HTTP.
 */
@Getter
@Builder
public class DepartmentResponse {

    /** ObjectId MongoDB del departamento */
    private String id;

    /** Nombre del departamento (ej: "Medición") */
    private String name;

    /** Descripción funcional del departamento */
    private String description;

    /**
     * Color hexadecimal para renderizar la Swimlane en GoJS.
     * Ej: "#4A90D9" — usar como backgroundColor del nodo Swimlane.
     */
    @JsonProperty("color_code")
    private String colorCode;
}
