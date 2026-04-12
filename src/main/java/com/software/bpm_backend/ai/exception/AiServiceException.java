package com.software.bpm_backend.ai.exception;

/**
 * Lanzada cuando el microservicio FastAPI responde con un error no recuperable.
 * Mapeada a HTTP 502 Bad Gateway en GlobalExceptionHandler.
 */
public class AiServiceException extends RuntimeException {

    public AiServiceException(String detail) {
        super("Error en el microservicio IA: " + detail);
    }
}
