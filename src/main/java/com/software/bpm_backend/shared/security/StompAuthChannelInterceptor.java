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
 * 2. SUBSCRIBE a /topic/tickets/{departmentId}: el claim "departmentId"
 *    del JWT debe coincidir exactamente con el {departmentId} del canal.
 *    Un funcionario del dept 69dbfaf9... NO puede suscribirse a otro canal.
 * 3. SUBSCRIBE a /topic/diagram/{policyId}: solo ROLE_ADMIN puede suscribirse.
 *
 * FIX: El departmentId ahora se extrae directamente del JWT en cada frame
 * SUBSCRIBE en lugar de depender únicamente de session attributes.
 * Esto resuelve la falla en modo SockJS donde Spring no propaga las session
 * attributes del CONNECT al SUBSCRIBE en la misma sesión HTTP.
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
    private static final String SESSION_DEPARTMENT_KEY = "departmentId";
    private static final String AUTHORIZATION_HEADER = "Authorization";

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;
    private final com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository policyRepository;
    private final com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository userRepository;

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

        // Regla 1: /topic/tickets/{departmentId}
        // El claim departmentId del JWT debe coincidir con el canal solicitado.
        if (destination.startsWith(TICKETS_PREFIX)) {
            validateTicketSubscription(accessor, auth, destination);
        }

        // Regla 2: /topic/diagram/{policyId}
        if (destination.startsWith(DIAGRAM_PREFIX)) {
            validateDiagramSubscription(accessor, auth, destination, DIAGRAM_PREFIX.length());
        }
    }

    private void handleSend(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null) {
            return;
        }

        UsernamePasswordAuthenticationToken auth = resolveAuthentication(accessor, false);
        accessor.setUser(auth);

        // Publicar cambios de diagrama requiere ROLE_ADMIN y estar en allowed_editors.
        if (destination.startsWith(APP_DIAGRAM_PREFIX)) {
            validateDiagramSubscription(accessor, auth, destination, APP_DIAGRAM_PREFIX.length());
        }
    }

    /**
     * Resuelve el principal autenticado a partir del JWT en el frame STOMP actual.
     *
     * Estrategia de resolución (por orden de prioridad):
     * 1. Si el accessor ya tiene un principal resuelto, lo reutiliza (evita re-parsing).
     * 2. Lee el header "Authorization" del frame STOMP actual (presente en CONNECT y SUBSCRIBE).
     * 3. Si no hay header → rechaza la conexión/mensaje.
     *
     * NOTA: No depende de session attributes para resolver el Principal porque en modo
     * SockJS, Spring puede no propagar el mapa de sesión entre frames CONNECT → SUBSCRIBE.
     * El JWT se re-valida en cada frame relevante para garantizar integridad.
     */
    private UsernamePasswordAuthenticationToken resolveAuthentication(
            StompHeaderAccessor accessor,
            boolean connectPhase) {

        // 1. Reutilizar principal ya resuelto si está disponible
        if (accessor.getUser() instanceof UsernamePasswordAuthenticationToken existing) {
            return existing;
        }

        // 2. Extraer JWT del header del frame STOMP actual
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

            // Cachear departmentId y userId en session attributes para uso posterior
            String departmentId = jwtService.extractClaim(
                    token, claims -> claims.get(SESSION_DEPARTMENT_KEY, String.class));
            String userId = jwtService.extractClaim(
                    token, claims -> claims.get("userId", String.class));
            if (accessor.getSessionAttributes() != null) {
                if (departmentId != null) {
                    accessor.getSessionAttributes().put(SESSION_DEPARTMENT_KEY, departmentId);
                }
                if (userId != null) {
                    accessor.getSessionAttributes().put("userId", userId);
                }
            }

            return new UsernamePasswordAuthenticationToken(
                    userDetails, null, userDetails.getAuthorities());

        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("WebSocket: JWT inválido — " + ex.getMessage());
        }
    }

    /**
     * Valida que el funcionario solo se suscriba al canal de su propio departamento.
     *
     * El departmentId se extrae del JWT presente en el frame SUBSCRIBE (fuente primaria).
     * Los session attributes se usan como caché de segundo nivel.
     *
     * Esto resuelve el bug original donde claimDept llegaba como null porque
     * session attributes no se propagaban en modo SockJS (falla B-SockJS-01).
     */
    private void validateTicketSubscription(StompHeaderAccessor accessor,
                                            UsernamePasswordAuthenticationToken auth,
                                            String destination) {
        String requestedDeptId = destination.substring(TICKETS_PREFIX.length());

        // Admins pueden suscribirse a cualquier canal de tickets (para monitoreo)
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        if (isAdmin) {
            log.debug("[STOMP SUBSCRIBE] Admin suscrito al canal tickets: {}", destination);
            return;
        }

        // Fuente primaria: JWT en el header del frame actual (no depende de session)
        String claimDeptId = null;
        String authHeader = accessor.getFirstNativeHeader(AUTHORIZATION_HEADER);
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            try {
                String token = authHeader.substring(7);
                claimDeptId = jwtService.extractClaim(
                        token, claims -> claims.get(SESSION_DEPARTMENT_KEY, String.class));
            } catch (Exception ex) {
                log.warn("[STOMP SUBSCRIBE] Error al extraer departmentId del JWT: {}", ex.getMessage());
            }
        }

        // Fuente secundaria: session attributes (caché, puede ser null en SockJS)
        if (claimDeptId == null && accessor.getSessionAttributes() != null) {
            Object deptObj = accessor.getSessionAttributes().get(SESSION_DEPARTMENT_KEY);
            if (deptObj != null) {
                claimDeptId = String.valueOf(deptObj);
            }
        }

        if (!requestedDeptId.equals(claimDeptId)) {
            log.warn("[STOMP SUBSCRIBE] Suscripción rechazada — funcionario '{}' " +
                            "intentó suscribirse a '{}' pero su departmentId en JWT es '{}'.",
                    auth.getName(), destination, claimDeptId);
            throw new IllegalArgumentException(
                    "WebSocket: no tienes permiso para suscribirte al canal " + destination);
        }

        log.debug("[STOMP SUBSCRIBE] Suscripción aceptada: {} → {}", auth.getName(), destination);
    }

    private void validateDiagramSubscription(StompHeaderAccessor accessor,
                                             UsernamePasswordAuthenticationToken auth,
                                             String destination,
                                             int prefixLength) {
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(grantedAuthority ->
                        grantedAuthority.getAuthority().equals("ROLE_ADMIN"));

        if (!isAdmin) {
            log.warn("[STOMP SUBSCRIBE] Suscripción rechazada a canal de diagrama — '{}' no es ADMIN.",
                    auth.getName());
            throw new IllegalArgumentException(
                    "WebSocket: solo ROLE_ADMIN puede interactuar con el diagrama " + destination);
        }

        String policyId = destination.substring(prefixLength);
        if (policyId.contains("/")) {
            policyId = policyId.substring(0, policyId.indexOf("/"));
        }

        // Extract userId from JWT
        String userId = null;
        String authHeader = accessor.getFirstNativeHeader(AUTHORIZATION_HEADER);
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            try {
                String token = authHeader.substring(7);
                userId = jwtService.extractClaim(
                        token, claims -> claims.get("userId", String.class));
            } catch (Exception ex) {
                log.warn("[STOMP SUBSCRIBE] Error al extraer userId del JWT: {}", ex.getMessage());
            }
        }

        if (userId == null && accessor.getSessionAttributes() != null) {
            Object userIdObj = accessor.getSessionAttributes().get("userId");
            if (userIdObj != null) {
                userId = String.valueOf(userIdObj);
            }
        }

        if (userId == null) {
            log.debug("[STOMP SUBSCRIBE] userId no encontrado en headers/session, buscando en BD para {}", auth.getName());
            com.software.bpm_backend.workflow.domain.model.SystemUser user = userRepository.findByEmail(auth.getName()).orElse(null);
            if (user != null) {
                userId = user.getId();
            }
        }

        if (userId == null) {
            throw new IllegalArgumentException("WebSocket: No se pudo determinar el userId para la conexión.");
        }

        com.software.bpm_backend.policy.domain.model.Policy policy = policyRepository.findById(policyId)
                .orElseThrow(() -> new IllegalArgumentException("Política no encontrada"));

        if (policy.getCollaborationMetadata() == null || 
            policy.getCollaborationMetadata().getAllowedEditors() == null || 
            !(policy.getCollaborationMetadata().getAllowedEditors().contains(userId) || 
              policy.getCollaborationMetadata().getAllowedEditors().contains(auth.getName()))) {
            
            log.warn("[STOMP SUBSCRIBE] Suscripción rechazada: usuario '{}' ({}) no está en allowedEditors de la política '{}'", userId, auth.getName(), policyId);
            throw new IllegalArgumentException("WebSocket: No eres colaborador de esta política.");
        }

        log.debug("[STOMP SUBSCRIBE] Admin {} suscrito/enviando a canal diagrama: {}", userId, destination);
    }
}
