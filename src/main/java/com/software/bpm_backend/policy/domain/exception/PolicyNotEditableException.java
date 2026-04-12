package com.software.bpm_backend.policy.domain.exception;

/**
 * Lanzada cuando se intenta editar el grafo de una política que está PUBLISHED.
 * Un documento PUBLISHED es inmutable — los cambios requieren una nueva versión.
 * ARCHITECTURE §1.2.
 */
public class PolicyNotEditableException extends RuntimeException {

    public PolicyNotEditableException(String policyId) {
        super("La política '" + policyId + "' está PUBLISHED y no puede ser editada. "
                + "Crea una nueva versión para modificarla.");
    }
}
