package com.enterprise.enms.ai;

import java.util.List;

/**
 * Structured AI diagnostic response with explicit evidence and human-approval requirement.
 */
public record AIResponse(
        List<ProbableCause> probableCauses,
        List<String> recommendedActions,
        boolean requiresHumanApproval,
        String engineSource
) {
    public record ProbableCause(
            String cause,
            List<String> evidence,
            String confidence
    ) {
    }
}
