package com.software.bpm_backend.shared.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;

import java.util.List;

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
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String TICKETS_PREFIX = "/topic/tickets/";
    private static final String DIAGRAM_PREFIX = "/topic/diagram/";

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;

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
        }

        return message;
    }

    // -------------------------------------------------------------------------
    // CONNECT — Validar JWT y cargar el principal en el contexto STOMP
    // -------------------------------------------------------------------------

    private void handleConnect(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            log.warn("[STOMP CONNECT] Conexión rechazada — header Authorization ausente.");
            throw new IllegalArgumentException(
                    "WebSocket: header Authorization requerido con JWT válido.");
        }

        String token = authHeader.substring(7);

        try {
            String subject = jwtService.extractSubject(token);

            if (jwtService.isTokenExpired(token)) {
                log.warn("[STOMP CONNECT] Conexión rechazada — JWT expirado para '{}'.", subject);
                throw new IllegalArgumentException("WebSocket: JWT expirado.");
            }

            UserDetails userDetails = userDetailsService.loadUserByUsername(subject);

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            userDetails, null, userDetails.getAuthorities());

            // Registrar el principal en la sesión STOMP para reusar en SUBSCRIBE
            accessor.setUser(authentication);
            SecurityContextHolder.getContext().setAuthentication(authentication);

            log.debug("[STOMP CONNECT] Conexión aceptada para '{}'.", subject);

        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("[STOMP CONNECT] Conexión rechazada — JWT inválido: {}", ex.getMessage());
            throw new IllegalArgumentException("WebSocket: JWT inválido — " + ex.getMessage());
        }
    }

    // -------------------------------------------------------------------------
    // SUBSCRIBE — Validar permisos sobre el canal solicitado
    // -------------------------------------------------------------------------

    private void handleSubscribe(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();

        if (destination == null) {
            return;
        }

        UsernamePasswordAuthenticationToken auth =
                (UsernamePasswordAuthenticationToken) accessor.getUser();

        if (auth == null) {
            log.warn("[STOMP SUBSCRIBE] Suscripción rechazada — sin principal en sesión: {}",
                    destination);
            throw new IllegalArgumentException(
                    "WebSocket: autenticación requerida para suscribirse a " + destination);
        }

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

    private void validateTicketSubscription(StompHeaderAccessor accessor,
                                            UsernamePasswordAuthenticationToken auth,
                                            String destination) {
        String requestedDept = destination.substring(TICKETS_PREFIX.length());

        // Extraer el claim departmentName del JWT que está en la sesión STOMP
        // Recuperamos el token del header nativo original (guardado en CONNECT)
        String authHeader = accessor.getFirstNativeHeader("Authorization");
        String claimDept = null;

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            try {
                claimDept = jwtService.extractClaim(
                        token, claims -> claims.get("departmentName", String.class));
            } catch (Exception ex) {
                log.warn("[STOMP SUBSCRIBE] No se pudo extraer departmentName del JWT.");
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
