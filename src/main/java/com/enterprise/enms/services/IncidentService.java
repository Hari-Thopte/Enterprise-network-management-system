package com.enterprise.enms.services;

import com.enterprise.enms.models.Incident;
import com.enterprise.enms.models.NetworkAlert;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Manages incident creation, assignment, and resolution (Module 17).
 */
public class IncidentService {

    private final AtomicLong seq = new AtomicLong(1);
    private final List<Incident> incidents = new ArrayList<>();

    public synchronized Incident createIncident(String title, NetworkAlert.Severity severity, String engineer) {
        Incident inc = new Incident(seq.getAndIncrement(), title, severity, engineer);
        incidents.add(inc);
        return inc;
    }

    public synchronized List<Incident> getIncidents() {
        return Collections.unmodifiableList(new ArrayList<>(incidents));
    }
}
