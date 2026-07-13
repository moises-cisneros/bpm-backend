package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.workflow.application.dto.DeactivateUserRequest;
import com.software.bpm_backend.workflow.application.dto.UserCreateDTO;
import com.software.bpm_backend.workflow.application.dto.UserDTO;
import com.software.bpm_backend.workflow.application.dto.UserUpdateDTO;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Lógica de negocio para gestión del ciclo de vida de usuarios (BE-49/50/51).
 *
 * RESTRICCIÓN ABSOLUTA: NUNCA llamar a userRepository.deleteById() ni deleteOne().
 * Todo "borrado" es un soft-delete: is_active=false + deactivation_reason + timestamp.
 */
@Service
@RequiredArgsConstructor
public class UserUseCase {

    private final UserRepository userRepository;
    private final ProcessInstanceRepository processInstanceRepository;
    private final PasswordEncoder passwordEncoder;

    public List<UserDTO> getAllUsers() {
        return userRepository.findAll().stream()
                .filter(u -> u.getRole() == com.software.bpm_backend.workflow.domain.model.UserRole.ROLE_ADMIN || 
                             u.getRole() == com.software.bpm_backend.workflow.domain.model.UserRole.ROLE_FUNCIONARIO)
                .map(this::toDTO).collect(Collectors.toList());
    }

    /** BE-51: Listar solo funcionarios activos (para asignación de tareas). */
    public List<UserDTO> getActiveUsers() {
        return userRepository.findAllByIsActiveTrue().stream()
                .filter(u -> u.getRole() == com.software.bpm_backend.workflow.domain.model.UserRole.ROLE_ADMIN || 
                             u.getRole() == com.software.bpm_backend.workflow.domain.model.UserRole.ROLE_FUNCIONARIO)
                .map(this::toDTO).collect(Collectors.toList());
    }

    /** BE-51: Listar funcionarios activos de un departamento específico (para reasignación). */
    public List<UserDTO> getActiveUsersByDepartment(String departmentId) {
        return userRepository.findActiveUsersByDepartmentId(departmentId)
                .stream().map(this::toDTO).collect(Collectors.toList());
    }

    public UserDTO getUserById(String id) {
        SystemUser user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado con ID: " + id));
        return toDTO(user);
    }

    public UserDTO createUser(UserCreateDTO dto) {
        if (userRepository.existsByEmail(dto.getEmail())) {
            throw new IllegalArgumentException("El email ya está registrado.");
        }

        SystemUser user = SystemUser.builder()
                .email(dto.getEmail())
                .password(passwordEncoder.encode(dto.getPassword()))
                .firstName(dto.getFirstName())
                .lastName(dto.getLastName())
                .phone(dto.getPhone())
                .role(dto.getRole())
                .department(dto.getDepartment())
                .isActive(true)
                .auditInfo(SystemUser.AuditInfo.builder()
                        .createdAt(Instant.now())
                        .build())
                .build();

        userRepository.save(user);
        return toDTO(user);
    }

    public UserDTO updateUser(String id, UserUpdateDTO dto) {
        SystemUser user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado con ID: " + id));

        if (dto.getFirstName() != null) user.setFirstName(dto.getFirstName());
        if (dto.getLastName() != null) user.setLastName(dto.getLastName());
        if (dto.getPhone() != null) user.setPhone(dto.getPhone());
        
        if (dto.getPassword() != null && !dto.getPassword().isBlank()) {
            user.setPassword(passwordEncoder.encode(dto.getPassword()));
        }
        if (dto.getRole() != null && !dto.getRole().equals(user.getRole())) {
            user.getLifecycleEvents().add(SystemUser.LifecycleEvent.builder()
                    .eventType("ROLE_CHANGE")
                    .timestamp(Instant.now())
                    .previousValue(user.getRole() != null ? user.getRole().name() : "NONE")
                    .newValue(dto.getRole().name())
                    .performedBy("SYSTEM")
                    .build());
            user.setRole(dto.getRole());
        }
        if (dto.getDepartment() != null && !Objects.equals(dto.getDepartment(), user.getDepartment())) {
            if (hasPendingTasks(id)) {
                throw new IllegalArgumentException("No se puede reasignar departamento: el usuario tiene trámites pendientes o en proceso.");
            }
            user.getLifecycleEvents().add(SystemUser.LifecycleEvent.builder()
                    .eventType("DEPT_TRANSFER")
                    .timestamp(Instant.now())
                    .previousValue(user.getDepartment() != null ? user.getDepartment().getDeptId() : "NONE")
                    .newValue(dto.getDepartment().getDeptId())
                    .performedBy("SYSTEM")
                    .build());
            user.setDepartment(dto.getDepartment());
        }

        userRepository.save(user);
        return toDTO(user);
    }

    /**
     * Soft-delete de usuario con motivo obligatorio (BE-50).
     * NUNCA elimina el documento físicamente de MongoDB.
     * Los trámites e historiales previos del usuario se preservan intactos.
     *
     * @param id     ID del usuario a desactivar
     * @param request Motivo de desactivación (obligatorio, ej: "Transferencia", "Cese")
     */
    public UserDTO deactivateUser(String id, DeactivateUserRequest request) {
        SystemUser user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado con ID: " + id));

        if (!user.isActive()) {
            throw new IllegalArgumentException("El usuario con ID " + id + " ya se encuentra desactivado.");
        }

        if (request.getReason() == null || request.getReason().isBlank()) {
            throw new IllegalArgumentException("El motivo de desactivación es obligatorio.");
        }

        if (hasPendingTasks(id)) {
            throw new IllegalArgumentException("No se puede desactivar: el usuario tiene trámites pendientes o en proceso.");
        }

        user.getLifecycleEvents().add(SystemUser.LifecycleEvent.builder()
                .eventType("DEACTIVATION")
                .timestamp(Instant.now())
                .previousValue("ACTIVE")
                .newValue("INACTIVE: " + request.getReason())
                .performedBy("SYSTEM")
                .build());

        user.setActive(false);
        user.setDeactivationReason(request.getReason());
        user.setDeactivatedAt(Instant.now());

        userRepository.save(user);
        return toDTO(user);
    }

    /**
     * Reactiva un usuario previamente desactivado.
     */
    public UserDTO reactivateUser(String id) {
        SystemUser user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado con ID: " + id));

        if (user.isActive()) {
            throw new IllegalArgumentException("El usuario con ID " + id + " ya está activo.");
        }

        user.getLifecycleEvents().add(SystemUser.LifecycleEvent.builder()
                .eventType("ACTIVATION")
                .timestamp(Instant.now())
                .previousValue("INACTIVE: " + user.getDeactivationReason())
                .newValue("ACTIVE")
                .performedBy("SYSTEM")
                .build());

        user.setActive(true);
        user.setDeactivationReason(null);
        user.setDeactivatedAt(null);

        userRepository.save(user);
        return toDTO(user);
    }

    private boolean hasPendingTasks(String userId) {
        return processInstanceRepository.findAll().stream()
                .filter(pi -> pi.getStatus() == com.software.bpm_backend.workflow.domain.model.InstanceStatus.ACTIVE)
                .flatMap(pi -> pi.getTaskRecords().stream())
                .anyMatch(task -> userId.equals(task.getAssigneeId()) 
                        && (task.getStatus() == TaskStatus.PENDING || task.getStatus() == TaskStatus.IN_PROGRESS));
    }

    private UserDTO toDTO(SystemUser user) {
        return UserDTO.builder()
                .id(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .phone(user.getPhone())
                .role(user.getRole())
                .department(user.getDepartment())
                .isActive(user.isActive())
                .deactivationReason(user.getDeactivationReason())
                .deactivatedAt(user.getDeactivatedAt())
                .build();
    }
}
