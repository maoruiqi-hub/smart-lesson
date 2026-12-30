package com.neu.CoursePlatform.integration;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.entity.Student;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Same-origin session exchange endpoints used by CourseWeave and the camp frontend. */
@RestController
@RequestMapping("/api/integration")
public class CourseWeaveIntegrationController {
    private static final Logger log = LoggerFactory.getLogger(CourseWeaveIntegrationController.class);
    private static final Set<String> ALLOWED_ORIGINS = Set.of(
            "http://127.0.0.1:5173",
            "http://127.0.0.1:3000"
    );
    private static final int MAX_BODY_BYTES = 4096;

    private final CourseWeaveIntegrationService service;
    private final CourseWeaveIntegrationProperties properties;
    private final ObjectMapper objectMapper;
    private final String contextPath;

    public CourseWeaveIntegrationController(CourseWeaveIntegrationService service,
                                            CourseWeaveIntegrationProperties properties,
                                            ObjectMapper objectMapper,
                                            @Value("${server.servlet.context-path:/practical-training}") String contextPath) {
        this.service = service;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.contextPath = contextPath == null || contextPath.isBlank() ? "/practical-training" : contextPath;
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public static final class Envelope {
        private final int code;
        private final String message;
        private final Object data;

        public Envelope(int code, String message, Object data) {
            this.code = code;
            this.message = message;
            this.data = data;
        }

        public int getCode() {
            return code;
        }

        public String getMessage() {
            return message;
        }

        public Object getData() {
            return data;
        }
    }

    @PostMapping("/session")
    public ResponseEntity<Envelope> createSession(HttpServletRequest request) {
        if (!originAllowed(request, true)) {
            return fail(403, "请求来源不被允许");
        }
        // Unavailable linkage must not disturb an independent local game session.
        try {
            service.requireAvailable();
        } catch (IntegrationException ex) {
            return fail(ex.status(), ex.getMessage());
        }
        // Any exchange attempt first drops the previous linked session; a failed
        // validation must leave the browser logged out rather than stale.
        HttpSession previous = request.getSession(false);
        if (previous != null) {
            invalidateQuietly(previous);
        }
        try {
            String token = bearerToken(request.getHeader("Authorization"));
            long classId = parseClassId(readBody(request));
            CourseWeaveIntegrationService.Resolved resolved = service.establish(token, classId);
            HttpSession session = request.getSession(true);
            session.removeAttribute("teacher");
            session.setAttribute("student", resolved.sessionStudent());
            session.setAttribute(CourseWeaveSession.ATTRIBUTE, resolved.session());
            return ok(resolved.response());
        } catch (IntegrationException ex) {
            return fail(ex.status(), ex.getMessage());
        }
    }

    @GetMapping("/session")
    public ResponseEntity<Envelope> getSession(HttpServletRequest request) {
        if (!originAllowed(request, false)) {
            return fail(403, "请求来源不被允许");
        }
        try {
            service.requireAvailable();
        } catch (IntegrationException ex) {
            return fail(ex.status(), ex.getMessage());
        }
        HttpSession session = request.getSession(false);
        if (session == null) {
            return fail(401, "联通会话不存在，请从文枢重新进入");
        }
        Object marker = session.getAttribute(CourseWeaveSession.ATTRIBUTE);
        if (!(marker instanceof CourseWeaveSession stored)) {
            return fail(401, "联通会话不存在，请从文枢重新进入");
        }
        Object studentObj = session.getAttribute("student");
        if (session.getAttribute("teacher") != null
                || !(studentObj instanceof Student student)
                || !stored.studentNo().equals(student.getStudentNo())) {
            invalidateQuietly(session);
            return fail(401, "联通身份已失效，请从文枢重新登录");
        }
        try {
            CourseWeaveIntegrationService.Resolved resolved = service.verify(stored);
            return ok(resolved.response());
        } catch (IntegrationException ex) {
            if (ex.status() != 503) {
                invalidateQuietly(session);
            }
            return fail(ex.status(), ex.getMessage());
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Envelope> logout(HttpServletRequest request, HttpServletResponse response) {
        if (!originAllowed(request, true)) {
            return fail(403, "请求来源不被允许");
        }
        HttpSession session = request.getSession(false);
        if (session != null) {
            invalidateQuietly(session);
        }
        clearSessionCookie(response);
        return ok(null);
    }

    @ExceptionHandler(IntegrationException.class)
    public ResponseEntity<Envelope> handleIntegrationError(IntegrationException ex) {
        return fail(ex.status(), ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Envelope> handleUnexpected(Exception ex) {
        log.error("CourseWeave integration request failed type={}", ex.getClass().getSimpleName());
        return fail(500, "服务器内部错误，请稍后重试");
    }

    private boolean originAllowed(HttpServletRequest request, boolean required) {
        String origin = request.getHeader("Origin");
        if (origin == null || origin.isEmpty()) {
            return !required;
        }
        return ALLOWED_ORIGINS.contains(origin);
    }

    private String bearerToken(String header) {
        if (header == null || header.isBlank()) {
            throw new IntegrationException(401, "请先登录文枢");
        }
        if (!header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw new IntegrationException(401, "登录凭证格式无效，请重新登录文枢");
        }
        String token = header.substring(7);
        if (token.isEmpty() || token.chars().anyMatch(ch -> ch <= 0x20 || ch >= 0x7f)) {
            throw new IntegrationException(401, "登录凭证格式无效，请重新登录文枢");
        }
        return token;
    }

    private long parseClassId(String body) {
        if (body.isBlank()) {
            throw new IntegrationException(400, "请求体不能为空");
        }
        JsonNode node;
        try {
            node = objectMapper.reader()
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(body);
        } catch (JsonProcessingException ex) {
            throw new IntegrationException(400, "请求体不是有效 JSON");
        }
        if (node == null || !node.isObject()) {
            throw new IntegrationException(400, "请求体必须是仅含 classId 的 JSON 对象");
        }
        if (node.size() != 1 || !node.has("classId")) {
            throw new IntegrationException(400, "请求体仅支持正整数 classId");
        }
        JsonNode classId = node.get("classId");
        if (classId == null || !classId.isIntegralNumber() || !classId.canConvertToLong()
                || classId.longValue() <= 0) {
            throw new IntegrationException(400, "classId 必须为正整数");
        }
        return classId.longValue();
    }

    private String readBody(HttpServletRequest request) {
        try {
            byte[] bytes = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
            if (bytes.length > MAX_BODY_BYTES) {
                throw new IntegrationException(400, "请求体过大");
            }
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IntegrationException(400, "无法读取请求体");
        }
    }

    private void clearSessionCookie(HttpServletResponse response) {
        String cookieName = properties.isEnabled() ? "CAMP_SESSION" : "JSESSIONID";
        ResponseCookie cookie = ResponseCookie.from(cookieName, "")
                .path(contextPath)
                .maxAge(0)
                .httpOnly(true)
                .sameSite("Lax")
                .secure(false)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private ResponseEntity<Envelope> ok(Object data) {
        return respond(200, new Envelope(200, "success", data));
    }

    private ResponseEntity<Envelope> fail(int status, String message) {
        return respond(status, new Envelope(status, message, null));
    }

    private ResponseEntity<Envelope> respond(int status, Envelope body) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.PRAGMA, "no-cache")
                .body(body);
    }

    private static void invalidateQuietly(HttpSession session) {
        try {
            session.invalidate();
        } catch (IllegalStateException ignored) {
            // Already invalidated by a concurrent request.
        }
    }
}
