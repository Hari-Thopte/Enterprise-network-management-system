package com.enterprise.enms.integration;

import com.enterprise.enms.ai.AIRequest;
import com.enterprise.enms.ai.AIResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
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
 * Includes bounded connect/request timeouts, single transient retry, and graceful fallback.
 */
public class AIServiceClient implements DiagnosticClient {

    private static final Logger log = LoggerFactory.getLogger(AIServiceClient.class);
    private static final String DEFAULT_AI_URL = "http://127.0.0.1:8000";
    private static final int MAX_ATTEMPTS = 2;

    private final String baseUrl;
    private final HttpClient httpClient;
    private final ObjectMapper mapper;
    private final Duration requestTimeout;

    public AIServiceClient() {
        this(resolveBaseUrl());
    }

    public AIServiceClient(String baseUrl) {
        this(baseUrl, Duration.ofSeconds(2), Duration.ofSeconds(5));
    }

    public AIServiceClient(String baseUrl, Duration connectTimeout, Duration requestTimeout) {
        String clean = (baseUrl == null || baseUrl.isBlank()) ? DEFAULT_AI_URL : baseUrl.trim();
        this.baseUrl = clean.endsWith("/") ? clean.substring(0, clean.length() - 1) : clean;
        this.requestTimeout = requestTimeout;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .build();
        this.mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    private static String resolveBaseUrl() {
        String envUrl = System.getenv("ENMS_AI_URL");
        if (envUrl != null && !envUrl.isBlank()) {
            return envUrl;
        }
        String legacyUrl = System.getenv("AI_SERVICE_URL");
        if (legacyUrl != null && !legacyUrl.isBlank()) {
            return legacyUrl;
        }
        return DEFAULT_AI_URL;
    }

    @Override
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
            log.debug("Python AI health check unreachable at {}: {}", baseUrl, ex.getMessage());
            return false;
        }
    }

    @Override
    public Optional<AIResponse> diagnose(AIRequest request) {
        try {
            String body = mapper.writeValueAsString(request);
            HttpResponse<String> resp = sendPostWithRetry("/diagnose", body);
            if (resp != null && resp.statusCode() == 200) {
                return Optional.of(parseAiResponse(resp.body()));
            }
        } catch (Exception ex) {
            log.warn("AI /diagnose failed ({}); falling back to Java local engine", ex.getMessage());
        }
        return Optional.empty();
    }

    @Override
    public Optional<JsonNode> detectAnomalies(String deviceName, String metricName, List<Double> values) {
        return postJson("/anomaly", Map.of(
                "device_name", deviceName,
                "metric_name", metricName,
                "values", values
        ));
    }

    @Override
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
            HttpResponse<String> resp = sendPostWithRetry(path, body);
            if (resp != null && resp.statusCode() == 200) {
                return Optional.of(mapper.readTree(resp.body()));
            }
        } catch (Exception ex) {
            log.debug("AI {} call failed ({}); using Java fallback", path, ex.getMessage());
        }
        return Optional.empty();
    }

    private HttpResponse<String> sendPostWithRetry(String path, String jsonBody) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(requestTimeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        IOException lastEx = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() < 500 || attempt == MAX_ATTEMPTS) {
                    return resp;
                }
                log.debug("AI {} returned HTTP {}, retrying (attempt {}/{})", path, resp.statusCode(), attempt, MAX_ATTEMPTS);
            } catch (IOException ex) {
                lastEx = ex;
                if (attempt == MAX_ATTEMPTS) {
                    throw ex;
                }
                Thread.sleep(150L * attempt);
            }
        }
        if (lastEx != null) {
            throw lastEx;
        }
        return null;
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
        boolean approval = root.path("requires_human_approval").asBoolean(true);
        String source = root.path("engine_source").asText("Python FastAPI AI Engine");
        return new AIResponse(causes, actions, approval, source);
    }

    public String getBaseUrl() {
        return baseUrl;
    }
}
