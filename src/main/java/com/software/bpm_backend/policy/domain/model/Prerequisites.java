package com.software.bpm_backend.policy.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * Clase embebida (sin @Document). Representa las condiciones previas
 * que un nodo requiere para pasar a estado AVAILABLE.
 * mode=ALL: todos los nodeIds deben estar COMPLETED.
 * mode=ANY: al menos uno debe estar COMPLETED.
 */
@Getter
@Setter
@Builder
public class Prerequisites {

    /** "ALL" o "ANY" */
    private String mode;

    @org.springframework.data.mongodb.core.mapping.Field("node_ids")
    private List<String> nodeIds;
}
