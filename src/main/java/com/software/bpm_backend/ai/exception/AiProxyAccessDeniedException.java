package com.software.bpm_backend.ai.exception;

/**
 * Lanzada cuando un admin intenta enviar un prompt a la IA sobre una política
 * de la que NO es el hostAdminId.
 *
 * ARCHITECTURE §5.1 — Capa 3: AiProxyService.validateHostAdmin().
 * Mapeada a HTTP 403 Forbidden en GlobalExceptionHandler.
 */
public class AiProxyAccessDeniedException extends RuntimeException {

    public AiProxyAccessDeniedException(String policyId, String callerEmail) {
        super("Solo el host admin de la política '" + policyId
                + "' puede enviar prompts a la IA. Solicitante: " + callerEmail);
    }
}
