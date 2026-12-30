package com.neu.CoursePlatform.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;

/**
 * Fixed-origin client for CourseWeave. Only GET /api/auth/me and
 * GET /api/classes/student are reachable; redirects are never followed and
 * the forwarded bearer token is never logged.
 */
@Component
public class CourseWeaveClient {
    private static final String ME_PATH = "/api/auth/me";
    private static final String STUDENT_CLASSES_PATH = "/api/classes/student";

    public record UpstreamUser(long id, String userType) {}

    public record UpstreamClass(long id, long courseId, String status) {}

    private final ObjectMapper objectMapper;
    private final HttpClient http;
    private final URI baseUri;
    private final String configError;
    private final long readTimeoutMs;

    public CourseWeaveClient(CourseWeaveIntegrationProperties properties, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        long connectMs = properties.getConnectTimeoutMs() > 0 ? properties.getConnectTimeoutMs() : 2000;
        long readMs = properties.getReadTimeoutMs() > 0 ? properties.getReadTimeoutMs() : 5000;
        this.readTimeoutMs = readMs;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectMs))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        URI parsed = null;
        String error = null;
        try {
            parsed = validateBaseUrl(properties.getBaseUrl());
        } catch (IntegrationException ex) {
            error = ex.getMessage();
        }
        this.baseUri = parsed;
        this.configError = error;
    }

    public void ensureConfigured() {
        if (configError != null) {
            throw new IntegrationException(503, configError);
        }
    }

    public UpstreamUser fetchUser(String token) {
        JsonNode data = getData(ME_PATH, token);
        if (!data.isObject()) {
            throw malformed();
        }
        long id = positiveLong(data.get("id"));
        JsonNode type = data.get("userType");
        if (type == null || !type.isTextual() || type.asText().isBlank()) {
            throw malformed();
        }
        return new UpstreamUser(id, type.asText());
    }

    public Optional<UpstreamClass> findStudentClass(String token, long classId) {
        JsonNode data = getData(STUDENT_CLASSES_PATH, token);
        if (!data.isArray()) {
            throw malformed();
        }
        for (JsonNode item : data) {
            if (!item.isObject()) {
                throw malformed();
            }
            JsonNode idNode = item.get("id");
            if (idNode == null || !idNode.isIntegralNumber() || !idNode.canConvertToLong()) {
                throw malformed();
            }
            if (idNode.longValue() != classId) {
                continue;
            }
            JsonNode status = item.get("status");
            if (status == null || !status.isTextual() || status.asText().isBlank()) {
                throw malformed();
            }
            long courseId = positiveLong(item.get("courseId"));
            return Optional.of(new UpstreamClass(classId, courseId, status.asText()));
        }
        return Optional.empty();
    }

    private JsonNode getData(String path, String token) {
        ensureConfigured();
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(baseUri.resolve(path))
                    .timeout(Duration.ofMillis(readTimeoutMs))
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
        } catch (IllegalArgumentException ex) {
            throw new IntegrationException(401, "登录凭证格式无效，请重新登录文枢");
        }
        HttpResponse<byte[]> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (java.net.http.HttpTimeoutException ex) {
            throw new IntegrationException(503, "文枢服务响应超时，请稍后重试");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IntegrationException(503, "文枢服务暂时不可用，请稍后重试");
        } catch (IOException | IllegalArgumentException ex) {
            throw new IntegrationException(503, "文枢服务暂时不可用，请检查网络后重试");
        }
        int status = response.statusCode();
        if (status == 401) {
            throw new IntegrationException(401, "文枢登录已失效，请重新登录");
        }
        if (status == 403) {
            throw new IntegrationException(403, "无权访问文枢课程数据");
        }
        if (status < 200 || status >= 300) {
            throw new IntegrationException(503, "文枢服务暂时不可用，请稍后重试");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(response.body());
        } catch (IOException ex) {
            throw new IntegrationException(503, "文枢服务响应异常，请稍后重试");
        }
        if (root == null || !root.isObject()) {
            throw malformed();
        }
        JsonNode codeNode = root.get("code");
        if (codeNode == null || !codeNode.isIntegralNumber() || !codeNode.canConvertToInt()) {
            throw malformed();
        }
        int code = codeNode.intValue();
        if (code == 401) {
            throw new IntegrationException(401, "文枢登录已失效，请重新登录");
        }
        if (code == 403) {
            throw new IntegrationException(403, "无权访问文枢课程数据");
        }
        if (code != 200) {
            throw malformed();
        }
        JsonNode data = root.get("data");
        if (data == null || data.isNull()) {
            throw malformed();
        }
        return data;
    }

    private static long positiveLong(JsonNode value) {
        if (value == null || !value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() <= 0) {
            throw malformed();
        }
        return value.longValue();
    }

    private static IntegrationException malformed() {
        return new IntegrationException(503, "文枢服务响应异常，请稍后重试");
    }

    private static URI validateBaseUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IntegrationException(503, "文枢联通地址未配置");
        }
        URI uri;
        try {
            uri = new URI(raw.trim());
        } catch (URISyntaxException ex) {
            throw new IntegrationException(503, "文枢联通地址配置无效");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        boolean schemeOk = "http".equals(scheme) || "https".equals(scheme);
        if (!schemeOk || uri.getHost() == null || uri.getHost().isBlank()
                || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IntegrationException(503, "文枢联通地址配置无效");
        }
        String path = uri.getRawPath();
        if (path != null && !path.isEmpty() && !"/".equals(path)) {
            throw new IntegrationException(503, "文枢联通地址配置无效");
        }
        try {
            return new URI(scheme, null, uri.getHost(), uri.getPort(), null, null, null);
        } catch (URISyntaxException ex) {
            throw new IntegrationException(503, "文枢联通地址配置无效");
        }
    }
}
