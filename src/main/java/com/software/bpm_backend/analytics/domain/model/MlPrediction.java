package com.software.bpm_backend.analytics.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

/**
 * Colección: ml_predictions
 * Cache de predicciones generadas por el microservicio de ML externo (BE-42/43).
 * El ml-service escribe en esta colección vía el endpoint interno POST /api/ml/predictions.
 * El backend solo lee desde aquí — no genera predicciones.
 *
 * Regla: @Data PROHIBIDO en @Document. Usar @Getter + @Setter + @Builder.
 */
@Document(collection = "ml_predictions")
@Getter
@Setter
@Builder
@CompoundIndexes({
    @CompoundIndex(name = "idx_process_type_valid",
        def = "{'processInstanceId': 1, 'type': 1, 'validUntil': 1}")
})
public class MlPrediction {

    @Id
    private String id;

    /** ID del trámite al que aplica esta predicción */
    private String processInstanceId;

    /**
     * Tipo de predicción:
     * - DELAY_RISK: riesgo de que el trámite se retrase
     * - PRIORITY_RECOMMENDATION: prioridad sugerida para atención
     * - ANOMALY: comportamiento anómalo detectado
     */
    private String type;

    /**
     * Resultado de la predicción (score, level, description).
     * Ejemplo: { "score": 0.87, "level": "HIGH", "description": "Nodo bloqueado +48h" }
     */
    private Map<String, Object> value;

    /** Momento de generación de la predicción (UTC) */
    private Instant generatedAt;

    /** Momento hasta el que esta predicción es válida (UTC) */
    private Instant validUntil;
}
