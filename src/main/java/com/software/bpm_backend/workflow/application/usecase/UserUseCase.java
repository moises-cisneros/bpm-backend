package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.workflow.application.dto.UserCreateDTO;
import com.software.bpm_backend.workflow.application.dto.UserDTO;
import com.software.bpm_backend.workflow.application.dto.UserUpdateDTO;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserUseCase {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public List<UserDTO> getAllUsers() {
        return userRepository.findAll().stream().map(this::toDTO).collect(Collectors.toList());
    }

    public UserDTO getUserById(String id) {
        SystemUser user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado con ID: " + id));
        return toDTO(user);
    }

    public UserDTO createUser(UserCreateDTO dto) {
        if (userRepository.existsByEmail(dto.getEmail())) {
            throw new IllegalArgumentException("El email ya está registrado");
        }

        SystemUser user = SystemUser.builder()
                .email(dto.getEmail())
                .password(passwordEncoder.encode(dto.getPassword()))
                .fullName(dto.getFullName())
                .roles(dto.getRoles() != null ? dto.getRoles() : List.of())
                .departmentIds(dto.getDepartmentIds() != null ? dto.getDepartmentIds() : List.of())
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
        if (dto.getRoles() != null) user.setRoles(dto.getRoles());
        if (dto.getDepartmentIds() != null) user.setDepartmentIds(dto.getDepartmentIds());

        userRepository.save(user);
        return toDTO(user);
    }

    public void deleteUser(String id) {
        userRepository.deleteById(id);
    }

    private UserDTO toDTO(SystemUser user) {
        return UserDTO.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .roles(user.getRoles())
                .departmentIds(user.getDepartmentIds())
                .build();
    }
}
