package com.software.bpm_backend.ai.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Configuración del WebClient para el microservicio FastAPI.
 *
 * ARCHITECTURE §5.3 — WebClientConfig con base-url desde application.properties.
 * AGENTS.md §2.1: inyección por constructor con @Value (no @Autowired en campo).
 *
 * El bean 'aiWebClient' es el único punto desde donde Spring Boot
 * puede comunicarse con FastAPI. El frontend nunca conoce la URL de FastAPI.
 */
@Configuration
public class WebClientConfig {

    private final String aiBaseUrl;

    public WebClientConfig(
            @Value("${ai.service.base-url}") String aiBaseUrl) {
        this.aiBaseUrl = aiBaseUrl;
    }

    /**
     * WebClient configurado con la base URL del microservicio FastAPI.
     * Content-Type JSON por defecto — no es necesario setearlo en cada llamada.
     */
    @Bean
    public WebClient aiWebClient() {
        return WebClient.builder()
                .baseUrl(aiBaseUrl)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }
}
