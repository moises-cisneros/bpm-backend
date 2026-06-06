package com.software.bpm_backend.analytics.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

/**
 * Colección: kpi_cache
 * Caché de KPIs analíticos calculados periódicamente por el job scheduler (BE-41).
 * El GET /api/analytics/kpis lee primero aquí para respuesta rápida.
 *
 * Regla: @Data PROHIBIDO en @Document. Usar @Getter + @Setter + @Builder.
 */
@Document(collection = "kpi_cache")
@Getter
@Setter
@Builder
public class KpiCache {

    @Id
    private String id;

    /** ID de la política a la que aplican estos KPIs */
    private String policyId;

    /** Nombre de la política (desnormalizado para respuesta rápida sin join) */
    private String policyName;

    /** Métricas calculadas: totalInstances, activeInstances, avgCompletionMinutes, etc. */
    private Map<String, Object> metrics;

    /** Inicio del período de cálculo (UTC) */
    private Instant periodFrom;

    /** Fin del período de cálculo (UTC) */
    private Instant periodTo;

    /** Momento del último cálculo (UTC) */
    private Instant calculatedAt;
}
