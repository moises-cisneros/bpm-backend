package com.software.bpm_backend.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.software.bpm_backend.ai.dto.AiDiagramCommandRequest;
import com.software.bpm_backend.ai.dto.DepartmentDto;
import com.software.bpm_backend.ai.dto.DiagramCommandResponse;
import com.software.bpm_backend.ai.dto.FastApiDiagramCommandRequest;
import com.software.bpm_backend.ai.exception.AiProxyAccessDeniedException;
import com.software.bpm_backend.ai.exception.AiServiceException;
import com.software.bpm_backend.policy.domain.exception.PolicyNotFoundException;
import com.software.bpm_backend.policy.domain.model.NodeType;
import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;

/**
 * Servicio proxy hacia el microservicio IA (FastAPI).
 *
 * Implementa las tres capas de seguridad definidas en ARCHITECTURE §5.1:
 *
 *   Capa 1 — JWT válido:       gestionada por JwtAuthenticationFilter (antes de llegar aquí)
 *   Capa 2 — Rol ADMIN:        gestionada por @PreAuthorize en AiProxyController
 *   Capa 3 — hostAdminId:      implementada aquí en validateAndBuildRequest()
 *             Solo el admin dueño de la política puede enviar prompts sobre ella.
 *
 * Además enriquece el body del request con:
 *   - currentDiagramJson: snapshot JSON del grafo en MongoDB
 *   - availableDepartments: lista de Swimlanes reales de la política
 *
 * AGENTS.md §2.1: inyección por constructor con @RequiredArgsConstructor.
 * ARCHITECTURE §5.4: Spring Boot, no FastAPI, es quien resuelve los departamentos.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AiProxyService {

    private final PolicyRepository policyRepository;
    private final WebClient aiWebClient;
    private final ObjectMapper objectMapper;

    @Value("${ai.internal-secret}")
    private String internalSecret;

    /**
     * Genera un comando de diagrama enviando el prompt enriquecido a FastAPI.
     *
     * Flujo:
     * 1. Buscar la política en MongoDB (→ 404 si no existe)
     * 2. Validar que callerEmail == policy.hostAdminId (→ 403 si no coincide)
     * 3. Extraer Swimlanes como availableDepartments
     * 4. Serializar el grafo actual como currentDiagramJson
     * 5. Construir FastApiDiagramCommandRequest enriquecido
     * 6. Enviar a FastAPI con header X-Internal-Token
     * 7. Retornar DiagramCommandResponse al controller
     *
     * @param request      DTO del frontend (prompt + policyId)
     * @param callerEmail  Email del admin extraído del JWT (por Spring Security)
     * @return DiagramCommandResponse con commands[] y explanation
     */
    public DiagramCommandResponse generateDiagramCommand(
            AiDiagramCommandRequest request, String callerEmail) {

        // --- Capa 3: Validar que el caller es el hostAdmin de la política ---
        Policy policy = policyRepository.findById(request.getPolicyId())
                .orElseThrow(() -> new PolicyNotFoundException(request.getPolicyId()));

        if (!policy.getHostAdminId().equals(callerEmail)) {
            throw new AiProxyAccessDeniedException(request.getPolicyId(), callerEmail);
        }

        // --- Inyección de departamentos reales (ARCHITECTURE §5.4) ---
        List<DepartmentDto> departments = extractSwimlaneDepartments(policy);

        // --- Serializar el grafo actual como snapshot JSON ---
        String currentDiagramJson = serializeDiagramToJson(policy);

        // --- Construir el body enriquecido para FastAPI ---
        FastApiDiagramCommandRequest fastApiRequest = FastApiDiagramCommandRequest.builder()
                .prompt(request.getPrompt())
                .policyId(request.getPolicyId())
                .currentDiagramJson(currentDiagramJson)
                .availableDepartments(departments)
                .build();

        log.info("[AI Proxy] Enviando prompt a FastAPI para política '{}' | caller='{}' | depts={}",
                request.getPolicyId(), callerEmail, departments.size());

        // --- Llamada WebClient a FastAPI con X-Internal-Token ---
        try {
            return aiWebClient.post()
                    .uri("/diagram/command")
                    .header("X-Internal-Token", internalSecret)
                    .bodyValue(fastApiRequest)
                    .retrieve()
                    .bodyToMono(DiagramCommandResponse.class)
                    .block(); // Síncrono — el controller HTTP espera la respuesta
        } catch (WebClientResponseException ex) {
            log.error("[AI Proxy] FastAPI respondió con error {}: {}",
                    ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new AiServiceException(
                    "FastAPI HTTP " + ex.getStatusCode() + ": " + ex.getResponseBodyAsString());
        } catch (Exception ex) {
            log.error("[AI Proxy] Error de conexión con FastAPI: {}", ex.getMessage());
            throw new AiServiceException("No se pudo conectar con el microservicio IA: " + ex.getMessage());
        }
    }

    // -------------------------------------------------------------------------
    // Métodos privados de soporte
    // -------------------------------------------------------------------------

    /**
     * Extrae la lista de departamentos de los nodos Swimlane de la política.
     * Solo los Swimlanes tienen departmentName — los nodos Action/Decision no.
     */
    private List<DepartmentDto> extractSwimlaneDepartments(Policy policy) {
        if (policy.getNodes() == null || policy.getNodes().isEmpty()) {
            return List.of();
        }

        return policy.getNodes().stream()
                .filter(node -> NodeType.SWIMLANE.equals(node.getType()))
                .map(node -> DepartmentDto.builder()
                        .nodeId(node.getId())
                        .departmentName(node.getDepartmentName())
                        .build())
                .toList();
    }

    /**
     * Serializa los nodes y edges de la política como snapshot JSON.
     * En caso de error de serialización, retorna un JSON vacío para no bloquear el flujo.
     */
    private String serializeDiagramToJson(Policy policy) {
        try {
            return objectMapper.writeValueAsString(new DiagramSnapshot(
                    policy.getNodes(), policy.getEdges()));
        } catch (JsonProcessingException ex) {
            log.warn("[AI Proxy] No se pudo serializar el diagrama: {}", ex.getMessage());
            return "{\"nodes\":[],\"edges\":[]}";
        }
    }

    /**
     * Clase interna para serialización — proyección plana del grafo.
     * CLAUDE.md §3: las clases de valor simples pueden usar @lombok.Value.
     */
    @lombok.Value
    private static class DiagramSnapshot {
        java.util.List<com.software.bpm_backend.policy.domain.model.Node> nodes;
        java.util.List<com.software.bpm_backend.policy.domain.model.Edge> edges;
    }
}
