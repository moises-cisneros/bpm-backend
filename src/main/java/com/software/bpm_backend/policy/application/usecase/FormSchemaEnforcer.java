package com.software.bpm_backend.policy.application.usecase;

import com.software.bpm_backend.policy.domain.model.ActionType;
import com.software.bpm_backend.policy.domain.model.FormFieldSchema;
import com.software.bpm_backend.policy.domain.model.FormFieldType;
import com.software.bpm_backend.policy.domain.model.Node;
import com.software.bpm_backend.policy.domain.model.NodeType;
import com.software.bpm_backend.policy.domain.model.NodeCategory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Normaliza el formSchema de cada nodo ACTION según su ActionType.
 *
 * CONTEXT.MD §2 y §4 — formSchema polimórfico:
 * - REGISTER_DATA: fuerza inserción de campos maestros (nombre, apellido, dirección, etc.)
 * - NOTIFICATION: valida presencia de canal, asunto, mensaje; inyecta faltantes
 * - UPLOAD_DOCUMENT: valida estructura archivo/tipoArchivo/multiple
 * - APPROVAL: valida instruccionAprobacion/decisionAprobacion
 * - FORM: sin transformación (campos definidos libremente por el admin)
 *
 * Se invoca antes de persistir y durante validación de publicación.
 */
@Service
@Slf4j
public class FormSchemaEnforcer {

    /** Campos maestros obligatorios para REGISTER_DATA (CONTEXT.MD §2). */
    private static final List<FormFieldSchema> REGISTER_DATA_MASTER_FIELDS = List.of(
            buildField("nombre", "Nombre del solicitante", FormFieldType.TEXT, true),
            buildField("apellido", "Apellido del solicitante", FormFieldType.TEXT, true),
            buildField("direccion", "Dirección principal", FormFieldType.TEXT, true),
            buildField("nacionalidad", "Nacionalidad del solicitante", FormFieldType.TEXT, true),
            buildField("documento", "Número de documento", FormFieldType.TEXT, true)
    );

    /** Campos requeridos para NOTIFICATION (CONTEXT.MD §2). */
    private static final List<FormFieldSchema> NOTIFICATION_DEFAULT_FIELDS = List.of(
            buildField("templateId", "1", FormFieldType.NUMBER, true),
            buildField("canal", "EMAIL", FormFieldType.TEXT, true),
            buildField("asunto", "Notificación del flujo", FormFieldType.TEXT, true),
            buildField("mensaje", "Mensaje de notificación", FormFieldType.TEXT, true)
    );

    /** Campos requeridos para UPLOAD_DOCUMENT (CONTEXT.MD §2). */
    private static final List<FormFieldSchema> UPLOAD_DOCUMENT_DEFAULT_FIELDS = List.of(
            buildField("archivo", "Documento requerido", FormFieldType.FILE, true),
            buildField("tipoArchivo", "PDF", FormFieldType.TEXT, false),
            buildField("multiple", "false", FormFieldType.CHECKBOX, false)
    );

    /** Campos requeridos para APPROVAL (CONTEXT.MD §2). */
    private static final List<FormFieldSchema> APPROVAL_DEFAULT_FIELDS = List.of(
            buildField("instruccionAprobacion", "Se requiere aprobación manual", FormFieldType.TEXT, true),
            buildField("decisionAprobacion", "Confirmación de aprobación", FormFieldType.CHECKBOX, true)
    );

    /**
     * Normaliza el formSchema de todos los nodos ACTION de una lista.
     * Nodos no-ACTION se ignoran.
     */
    public void enforceAll(List<Node> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return;
        }

        for (Node node : nodes) {
            if (node == null) {
                continue;
            }
            if (!isActionNode(node)) {
                continue;
            }
            enforce(node);
        }
    }

    /**
     * Normaliza el formSchema de un nodo ACTION individual.
     * Si el nodo no es ACTION o no tiene actionType, no se aplica ninguna transformación.
     */
    public void enforce(Node node) {
        if (node == null || !isActionNode(node) || node.getActionType() == null) {
            return;
        }

        switch (node.getActionType()) {
            case REGISTER_DATA -> enforceRegisterData(node);
            case NOTIFICATION -> enforceNotification(node);
            case UPLOAD_DOCUMENT -> enforceUploadDocument(node);
            case APPROVAL -> enforceApproval(node);
            case FORM -> { /* Sin transformación: campos libres del admin */ }
        }
    }

    /**
     * Valida que el formSchema del nodo sea coherente con su actionType.
     * Retorna lista de errores (vacía si pasa validación).
     */
    public List<String> validate(Node node) {
        List<String> errors = new ArrayList<>();

        if (node == null || !isActionNode(node)) {
            return errors;
        }

        if (node.getActionType() == null) {
            errors.add("El nodo ACTION '" + node.getId() + "' debe tener un actionType definido.");
            return errors;
        }

        switch (node.getActionType()) {
            case REGISTER_DATA -> validateMasterFields(node, errors);
            case NOTIFICATION -> {
                validateRequiredFieldNames(node, Set.of("templateId", "canal", "asunto", "mensaje"), errors);
                validateNotificationTemplateId(node, errors);
            }
            case UPLOAD_DOCUMENT -> validateRequiredFieldNames(node, Set.of("archivo"), errors);
            case APPROVAL -> validateRequiredFieldNames(node, Set.of("instruccionAprobacion", "decisionAprobacion"), errors);
            case FORM -> {
                if (node.getFormSchema() == null || node.getFormSchema().isEmpty()) {
                    errors.add("El nodo ACTION tipo FORM '" + node.getId()
                            + "' debe tener al menos un campo en formSchema.");
                }
            }
        }

        return errors;
    }

    // -------------------------------------------------------------------------
    // Enforcement methods
    // -------------------------------------------------------------------------

    private void enforceRegisterData(Node node) {
        List<FormFieldSchema> schema = ensureSchemaList(node);
        Set<String> existingNames = schema.stream()
                .map(FormFieldSchema::getFieldName)
                .collect(Collectors.toSet());

        for (FormFieldSchema masterField : REGISTER_DATA_MASTER_FIELDS) {
            if (!existingNames.contains(masterField.getFieldName())) {
                schema.add(cloneField(masterField));
                log.debug("[FormSchemaEnforcer] Campo maestro '{}' inyectado en nodo REGISTER_DATA '{}'.",
                        masterField.getFieldName(), node.getId());
            }
        }
    }

    private void enforceNotification(Node node) {
        ensureDefaults(node, NOTIFICATION_DEFAULT_FIELDS);
        normalizeNotificationTemplateId(node);
    }

    private void enforceUploadDocument(Node node) {
        ensureDefaults(node, UPLOAD_DOCUMENT_DEFAULT_FIELDS);
    }

    private void enforceApproval(Node node) {
        ensureDefaults(node, APPROVAL_DEFAULT_FIELDS);
    }

    // -------------------------------------------------------------------------
    // Validation helpers
    // -------------------------------------------------------------------------

    private void validateMasterFields(Node node, List<String> errors) {
        List<FormFieldSchema> schema = node.getFormSchema();
        if (schema == null || schema.isEmpty()) {
            errors.add("El nodo REGISTER_DATA '" + node.getId()
                    + "' debe contener los campos maestros obligatorios.");
            return;
        }

        Set<String> existingNames = schema.stream()
                .map(FormFieldSchema::getFieldName)
                .collect(Collectors.toSet());

        for (FormFieldSchema masterField : REGISTER_DATA_MASTER_FIELDS) {
            if (!existingNames.contains(masterField.getFieldName())) {
                errors.add("El nodo REGISTER_DATA '" + node.getId()
                        + "' no contiene el campo maestro obligatorio: '" + masterField.getFieldName() + "'.");
            }
        }
    }

    private void validateRequiredFieldNames(Node node, Set<String> requiredNames, List<String> errors) {
        List<FormFieldSchema> schema = node.getFormSchema();
        Set<String> existingNames = (schema != null)
                ? schema.stream().map(FormFieldSchema::getFieldName).collect(Collectors.toSet())
                : Set.of();

        for (String required : requiredNames) {
            if (!existingNames.contains(required)) {
                errors.add("El nodo " + node.getActionType() + " '" + node.getId()
                        + "' no contiene el campo requerido: '" + required + "'.");
            }
        }
    }

    private void validateNotificationTemplateId(Node node, List<String> errors) {
        if (node.getFormSchema() == null || node.getFormSchema().isEmpty()) {
            return;
        }

        FormFieldSchema templateField = node.getFormSchema().stream()
                .filter(field -> field != null && "templateId".equals(field.getFieldName()))
                .findFirst()
                .orElse(null);

        if (templateField == null) {
            return;
        }

        Integer parsed = parsePositiveInt(templateField.getDescription());
        if (parsed == null) {
            errors.add("El nodo NOTIFICATION '" + node.getId()
                    + "' debe declarar templateId como entero positivo en formSchema.");
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void ensureDefaults(Node node, List<FormFieldSchema> defaults) {
        List<FormFieldSchema> schema = ensureSchemaList(node);
        Set<String> existingNames = schema.stream()
                .map(FormFieldSchema::getFieldName)
                .collect(Collectors.toSet());

        for (FormFieldSchema defaultField : defaults) {
            if (!existingNames.contains(defaultField.getFieldName())) {
                schema.add(cloneField(defaultField));
            }
        }
    }

    private void normalizeNotificationTemplateId(Node node) {
        List<FormFieldSchema> schema = ensureSchemaList(node);
        for (FormFieldSchema field : schema) {
            if (field == null || !"templateId".equals(field.getFieldName())) {
                continue;
            }

            Integer parsed = parsePositiveInt(field.getDescription());
            int safeValue = parsed != null ? parsed : 1;
            field.setFieldType(FormFieldType.NUMBER);
            field.setRequired(true);
            field.setDescription(String.valueOf(safeValue));
            if (field.getOptions() == null) {
                field.setOptions(new ArrayList<>());
            } else {
                field.getOptions().clear();
            }
            return;
        }
    }

    private List<FormFieldSchema> ensureSchemaList(Node node) {
        if (node.getFormSchema() == null) {
            node.setFormSchema(new ArrayList<>());
        }
        return node.getFormSchema();
    }

    private boolean isActionNode(Node node) {
        if (NodeType.ACTION.equals(node.getType())) {
            return true;
        }
        return NodeCategory.ACTION.equals(node.getCategory());
    }

    private static FormFieldSchema buildField(String name, String description,
                                               FormFieldType type, boolean required) {
        return FormFieldSchema.builder()
                .fieldName(name)
                .description(description)
                .fieldType(type)
                .required(required)
                .options(new ArrayList<>())
                .build();
    }

    private static FormFieldSchema cloneField(FormFieldSchema source) {
        return FormFieldSchema.builder()
                .fieldName(source.getFieldName())
                .description(source.getDescription())
                .fieldType(source.getFieldType())
                .required(source.isRequired())
                .options(source.getOptions() != null ? new ArrayList<>(source.getOptions()) : new ArrayList<>())
                .build();
    }

    private Integer parsePositiveInt(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        try {
            int parsed = Integer.parseInt(raw.trim());
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
