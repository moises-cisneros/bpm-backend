package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.workflow.application.dto.Client360Response;
import com.software.bpm_backend.workflow.application.dto.ClientProcessResponse;
import com.software.bpm_backend.workflow.domain.model.InstanceStatus;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.domain.model.UserRole;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CustomerUseCase {

    private final UserRepository userRepository;
    private final ProcessInstanceRepository processInstanceRepository;

    public List<Client360Response> getClients360View() {
        return userRepository.findAll().stream()
                .filter(user -> user.getRole() == UserRole.ROLE_CLIENTE)
                .map(this::buildClient360Response)
                .collect(Collectors.toList());
    }

    public List<ClientProcessResponse> getClientProcesses(String clientId) {
        return processInstanceRepository.findAll().stream()
                .filter(pi -> pi.getCustomer() != null && clientId.equals(pi.getCustomer().getUserId()))
                .map(this::toProcessResponse)
                .collect(Collectors.toList());
    }

    private Client360Response buildClient360Response(SystemUser user) {
        List<ProcessInstance> processes = processInstanceRepository.findAll().stream()
                .filter(pi -> pi.getCustomer() != null && user.getId().equals(pi.getCustomer().getUserId()))
                .collect(Collectors.toList());

        List<ClientProcessResponse> tramites = processes.stream()
                .map(this::toProcessResponse)
                .collect(Collectors.toList());

        return Client360Response.builder()
                .id(user.getId())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .isActive(user.isActive())
                .tramites(tramites)
                .build();
    }

    private ClientProcessResponse toProcessResponse(ProcessInstance pi) {
        String assignedOfficialName = "No asignado";
        if (pi.getTaskRecords() != null && !pi.getTaskRecords().isEmpty()) {
            TaskRecord currentTask = pi.getTaskRecords().get(pi.getTaskRecords().size() - 1);
            if (currentTask.getAssigneeId() != null) {
                assignedOfficialName = userRepository.findById(currentTask.getAssigneeId())
                        .map(u -> u.getFirstName() + " " + u.getLastName())
                        .orElse("Funcionario Desconocido");
            }
        }

        return ClientProcessResponse.builder()
                .processId(pi.getId())
                .policyName(pi.getPolicy() != null ? pi.getPolicy().getName() : "Desconocido")
                .status(pi.getStatus().name())
                .expectedEndDate(pi.getExpectedEndDate() != null ? pi.getExpectedEndDate().toString() : null)
                .assignedOfficialName(assignedOfficialName)
                .build();
    }
}
