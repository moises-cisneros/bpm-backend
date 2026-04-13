package com.software.bpm_backend.policy.domain.exception;

import java.util.List;

/**
 * Error de negocio al intentar publicar una politica con grafo invalido.
 */
public class PolicyGraphValidationException extends RuntimeException {

    private final List<String> errors;

    public PolicyGraphValidationException(String policyId, List<String> errors) {
        super("La politica '" + policyId + "' no puede publicarse porque el grafo contiene errores de validacion.");
        this.errors = List.copyOf(errors);
    }

    public List<String> getErrors() {
        return errors;
    }
}
