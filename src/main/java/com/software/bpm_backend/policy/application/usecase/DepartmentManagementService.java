package com.software.bpm_backend.policy.application.usecase;

import com.software.bpm_backend.policy.domain.exception.DepartmentInUseException;
import com.software.bpm_backend.policy.domain.exception.DepartmentNotFoundException;
import com.software.bpm_backend.policy.domain.model.Department;
import com.software.bpm_backend.policy.domain.model.Node;
import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.domain.model.PolicyStatus;
import com.software.bpm_backend.policy.infrastructure.persistence.DepartmentRepository;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Casos de uso para gestión completa de departamentos (BE-13/14/15).
 *
 * CRUD completo:
 * - POST   /api/v1/departments        — Crear departamento
 * - GET    /api/v1/departments        — Listar todos
 * - GET    /api/v1/departments/{id}   — Obtener por ID
 * - PUT    /api/v1/departments/{id}   — Actualizar
 * - DELETE /api/v1/departments/{id}   — Eliminar (BE-15: bloqueado si referenciado en PUBLISHED)
 *
 * Asignación de usuarios (BE-14):
 * - PATCH /api/v1/users/{id}/departments — Asignar departamento a usuario
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DepartmentManagementService {

    private final DepartmentRepository departmentRepository;
    private final PolicyRepository policyRepository;
    private final UserRepository userRepository;

    public List<Department> listAll() {
        return departmentRepository.findAll();
    }

    public Department getById(String departmentId) {
        return departmentRepository.findById(departmentId)
                .orElseThrow(() -> new DepartmentNotFoundException(departmentId));
    }

    /**
     * Crea un nuevo departamento (BE-13).
     */
    public Department create(String name, String description, String colorCode) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("El nombre del departamento es requerido.");
        }
        if (departmentRepository.existsByName(name.trim())) {
            throw new IllegalArgumentException("Ya existe un departamento con el nombre: " + name.trim());
        }

        Department dept = Department.builder()
                .name(name.trim())
                .description(description != null ? description.trim() : null)
                .colorCode(colorCode)
                .build();

        return departmentRepository.save(dept);
    }

    /**
     * Actualiza nombre, descripción y colorCode de un departamento (BE-13).
     */
    public Department update(String departmentId, String name, String description, String colorCode) {
        Department dept = getById(departmentId);

        if (name != null && !name.isBlank()) {
            String trimmed = name.trim();
            if (!trimmed.equals(dept.getName()) && departmentRepository.existsByName(trimmed)) {
                throw new IllegalArgumentException("Ya existe un departamento con el nombre: " + trimmed);
            }
            dept.setName(trimmed);
        }

        if (description != null) {
            dept.setDescription(description.trim().isEmpty() ? null : description.trim());
        }

        if (colorCode != null && !colorCode.isBlank()) {
            dept.setColorCode(colorCode.trim());
        }

        return departmentRepository.save(dept);
    }

    /**
     * Elimina un departamento validando que no esté referenciado en ninguna
     * política PUBLISHED (BE-15).
     */
    public void delete(String departmentId) {
        Department dept = getById(departmentId);

        // BE-15: Verificar que no esté referenciado en políticas PUBLISHED
        boolean referencedInPublished = policyRepository.findByStatus(PolicyStatus.PUBLISHED)
                .stream()
                .anyMatch(policy -> isDepartmentUsedInPolicy(policy, departmentId));

        if (referencedInPublished) {
            throw new DepartmentInUseException(departmentId);
        }

        // Restricción: Solo se puede eliminar si no tiene funcionarios asignados
        List<SystemUser> assignedUsers = userRepository.findActiveUsersByDepartmentId(departmentId);
        if (assignedUsers != null && !assignedUsers.isEmpty()) {
            throw new IllegalArgumentException("No se puede eliminar el departamento porque tiene funcionarios asignados.");
        }

        // Soft Delete
        dept.setActive(false);
        departmentRepository.save(dept);
        log.info("[DEPT DELETE] Departamento inactivado (Soft-delete). id='{}', name='{}'",
                departmentId, dept.getName());
    }

    /**
     * Asigna un departamento a un usuario funcionario (BE-14).
     * Actualiza el campo departmentId del usuario.
     *
     * @param userId       ID del usuario a actualizar
     * @param departmentId ID del departamento a asignar
     */
    public SystemUser assignDepartmentToUser(String userId, String departmentId) {
        SystemUser user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado: " + userId));

        // Verificar que el departamento existe
        getById(departmentId);

        user.setDepartment(com.software.bpm_backend.workflow.domain.model.SystemUser.DepartmentRef.builder().deptId(departmentId).name("Unknown").build());
        SystemUser saved = userRepository.save(user);
        log.info("[DEPT ASSIGN] Usuario '{}' asignado a departamento '{}'.", userId, departmentId);
        return saved;
    }

    /**
     * Verifica si un departamento está referenciado en los nodos de una política.
     * Comprueba tanto departmentId en nodos SWIMLANE como en nodos ACTION directos.
     */
    private boolean isDepartmentUsedInPolicy(Policy policy, String departmentId) {
        if (policy.getNodes() == null) {
            return false;
        }
        return policy.getNodes().stream()
                .filter(node -> node != null)
                .anyMatch(node -> departmentId.equals(node.getDepartmentId()));
    }
}
