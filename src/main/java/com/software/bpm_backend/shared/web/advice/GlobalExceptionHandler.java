package com.software.bpm_backend.shared.web.advice;

import com.software.bpm_backend.ai.exception.AiProxyAccessDeniedException;
import com.software.bpm_backend.ai.exception.AiServiceException;
import com.software.bpm_backend.policy.domain.exception.PolicyDeleteNotAllowedException;
import com.software.bpm_backend.policy.domain.exception.PolicyGraphValidationException;
import com.software.bpm_backend.policy.domain.exception.PolicyNotEditableException;
import com.software.bpm_backend.policy.domain.exception.PolicyNotFoundException;
import com.software.bpm_backend.workflow.domain.exception.TaskAlreadyClaimedException;
import com.software.bpm_backend.workflow.domain.exception.TaskNotFoundException;
import com.software.bpm_backend.workflow.domain.exception.TaskNotInProgressException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Manejo global de excepciones. AGENTS.md §2.4:
 * - Nunca retornar 500 con mensaje genérico.
 * - Toda excepción de negocio tiene clase en domain.exception.
 * - PROHIBIDO capturar y relanzar RuntimeException genérico.
 *
 * Usa RFC 9457 ProblemDetail (disponible en Spring 6+ / Boot 3+).
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(TaskNotFoundException.class)
    public ProblemDetail handleTaskNotFound(TaskNotFoundException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        detail.setType(URI.create("/errors/task-not-found"));
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }

    @ExceptionHandler(PolicyNotFoundException.class)
    public ProblemDetail handlePolicyNotFound(PolicyNotFoundException ex, HttpServletRequest request) {
        log.warn("[HTTP 404] policy-not-found. method='{}', path='{}', detail='{}'",
                request.getMethod(), request.getRequestURI(), ex.getMessage());
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        detail.setType(URI.create("/errors/policy-not-found"));
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }

    @ExceptionHandler(PolicyNotEditableException.class)
    public ProblemDetail handlePolicyNotEditable(PolicyNotEditableException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        detail.setType(URI.create("/errors/policy-not-editable"));
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }

    @ExceptionHandler(PolicyDeleteNotAllowedException.class)
    public ProblemDetail handlePolicyDeleteNotAllowed(PolicyDeleteNotAllowedException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        detail.setType(URI.create("/errors/policy-delete-not-allowed"));
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }

    @ExceptionHandler(PolicyGraphValidationException.class)
    public ProblemDetail handlePolicyGraphValidation(PolicyGraphValidationException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        detail.setType(URI.create("/errors/policy-graph-invalid"));
        detail.setProperty("timestamp", Instant.now());
        detail.setProperty("errors", ex.getErrors());
        // IDs de nodos con problemas para que el frontend los resalte en el canvas.
        if (!ex.getInvalidNodeIds().isEmpty()) {
            detail.setProperty("invalidNodeIds", ex.getInvalidNodeIds());
        }
        return detail;
    }


    @ExceptionHandler(TaskAlreadyClaimedException.class)
    public ProblemDetail handleTaskAlreadyClaimed(TaskAlreadyClaimedException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        detail.setType(URI.create("/errors/task-already-claimed"));
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }

    @ExceptionHandler(TaskNotInProgressException.class)
    public ProblemDetail handleTaskNotInProgress(TaskNotInProgressException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        detail.setType(URI.create("/errors/task-not-in-progress"));
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        fe -> fe.getDefaultMessage() != null ? fe.getDefaultMessage() : "inválido"));

        ProblemDetail detail = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Validación fallida");
        detail.setType(URI.create("/errors/validation"));
        detail.setProperty("timestamp", Instant.now());
        detail.setProperty("fields", errors);
        return detail;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("[HTTP 403] forbidden. method='{}', path='{}', detail='{}'",
                request.getMethod(), request.getRequestURI(), ex.getMessage());
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        detail.setType(URI.create("/errors/forbidden"));
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthenticationException(AuthenticationException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, "Credenciales inválidas o token expirado.");
        detail.setType(URI.create("/errors/unauthorized"));
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }

    @ExceptionHandler(AiProxyAccessDeniedException.class)
    public ProblemDetail handleAiProxyAccessDenied(AiProxyAccessDeniedException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        detail.setType(URI.create("/errors/ai-access-denied"));
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }

    @ExceptionHandler(AiServiceException.class)
    public ProblemDetail handleAiServiceException(AiServiceException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_GATEWAY, ex.getMessage());
        detail.setType(URI.create("/errors/ai-service-unavailable"));
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        detail.setType(URI.create("/errors/bad-request"));
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }
}
