package com.software.bpm_backend.workflow.domain.exception;

/**
 * Lanzada cuando findAndModify no devuelve documento (la tarea ya fue reclamada
 * por otro funcionario, o no está en estado AVAILABLE).
 * El GlobalExceptionHandler la mapea a HTTP 409 Conflict.
 */
public class TaskAlreadyClaimedException extends RuntimeException {

    public TaskAlreadyClaimedException(String taskId) {
        super("La tarea '" + taskId + "' ya fue reclamada o no está disponible.");
    }
}
