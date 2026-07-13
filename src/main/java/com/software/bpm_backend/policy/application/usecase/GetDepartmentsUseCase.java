package com.software.bpm_backend.policy.application.usecase;

import com.software.bpm_backend.policy.application.dto.DepartmentResponse;
import com.software.bpm_backend.policy.infrastructure.persistence.DepartmentRepository;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * Caso de uso para exponer el catálogo maestro de departamentos.
 */
@Service
@RequiredArgsConstructor
public class GetDepartmentsUseCase {

    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;

    public List<DepartmentResponse> execute() {
        return departmentRepository.findAll().stream()
                .filter(com.software.bpm_backend.policy.domain.model.Department::isActive)
                .sorted(Comparator.comparing(dept -> dept.getName().toLowerCase()))
                .map(dept -> {
                    List<SystemUser> assignedUsers = userRepository.findActiveUsersByDepartmentId(dept.getId());
                    List<DepartmentResponse.FunctionaryDTO> funcs = assignedUsers.stream()
                            .map(u -> DepartmentResponse.FunctionaryDTO.builder()
                                    .id(u.getId())
                                    .nombre(u.getFirstName())
                                    .apellido(u.getLastName())
                                    .correo(u.getEmail())
                                    .build())
                            .toList();

                    return DepartmentResponse.builder()
                            .id(dept.getId())
                            .name(dept.getName())
                            .description(dept.getDescription())
                            .colorCode(dept.getColorCode())
                            .funcionariosAsignados(funcs)
                            .build();
                })
                .toList();
    }
}