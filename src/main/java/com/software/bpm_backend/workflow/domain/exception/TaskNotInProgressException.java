package com.software.bpm_backend.workflow.domain.exception;

/**
 * Lanzada cuando se intenta completar una TaskRecord que no está en estado IN_PROGRESS.
 * El GlobalExceptionHandler la mapea a HTTP 409 Conflict.
 */
public class TaskNotInProgressException extends RuntimeException {

    public TaskNotInProgressException(String taskId, String currentStatus) {
        super("La tarea '" + taskId + "' no está en estado IN_PROGRESS. Estado actual: " + currentStatus);
    }
}
