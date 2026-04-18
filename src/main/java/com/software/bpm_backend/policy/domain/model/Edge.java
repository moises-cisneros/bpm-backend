package com.software.bpm_backend.policy.domain.model;

import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

/**
 * Clase embebida dentro del documento Policy.
 * Representa una arista del grafo BPM entre dos nodos.
 * El campo 'condition' usa el formato "fieldId:operator:value" evaluado
 * por ConditionEvaluator. Null o vacío significa que la arista siempre es traversable.
 */
@Getter
@Setter
@Builder
public class Edge {

    /** UUID único de la arista */
    @JsonAlias({"_id"})
    private String id;

    private String sourceNodeId;

    private String targetNodeId;

    /** Etiqueta visible de la arista (ej: SI/NO). Alias text para compatibilidad GoJS. */
    @JsonAlias({"text"})
    private String label;

    /** Ej: "approved:eq:true" o null para transición incondicional */
    private String condition;
}
