package com.software.bpm_backend.policy.domain.exception;

import java.util.List;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Error de negocio al intentar publicar una política con grafo inválido.
 * Expone tanto los mensajes legibles como los IDs de nodos problemáticos
 * para que el frontend pueda resaltarlos visualmente.
 */
public class PolicyGraphValidationException extends RuntimeException {

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}");

    private final List<String> errors;
    private final Set<String> invalidNodeIds;

    public PolicyGraphValidationException(String policyId, List<String> errors) {
        super("La politica '" + policyId + "' no puede publicarse porque el grafo contiene errores de validacion.");
        this.errors = List.copyOf(errors);
        this.invalidNodeIds = extractNodeIds(errors);
    }

    public List<String> getErrors() {
        return errors;
    }

    /** IDs de nodos mencionados en los errores de validación (para resaltar en el canvas). */
    public Set<String> getInvalidNodeIds() {
        return invalidNodeIds;
    }

    private static Set<String> extractNodeIds(List<String> errors) {
        Set<String> ids = new LinkedHashSet<>();
        for (String error : errors) {
            if (error == null) continue;
            Matcher m = UUID_PATTERN.matcher(error);
            while (m.find()) {
                ids.add(m.group());
            }
        }
        return Set.copyOf(ids);
    }
}
