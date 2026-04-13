package com.software.bpm_backend.policy.application.dto;

public enum PolicyListStatusFilter {
    DRAFT,
    PUBLISHED,
    COMPLETED;

    public static PolicyListStatusFilter fromQuery(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        try {
            return PolicyListStatusFilter.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("status invalido. Valores permitidos: DRAFT, PUBLISHED, COMPLETED");
        }
    }
}
