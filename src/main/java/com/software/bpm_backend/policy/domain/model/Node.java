package com.software.bpm_backend.policy.domain.model;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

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
    private String id;

    private NodeType type;

    /**
     * Categoría visual para el frontend (START, END, ACTION, DECISION).
     * Puede ser null en nodos SWIMLANE.
     */
    private NodeCategory category;

    /** Solo relevante si type == SWIMLANE */
    private String departmentName;

    /** Si es nodo hijo, referencia al id del SWIMLANE padre. Null si es raíz. */
    private String parentId;

    /** Compatibilidad GoJS: id del nodo grupo (swimlane) al que pertenece este nodo. */
    private String group;

    /**
     * Tamaño del nodo en formato GoJS "ancho alto" (ej: "800 120").
     * Esencial para preservar el tamaño redimensionado de los Swimlanes.
     */
    private String size;

    /**
     * Posición del nodo en formato GoJS "x y" (ej: "150 200").
     * Permite restaurar la posición exacta de cada nodo al recargar el diagrama.
     */
    private String loc;

    private String label;

    private String description;

    /** Schema del formulario que debe completar el funcionario */
    private List<Object> formSchema;

    private Prerequisites prerequisites;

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
