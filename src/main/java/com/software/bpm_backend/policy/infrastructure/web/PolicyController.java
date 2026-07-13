package com.software.bpm_backend.policy.infrastructure.web;

import com.software.bpm_backend.policy.application.dto.CreatePolicyRequest;
import com.software.bpm_backend.policy.application.dto.PolicyDetailResponse;
import com.software.bpm_backend.policy.application.dto.PolicyPublishRequest;
import com.software.bpm_backend.policy.application.dto.PolicyPublishResponse;
import com.software.bpm_backend.policy.application.dto.PolicySummaryResponse;
import com.software.bpm_backend.policy.application.dto.UpdatePolicyMetadataRequest;
import com.software.bpm_backend.policy.application.usecase.NodeFormSchemaService;
import com.software.bpm_backend.policy.application.usecase.PolicyManagementService;
import com.software.bpm_backend.policy.domain.model.FormFieldSchema;
import com.software.bpm_backend.policy.domain.model.Policy;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controller de gestión de políticas (BE-01/02/03/04/06/07/16/17).
 *
 * Matriz de roles:
 * - ADMIN: CRUD completo, publicar, actualizar formSchema.
 * - FUNCIONARIO: lectura de políticas publicadas (para ver el flujo de sus tareas).
 * - CLIENTE: sin acceso (políticas son documentos internos del sistema).
 */
@RestController
@RequestMapping("/api/v1/policies")
@RequiredArgsConstructor
public class PolicyController {

    private final PolicyManagementService policyManagementService;
    private final NodeFormSchemaService nodeFormSchemaService;

    /** Lista políticas filtradas por estado. FUNCIONARIO puede ver PUBLISHED para seguimiento. */
    @PreAuthorize("hasAnyRole('ADMIN', 'FUNCIONARIO')")
    @GetMapping
    public ResponseEntity<List<PolicySummaryResponse>> listPolicies(
            @RequestParam(required = false) String status) {

        List<PolicySummaryResponse> response = policyManagementService.listPolicies(status);
        return ResponseEntity.ok(response);
    }

    /** Lista políticas en borrador. Solo ADMIN puede ver borradores. */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/drafts")
    public ResponseEntity<List<PolicySummaryResponse>> listDraftPolicies() {
        List<PolicySummaryResponse> response = policyManagementService.listDraftPolicies();
        return ResponseEntity.ok(response);
    }

    /** Lista políticas compartidas con el usuario autenticado (colaborador). Solo ADMIN. */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/shared")
    public ResponseEntity<List<PolicySummaryResponse>> listSharedPolicies(
            @AuthenticationPrincipal UserDetails userDetails) {
        // En un caso real, el username suele ser el email y para buscar por ID se usaría un servicio
        // Asumiremos que el frontend / jwt usan el ID o email y coinciden con la creación.
        // Dado que se asocia por ID o email en DatabaseSeeder, pasamos username.
        List<PolicySummaryResponse> response = policyManagementService.listSharedPolicies(userDetails.getUsername());
        return ResponseEntity.ok(response);
    }

    /** Lista políticas creadas por el usuario autenticado. Solo ADMIN. */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/me")
    public ResponseEntity<List<PolicySummaryResponse>> listMyPolicies(
            @AuthenticationPrincipal UserDetails userDetails) {
        List<PolicySummaryResponse> response = policyManagementService.listMyPolicies(userDetails.getUsername());
        return ResponseEntity.ok(response);
    }

    /** Detalle de un borrador. Solo ADMIN. */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/drafts/{id}")
    public ResponseEntity<PolicyDetailResponse> getDraftPolicyById(@PathVariable String id) {
        PolicyDetailResponse response = policyManagementService.getDraftPolicyById(id);
        return ResponseEntity.ok(response);
    }

    /** Detalle de una política por ID. FUNCIONARIO puede ver publicadas. */
    @PreAuthorize("hasAnyRole('ADMIN', 'FUNCIONARIO')")
    @GetMapping("/{id}")
    public ResponseEntity<PolicyDetailResponse> getPolicyById(@PathVariable String id) {
        PolicyDetailResponse response = policyManagementService.getPolicyById(id);
        return ResponseEntity.ok(response);
    }

    /** Crea un nuevo borrador de política. Solo ADMIN. */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ResponseEntity<PolicySummaryResponse> createPolicy(
            @Valid @RequestBody CreatePolicyRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {

        PolicySummaryResponse response = policyManagementService.createDraftPolicy(request, userDetails.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /** Actualiza metadata de una política DRAFT. Solo ADMIN. */
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}/metadata")
    public ResponseEntity<PolicySummaryResponse> updateMetadata(
            @PathVariable String id,
            @Valid @RequestBody UpdatePolicyMetadataRequest request) {

        PolicySummaryResponse response = policyManagementService.updateMetadata(id, request);
        return ResponseEntity.ok(response);
    }

    /** Elimina un borrador de política (solo DRAFT, no PUBLISHED). Solo ADMIN. */
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletePolicy(@PathVariable String id) {
        policyManagementService.deleteDraftPolicy(id);
        return ResponseEntity.noContent().build();
    }

    /** Publica una política DRAFT → PUBLISHED (inmutable desde ese momento). Solo ADMIN. */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/publish")
    public ResponseEntity<PolicyPublishResponse> publishPolicy(
            @PathVariable String id,
            @Valid @RequestBody PolicyPublishRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        PolicyPublishResponse response = policyManagementService.publishPolicy(id, request, userDetails.getUsername());
        return ResponseEntity.ok(response);
    }

    /** Clona una política publicada a un nuevo borrador (V2). Solo ADMIN. */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/clone")
    public ResponseEntity<PolicySummaryResponse> clonePolicy(
            @PathVariable String id,
            @AuthenticationPrincipal UserDetails userDetails) {
        PolicySummaryResponse response = policyManagementService.clonePolicy(id, userDetails.getUsername());
        return ResponseEntity.ok(response);
    }

    /** Añade o elimina colaboradores (administradores) a una política DRAFT. Solo ADMIN. */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/collaborators")
    public ResponseEntity<Void> manageCollaborators(
            @PathVariable String id,
            @RequestBody java.util.Map<String, List<String>> payload) {
        List<String> add = payload.get("add");
        List<String> remove = payload.get("remove");
        policyManagementService.manageCollaborators(id, add, remove);
        return ResponseEntity.ok().build();
    }

    /**
     * Actualiza el formSchema de un nodo ACTION en una política DRAFT (BE-16/17).
     * PATCH /api/v1/policies/{id}/nodes/{nodeId}/form — Solo ADMIN.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/{id}/nodes/{nodeId}/form")
    public ResponseEntity<Policy> updateNodeFormSchema(
            @PathVariable String id,
            @PathVariable String nodeId,
            @RequestBody List<FormFieldSchema> formSchema) {
        Policy updated = nodeFormSchemaService.updateNodeFormSchema(id, nodeId, formSchema);
        return ResponseEntity.ok(updated);
    }
}
