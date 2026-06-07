package com.software.bpm_backend.policy.application.usecase;

import com.software.bpm_backend.policy.domain.model.Edge;
import com.software.bpm_backend.policy.domain.model.DecisionType;
import com.software.bpm_backend.policy.domain.model.Node;
import com.software.bpm_backend.policy.domain.model.NodeType;
import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.domain.model.PolicyStatus;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PolicyGraphValidatorServiceTest {

    private final PolicyGraphValidatorService validatorService = new PolicyGraphValidatorService(new FormSchemaEnforcer());

    @Test
    void shouldDetectNodeOutsideSwimlaneAndInvalidActionOutDegree() {
        Node swimlane = Node.builder()
                .id("sw1")
                .type(NodeType.SWIMLANE)
                .departmentId("ObjectId-Comercial")
                .build();

        Node start = Node.builder()
                .id("n-start")
                .type(NodeType.START)
                .parentId("sw1")
                .build();

        Node action = Node.builder()
                .id("n-action")
                .type(NodeType.ACTION)
                .actionType(com.software.bpm_backend.policy.domain.model.ActionType.FORM)
                .formSchema(List.of(com.software.bpm_backend.policy.domain.model.FormFieldSchema.builder().fieldName("f1").build()))
                .parentId("sw1")
                .build();

        Node orphan = Node.builder()
                .id("n-orphan")
                .type(NodeType.ACTION)
                .actionType(com.software.bpm_backend.policy.domain.model.ActionType.FORM)
                .formSchema(List.of(com.software.bpm_backend.policy.domain.model.FormFieldSchema.builder().fieldName("f1").build()))
                .build();

        Node endA = Node.builder()
                .id("n-end-a")
                .type(NodeType.END)
                .parentId("sw1")
                .build();

        Node endB = Node.builder()
                .id("n-end-b")
                .type(NodeType.END)
                .parentId("sw1")
                .build();

        Node endC = Node.builder()
                .id("n-end-c")
                .type(NodeType.END)
                .parentId("sw1")
                .build();

        List<Edge> edges = List.of(
                edge("e1", "n-start", "n-action"),
                edge("e2", "n-action", "n-end-a"),
                edge("e3", "n-action", "n-end-b"),
                edge("e4", "n-action", "n-end-c")
        );

        Policy policy = Policy.builder()
                .id("p1")
                .name("Policy test")
                .status(PolicyStatus.DRAFT)
                .version(1)
                .nodes(List.of(swimlane, start, action, orphan, endA, endB, endC))
                .edges(edges)
                .build();

        List<String> errors = validatorService.validate(policy);

        assertFalse(errors.isEmpty());
        assertTrue(errors.stream().anyMatch(error -> error.contains("n-orphan")));
        assertTrue(errors.stream().anyMatch(error -> error.contains("n-action")));
    }

    @Test
    void shouldValidateGraphWhenAllRulesPass() {
        Node swimlane = Node.builder()
                .id("sw1")
                .type(NodeType.SWIMLANE)
                .departmentId("ObjectId-Operaciones")
                .build();

        Node start = Node.builder()
                .id("n-start")
                .type(NodeType.START)
                .parentId("sw1")
                .build();

        Node decision = Node.builder()
                .id("n-decision")
                .type(NodeType.DECISION)
                .decisionType(DecisionType.CONDITIONAL)
                .parentId("sw1")
                .build();

        Node actionTrue = Node.builder()
                .id("n-action-true")
                .type(NodeType.ACTION)
                .actionType(com.software.bpm_backend.policy.domain.model.ActionType.FORM)
                .formSchema(List.of(com.software.bpm_backend.policy.domain.model.FormFieldSchema.builder().fieldName("f1").build()))
                .parentId("sw1")
                .build();

        Node actionFalse = Node.builder()
                .id("n-action-false")
                .type(NodeType.ACTION)
                .actionType(com.software.bpm_backend.policy.domain.model.ActionType.FORM)
                .formSchema(List.of(com.software.bpm_backend.policy.domain.model.FormFieldSchema.builder().fieldName("f1").build()))
                .parentId("sw1")
                .build();

        Node endTrue = Node.builder()
                .id("n-end-true")
                .type(NodeType.END)
                .parentId("sw1")
                .build();

        Node endFalse = Node.builder()
                .id("n-end-false")
                .type(NodeType.END)
                .parentId("sw1")
                .build();

        List<Edge> edges = List.of(
                edge("e1", "n-start", "n-decision"),
                edge("e2", "n-decision", "n-action-true", "SI"),
                edge("e3", "n-decision", "n-action-false", "NO"),
                edge("e4", "n-action-true", "n-end-true"),
                edge("e5", "n-action-false", "n-end-false")
        );

        Policy policy = Policy.builder()
                .id("p2")
                .name("Policy valida")
                .status(PolicyStatus.DRAFT)
                .version(1)
                .nodes(List.of(swimlane, start, decision, actionTrue, actionFalse, endTrue, endFalse))
                .edges(edges)
                .build();

        List<String> errors = validatorService.validate(policy);

        assertTrue(errors.isEmpty());
    }

    @Test
    void shouldFailWhenConditionalDecisionDoesNotExposeSiNoConditions() {
        Node swimlane = Node.builder()
                .id("sw1")
                .type(NodeType.SWIMLANE)
                .departmentId("ObjectId-Operaciones")
                .build();

        Node start = Node.builder()
                .id("n-start")
                .type(NodeType.START)
                .parentId("sw1")
                .build();

        Node decision = Node.builder()
                .id("n-decision")
                .type(NodeType.DECISION)
                .decisionType(DecisionType.CONDITIONAL)
                .parentId("sw1")
                .build();

        Node actionA = Node.builder()
                .id("n-action-a")
                .type(NodeType.ACTION)
                .actionType(com.software.bpm_backend.policy.domain.model.ActionType.FORM)
                .formSchema(List.of(com.software.bpm_backend.policy.domain.model.FormFieldSchema.builder().fieldName("f1").build()))
                .parentId("sw1")
                .build();

        Node actionB = Node.builder()
                .id("n-action-b")
                .type(NodeType.ACTION)
                .actionType(com.software.bpm_backend.policy.domain.model.ActionType.FORM)
                .formSchema(List.of(com.software.bpm_backend.policy.domain.model.FormFieldSchema.builder().fieldName("f1").build()))
                .parentId("sw1")
                .build();

        Node endA = Node.builder()
                .id("n-end-a")
                .type(NodeType.END)
                .parentId("sw1")
                .build();

        Node endB = Node.builder()
                .id("n-end-b")
                .type(NodeType.END)
                .parentId("sw1")
                .build();

        List<Edge> edges = List.of(
                edge("e1", "n-start", "n-decision"),
                edge("e2", "n-decision", "n-action-a", "APROBADO"),
                edge("e3", "n-decision", "n-action-b", "RECHAZADO"),
                edge("e4", "n-action-a", "n-end-a"),
                edge("e5", "n-action-b", "n-end-b")
        );

        Policy policy = Policy.builder()
                .id("p3")
                .name("Policy invalida")
                .status(PolicyStatus.DRAFT)
                .version(1)
                .nodes(List.of(swimlane, start, decision, actionA, actionB, endA, endB))
                .edges(edges)
                .build();

        List<String> errors = validatorService.validate(policy);

        assertTrue(errors.stream().anyMatch(error -> error.contains("SI") && error.contains("NO")));
    }

    private static Edge edge(String id, String source, String target) {
        return Edge.builder()
                .id(id)
                .sourceNodeId(source)
                .targetNodeId(target)
                .build();
    }

    private static Edge edge(String id, String source, String target, String condition) {
        return Edge.builder()
                .id(id)
                .sourceNodeId(source)
                .targetNodeId(target)
                .condition(condition)
                .build();
    }
}
