package com.software.bpm_backend.policy.infrastructure.web;

import com.software.bpm_backend.policy.application.dto.DepartmentResponse;
import com.software.bpm_backend.policy.application.usecase.GetDepartmentsUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Endpoint para catálogo maestro de departamentos consumido por la paleta de diseño.
 */
@RestController
@RequestMapping("/api/v1/departments")
@RequiredArgsConstructor
public class DepartmentController {

    private final GetDepartmentsUseCase getDepartmentsUseCase;

    @GetMapping
    public ResponseEntity<List<DepartmentResponse>> listDepartments() {
        return ResponseEntity.ok(getDepartmentsUseCase.execute());
    }
}