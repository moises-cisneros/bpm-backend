package com.software.bpm_backend.policy.infrastructure.web;

import com.software.bpm_backend.policy.application.dto.DiagramUpdateRequest;
import com.software.bpm_backend.policy.application.usecase.DiagramPersistenceCoordinator;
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

import java.security.Principal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PolicyDiagramControllerTest {

    @Mock
    private PolicyRepository policyRepository;

    @Mock
    private DiagramPersistenceCoordinator diagramPersistenceCoordinator;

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

        controller.updateDiagram(policyId, request, "session-1", principal("admin@test"));

        verify(diagramPersistenceCoordinator, never()).enqueueUpdate(any(), any(), any(), any());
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

        controller.updateDiagram(policyId, request, "session-1", principal("admin@test"));

        verify(diagramPersistenceCoordinator)
            .enqueueUpdate(eq(policyId), eq("session-1"), eq("admin@test"), eq(request));
    }

    @Test
    void shouldRejectUpdateWhenPersistedHasGroupsButIncomingHasNone() {
        String policyId = "policy-1";
        Policy existing = Policy.builder()
                .id(policyId)
                .status(PolicyStatus.DRAFT)
                .nodes(List.of(
                        Node.builder().id("lane-1").label("Comercial").build(),
                        Node.builder().id("n1").group("lane-1").label("Nodo agrupado").build()
                ))
                .edges(List.of())
                .build();

        DiagramUpdateRequest request = new DiagramUpdateRequest();
        request.setNodes(List.of(
                Node.builder().id("lane-1").label("Comercial").build(),
                Node.builder().id("n1").label("Nodo sin group").build()
        ));
        request.setEdges(List.of());
        request.setIsClearAll(false);

        when(policyRepository.findById(policyId)).thenReturn(Optional.of(existing));

        controller.updateDiagram(policyId, request, "session-1", principal("admin@test"));

        verify(diagramPersistenceCoordinator, never()).enqueueUpdate(any(), any(), any(), any());
    }

        @Test
        void shouldRejectInvalidPayloadWhenNodesOrEdgesIsNull() {
                String policyId = "policy-1";

                DiagramUpdateRequest request = new DiagramUpdateRequest();
                request.setNodes(null);
                request.setEdges(List.of());

                controller.updateDiagram(policyId, request, "session-1", principal("admin@test"));

                verify(policyRepository, never()).findById(any());
                verify(diagramPersistenceCoordinator, never()).enqueueUpdate(any(), any(), any(), any());
        }

        @Test
        void shouldNormalizeHierarchyWhenGroupExistsWithoutParentId() {
                String policyId = "policy-1";
                Policy existing = Policy.builder()
                                .id(policyId)
                                .status(PolicyStatus.DRAFT)
                                .nodes(List.of(Node.builder().id("lane-1").label("Comercial").build()))
                                .edges(List.of())
                                .build();

                DiagramUpdateRequest request = new DiagramUpdateRequest();
                request.setNodes(List.of(
                                Node.builder().id("n1").label("Nodo invalido").group("lane-1").parentId(null).build()
                ));
                request.setEdges(List.of());
                request.setIsClearAll(false);

                when(policyRepository.findById(policyId)).thenReturn(Optional.of(existing));

                controller.updateDiagram(policyId, request, "session-1", principal("admin@test"));

                assertEquals("lane-1", request.getNodes().get(0).getParentId());
                verify(diagramPersistenceCoordinator)
                        .enqueueUpdate(eq(policyId), eq("session-1"), eq("admin@test"), eq(request));
        }

        @Test
        void shouldRejectUpdateWhenGroupAndParentIdConflict() {
                String policyId = "policy-1";
                Policy existing = Policy.builder()
                                .id(policyId)
                                .status(PolicyStatus.DRAFT)
                                .nodes(List.of(Node.builder().id("lane-1").label("Comercial").build()))
                                .edges(List.of())
                                .build();

                DiagramUpdateRequest request = new DiagramUpdateRequest();
                request.setNodes(List.of(
                                Node.builder().id("n1").label("Nodo invalido").group("lane-1").parentId("lane-2").build()
                ));
                request.setEdges(List.of());
                request.setIsClearAll(false);

                when(policyRepository.findById(policyId)).thenReturn(Optional.of(existing));

                controller.updateDiagram(policyId, request, "session-1", principal("admin@test"));

                verify(diagramPersistenceCoordinator, never()).enqueueUpdate(any(), any(), any(), any());
        }

    private Principal principal(String username) {
        return () -> username;
    }
}
