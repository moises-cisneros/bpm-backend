package com.software.bpm_backend.dashboard.application.usecase;

import com.software.bpm_backend.dashboard.application.dto.DepartmentStatusResponse;
import com.software.bpm_backend.dashboard.application.dto.DepartmentUserStatusResponse;
import com.software.bpm_backend.policy.domain.model.Department;
import com.software.bpm_backend.policy.infrastructure.persistence.DepartmentRepository;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GetDepartmentsStatusUseCase {

    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final ProcessInstanceRepository processInstanceRepository;

    public List<DepartmentStatusResponse> execute() {
        Set<String> assignedUsers = resolveAssignedUsers();
        List<SystemUser> users = userRepository.findAll();

        return departmentRepository.findAll().stream()
                .map(department -> DepartmentStatusResponse.builder()
                        .departmentId(department.getId())
                        .departmentName(department.getName())
                        .colorCode(department.getColorCode())
                        .users(mapUsersForDepartment(department, users, assignedUsers))
                        .build())
                .toList();
    }

    private Set<String> resolveAssignedUsers() {
        Set<String> assigned = new HashSet<>();
        for (ProcessInstance instance : processInstanceRepository.findAll()) {
            if (instance.getTaskRecords() == null) {
                continue;
            }
            for (TaskRecord task : instance.getTaskRecords()) {
                if (task.getAssigneeId() == null || task.getAssigneeId().isBlank()) {
                    continue;
                }
                if (task.getStatus() == TaskStatus.IN_PROGRESS || task.getStatus() == TaskStatus.OVERDUE) {
                    assigned.add(task.getAssigneeId());
                }
            }
        }
        return assigned;
    }

    private List<DepartmentUserStatusResponse> mapUsersForDepartment(
            Department department,
            List<SystemUser> users,
            Set<String> assignedUsers) {
        return users.stream()
                .filter(user -> user.getDepartments() != null && user.getDepartments().stream().anyMatch(d -> d.getDeptId().equals(department.getId())))
                .map(user -> DepartmentUserStatusResponse.builder()
                        .userId(user.getId())
                        .email(user.getEmail())
                        .fullName(user.getFullName())
                        .assigned(assignedUsers.contains(user.getEmail()))
                        .build())
                .collect(Collectors.toList());
    }
}
