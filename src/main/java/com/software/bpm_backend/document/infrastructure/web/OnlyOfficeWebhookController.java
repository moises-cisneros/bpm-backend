package com.software.bpm_backend.document.infrastructure.web;

import com.software.bpm_backend.document.application.OnlyOfficeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/webhooks/onlyoffice")
@RequiredArgsConstructor
public class OnlyOfficeWebhookController {

    private final OnlyOfficeService onlyOfficeService;

    /** BE-17: Controlador del Callback de OnlyOffice (Async S3 Overwrite) */
    @PostMapping
    @PreAuthorize("permitAll()")
    public ResponseEntity<Map<String, Object>> handleCallback(
            @RequestParam String docId,
            @RequestBody Map<String, Object> payload) {
        
        // El documento se procesa asíncronamente para retornar rápido el {"error": 0} al editor
        onlyOfficeService.processCallback(docId, payload);
        
        return ResponseEntity.ok(Map.of("error", 0));
    }
}
