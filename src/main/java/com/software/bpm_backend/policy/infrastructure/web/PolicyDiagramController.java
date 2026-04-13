package com.software.bpm_backend.policy.infrastructure.web;

import com.software.bpm_backend.policy.application.dto.DiagramSnapshotResponse;
import com.software.bpm_backend.policy.application.dto.DiagramUpdateRequest;
import com.software.bpm_backend.policy.domain.exception.PolicyNotEditableException;
import com.software.bpm_backend.policy.domain.exception.PolicyNotFoundException;
import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.domain.model.PolicyStatus;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.List;

/**
 * Controller STOMP para la edición colaborativa del diagrama.
 *
 * ARCHITECTURE §2.2 — Canal /topic/diagram/{policyId}:
 * - Receptor del mensaje: /app/diagram/{policyId}/update
 * - Broadcast a: /topic/diagram/{policyId}
 * - Restricción: solo ROLE_ADMIN puede publicar.
 * - Si la política está PUBLISHED → rechazar con PolicyNotEditableException.
 *
 * CLAUDE.md §1: vive en policy/infrastructure/web/ (no en shared/).
 * AGENTS.md §2.1: inyección por constructor con @RequiredArgsConstructor.
 */
@Controller
@RequiredArgsConstructor
@Slf4j
public class PolicyDiagramController {

    private final PolicyRepository policyRepository;
    private final SimpMessagingTemplate messagingTemplate;

    /**
     * Recibe una actualización del grafo de un admin y la difunde a todos los suscriptores.
     *
     * Validaciones:
     * 1. @PreAuthorize garantiza que solo ROLE_ADMIN puede publicar.
     * 2. La política debe existir y estar en estado DRAFT (no PUBLISHED).
     * 3. El emisor debe ser admin — la validación de hostAdminId queda para
     *    una siguiente iteración si se requiere restricción más granular.
     *
     * @param policyId  ID de la política (variable de ruta STOMP)
     * @param request   Payload con nodes + edges (snapshot completo)
     * @param principal Principal STOMP (usuario autenticado)
     */
    @MessageMapping("/diagram/{policyId}/update")
    @PreAuthorize("hasRole('ADMIN')")
    public void updateDiagram(
            @DestinationVariable String policyId,
            @Payload DiagramUpdateRequest request,
            Principal principal) {

        // 1. Verificar que la política existe
        Policy policy = policyRepository.findById(policyId)
                .orElseThrow(() -> new PolicyNotFoundException(policyId));

        // 2. Verificar que la política está en DRAFT — PUBLISHED es inmutable
        if (PolicyStatus.PUBLISHED.equals(policy.getStatus())) {
            log.warn("[STOMP DIAGRAM] Admin '{}' intentó editar política PUBLISHED '{}'.",
                    principal.getName(), policyId);
            throw new PolicyNotEditableException(policyId);
        }

        // Escudo anti-sobreescritura: bloquear payload vacío accidental salvo clear-all explícito.
        boolean incomingEmpty = isNullOrEmpty(request.getNodes()) && isNullOrEmpty(request.getEdges());
        boolean persistedHasGraph = !isNullOrEmpty(policy.getNodes()) || !isNullOrEmpty(policy.getEdges());
        boolean clearAllRequested = Boolean.TRUE.equals(request.getIsClearAll());
        if (incomingEmpty && persistedHasGraph && !clearAllRequested) {
            log.warn("Warning: Intentando sobreescribir un grafo existente con un payload vacío. " +
                    "Actualización rechazada. policyId='{}', actor='{}'",
                    policyId, principal.getName());
            return;
        }

        // 3. Persistir el grafo actualizado en MongoDB
        policy.setNodes(request.getNodes());
        policy.setEdges(request.getEdges());
        policyRepository.save(policy);

        log.info("[STOMP DIAGRAM] Grafo de política '{}' actualizado por '{}'.",
                policyId, principal.getName());

        // 4. Broadcast a todos los admins suscritos al canal del diagrama
        DiagramSnapshotResponse snapshot = DiagramSnapshotResponse.builder()
                .policyId(policyId)
                .nodes(policy.getNodes())
                .edges(policy.getEdges())
                .build();

        messagingTemplate.convertAndSend("/topic/diagram/" + policyId, snapshot);
    }

        private boolean isNullOrEmpty(List<?> value) {
                return value == null || value.isEmpty();
        }
}
