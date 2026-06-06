package com.software.bpm_backend.policy.domain.exception;

/**
 * Excepción lanzada cuando se intenta eliminar un departamento que está siendo
 * referenciado por al menos una política en estado PUBLISHED (BE-15).
 */
public class DepartmentInUseException extends RuntimeException {

    public DepartmentInUseException(String departmentId) {
        super("El departamento '" + departmentId
                + "' está referenciado en una política PUBLISHED y no puede eliminarse.");
    }
}
