package com.software.bpm_backend.analytics.infrastructure.web;

import com.software.bpm_backend.analytics.application.AnalyticsService;
import com.software.bpm_backend.analytics.domain.model.MlPrediction;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Controller de Analytics, KPIs y predicciones ML (BE-40/41/42/43).
 *
 * GET  /api/v1/analytics/kpis?policyId=&from=&to=  — KPIs del dashboard (BE-40)
 * GET  /api/v1/predictions/{processId}              — Predicciones vigentes (BE-42)
 * POST /api/internal/ml/predictions                 — Endpoint para ml-service (BE-43)
 */
@RestController
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    /**
     * Retorna KPIs y métricas para una política en un rango temporal (BE-40).
     * Solo accesible por ADMINISTRADOR.
     *
     * @param policyId Filtro por política (opcional — null = global)
     * @param from     Inicio del período ISO-8601 (opcional)
     * @param to       Fin del período ISO-8601 (opcional)
     */
    @GetMapping("/api/v1/analytics/kpis")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getKpis(
            @RequestParam(required = false) String policyId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {

        Map<String, Object> kpis = analyticsService.getKpis(policyId, from, to);
        return ResponseEntity.ok(kpis);
    }

    /**
     * Consulta predicciones ML vigentes para un trámite (BE-42).
     * Accesible por ADMIN y FUNCIONARIO asignado.
     *
     * @param processId ID del trámite
     */
    @GetMapping("/api/v1/predictions/{processId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FUNCIONARIO')")
    public ResponseEntity<List<MlPrediction>> getPredictions(@PathVariable String processId) {
        List<MlPrediction> predictions = analyticsService.getPredictions(processId);
        return ResponseEntity.ok(predictions);
    }

    /**
     * Endpoint interno para que el ml-service escriba predicciones en MongoDB (BE-43).
     * Solo accesible desde la red interna — no expuesto al exterior.
     *
     * El AI service autentica con el mismo JWT interno (ai-internal-secret).
     */
    @PostMapping("/api/internal/ml/predictions")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<MlPrediction> savePrediction(
            @RequestBody MlPredictionRequest request) {

        MlPrediction saved = analyticsService.savePrediction(
                request.getProcessInstanceId(),
                request.getType(),
                request.getValue(),
                request.getValidUntil());

        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // -------------------------------------------------------------------------
    // DTOs internos
    // -------------------------------------------------------------------------

    @Data
    public static class MlPredictionRequest {
        private String processInstanceId;
        private String type;
        private Map<String, Object> value;
        private Instant validUntil;
    }
}
