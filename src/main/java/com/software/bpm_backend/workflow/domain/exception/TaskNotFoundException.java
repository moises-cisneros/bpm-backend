package com.software.bpm_backend.workflow.domain.exception;

/**
 * Lanzada cuando se intenta operar sobre una TaskRecord que no existe.
 * El GlobalExceptionHandler la mapea a HTTP 404.
 */
public class TaskNotFoundException extends RuntimeException {

    public TaskNotFoundException(String taskId) {
        super("Tarea no encontrada con id: " + taskId);
    }
}
