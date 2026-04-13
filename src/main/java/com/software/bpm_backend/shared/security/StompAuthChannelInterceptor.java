package com.software.bpm_backend.shared.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;

/**
 * Interceptor STOMP que protege las conexiones WebSocket a nivel de mensaje.
 *
 * ARCHITECTURE §2.4 — El JWT se valida en el handshake/interceptor.
 * Si el token es inválido, la conexión se rechaza antes de que el cliente
 * pueda suscribirse a cualquier canal.
 *
 * Reglas implementadas:
 * 1. CONNECT: el header STOMP "Authorization" debe contener un JWT válido.
 *    Si no → lanza IllegalArgumentException → conexión rechazada.
 * 2. SUBSCRIBE a /topic/tickets/{departmentName}: el claim "departmentName"
 *    del JWT debe coincidir exactamente con el {departmentName} del canal.
 *    Un funcionario de Medición NO puede suscribirse a /topic/tickets/Comercial.
 * 3. SUBSCRIBE a /topic/diagram/{policyId}: solo ROLE_ADMIN puede suscribirse.
 *
 * AGENTS.md §2.1: inyección por constructor con @RequiredArgsConstructor.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StompAuthChannelInterceptor implements ChannelInterceptor, Ordered {

    private static final String TICKETS_PREFIX = "/topic/tickets/";
    private static final String DIAGRAM_PREFIX = "/topic/diagram/";
    private static final String APP_DIAGRAM_PREFIX = "/app/diagram/";
    private static final String SESSION_DEPARTMENT_KEY = "departmentName";
    private static final String AUTHORIZATION_HEADER = "Authorization";

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 99;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();

        if (StompCommand.CONNECT.equals(command)) {
            handleConnect(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            handleSubscribe(accessor);
        } else if (StompCommand.SEND.equals(command)) {
            handleSend(accessor);
        }

        return message;
    }

    // -------------------------------------------------------------------------
    // CONNECT — Validar JWT y cargar el principal en el contexto STOMP
    // -------------------------------------------------------------------------

    private void handleConnect(StompHeaderAccessor accessor) {
        UsernamePasswordAuthenticationToken authentication = resolveAuthentication(accessor, true);
        accessor.setUser(authentication);
        log.debug("[STOMP CONNECT] Conexión aceptada para '{}'.", authentication.getName());
    }

    // -------------------------------------------------------------------------
    // SUBSCRIBE — Validar permisos sobre el canal solicitado
    // -------------------------------------------------------------------------

    private void handleSubscribe(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();

        if (destination == null) {
            return;
        }

        UsernamePasswordAuthenticationToken auth = resolveAuthentication(accessor, false);
        accessor.setUser(auth);

        // Regla 1: /topic/tickets/{departmentName}
        // El claim departmentName del JWT debe coincidir con el canal solicitado.
        if (destination.startsWith(TICKETS_PREFIX)) {
            validateTicketSubscription(accessor, auth, destination);
        }

        // Regla 2: /topic/diagram/{policyId}
        // Solo ROLE_ADMIN puede suscribirse.
        if (destination.startsWith(DIAGRAM_PREFIX)) {
            validateDiagramSubscription(auth, destination);
        }
    }

    private void handleSend(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null) {
            return;
        }

        UsernamePasswordAuthenticationToken auth = resolveAuthentication(accessor, false);
        accessor.setUser(auth);

        // Publicar cambios de diagrama requiere ROLE_ADMIN.
        if (destination.startsWith(APP_DIAGRAM_PREFIX)) {
            validateDiagramSubscription(auth, destination);
        }
    }

    private UsernamePasswordAuthenticationToken resolveAuthentication(
            StompHeaderAccessor accessor,
            boolean connectPhase) {

        if (accessor.getUser() instanceof UsernamePasswordAuthenticationToken existing) {
            return existing;
        }

        String authHeader = accessor.getFirstNativeHeader(AUTHORIZATION_HEADER);

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            String phase = connectPhase ? "CONNECT" : "MESSAGE";
            log.warn("[STOMP {}] Rechazado — header Authorization ausente.", phase);
            throw new IllegalArgumentException(
                    "WebSocket: header Authorization requerido con JWT válido.");
        }

        String token = authHeader.substring(7);

        try {
            String subject = jwtService.extractSubject(token);

            if (jwtService.isTokenExpired(token)) {
                throw new IllegalArgumentException("WebSocket: JWT expirado.");
            }

            UserDetails userDetails = userDetailsService.loadUserByUsername(subject);

            String departmentName = jwtService.extractClaim(
                    token, claims -> claims.get(SESSION_DEPARTMENT_KEY, String.class));
            if (accessor.getSessionAttributes() != null && departmentName != null) {
                accessor.getSessionAttributes().put(SESSION_DEPARTMENT_KEY, departmentName);
            }

            return new UsernamePasswordAuthenticationToken(
                    userDetails, null, userDetails.getAuthorities());

        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("WebSocket: JWT inválido — " + ex.getMessage());
        }
    }

    private void validateTicketSubscription(StompHeaderAccessor accessor,
                                            UsernamePasswordAuthenticationToken auth,
                                            String destination) {
        String requestedDept = destination.substring(TICKETS_PREFIX.length());

        String claimDept = null;
        if (accessor.getSessionAttributes() != null) {
            Object deptObj = accessor.getSessionAttributes().get(SESSION_DEPARTMENT_KEY);
            if (deptObj != null) {
                claimDept = String.valueOf(deptObj);
            }
        }

        // Admins pueden suscribirse a cualquier canal de tickets (para monitoreo)
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        if (isAdmin) {
            log.debug("[STOMP SUBSCRIBE] Admin suscrito al canal tickets: {}", destination);
            return;
        }

        if (!requestedDept.equals(claimDept)) {
            log.warn("[STOMP SUBSCRIBE] Suscripción rechazada — funcionario '{}' " +
                            "intentó suscribirse a '{}' pero su dto es '{}'.",
                    auth.getName(), destination, claimDept);
            throw new IllegalArgumentException(
                    "WebSocket: no tienes permiso para suscribirte al canal " + destination);
        }

        log.debug("[STOMP SUBSCRIBE] Suscripción aceptada: {} → {}", auth.getName(), destination);
    }

    private void validateDiagramSubscription(UsernamePasswordAuthenticationToken auth,
                                             String destination) {
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(grantedAuthority ->
                        grantedAuthority.getAuthority().equals("ROLE_ADMIN"));

        if (!isAdmin) {
            log.warn("[STOMP SUBSCRIBE] Suscripción rechazada a canal de diagrama — '{}' no es ADMIN.",
                    auth.getName());
            throw new IllegalArgumentException(
                    "WebSocket: solo ROLE_ADMIN puede suscribirse al canal " + destination);
        }

        log.debug("[STOMP SUBSCRIBE] Admin suscrito al canal diagrama: {}", destination);
    }
}
