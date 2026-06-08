package com.software.bpm_backend.workflow.infrastructure.web;

import com.software.bpm_backend.workflow.application.dto.DeactivateUserRequest;
import com.software.bpm_backend.workflow.application.dto.UserCreateDTO;
import com.software.bpm_backend.workflow.application.dto.UserDTO;
import com.software.bpm_backend.workflow.application.dto.UserUpdateDTO;
import com.software.bpm_backend.workflow.application.usecase.UserUseCase;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Controller de gestión avanzada del ciclo de vida de usuarios (BE-49/50/51).
 *
 * RESTRICCIÓN: DELETE /{id} ha sido eliminado. El único mecanismo de "borrado"
 * es PATCH /{id}/deactivate (soft-delete) con motivo obligatorio.
 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserUseCase userUseCase;

    @Value("${flowgov.harness.sdk-key:enabled}")
    private String harnessKey;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserDTO>> getAllUsers() {
        return ResponseEntity.ok(userUseCase.getAllUsers());
    }

    /** BE-51: Solo usuarios activos — para uso en asignación de tareas. */
    @GetMapping("/active")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserDTO>> getActiveUsers() {
        return ResponseEntity.ok(userUseCase.getActiveUsers());
    }

    /** BE-51: Activos por departamento — para reasignación masiva. */
    @GetMapping("/active/department/{departmentId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserDTO>> getActiveUsersByDepartment(
            @PathVariable String departmentId) {
        return ResponseEntity.ok(userUseCase.getActiveUsersByDepartment(departmentId));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserDTO> getUserById(@PathVariable String id) {
        return ResponseEntity.ok(userUseCase.getUserById(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserDTO> createUser(@Valid @RequestBody UserCreateDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userUseCase.createUser(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateUser(@PathVariable String id,
                                              @Valid @RequestBody UserUpdateDTO request) {
        if ("disabled".equalsIgnoreCase(harnessKey)) {
            return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .body("Feature ff_user_lifecycle is disabled");
        }
        return ResponseEntity.ok(userUseCase.updateUser(id, request));
    }

    /**
     * Soft-delete de usuario con motivo obligatorio (BE-50).
     * REEMPLAZA el DELETE que existía antes — el hard delete está prohibido.
     */
    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deactivateUser(
            @PathVariable String id,
            @Valid @RequestBody DeactivateUserRequest request) {
        if ("disabled".equalsIgnoreCase(harnessKey)) {
            return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .body("Feature ff_user_lifecycle is disabled");
        }
        return ResponseEntity.ok(userUseCase.deactivateUser(id, request));
    }

    /**
     * Reactiva un usuario previamente desactivado.
     */
    @PatchMapping("/{id}/reactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserDTO> reactivateUser(@PathVariable String id) {
        return ResponseEntity.ok(userUseCase.reactivateUser(id));
    }
}
