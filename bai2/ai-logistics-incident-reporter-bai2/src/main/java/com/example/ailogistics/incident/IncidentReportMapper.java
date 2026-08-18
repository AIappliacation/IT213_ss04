package com.example.ailogistics.incident;

import java.util.Set;

/**
 * Defensive boundary between untrusted AI extraction and persistence.
 */
public final class IncidentReportMapper {

    private static final Set<String> ALLOWED_SEVERITIES =
            Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL");

    private IncidentReportMapper() {
    }

    public static IncidentReport toEntity(IncidentExtraction extraction) {
        if (extraction == null) {
            throw new IllegalArgumentException("Incident extraction must not be null");
        }

        requireNotBlank(extraction.driverId(), "driverId");
        requireNotBlank(extraction.incidentType(), "incidentType");
        requireNotBlank(extraction.description(), "description");
        requireNotBlank(extraction.severity(), "severity");

        String severity = extraction.severity().toUpperCase();
        if (!ALLOWED_SEVERITIES.contains(severity)) {
            throw new IllegalArgumentException(
                    "Unsupported severity: " + extraction.severity()
            );
        }

        // Deliberately do not copy an ID: the database owns the generated ID.
        return new IncidentReport(
                extraction.driverId(),
                extraction.incidentType(),
                extraction.description(),
                severity
        );
    }

    private static void requireNotBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
