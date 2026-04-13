package com.software.bpm_backend.policy.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * Clase embebida dentro del documento Policy.
 * Representa un nodo del grafo BPM (Nodo de Calle/Swimlane, Tarea, Decisión, etc.).
 * NO lleva @Document porque vive embebido dentro de 'policies'.
 */
@Getter
@Setter
@Builder
public class Node {

    /** UUID generado en el cliente o back */
    private String id;

    private NodeType type;

    /**
     * Categoría visual para el frontend (START, END, ACTION, DECISION).
     * Puede ser null en nodos SWIMLANE.
     */
    private NodeCategory category;

    /** Solo relevante si type == SWIMLANE */
    private String departmentName;

    /** Si es nodo hijo, referencia al id del SWIMLANE padre. Null si es raíz. */
    private String parentId;

    private String label;

    private String description;

    /** Schema del formulario que debe completar el funcionario */
    private List<Object> formSchema;

    private Prerequisites prerequisites;
}
