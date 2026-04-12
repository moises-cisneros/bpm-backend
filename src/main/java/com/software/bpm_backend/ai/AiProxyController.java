package com.software.bpm_backend.ai;

import com.software.bpm_backend.ai.dto.AiDiagramCommandRequest;
import com.software.bpm_backend.ai.dto.DiagramCommandResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API Gateway interno para el microservicio de Inteligencia Artificial (FastAPI).
 *
 * ARCHITECTURE §5.1 — Es el ÚNICO punto de entrada del frontend para interactuar
 * con la IA. Angular y Flutter nunca conocen la URL de FastAPI.
 *
 * Cadena de seguridad (tres capas):
 *   Capa 1 — JWT válido:   JwtAuthenticationFilter (antes de este controller)
 *   Capa 2 — Rol ADMIN:    @PreAuthorize("hasRole('ADMIN')")
 *   Capa 3 — hostAdminId:  AiProxyService.generateDiagramCommand()
 *
 * AGENTS.md §2.1: inyección por constructor con @RequiredArgsConstructor.
 * CLAUDE.md §4: recibe y retorna DTOs — nunca expone documentos @Document.
 */
@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiProxyController {

    private final AiProxyService aiProxyService;

    /**
     * Genera un comando de modificación del diagrama usando IA.
     *
     * El cliente envía solo {prompt, policyId}.
     * El backend enriquece el request con {currentDiagramJson, availableDepartments}
     * extraídos de MongoDB antes de delegarlo a FastAPI.
     *
     * El `callerEmail` se extrae del SecurityContext (JWT) — no del body del request.
     * Esto garantiza que el frontend no puede suplantar a otro admin como caller.
     *
     * @param request     DTO del frontend: prompt + policyId
     * @param userDetails Principal extraído del SecurityContext por Spring Security
     * @return DiagramCommandResponse con commands[] y explanation de la IA
     */
    @PostMapping("/diagram/command")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DiagramCommandResponse> generateDiagramCommand(
            @Valid @RequestBody AiDiagramCommandRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {

        String callerEmail = userDetails.getUsername();

        DiagramCommandResponse response =
                aiProxyService.generateDiagramCommand(request, callerEmail);

        return ResponseEntity.ok(response);
    }
}
