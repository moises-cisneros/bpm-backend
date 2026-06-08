package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.workflow.application.dto.DeactivateUserRequest;
import com.software.bpm_backend.workflow.application.dto.UserCreateDTO;
import com.software.bpm_backend.workflow.application.dto.UserDTO;
import com.software.bpm_backend.workflow.application.dto.UserUpdateDTO;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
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
    private final PasswordEncoder passwordEncoder;

    public List<UserDTO> getAllUsers() {
        return userRepository.findAll().stream().map(this::toDTO).collect(Collectors.toList());
    }

    /** BE-51: Listar solo funcionarios activos (para asignación de tareas). */
    public List<UserDTO> getActiveUsers() {
        return userRepository.findAllByIsActiveTrue().stream().map(this::toDTO).collect(Collectors.toList());
    }

    /** BE-51: Listar funcionarios activos de un departamento específico (para reasignación). */
    public List<UserDTO> getActiveUsersByDepartment(String departmentId) {
        return userRepository.findByDepartmentIdsContainingAndIsActiveTrue(departmentId)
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
                .fullName(dto.getFullName())
                .roles(dto.getRoles() != null ? dto.getRoles() : List.of())
                .departmentIds(dto.getDepartmentIds() != null ? dto.getDepartmentIds() : List.of())
                .isActive(true)
                .auditMetadata(SystemUser.AuditMetadata.builder()
                        .createdAt(Instant.now())
                        .build())
                .build();

        userRepository.save(user);
        return toDTO(user);
    }

    public UserDTO updateUser(String id, UserUpdateDTO dto) {
        SystemUser user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado con ID: " + id));

        if (dto.getFullName() != null) user.setFullName(dto.getFullName());
        if (dto.getPassword() != null && !dto.getPassword().isBlank()) {
            user.setPassword(passwordEncoder.encode(dto.getPassword()));
        }
        if (dto.getRoles() != null && !dto.getRoles().equals(user.getRoles())) {
            user.getLifecycleEvents().add(SystemUser.LifecycleEvent.builder()
                    .eventType("ROLE_CHANGE")
                    .timestamp(Instant.now())
                    .previousValue(user.getRoles() != null ? user.getRoles().toString() : "[]")
                    .newValue(dto.getRoles().toString())
                    .performedBy("SYSTEM")
                    .build());
            user.setRoles(dto.getRoles());
        }
        if (dto.getDepartmentIds() != null && !dto.getDepartmentIds().equals(user.getDepartmentIds())) {
            user.getLifecycleEvents().add(SystemUser.LifecycleEvent.builder()
                    .eventType("DEPT_TRANSFER")
                    .timestamp(Instant.now())
                    .previousValue(user.getDepartmentIds() != null ? user.getDepartmentIds().toString() : "[]")
                    .newValue(dto.getDepartmentIds().toString())
                    .performedBy("SYSTEM")
                    .build());
            user.setDepartmentIds(dto.getDepartmentIds());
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
     * @param reason Motivo de desactivación (obligatorio, ej: "Transferencia", "Cese")
     */
    public UserDTO deactivateUser(String id, DeactivateUserRequest request) {
        SystemUser user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado con ID: " + id));

        if (!user.isActive()) {
            throw new IllegalArgumentException("El usuario con ID " + id + " ya se encuentra desactivado.");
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

    private UserDTO toDTO(SystemUser user) {
        return UserDTO.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .roles(user.getRoles())
                .departmentIds(user.getDepartmentIds())
                .isActive(user.isActive())
                .deactivationReason(user.getDeactivationReason())
                .deactivatedAt(user.getDeactivatedAt())
                .build();
    }
}
