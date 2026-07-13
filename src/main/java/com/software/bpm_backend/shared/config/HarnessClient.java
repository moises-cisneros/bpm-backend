package com.software.bpm_backend.shared.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class HarnessClient {

    @Value("${flowgov.harness.sdk-key:enabled}")
    private String harnessKey;

    /**
     * Evalúa si una feature flag está habilitada.
     * En un entorno real usaría io.harness.cf.client.api.CfClient.
     * Por simplicidad, aquí simulamos que todas están habilitadas excepto si
     * la key global es "disabled".
     */
    public boolean isEnabled(String flagIdentifier) {
        if ("disabled".equalsIgnoreCase(harnessKey)) {
            return false;
        }
        // Aquí se puede agregar lógica específica por flag si se desea mockear estados.
        return true;
    }
}
