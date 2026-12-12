package com.enterprise.enms.collectors;

import com.enterprise.enms.models.NetworkMetric;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpURLConnection;
import java.net.PasswordAuthentication;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Checks HTTP/RESTCONF service availability using URL, URLConnection, HttpURLConnection,
 * CookieHandler/CookieManager, and Authenticator.
 */
public class HttpServiceCollector implements NetworkCollector {

    private final CookieManager cookieManager;

    public HttpServiceCollector() {
        this.cookieManager = new CookieManager();
        this.cookieManager.setCookiePolicy(CookiePolicy.ACCEPT_ALL);
        CookieHandler.setDefault(this.cookieManager);
    }

    @Override
    public String getProtocolName() {
        return "HTTP/RESTCONF";
    }

    @Override
    public CollectorResult collect(String targetUrlOrHost, Map<String, String> options) {
        String targetUrl = normalizeUrl(targetUrlOrHost, options);
        int timeoutMs = parseInt(options != null ? options.get("timeoutMs") : null, 2500);
        String username = options != null ? options.get("username") : null;
        String password = options != null ? options.get("password") : null;

        if (username != null && !username.isBlank() && password != null) {
            Authenticator.setDefault(new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    return new PasswordAuthentication(username, password.toCharArray());
                }
            });
        }

        long startNs = System.nanoTime();
        HttpURLConnection conn = null;
        try {
            URL url = URI.create(targetUrl).toURL();
            URLConnection rawConn = url.openConnection();
            if (!(rawConn instanceof HttpURLConnection httpConn)) {
                return new CollectorResult(false, getProtocolName(),
                        "Unsupported URL scheme: " + targetUrl, List.of(), Map.of());
            }
            conn = httpConn;
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);

            int status = conn.getResponseCode();
            double latencyMs = (System.nanoTime() - startNs) / 1_000_000.0;
            String bodyPreview = readPreview(conn, status);

            boolean ok = status >= 200 && status < 400;
            int cookieCount = cookieManager.getCookieStore().getCookies().size();
            return new CollectorResult(
                    ok,
                    getProtocolName(),
                    String.format("HTTP %d from %s (%.1f ms, cookies=%d)", status, targetUrl, latencyMs, cookieCount),
                    List.of(new NetworkMetric(url.getHost(), "http", "latency_ms", latencyMs, "ms", "HTTP")),
                    Map.of(
                            "statusCode", String.valueOf(status),
                            "cookieCount", String.valueOf(cookieCount),
                            "preview", bodyPreview
                    )
            );
        } catch (IOException | IllegalArgumentException ex) {
            return new CollectorResult(false, getProtocolName(),
                    "HTTP check failed for " + targetUrl + ": " + ex.getMessage(),
                    List.of(), Map.of());
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    public CookieManager getCookieManager() {
        return cookieManager;
    }

    private static String normalizeUrl(String target, Map<String, String> options) {
        if (target == null || target.isBlank()) {
            return "http://127.0.0.1:8000/health";
        }
        String trimmed = target.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        String port = options != null && options.get("port") != null && !options.get("port").isBlank()
                ? options.get("port").trim() : "80";
        return "http://" + trimmed + ":" + port + "/";
    }

    private static String readPreview(HttpURLConnection conn, int status) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                status >= 400 && conn.getErrorStream() != null ? conn.getErrorStream() : conn.getInputStream(),
                StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            return line != null ? line.substring(0, Math.min(120, line.length())) : "";
        } catch (IOException ex) {
            return "";
        }
    }

    private static int parseInt(String val, int fallback) {
        if (val == null || val.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
