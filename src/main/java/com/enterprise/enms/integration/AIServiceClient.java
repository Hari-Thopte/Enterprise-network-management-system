package com.enterprise.enms.integration;

import com.enterprise.enms.ai.AIRequest;
import com.enterprise.enms.ai.AIResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * HTTP/JSON client for communicating with the optional Python FastAPI ML &amp; AI service.
 */
public class AIServiceClient {

    private final String baseUrl;
    private final HttpClient httpClient;
    private final ObjectMapper mapper;

    public AIServiceClient() {
        this("http://127.0.0.1:8000");
    }

    public AIServiceClient(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        this.mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    public boolean isHealthy() {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/health"))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            return resp.statusCode() == 200;
        } catch (Exception ex) {
            return false;
        }
    }

    public Optional<AIResponse> diagnose(AIRequest request) {
        try {
            String body = mapper.writeValueAsString(request);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/diagnose"))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                return Optional.empty();
            }
            return Optional.of(parseAiResponse(resp.body()));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public Optional<JsonNode> detectAnomalies(String deviceName, String metricName, List<Double> values) {
        return postJson("/anomaly", Map.of(
                "device_name", deviceName,
                "metric_name", metricName,
                "values", values
        ));
    }

    public Optional<JsonNode> forecast(String deviceName, String metricName, List<Double> values, int stepsAhead) {
        return postJson("/forecast", Map.of(
                "device_name", deviceName,
                "metric_name", metricName,
                "values", values,
                "steps_ahead", stepsAhead
        ));
    }

    private Optional<JsonNode> postJson(String path, Object payload) {
        try {
            String body = mapper.writeValueAsString(payload);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                return Optional.empty();
            }
            return Optional.of(mapper.readTree(resp.body()));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private AIResponse parseAiResponse(String json) throws Exception {
        JsonNode root = mapper.readTree(json);
        List<AIResponse.ProbableCause> causes = new ArrayList<>();
        for (JsonNode c : root.path("probable_causes")) {
            List<String> ev = new ArrayList<>();
            for (JsonNode e : c.path("evidence")) {
                ev.add(e.asText());
            }
            causes.add(new AIResponse.ProbableCause(
                    c.path("cause").asText(),
                    ev,
                    c.path("confidence").asText("moderate")
            ));
        }
        List<String> actions = new ArrayList<>();
        for (JsonNode a : root.path("recommended_actions")) {
            actions.add(a.asText());
        }
        return new AIResponse(causes, actions, true, "Python AI Service");
    }
}
