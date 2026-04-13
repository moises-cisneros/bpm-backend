package com.software.bpm_backend.shared.config;

import com.software.bpm_backend.shared.security.StompAuthChannelInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.security.messaging.context.SecurityContextChannelInterceptor;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Configuración de WebSockets con STOMP.
 * ARCHITECTURE §2.1 — canales:
 *   /topic/diagram/{policyId}   → colaboración en el diagrama (solo ROLE_ADMIN)
 *   /topic/tickets/{deptName}   → tablero de funcionarios (modelo Pull)
 *
 * ARCHITECTURE §2.4 — Autenticación del Handshake:
 *   El JWT se valida en StompAuthChannelInterceptor para CONNECT y SUBSCRIBE.
 */
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAuthChannelInterceptor stompAuthChannelInterceptor;

    @Bean
    public SecurityContextChannelInterceptor securityContextChannelInterceptor() {
        return new SecurityContextChannelInterceptor();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*")
                .withSockJS();
    }

    /**
     * Registra el interceptor en el canal inbound (mensajes del cliente al servidor).
     * Este es el punto donde se validan CONNECT y SUBSCRIBE.
     */
    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(
                stompAuthChannelInterceptor,
                securityContextChannelInterceptor());
    }
}

