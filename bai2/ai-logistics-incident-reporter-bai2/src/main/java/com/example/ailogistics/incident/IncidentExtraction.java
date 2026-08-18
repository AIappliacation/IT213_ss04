package com.example.ailogistics.incident;

/**
 * Immutable DTO representing raw structured data extracted by an LLM.
 *
 * This type intentionally does NOT contain:
 * - JPA annotations
 * - database identifiers
 * - persistence state
 * - database-specific rules
 *
 * The LLM output is treated as untrusted input. Business validation belongs
 * in the mapping/application layer before creating the JPA Entity.
 */
public record IncidentExtraction(
        String driverId,
        String incidentType,
        String description,
        String severity
) {
    public IncidentExtraction {
        driverId = normalize(driverId);
        incidentType = normalize(incidentType);
        description = normalize(description);
        severity = normalize(severity);
    }

    private static String normalize(String value) {
        return value == null ? null : value.trim();
    }
}
