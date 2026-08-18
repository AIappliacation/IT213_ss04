package com.example.ailogistics.incident;

import jakarta.persistence.*;

@Entity
@Table(name = "incident_reports")
public class IncidentReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "driver_id", nullable = false, length = 100)
    private String driverId;

    @Column(name = "incident_type", nullable = false, length = 100)
    private String incidentType;

    @Column(name = "description", nullable = false, length = 2000)
    private String description;

    @Column(name = "severity", nullable = false, length = 20)
    private String severity;

    /**
     * Required by JPA/Hibernate.
     * Protected keeps it out of normal application construction.
     */
    protected IncidentReport() {
    }

    public IncidentReport(
            String driverId,
            String incidentType,
            String description,
            String severity
    ) {
        this.driverId = driverId;
        this.incidentType = incidentType;
        this.description = description;
        this.severity = severity;
    }

    public Long getId() {
        return id;
    }

    public String getDriverId() {
        return driverId;
    }

    public String getIncidentType() {
        return incidentType;
    }

    public String getDescription() {
        return description;
    }

    public String getSeverity() {
        return severity;
    }
}
