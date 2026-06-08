package com.software.bpm_backend.report.infrastructure.web;

import com.software.bpm_backend.mcp.application.McpToolService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import com.software.bpm_backend.report.domain.model.GeneratedReport;
import com.software.bpm_backend.report.infrastructure.persistence.GeneratedReportRepository;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Controller para generación y ejecución de reportes por lenguaje natural (BE-37/38/39).
 *
 * ARCHITECTURE §Épica 7 — Reportes por Lenguaje Natural:
 * - POST /api/v1/reports/execute  — recibe query generada por IA y retorna datos (BE-39).
 * - GET  /api/v1/reports/catalog  — catálogo de políticas para contexto del LLM (BE-38).
 *
 * El flujo completo es:
 * 1. El Admin envía una query en lenguaje natural al AI Service.
 * 2. El AI Service usa MCP get_policies_catalog para obtener contexto.
 * 3. El LLM genera un pipeline MongoDB de aggregation.
 * 4. El AI Service llama a POST /api/v1/reports/execute con el pipeline generado.
 * 5. El backend ejecuta el pipeline via McpToolService.execute_mongo_query (BE-37).
 */
@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@Slf4j
public class ReportController {

    private final McpToolService mcpToolService;
    private final GeneratedReportRepository generatedReportRepository;

    /**
     * Ejecuta una query de aggregation MongoDB generada por IA (BE-39).
     *
     * El pipeline debe contener solo etapas de lectura (validado por McpToolService).
     * Solo accesible por ADMINISTRADOR.
     *
     * @param request Contiene collection y pipeline generados por el LLM
     * @param userDetails Principal del JWT para auditoría
     * @return Lista de documentos resultado de la aggregation
     */
    @PostMapping("/execute")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Map<String, Object>>> executeReport(
            @RequestBody ReportExecuteRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {

        log.info("[REPORT EXECUTE] Admin '{}' ejecutando pipeline. collection='{}', stages={}",
                userDetails.getUsername(),
                request.getCollection(),
                request.getPipeline() != null ? request.getPipeline().size() : 0);

        Map<String, Object> params = Map.of(
                "collection", request.getCollection() != null
                        ? request.getCollection() : "process_instances",
                "pipeline", request.getPipeline() != null ? request.getPipeline() : List.of());

        long startTime = System.currentTimeMillis();

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> results =
                (List<Map<String, Object>>) mcpToolService.execute("execute_mongo_query", params);

        long executionTimeMs = System.currentTimeMillis() - startTime;

        GeneratedReport reportLog = GeneratedReport.builder()
                .userId(userDetails.getUsername()) // Guardamos el email o ID usado como principal
                .queryNatural(request.getNaturalLanguageQuery())
                .queryGenerated(GeneratedReport.QueryGenerated.builder()
                        .pipeline(request.getPipeline())
                        .build())
                .createdAt(Instant.now())
                .resultSummary(GeneratedReport.ResultSummary.builder()
                        .totalRows(results != null ? results.size() : 0)
                        .executionTimeMs(executionTimeMs)
                        .build())
                .build();
        generatedReportRepository.save(reportLog);

        return ResponseEntity.ok(results);
    }

    /**
     * Retorna el catálogo de políticas publicadas para contexto del LLM (BE-38).
     * El AI Service llama a este endpoint para obtener contexto antes de generar reportes.
     */
    @GetMapping("/catalog")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Object> getPoliciesCatalog() {
        Object catalog = mcpToolService.execute("get_policies_catalog", Map.of());
        return ResponseEntity.ok(catalog);
    }

    // -------------------------------------------------------------------------
    // DTOs internos
    // -------------------------------------------------------------------------

    @Data
    public static class ReportExecuteRequest {
        /** Colección MongoDB sobre la que ejecutar el pipeline */
        private String collection;

        /** Pipeline de aggregation MongoDB generado por el LLM */
        private List<Map<String, Object>> pipeline;

        /** Query en lenguaje natural (para auditoría y trazabilidad) */
        private String naturalLanguageQuery;
    }
}
