package com.enterprise.enms.ai;

import com.enterprise.enms.integration.AIServiceClient;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Optional;

/**
 * Layer 2 predictive maintenance &amp; capacity forecasting service.
 * Always reports forecast horizon and uncertainty bounds.
 */
public class PredictionService {

    private final AIServiceClient aiClient;

    public PredictionService(AIServiceClient aiClient) {
        this.aiClient = aiClient;
    }

    public ForecastResult forecast(String deviceName, String metricName, List<Double> values, int stepsAhead) {
        if (values == null || values.size() < 3) {
            return new ForecastResult(deviceName, metricName, 0.0, 0.0, 0.0,
                    stepsAhead, "Insufficient samples for forecasting", "Java Linear Trend v1");
        }

        if (aiClient != null) {
            Optional<JsonNode> remote = aiClient.forecast(deviceName, metricName, values, stepsAhead);
            if (remote.isPresent()) {
                JsonNode n = remote.get();
                return new ForecastResult(
                        deviceName,
                        metricName,
                        n.path("predicted_value").asDouble(),
                        n.path("confidence_interval_low").asDouble(),
                        n.path("confidence_interval_high").asDouble(),
                        stepsAhead,
                        n.path("summary").asText(),
                        n.path("model_version").asText("python-trend-v1")
                );
            }
        }

        // Ordinary least squares linear trend + residual standard error interval
        int n = values.size();
        double sumX = 0, sumY = 0, sumXY = 0, sumXX = 0;
        for (int i = 0; i < n; i++) {
            sumX += i;
            sumY += values.get(i);
            sumXY += i * values.get(i);
            sumXX += i * i;
        }
        double denom = n * sumXX - sumX * sumX;
        double slope = denom != 0 ? (n * sumXY - sumX * sumY) / denom : 0.0;
        double intercept = (sumY - slope * sumX) / n;

        double targetX = (n - 1) + stepsAhead;
        double predicted = intercept + slope * targetX;

        double sqErr = 0;
        for (int i = 0; i < n; i++) {
            double fit = intercept + slope * i;
            sqErr += Math.pow(values.get(i) - fit, 2);
        }
        double rmse = Math.sqrt(sqErr / Math.max(1, n - 2));
        double margin = 1.96 * rmse;
        double low = predicted - margin;
        double high = predicted + margin;

        String summary = String.format("Forecast +%d intervals: %.2f (95%% CI: [%.2f, %.2f])",
                stepsAhead, predicted, low, high);
        return new ForecastResult(deviceName, metricName, predicted, low, high,
                stepsAhead, summary, "Java Linear Trend v1");
    }

    public record ForecastResult(
            String deviceName,
            String metricName,
            double predictedValue,
            double confidenceLow,
            double confidenceHigh,
            int horizonIntervals,
            String summary,
            String modelVersion
    ) {
    }
}
