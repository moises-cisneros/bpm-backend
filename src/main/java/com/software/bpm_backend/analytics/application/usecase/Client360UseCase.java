package com.software.bpm_backend.analytics.application.usecase;

import com.software.bpm_backend.analytics.application.dto.Client360Response;
import com.software.bpm_backend.workflow.domain.model.InstanceStatus;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.domain.model.UserRole;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class Client360UseCase {

    private final MongoTemplate mongoTemplate;

    public List<Client360Response> getClients360View() {
        Query query = new Query(Criteria.where("roles").in(UserRole.ROLE_CLIENTE));
        List<SystemUser> clients = mongoTemplate.find(query, SystemUser.class, "users");

        List<Client360Response> responses = new ArrayList<>();

        for (SystemUser client : clients) {
            Query processQuery = new Query(Criteria.where("customer.user_id").is(client.getId()));
            List<ProcessInstance> instances = mongoTemplate.find(processQuery, ProcessInstance.class, "process_instances");

            List<Client360Response.ProcessSummary> activeProcesses = new ArrayList<>();
            List<Client360Response.ProcessSummary> completedProcesses = new ArrayList<>();

            for (ProcessInstance instance : instances) {
                Client360Response.ProcessSummary summary = Client360Response.ProcessSummary.builder()
                        .processId(instance.getId())
                        .policyName(instance.getPolicy().getName())
                        .status(instance.getStatus())
                        .startDate(instance.getStartDate())
                        .expectedEndDate(instance.getEndDate())
                        .activeNodes(instance.getActiveNodes())
                        .build();

                if (instance.getStatus() == InstanceStatus.ACTIVE) {
                    activeProcesses.add(summary);
                } else if (instance.getStatus() == InstanceStatus.COMPLETED) {
                    completedProcesses.add(summary);
                }
            }

            responses.add(Client360Response.builder()
                    .clientId(client.getId())
                    .clientName(client.getFullName())
                    .clientEmail(client.getEmail())
                    .isActive(client.isActive())
                    .activeProcesses(activeProcesses)
                    .completedProcesses(completedProcesses)
                    .build());
        }

        return responses;
    }
}
