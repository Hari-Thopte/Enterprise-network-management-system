package com.enterprise.enms.models;

import java.time.Instant;

/**
 * Represents a tracked network incident (Module 17).
 */
public class Incident {

    private final long id;
    private final String title;
    private final NetworkAlert.Severity severity;
    private String assignedEngineer;
    private String status;
    private String resolutionNotes;
    private final Instant createdAtUtc;
    private Instant resolvedAtUtc;

    public Incident(long id, String title, NetworkAlert.Severity severity, String assignedEngineer) {
        this.id = id;
        this.title = title;
        this.severity = severity;
        this.assignedEngineer = assignedEngineer;
        this.status = "Open";
        this.createdAtUtc = Instant.now();
    }

    public long getId() { return id; }
    public String getTitle() { return title; }
    public NetworkAlert.Severity getSeverity() { return severity; }
    public String getAssignedEngineer() { return assignedEngineer; }
    public String getStatus() { return status; }
    public String getResolutionNotes() { return resolutionNotes; }
    public Instant getCreatedAtUtc() { return createdAtUtc; }
    public Instant getResolvedAtUtc() { return resolvedAtUtc; }

    public void assignTo(String engineer) {
        this.assignedEngineer = engineer;
        if ("Open".equals(this.status)) {
            this.status = "In Progress";
        }
    }

    public void resolve(String notes) {
        this.status = "Resolved";
        this.resolutionNotes = notes;
        this.resolvedAtUtc = Instant.now();
    }
}
