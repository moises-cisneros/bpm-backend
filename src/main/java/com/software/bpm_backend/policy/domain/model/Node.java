package com.software.bpm_backend.policy.domain.model;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Clase embebida dentro del documento Policy.
 * Representa un nodo del grafo BPM (Nodo de Calle/Swimlane, Tarea, Decisión, etc.).
 * NO lleva @Document porque vive embebido dentro de 'policies'.
 *
 * DISEÑO DE PROPIEDADES VISUALES:
 * - Los campos explícitos (group, size, loc) cubren las propiedades GoJS más frecuentes.
 * - El mapa `properties` actúa como "catch-all" para cualquier metadato visual adicional
 *   que GoJS genere en el futuro, sin requerir cambios en el modelo Java.
 */
@Getter
@Setter
@Builder
public class Node {

    /** UUID generado en el cliente o back */
    @JsonAlias({"_id"})
    private String id;

    private NodeType type;

    /**
     * Categoría visual para el frontend (START, END, ACTION, DECISION).
     * Puede ser null en nodos SWIMLANE.
     */
    private NodeCategory category;

    /** ID técnico del departamento (ObjectId) para swimlanes y nodos asignables. */
    @org.springframework.data.mongodb.core.mapping.Field("department_id")
    private String departmentId;

    @org.springframework.data.mongodb.core.mapping.Field("department_name")
    private String departmentName;

    /** Si es nodo hijo, referencia al ID del SWIMLANE padre. Null si es raíz. */
    @org.springframework.data.mongodb.core.mapping.Field("parent_id")
    private String parentId;

    /** Compatibilidad GoJS: id del nodo grupo (swimlane) al que pertenece este nodo. */
    private String group;

    /** Compatibilidad GoJS: true cuando el nodo debe tratarse como Group (ej. SWIMLANE). */
    private Boolean isGroup;

    /**
     * Tamaño del nodo en formato GoJS "ancho alto" (ej: "800 120").
     * Esencial para preservar el tamaño redimensionado de los Swimlanes.
     */
    private String size;

    /** Dimensión explícita de ancho para escenarios donde el frontend no usa `size`. */
    private Double width;

    /** Dimensión explícita de alto para escenarios donde el frontend no usa `size`. */
    private Double height;

    /**
     * Posición del nodo en formato GoJS "x y" (ej.: "150 200").
     * Permite restaurar la posición exacta de cada nodo al recargar el diagrama.
     */
    private String loc;

    /**
     * Identificador visual unificado del nodo.
     * Reemplaza el antiguo campo actionName — los documentos legacy
     * con actionName se mapean aquí gracias a @JsonAlias.
     */
    @JsonAlias({"actionName", "nodeName"})
    private String label;

    private String description;

    /** Tipo de acción para nodos ACTION. */
    @JsonAlias({"ActionType", "action_type"})
    private ActionType actionType;

    /** Condiciones salientes usadas por nodos DECISION. */
    private List<String> conditions;

    /** Tipo de decisión para nodos DECISION. */
    @JsonAlias({"DecisionType", "decision_type"})
    private DecisionType decisionType;

    /** Solo aplica para decisionType == LOOP: cantidad de iteraciones del ciclo. */
    @JsonAlias({"LoopCount", "loop_count"})
    private Integer loopCount;

    /**
     * Schema estructurado del formulario dinámico que debe completar el funcionario.
     * En MongoDB se persiste como lista de subdocumentos (mapas JSON por campo).
     */
    @Builder.Default
    @JsonAlias({"FormSchema", "form_schema", "formSchemaMap"})
    @JsonSetter(nulls = Nulls.AS_EMPTY)
    @org.springframework.data.mongodb.core.mapping.Field("form_schema")
    private List<FormFieldSchema> formSchema = new ArrayList<>();

    private Prerequisites prerequisites;

    /**
     * Nivel de permiso documental para el funcionario asignado a este nodo (BE-31).
     * Controla qué operaciones puede realizar sobre los documentos del trámite.
     * Por defecto NONE (sin acceso) si no se especifica.
     */
    @Builder.Default
    @org.springframework.data.mongodb.core.mapping.Field("document_permission")
    private DocumentPermission documentPermission = DocumentPermission.NONE;

    /** Referencia a un documento base en S3 para Eager Provisioning (BE-xx). */
    @org.springframework.data.mongodb.core.mapping.Field("template_reference")
    private TemplateReference templateReference;

    @Getter
    @Setter
    @Builder
    public static class TemplateReference {
        @org.springframework.data.mongodb.core.mapping.Field("file_name")
        private String fileName;
        @org.springframework.data.mongodb.core.mapping.Field("s3_url")
        private String s3Url;
    }

    /**
     * Mapa de propiedades visuales/dinámicas adicionales de GoJS.
     * Captura cualquier campo JSON desconocido enviado por el frontend
     * sin ignorarlo (comportamiento por defecto de Jackson).
     *
     * Uso: si GoJS añade nuevas propiedades visuales (ej: "angle", "opacity"),
     * llegarán aquí automáticamente y se persistirán en MongoDB sin cambios de código.
     */
    @Builder.Default
    private Map<String, Object> properties = new HashMap<>();

    /**
     * Jackson llama a este método por cada campo JSON que NO coincide
     * con un campo explícito de esta clase. Los campos extra se guardan
     * en el mapa `properties`, preservando el estado visual completo.
     */
    @JsonAnySetter
    public void setDynamicProperty(String key, Object value) {
        if ("_id".equals(key)) {
            if (this.id == null && value != null) {
                this.id = String.valueOf(value);
            }
            return;
        }
        if (this.properties == null) {
            this.properties = new HashMap<>();
        }
        this.properties.put(key, value);
    }

    /**
     * Jackson usa este método al serializar: expande el mapa `properties`
     * como campos de primer nivel en el JSON de salida, de modo que el
     * frontend recibe exactamente la misma estructura que envió.
     */
    @JsonAnyGetter
    public Map<String, Object> getDynamicProperties() {
        return this.properties;
    }
}
