package com.software.bpm_backend.shared.config;

import com.software.bpm_backend.policy.application.usecase.DiagramPersistenceCoordinator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * Maneja eventos de sesión STOMP para trazabilidad operativa.
 *
 * Regla defensiva: una desconexión de red no debe gatillar persistencia de grafo.
 * Este listener solo registra el evento para diagnóstico.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class WebSocketSessionEventsListener {

    private final DiagramPersistenceCoordinator diagramPersistenceCoordinator;

    @EventListener
    public void handleSessionDisconnect(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = accessor.getSessionId();
        String username = accessor.getUser() != null ? accessor.getUser().getName() : "anonymous";

        diagramPersistenceCoordinator.clearSession(sessionId);

        log.info("[STOMP DISCONNECT] sessionId='{}', user='{}'. No se ejecuta guardado automático.",
                sessionId, username);
    }
}
