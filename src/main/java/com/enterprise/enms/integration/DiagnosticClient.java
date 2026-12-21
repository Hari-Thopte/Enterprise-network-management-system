package com.enterprise.enms.integration;

import com.enterprise.enms.ai.AIRequest;
import com.enterprise.enms.ai.AIResponse;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Optional;

/**
 * Abstraction for the external Python FastAPI ML &amp; AI diagnostic service.
 */
public interface DiagnosticClient {

    boolean isHealthy();

    Optional<AIResponse> diagnose(AIRequest request);

    Optional<JsonNode> detectAnomalies(String deviceName, String metricName, List<Double> values);

    Optional<JsonNode> forecast(String deviceName, String metricName, List<Double> values, int stepsAhead);
}
