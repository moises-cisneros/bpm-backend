package com.software.bpm_backend.policy.application.usecase;

import com.software.bpm_backend.policy.domain.exception.PolicyNotFoundException;
import com.software.bpm_backend.policy.domain.exception.PolicyNotEditableException;
import com.software.bpm_backend.policy.domain.model.FormFieldSchema;
import com.software.bpm_backend.policy.domain.model.FormFieldType;
import com.software.bpm_backend.policy.domain.model.Node;
import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.domain.model.PolicyStatus;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Caso de uso para actualizar el formSchema de un nodo ACTION (BE-16/17).
 *
 * ARCHITECTURE §Épica 2:
 * - PATCH /api/v1/policies/{id}/nodes/{nodeId}/form
 * - Solo políticas DRAFT son editables (ADR-004).
 * - Valida que todos los fieldType sean válidos: TEXT, NUMBER, DATE, BOOLEAN, SELECT, IMAGE, SIGNATURE.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NodeFormSchemaService {

    private static final Set<FormFieldType> VALID_FIELD_TYPES = Arrays.stream(FormFieldType.values())
            .collect(Collectors.toSet());

    private final PolicyRepository policyRepository;

    /**
     * Actualiza el formSchema del nodo especificado en la política (BE-16/17).
     *
     * @param policyId   ID de la política
     * @param nodeId     ID del nodo ACTION a actualizar
     * @param formSchema Nuevo schema de formulario
     * @return Política actualizada
     */
    public Policy updateNodeFormSchema(String policyId, String nodeId,
                                        List<FormFieldSchema> formSchema) {
        Policy policy = policyRepository.findById(policyId)
                .orElseThrow(() -> new PolicyNotFoundException(policyId));

        // ADR-004: Solo políticas DRAFT son editables
        if (!PolicyStatus.DRAFT.equals(policy.getStatus())) {
            throw new PolicyNotEditableException(policyId);
        }

        // Validar tipos de campo (BE-17)
        validateFormSchema(formSchema, policyId, nodeId);

        // Buscar y actualizar el nodo
        Node targetNode = policy.getNodes().stream()
                .filter(n -> n != null && n.getId() != null && n.getId().equals(nodeId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Nodo no encontrado: nodeId='" + nodeId + "' en política '" + policyId + "'"));

        targetNode.setFormSchema(formSchema);

        Policy saved = policyRepository.save(policy);
        log.info("[FORM SCHEMA] Actualizado. policyId='{}', nodeId='{}', fields={}",
                policyId, nodeId, formSchema != null ? formSchema.size() : 0);

        return saved;
    }

    /**
     * Retorna el formSchema de un nodo para uso por el MCP get_form_schema (BE-18).
     *
     * @param policyId ID de la política
     * @param nodeId   ID del nodo
     * @return Lista de FormFieldSchema o lista vacía si no existe
     */
    public List<FormFieldSchema> getFormSchema(String policyId, String nodeId) {
        Policy policy = policyRepository.findById(policyId)
                .orElseThrow(() -> new PolicyNotFoundException(policyId));

        return policy.getNodes().stream()
                .filter(n -> n != null && n.getId() != null && n.getId().equals(nodeId))
                .findFirst()
                .map(node -> node.getFormSchema() != null ? node.getFormSchema() : List.<FormFieldSchema>of())
                .orElse(List.of());
    }

    /**
     * Valida que todos los campos del formSchema tengan tipos válidos (BE-17).
     * Tipos aceptados: TEXT, NUMBER, DATE, BOOLEAN, SELECT, IMAGE, SIGNATURE
     */
    private void validateFormSchema(List<FormFieldSchema> formSchema,
                                    String policyId, String nodeId) {
        if (formSchema == null || formSchema.isEmpty()) {
            return; // Schema vacío es válido (se puede limpiar el formulario)
        }

        for (int i = 0; i < formSchema.size(); i++) {
            FormFieldSchema field = formSchema.get(i);
            if (field == null) {
                throw new IllegalArgumentException(
                        "Campo nulo en formSchema en posición " + i);
            }
            if (field.getFieldName() == null || field.getFieldName().isBlank()) {
                throw new IllegalArgumentException(
                        "fieldName es requerido en campo posición " + i);
            }
            if (field.getFieldType() == null) {
                throw new IllegalArgumentException(
                        "fieldType es requerido para campo '" + field.getFieldName() + "'");
            }
            if (!VALID_FIELD_TYPES.contains(field.getFieldType())) {
                throw new IllegalArgumentException(
                        "Tipo de campo inválido '" + field.getFieldType()
                                + "' para campo '" + field.getFieldName()
                                + "'. Tipos válidos: TEXT, NUMBER, DATE, BOOLEAN, SELECT, IMAGE, SIGNATURE");
            }
            // Validar que SELECT/DROPDOWN tengan opciones
            if ((field.getFieldType() == FormFieldType.SELECT
                    || field.getFieldType() == FormFieldType.DROPDOWN)
                    && (field.getOptions() == null || field.getOptions().isEmpty())) {
                throw new IllegalArgumentException(
                        "El campo '" + field.getFieldName()
                                + "' de tipo SELECT/DROPDOWN debe tener al menos una opción.");
            }
        }
    }
}
