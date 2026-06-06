package com.software.bpm_backend.policy.domain.exception;

/**
 * Excepción lanzada cuando no se encuentra un departamento por ID (BE-13).
 */
public class DepartmentNotFoundException extends RuntimeException {

    public DepartmentNotFoundException(String departmentId) {
        super("Departamento no encontrado: " + departmentId);
    }
}
