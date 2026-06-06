package com.software.bpm_backend.policy.infrastructure.web;

import com.software.bpm_backend.policy.application.dto.DepartmentResponse;
import com.software.bpm_backend.policy.application.usecase.DepartmentManagementService;
import com.software.bpm_backend.policy.application.usecase.GetDepartmentsUseCase;
import com.software.bpm_backend.policy.domain.model.Department;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller de gestión de departamentos (BE-13/14/15).
 *
 * GET    /api/v1/departments          — Listar todos (catálogo maestro para diseño)
 * POST   /api/v1/departments          — Crear departamento (BE-13)
 * GET    /api/v1/departments/{id}     — Obtener por ID
 * PUT    /api/v1/departments/{id}     — Actualizar (BE-13)
 * DELETE /api/v1/departments/{id}     — Eliminar (BE-15: bloqueado si PUBLISHED)
 * PATCH  /api/v1/users/{id}/departments — Asignar departamento a usuario (BE-14)
 */
@RestController
@RequiredArgsConstructor
public class DepartmentController {

    private final GetDepartmentsUseCase getDepartmentsUseCase;
    private final DepartmentManagementService departmentManagementService;

    @GetMapping("/api/v1/departments")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<DepartmentResponse>> listDepartments() {
        return ResponseEntity.ok(getDepartmentsUseCase.execute());
    }

    @GetMapping("/api/v1/departments/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Department> getDepartmentById(@PathVariable String id) {
        Department dept = departmentManagementService.getById(id);
        return ResponseEntity.ok(dept);
    }

    @PostMapping("/api/v1/departments")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Department> createDepartment(@Valid @RequestBody DepartmentRequest request) {
        Department created = departmentManagementService.create(
                request.getName(), request.getDescription(), request.getColorCode());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/api/v1/departments/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Department> updateDepartment(
            @PathVariable String id,
            @Valid @RequestBody DepartmentRequest request) {
        Department updated = departmentManagementService.update(
                id, request.getName(), request.getDescription(), request.getColorCode());
        return ResponseEntity.ok(updated);
    }

    /**
     * Elimina un departamento (BE-15).
     * Lanza DepartmentInUseException si está referenciado en política PUBLISHED.
     */
    @DeleteMapping("/api/v1/departments/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteDepartment(@PathVariable String id) {
        departmentManagementService.delete(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Asigna un departamento a un usuario funcionario (BE-14).
     * Solo el administrador puede realizar esta operación.
     *
     * @param userId       ID del usuario
     * @param departmentId ID del departamento a asignar
     */
    @PatchMapping("/api/v1/users/{userId}/departments")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SystemUser> assignDepartment(
            @PathVariable String userId,
            @RequestParam String departmentId) {
        SystemUser updated = departmentManagementService.assignDepartmentToUser(userId, departmentId);
        return ResponseEntity.ok(updated);
    }

    // -------------------------------------------------------------------------
    // DTOs internos
    // -------------------------------------------------------------------------

    @Data
    public static class DepartmentRequest {
        @NotBlank(message = "El nombre del departamento es requerido")
        private String name;

        private String description;

        private String colorCode;
    }
}