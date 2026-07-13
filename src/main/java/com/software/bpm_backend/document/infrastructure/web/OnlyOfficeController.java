package com.software.bpm_backend.document.infrastructure.web;

import com.software.bpm_backend.document.application.OnlyOfficeService;
import com.software.bpm_backend.policy.domain.model.DocumentPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

@RestController
@RequestMapping("/api/onlyoffice")
@RequiredArgsConstructor
public class OnlyOfficeController {

    private final OnlyOfficeService onlyOfficeService;

    /** BE-16: Endpoint GET /api/onlyoffice/config firmado con JWT */
    @GetMapping("/config")
    @PreAuthorize("hasAnyRole('ADMIN', 'FUNCIONARIO')")
    public ResponseEntity<Map<String, Object>> getConfig(
            @RequestParam String documentId,
            @RequestParam String processInstanceId,
            @RequestParam String permission,
            @RequestParam(required = false) String nodeId,
            HttpServletRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {

        DocumentPermission docPermission = DocumentPermission.valueOf(permission);
        String ipAddress = request.getRemoteAddr();
        Map<String, Object> config = onlyOfficeService.generateEditorConfig(
                documentId, userDetails.getUsername(), processInstanceId, docPermission, nodeId, ipAddress);
        return ResponseEntity.ok(config);
    }
}
