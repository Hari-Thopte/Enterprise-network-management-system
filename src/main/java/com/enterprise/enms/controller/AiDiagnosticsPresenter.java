package com.enterprise.enms.controller;

import com.enterprise.enms.ai.AIResponse;
import com.enterprise.enms.ai.AnomalyDetectionService;
import com.enterprise.enms.ai.PredictionService;
import com.enterprise.enms.models.NetworkAlert;

import java.util.List;

/**
 * Formats Hybrid AI diagnosis, rule alerts, and ML forecast results for the UI.
 */
final class AiDiagnosticsPresenter {

    private AiDiagnosticsPresenter() {
    }

    static String formatDiagnosis(AIResponse resp) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== HYBRID AI ROOT CAUSE DIAGNOSIS ===").append(System.lineSeparator());
        sb.append("Engine: ").append(resp.engineSource()).append(System.lineSeparator());
        sb.append("Human-in-the-Loop Approval Required: ")
                .append(resp.requiresHumanApproval() ? "Yes (Advisory Only)" : "No")
                .append(System.lineSeparator()).append(System.lineSeparator());

        for (AIResponse.ProbableCause pc : resp.probableCauses()) {
            sb.append("Probable Cause [Confidence: ").append(pc.confidence()).append("]: ")
                    .append(pc.cause()).append(System.lineSeparator());
            sb.append("Evidence Chain:").append(System.lineSeparator());
            int step = 1;
            for (String ev : pc.evidence()) {
                sb.append("  ").append(step++).append(". ").append(ev).append(System.lineSeparator());
            }
            sb.append(System.lineSeparator());
        }
        sb.append("Recommended Next Steps:").append(System.lineSeparator());
        for (String act : resp.recommendedActions()) {
            sb.append("  * ").append(act).append(System.lineSeparator());
        }
        return sb.toString();
    }

    static String formatMlSample(
            List<NetworkAlert> ruleAlerts,
            AnomalyDetectionService.AnomalyResult anom,
            PredictionService.ForecastResult forecast
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== LAYER 1: RULE ENGINE ===").append(System.lineSeparator());
        sb.append("Triggered alerts: ").append(ruleAlerts.size()).append(System.lineSeparator());
        for (NetworkAlert a : ruleAlerts) {
            sb.append("  [").append(a.getSeverity()).append("] ").append(a.getDescription())
                    .append(System.lineSeparator());
        }
        sb.append(System.lineSeparator()).append("=== LAYER 2: ML ANOMALY DETECTION ===").append(System.lineSeparator());
        sb.append("Model: ").append(anom.modelVersion()).append(System.lineSeparator());
        sb.append("Anomaly Detected: ").append(anom.anomalyDetected()).append(" | ").append(anom.summary())
                .append(System.lineSeparator());
        sb.append(System.lineSeparator()).append("=== LAYER 2: PREDICTIVE FORECAST ===").append(System.lineSeparator());
        sb.append("Model: ").append(forecast.modelVersion()).append(System.lineSeparator());
        sb.append(forecast.summary()).append(System.lineSeparator());
        return sb.toString();
    }
}
