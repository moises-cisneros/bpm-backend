package com.software.bpm_backend.mcp.infrastructure.web;

import com.software.bpm_backend.mcp.application.McpToolService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Controller de herramientas MCP expuestas para el AI Service (BE-10/11/12/18/37/38, ADR-005).
 *
 * ARCHITECTURE §7 — Exposición de MCPs (Model Context Protocol):
 * - Endpoint base: POST /api/mcp/tools/{toolName}
 * - Seguridad: Header X-MCP-Api-Key validado contra flowgov.mcp.api-key (BE-12).
 * - No son accesibles desde el exterior — solo desde la red interna (bpm-ai-service).
 *
 * Tools disponibles:
 * - apply_diagram_operation  → add_node, connect_nodes, set_condition (BE-10)
 * - get_form_schema          → retorna schema JSON de un nodo (BE-11/18)
 * - get_policies_catalog     → listado de políticas publicadas (BE-38)
 * - execute_mongo_query      → aggregation de solo lectura (BE-37)
 * - get_process_instance     → estado completo de un trámite
 * - get_active_tasks_for_user → tareas activas de un funcionario
 */
@RestController
@RequestMapping("/api/mcp/tools")
@RequiredArgsConstructor
@Slf4j
public class McpController {

    private final McpToolService mcpToolService;

    @Value("${flowgov.mcp.api-key}")
    private String mcpApiKey;

    /**
     * Despacha la herramienta MCP solicitada (BE-10/11/12).
     *
     * @param toolName   Nombre de la herramienta (path variable)
     * @param apiKey     Header X-MCP-Api-Key para autenticación interna
     * @param params     Body JSON con los parámetros de la herramienta
     * @return Resultado estructurado de la herramienta
     */
    @PostMapping("/{toolName}")
    public ResponseEntity<Object> executeTool(
            @PathVariable String toolName,
            @RequestHeader(value = "X-MCP-Api-Key", required = false) String apiKey,
            @RequestBody(required = false) Map<String, Object> params) {

        // BE-12: Validar API Key interna
        if (!mcpApiKey.equals(apiKey)) {
            log.warn("[MCP SECURITY] Intento de acceso sin API Key válida. tool='{}'", toolName);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "X-MCP-Api-Key inválida o ausente."));
        }

        if (params == null) {
            params = Map.of();
        }

        log.debug("[MCP] Ejecutando tool='{}', params={}", toolName, params.keySet());

        Object result = mcpToolService.execute(toolName, params);
        return ResponseEntity.ok(result);
    }
}
