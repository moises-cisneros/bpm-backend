package com.software.bpm_backend.policy.infrastructure.web;

import com.software.bpm_backend.policy.application.dto.DiagramUpdateRequest;
import com.software.bpm_backend.policy.domain.model.Edge;
import com.software.bpm_backend.policy.domain.model.Node;
import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.domain.model.PolicyStatus;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.security.Principal;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PolicyDiagramControllerTest {

    @Mock
    private PolicyRepository policyRepository;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private PolicyDiagramController controller;

    @Test
    void shouldRejectEmptyPayloadWhenPolicyAlreadyHasGraphAndNoClearAll() {
        String policyId = "policy-1";
        Policy existing = Policy.builder()
                .id(policyId)
                .status(PolicyStatus.DRAFT)
                .nodes(List.of(Node.builder().id("n1").label("Nodo existente").build()))
                .edges(List.of(Edge.builder().id("e1").sourceNodeId("n1").targetNodeId("n1").build()))
                .build();

        DiagramUpdateRequest request = new DiagramUpdateRequest();
        request.setNodes(List.of());
        request.setEdges(List.of());
        request.setIsClearAll(null);

        when(policyRepository.findById(policyId)).thenReturn(Optional.of(existing));

        controller.updateDiagram(policyId, request, principal("admin@test"));

        verify(policyRepository, never()).save(any(Policy.class));
        verify(messagingTemplate, never()).convertAndSend(any(String.class), any(Object.class));
    }

    @Test
    void shouldAllowExplicitClearAllWhenFlagIsTrue() {
        String policyId = "policy-1";
        Policy existing = Policy.builder()
                .id(policyId)
                .status(PolicyStatus.DRAFT)
                .nodes(List.of(Node.builder().id("n1").label("Nodo existente").build()))
                .edges(List.of(Edge.builder().id("e1").sourceNodeId("n1").targetNodeId("n1").build()))
                .build();

        DiagramUpdateRequest request = new DiagramUpdateRequest();
        request.setNodes(List.of());
        request.setEdges(List.of());
        request.setIsClearAll(true);

        when(policyRepository.findById(policyId)).thenReturn(Optional.of(existing));

        controller.updateDiagram(policyId, request, principal("admin@test"));

        verify(policyRepository).save(any(Policy.class));
        verify(messagingTemplate).convertAndSend(any(String.class), any(Object.class));
    }

    private Principal principal(String username) {
        return () -> username;
    }
}
