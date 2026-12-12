package com.enterprise.enms.ai;

import java.util.List;

/**
 * Structured evidence payload sent to the AI Diagnostic Engine (never raw unrestricted network access).
 */
public record AIRequest(
        String event,
        List<String> affectedDepartments,
        int affectedDevices,
        String commonUpstreamDevice,
        String upstreamStatus,
        String uplinkStatus,
        List<String> recentEvents
) {
}
