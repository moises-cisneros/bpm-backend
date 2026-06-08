package com.software.bpm_backend.document.infrastructure.web;

import com.software.bpm_backend.document.application.AuditLogService;
import com.software.bpm_backend.document.application.DocumentService;
import com.software.bpm_backend.document.domain.model.AuditAction;
import com.software.bpm_backend.document.domain.model.DocumentAuditLog;
import com.software.bpm_backend.document.domain.model.DocumentRecord;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Controller de gestión documental (BE-28/29/30/36).
 *
 * POST   /api/v1/documents/upload          — Subir documento a S3 (BE-28)
 * GET    /api/v1/documents/{id}/download   — URL firmada S3 (BE-29/30)
 * GET    /api/v1/documents/tramite/{pid}   — Listar documentos de un trámite
 * GET    /api/v1/audit-logs               — Consultar audit logs (BE-36, solo ADMIN)
 */
@RestController
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;
    private final AuditLogService auditLogService;
    private final com.software.bpm_backend.document.application.EtherpadService etherpadService;

    /**
     * Sube un documento a S3 y registra metadata + audit log (BE-28/32).
     *
     * @param file              Archivo multipart
     * @param processInstanceId ID del trámite
     * @param nodeId            ID del nodo activo del funcionario
     * @param userDetails       Principal del JWT
     * @param request           Request HTTP para extraer IP de origen
     */
    @PostMapping(value = "/api/v1/documents/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('FUNCIONARIO', 'ADMIN')")
    public ResponseEntity<DocumentRecord> uploadDocument(
            @RequestParam("file") MultipartFile file,
            @RequestParam("processInstanceId") String processInstanceId,
            @RequestParam("nodeId") String nodeId,
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest request) throws IOException {

        String userId = userDetails.getUsername();
        String ipOrigin = extractIp(request);

        DocumentRecord record = documentService.uploadDocument(
                file, processInstanceId, nodeId, userId, ipOrigin);

        return ResponseEntity.status(HttpStatus.CREATED).body(record);
    }

    /**
     * Genera y retorna una URL pre-firmada S3 con TTL de 15 minutos (BE-29/30).
     *
     * @param documentId   ID del documento
     * @param nodeId       ID del nodo activo (para verificar permiso)
     * @param userDetails  Principal del JWT
     * @param request      Request HTTP para IP de origen
     */
    @GetMapping("/api/v1/documents/{documentId}/download")
    @PreAuthorize("hasAnyRole('FUNCIONARIO', 'ADMIN')")
    public ResponseEntity<Map<String, String>> downloadDocument(
            @PathVariable String documentId,
            @RequestParam(required = false) String nodeId,
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest request) {

        String userId = userDetails.getUsername();
        String ipOrigin = extractIp(request);
        String effectiveNodeId = nodeId != null ? nodeId : "";

        String signedUrl = documentService.generatePresignedUrl(
                documentId, userId, effectiveNodeId, ipOrigin);

        return ResponseEntity.ok(Map.of("signedUrl", signedUrl));
    }

    /**
     * Lista todos los documentos de un trámite.
     */
    @GetMapping("/api/v1/documents/tramite/{processInstanceId}")
    @PreAuthorize("hasAnyRole('FUNCIONARIO', 'ADMIN')")
    public ResponseEntity<List<DocumentRecord>> listByTramite(
            @PathVariable String processInstanceId) {

        List<DocumentRecord> records = documentService.listByProcessInstance(processInstanceId);
        return ResponseEntity.ok(records);
    }

    /**
     * Consulta audit logs con filtros opcionales (BE-36).
     * Solo accesible por ADMINISTRADOR.
     *
     * @param documentId  Filtrar por documento (opcional)
     * @param userId      Filtrar por usuario (opcional)
     * @param action      Filtrar por acción (VIEW, UPLOAD, MODIFY, DELETE) (opcional)
     * @param from        Inicio del rango temporal ISO-8601 (opcional)
     * @param to          Fin del rango temporal ISO-8601 (opcional)
     */
    @GetMapping("/api/v1/audit-logs")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<DocumentAuditLog>> getAuditLogs(
            @RequestParam(required = false) String documentId,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {

        AuditAction auditAction = null;
        if (action != null && !action.isBlank()) {
            try {
                auditAction = AuditAction.valueOf(action.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Acción de auditoría inválida: " + action
                        + ". Valores válidos: VIEW, UPLOAD, MODIFY, DELETE");
            }
        }

        List<DocumentAuditLog> logs = auditLogService.query(documentId, userId, auditAction, from, to);
        return ResponseEntity.ok(logs);
    }

    /**
     * Crea una sesión colaborativa en Etherpad (BE-36A).
     */
    @PostMapping("/api/v1/documents/etherpad/session")
    @PreAuthorize("hasAnyRole('FUNCIONARIO', 'ADMIN')")
    public ResponseEntity<Map<String, String>> createCollaborativeSession(
            @RequestParam String processInstanceId,
            @AuthenticationPrincipal UserDetails userDetails) {
        
        String userId = userDetails.getUsername();
        // Normalmente tendríamos el nombre completo del usuario, pero usaremos el userId por simplicidad
        Map<String, String> sessionData = etherpadService.createCollaborativeSession(processInstanceId, userId, userId);
        
        return ResponseEntity.ok(sessionData);
    }

    private String extractIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
