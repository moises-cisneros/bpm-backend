package com.software.bpm_backend.analytics.infrastructure.persistence;

import com.software.bpm_backend.analytics.domain.model.MlPrediction;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * Repositorio para la colección 'ml_predictions' (BE-42/43).
 */
@Repository
public interface MlPredictionRepository extends MongoRepository<MlPrediction, String> {

    /** Busca predicciones vigentes para un trámite (validUntil > ahora) */
    List<MlPrediction> findByProcessInstanceIdAndValidUntilAfter(
            String processInstanceId, Instant now);

    List<MlPrediction> findByProcessInstanceId(String processInstanceId);
}
