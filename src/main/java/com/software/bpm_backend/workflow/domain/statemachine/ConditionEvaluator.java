package com.software.bpm_backend.workflow.domain.statemachine;

import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Evaluador de condiciones de aristas del grafo BPM.
 *
 * Formato de condition: "fieldId:operator:value"
 * Operadores soportados: eq, neq, gt, lt
 *
 * ARCHITECTURE §3.2 — PROHIBIDO usar eval() o reflexión dinámica.
 * Se usa switch explícito de Java 14+.
 */
@Component
public class ConditionEvaluator {

    public boolean evaluate(String condition, Map<String, Object> formData) {
        if (condition == null || condition.isBlank()) {
            return true;
        }

        String[] parts = condition.split(":");
        if (parts.length != 3) {
            return false;
        }

        String field = parts[0];
        String operator = parts[1];
        String expected = parts[2];
        Object actual = formData.get(field);

        if (actual == null) {
            return false;
        }

        return switch (operator) {
            case "eq"  -> String.valueOf(actual).equals(expected);
            case "neq" -> !String.valueOf(actual).equals(expected);
            case "gt"  -> Double.parseDouble(String.valueOf(actual)) > Double.parseDouble(expected);
            case "lt"  -> Double.parseDouble(String.valueOf(actual)) < Double.parseDouble(expected);
            default    -> false;
        };
    }
}
