package com.example.ailogistics.incident;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IncidentModelTest {

    @Test
    void shouldMapExtractionToEntityDefensively() {
        IncidentExtraction extraction = new IncidentExtraction(
                "DRV-001",
                "ACCIDENT",
                "Truck collided with another vehicle",
                " high "
        );

        IncidentReport entity = IncidentReportMapper.toEntity(extraction);

        assertNull(entity.getId());
        assertEquals("DRV-001", entity.getDriverId());
        assertEquals("ACCIDENT", entity.getIncidentType());
        assertEquals("Truck collided with another vehicle", entity.getDescription());
        assertEquals("HIGH", entity.getSeverity());
    }

    @Test
    void shouldRejectMissingRequiredData() {
        IncidentExtraction extraction = new IncidentExtraction(
                "DRV-001",
                "ACCIDENT",
                "",
                "HIGH"
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> IncidentReportMapper.toEntity(extraction)
        );
    }

    @Test
    void shouldRejectUnknownSeverity() {
        IncidentExtraction extraction = new IncidentExtraction(
                "DRV-001",
                "ACCIDENT",
                "Some description",
                "URGENT"
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> IncidentReportMapper.toEntity(extraction)
        );
    }
}
