package com.enterprise.enms.ai;

import com.enterprise.enms.integration.AIServiceClient;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Layer 2 ML Anomaly Detection service using the Python Isolation Forest microservice
 * with a deterministic statistical Z-score baseline fallback.
 */
public class AnomalyDetectionService {

    private final AIServiceClient aiClient;

    public AnomalyDetectionService(AIServiceClient aiClient) {
        this.aiClient = aiClient;
    }

    public AnomalyResult analyzeSeries(String deviceName, String metricName, List<Double> values) {
        if (values == null || values.size() < 4) {
            return new AnomalyResult(deviceName, metricName, false, 0.0, 0.0, 0.0,
                    "Insufficient historical samples (need >= 4)", "Java Statistical Baseline");
        }

        if (aiClient != null) {
            Optional<JsonNode> remote = aiClient.detectAnomalies(deviceName, metricName, values);
            if (remote.isPresent()) {
                JsonNode n = remote.get();
                return new AnomalyResult(
                        deviceName,
                        metricName,
                        n.path("is_anomaly").asBoolean(false),
                        n.path("observed_value").asDouble(),
                        n.path("expected_value").asDouble(),
                        n.path("anomaly_score").asDouble(),
                        n.path("summary").asText(),
                        n.path("model_version").asText("python-isolation-forest-v1")
                );
            }
        }

        // Statistical baseline fallback (mean + 2.5 * stdDev over baseline excluding latest sample)
        int n = values.size();
        double latest = values.get(n - 1);
        List<Double> baseline = new ArrayList<>(values.subList(0, n - 1));
        double mean = baseline.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        double variance = baseline.stream()
                .mapToDouble(v -> Math.pow(v - mean, 2))
                .average()
                .orElse(0.0);
        double stdDev = Math.max(1e-6, Math.sqrt(variance));
        double zScore = Math.abs(latest - mean) / stdDev;
        boolean anomaly = zScore >= 2.5;

        String summary = anomaly
                ? String.format("Observed %.2f deviates %.1fσ from baseline %.2f", latest, zScore, mean)
                : String.format("Observed %.2f is within normal baseline (%.2f ± %.2f)", latest, mean, stdDev);

        return new AnomalyResult(deviceName, metricName, anomaly, latest, mean, zScore,
                summary, "Java Z-Score Baseline v1");
    }

    public record AnomalyResult(
            String deviceName,
            String metricName,
            boolean anomalyDetected,
            double observedValue,
            double expectedValue,
            double anomalyScore,
            String summary,
            String modelVersion
    ) {
    }
}
