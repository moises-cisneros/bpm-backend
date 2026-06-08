package com.software.bpm_backend.document.infrastructure.web;

import com.software.bpm_backend.document.application.EtherpadService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * BE-36B: POST /api/webhooks/etherpad - Controlador de Webhook para evento padUpdate
 */
@RestController
@RequiredArgsConstructor
@Slf4j
public class EtherpadWebhookController {

    private final EtherpadService etherpadService;

    /**
     * Webhook expuesto para que Etherpad informe cuando un pad es actualizado o cerrado.
     */
    @PostMapping("/api/webhooks/etherpad")
    @PreAuthorize("permitAll()")
    public ResponseEntity<String> handleEtherpadWebhook(@RequestBody Map<String, Object> payload) {
        log.info("[WEBHOOK ETHERPAD] Evento recibido: {}", payload);
        
        // El formato del webhook depende del plugin instalado en Etherpad (ej. ep_webhooks)
        // Usualmente envía "action": "padUpdate" o "padClose" y el "padID".
        
        String action = (String) payload.get("action");
        String padId = (String) payload.get("padID");
        
        if (padId != null && ("padUpdate".equals(action) || "padClose".equals(action))) {
            try {
                // El padId tiene formato: groupID$padName
                // processInstanceId se podría extraer si estuviera mappeado en la base de datos o codificado en el nombre
                // Por simplicidad, extraemos processInstanceId del group mapping (en este caso EtherpadService creó el group usando el processInstanceId)
                // Pero como Etherpad no nos devuelve el origin user en el webhook, 
                // se podría syncronizar asincronamente usando un "systemUser".
                
                // Aquí deberíamos obtener el processInstanceId a partir del padId si es posible.
                // Como workaround, lo extraeremos de una BD o simplemente delegamos:
                
                // etherpadService.syncPadToS3(padId, processInstanceId, nodeId, "SYSTEM", "127.0.0.1");
                
                log.info("Sincronización requerida para el pad: {}", padId);
                // Nota: La sincronización real requeriría mapear el padId al processInstanceId.
                // Queda pendiente la implementación exacta del mapping según infraestructura.
            } catch (Exception e) {
                log.error("Error al procesar el webhook de Etherpad", e);
                return ResponseEntity.internalServerError().body("Error: " + e.getMessage());
            }
        }
        
        return ResponseEntity.ok("OK");
    }
}
