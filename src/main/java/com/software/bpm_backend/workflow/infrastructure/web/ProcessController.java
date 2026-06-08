package com.software.bpm_backend.workflow.infrastructure.web;

import com.software.bpm_backend.workflow.application.dto.ProcessStatusResponse;
import com.software.bpm_backend.workflow.application.usecase.GetProcessStatusUseCase;
import com.software.bpm_backend.workflow.application.usecase.TramiteService;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Controller para consulta de estado de trámites (BE-25/26).
 *
 * GET  /api/v1/processes/{id}/status — Estado del trámite con historial de nodos.
 * POST /api/v1/processes             — Iniciar un nuevo trámite (BE-20).
 *
 * ARCHITECTURE §Épica 3 — CU-08:
 * - Funcionarios y admins pueden ver cualquier trámite.
 * - Clientes solo pueden ver sus propios trámites (ownership por clientId/startedBy).
 */
@RestController
@RequestMapping("/api/v1/processes")
@RequiredArgsConstructor
public class ProcessController {

    private final GetProcessStatusUseCase getProcessStatusUseCase;
    private final TramiteService tramiteService;

    /**
     * Retorna el estado del trámite con historial de nodos (BE-25).
     * El cliente solo puede ver su propio trámite (BE-26).
     *
     * @param processInstanceId ID del trámite
     * @param userDetails       Principal del JWT para validar ownership
     */
    @GetMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'FUNCIONARIO', 'CLIENTE')")
    public ResponseEntity<ProcessStatusResponse> getProcessStatus(
            @PathVariable("id") String processInstanceId,
            @AuthenticationPrincipal UserDetails userDetails) {

        // BE-26: Si tiene ROLE_ADMIN o ROLE_FUNCIONARIO → acceso total. ROLE_CLIENTE → solo el suyo.
        boolean isAdminOrFuncionario = userDetails.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())
                        || "ROLE_FUNCIONARIO".equals(a.getAuthority()));

        ProcessStatusResponse response = getProcessStatusUseCase.execute(
                processInstanceId, userDetails.getUsername(), isAdminOrFuncionario);

        return ResponseEntity.ok(response);
    }

    /**
     * Inicia un nuevo trámite (BE-20).
     * El campo clientId se completa con el email del iniciador cuando el rol es CLIENTE.
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FUNCIONARIO', 'CLIENTE')")
    public ResponseEntity<ProcessInstance> startProcess(
            @Valid @RequestBody StartProcessRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {

        String startedBy = userDetails.getUsername();

        // Si el iniciador es un cliente, su email se asigna como clientId para ownership
        boolean isClient = userDetails.getAuthorities().stream()
                .anyMatch(a -> "ROLE_CLIENTE".equals(a.getAuthority()));
        String clientId = isClient ? startedBy : request.getClientId();

        ProcessInstance instance = tramiteService.initProcess(
                request.getPolicyId(),
                request.getClientName() != null ? request.getClientName() : startedBy,
                request.getClientData(),
                startedBy,
                clientId
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(instance);
    }

    // -------------------------------------------------------------------------
    // DTOs internos
    // -------------------------------------------------------------------------

    @Data
    public static class StartProcessRequest {
        @NotBlank
        private String policyId;

        private String clientName;

        /** Email del cliente registrado en el sistema (para ownership BE-26). Opcional. */
        private String clientId;

        private Map<String, Object> clientData;
    }
}
