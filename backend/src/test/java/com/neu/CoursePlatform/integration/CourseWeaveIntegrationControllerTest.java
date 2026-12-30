package com.neu.CoursePlatform.integration;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.student.StudentStudySchema;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.servlet.context-path=/practical-training",
        "spring.datasource.url=jdbc:h2:mem:courseweave_it;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.sql.init.mode=always",
        "spring.sql.init.data-locations=classpath:study-demo.sql",
        "app.performance-indexes.enabled=false",
        "T62_CURRICULUM_URL=",
        "agentic.mode=mock",
        "courseweave.enabled=true",
        "courseweave.connect-timeout-ms=500",
        "courseweave.read-timeout-ms=600"
})
class CourseWeaveIntegrationControllerTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String ORIGIN_WEB = "http://127.0.0.1:5173";
    private static final String ORIGIN_CAMP = "http://127.0.0.1:3000";
    private static final Path BINDINGS_FILE;
    private static final HttpServer UPSTREAM;
    private static final int UPSTREAM_PORT;
    private static final List<RecordedCall> CALLS = Collections.synchronizedList(new ArrayList<>());
    private static volatile StubHandler handler;

    private static final Map<Long, UserFixture> FIXTURES = Map.of(
            700001L, new UserFixture("STUDENT", List.of(new ClassFixture(700, 700, "OPEN"))),
            42001L, new UserFixture("STUDENT", List.of(
                    new ClassFixture(700, 700, "OPEN"),
                    new ClassFixture(701, 700, "OPEN"))),
            700003L, new UserFixture("STUDENT", List.of(new ClassFixture(700, 700, "OPEN"))),
            999001L, new UserFixture("STUDENT", List.of(new ClassFixture(700, 700, "OPEN"))),
            999002L, new UserFixture("STUDENT", List.of(new ClassFixture(700, 700, "OPEN"))),
            999003L, new UserFixture("TEACHER", List.of(new ClassFixture(700, 700, "OPEN"))),
            999004L, new UserFixture("STUDENT", List.of(new ClassFixture(700, 999, "OPEN"))),
            999005L, new UserFixture("STUDENT", List.of(new ClassFixture(701, 700, "OPEN"))),
            999006L, new UserFixture("STUDENT", List.of(new ClassFixture(700, 700, "CLOSED")))
    );

    static {
        try {
            BINDINGS_FILE = Files.createTempFile("courseweave-bindings-", ".json");
            Files.writeString(BINDINGS_FILE, """
                    {"bindings":[
                      {"userId":700001,"classId":700,"courseId":700,"studentNo":"7701","courseCode":"1"},
                      {"userId":42001,"classId":700,"courseId":700,"studentNo":"7702","courseCode":"1"},
                      {"userId":42001,"classId":701,"courseId":700,"studentNo":"7702","courseCode":"1"},
                      {"userId":999001,"classId":700,"courseId":700,"studentNo":"9999","courseCode":"1"},
                      {"userId":999002,"classId":700,"courseId":700,"studentNo":"7703","courseCode":"missing"}
                    ]}
                    """);
            BINDINGS_FILE.toFile().deleteOnExit();
            handler = CourseWeaveIntegrationControllerTest::defaultUpstream;
            UPSTREAM = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            UPSTREAM.setExecutor(Executors.newCachedThreadPool());
            UPSTREAM.createContext("/", CourseWeaveIntegrationControllerTest::serveUpstream);
            UPSTREAM.start();
            UPSTREAM_PORT = UPSTREAM.getAddress().getPort();
        } catch (Exception ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        StudentStudySchema.register(registry);
        registry.add("courseweave.base-url", () -> "http://127.0.0.1:" + UPSTREAM_PORT);
        registry.add("courseweave.bindings-file", () -> BINDINGS_FILE.toString());
    }

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate db;

    @BeforeEach
    void reset() {
        handler = CourseWeaveIntegrationControllerTest::defaultUpstream;
        CALLS.clear();
        Integer count = db.queryForObject("select count(*) from student where student_no='7703'", Integer.class);
        if (count != null && count == 0) {
            db.update("insert into student(student_no,name,username,password) values " +
                    "('7703','第三位同学','study7703','StudyDemo7703')");
        }
    }

    @AfterAll
    static void stopUpstream() {
        UPSTREAM.stop(0);
    }

    @Test
    void exchangesSessionForBoundStudentAndReusesItForGameRequests() throws Exception {
        CampBrowser browser = new CampBrowser(port);
        Response created = browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-700001", ORIGIN_WEB, false);
        assertSuccess(created, 700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);
        assertNoStore(created);
        assertFalse(created.rawBody().contains("user-700001"));
        String setCookie = created.setCookies().stream()
                .filter(value -> value.startsWith("CAMP_SESSION="))
                .findFirst().orElseThrow();
        assertTrue(setCookie.contains("Path=/practical-training"), setCookie);
        String lowerCookie = setCookie.toLowerCase(Locale.ROOT);
        assertTrue(lowerCookie.contains("httponly"), setCookie);
        assertTrue(lowerCookie.contains("samesite=lax"), setCookie);
        assertFalse(lowerCookie.contains("secure"), setCookie);
        assertNotNull(browser.cookie);
        assertTrue(browser.cookie.startsWith("CAMP_SESSION="));
        assertEquals(2, CALLS.size());
        assertEquals(List.of("/api/auth/me", "/api/classes/student"),
                CALLS.stream().map(RecordedCall::path).toList());
        for (RecordedCall call : CALLS) {
            assertEquals("GET", call.method());
            assertEquals("Bearer user-700001", call.authorization());
        }

        Response restored = browser.send("GET", "/api/integration/session", null, null, null, true);
        assertSuccess(restored, 700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);
        assertNoStore(restored);

        Response protectedGame = browser.send("GET", "/api/courses/1", null, null, null, true);
        assertEquals(200, protectedGame.status());
        assertEquals(200, protectedGame.json().get("code").asInt());
        assertEquals("Python 序列基础", protectedGame.json().get("data").get("courseName").asText());
        assertTrue(CALLS.size() >= 6);
        for (RecordedCall call : CALLS) {
            assertEquals("GET", call.method());
            assertTrue(call.path().equals("/api/auth/me") || call.path().equals("/api/classes/student"));
            assertEquals("Bearer user-700001", call.authorization());
        }
    }

    @Test
    void multiClassAndAccountSwitchesInvalidateOldSession() throws Exception {
        CampBrowser browser = new CampBrowser(port);
        Response first = browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-42001", ORIGIN_CAMP, false);
        assertSuccess(first, 42001L, "7702", "第二位同学", "1", "Python 序列基础", 700, 700);
        String oldCookie = browser.cookie;

        Response switchedClass = browser.send("POST", "/api/integration/session", "{\"classId\":701}",
                "Bearer user-42001", ORIGIN_CAMP, false);
        assertSuccess(switchedClass, 42001L, "7702", "第二位同学", "1", "Python 序列基础", 701, 700);
        assertNotEquals(oldCookie, browser.cookie);
        CampBrowser stale = new CampBrowser(port);
        stale.cookie = oldCookie;
        assertError(stale.send("GET", "/api/integration/session", null, null, null, true), 401);
        assertError(stale.send("GET", "/api/courses/1", null, null, null, true), 401);

        Response switchedUser = browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-700001", ORIGIN_WEB, false);
        assertSuccess(switchedUser, 700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);
        CampBrowser staleClass = new CampBrowser(port);
        staleClass.cookie = oldCookie;
        assertError(staleClass.send("GET", "/api/integration/session", null, null, null, true), 401);
    }

    @Test
    void failedExchangeKeepsPreviousSessionInvalidated() throws Exception {
        CampBrowser browser = new CampBrowser(port);
        assertSuccess(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-700001", ORIGIN_WEB, false),
                700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);
        String oldCookie = browser.cookie;

        Response unboundClass = browser.send("POST", "/api/integration/session", "{\"classId\":999}",
                "Bearer user-700001", ORIGIN_WEB, false);
        assertError(unboundClass, 403);

        CampBrowser stale = new CampBrowser(port);
        stale.cookie = oldCookie;
        assertError(stale.send("GET", "/api/integration/session", null, null, null, true), 401);
        assertError(stale.send("GET", "/api/courses/1", null, null, null, true), 401);

        Response badToken = browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-123456", ORIGIN_WEB, false);
        assertError(badToken, 401);
    }

    @Test
    void unboundAndMissingTargetsReturn404() throws Exception {
        CampBrowser browser = new CampBrowser(port);
        assertError(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-700003", ORIGIN_WEB, false), 404);
        assertError(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-999001", ORIGIN_WEB, false), 404);
        assertError(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-999002", ORIGIN_WEB, false), 404);
        assertError(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-999004", ORIGIN_WEB, false), 404);
    }

    @Test
    void rejectsNonStudentsForeignClassesAndUntrustedOrigins() throws Exception {
        CampBrowser browser = new CampBrowser(port);
        assertError(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-999003", ORIGIN_WEB, false), 403);
        assertError(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-999005", ORIGIN_WEB, false), 403);
        assertError(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-999006", ORIGIN_WEB, false), 403);
        assertError(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-700001", null, true), 403);
        assertError(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-700001", "http://localhost:5173", false), 403);
        assertError(browser.send("POST", "/api/integration/logout", null,
                "Bearer user-700001", null, true), 403);

        Response created = browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-700001", ORIGIN_WEB, false);
        assertSuccess(created, 700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);
        assertError(browser.send("GET", "/api/integration/session", null, null,
                "http://evil.example", false), 403);
        assertSuccess(browser.send("GET", "/api/integration/session", null, null, null, true),
                700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);
    }

    @Test
    void validatesRequestParametersAndAuthorization() throws Exception {
        CampBrowser browser = new CampBrowser(port);
        String[] invalidBodies = {
                null, "", "{}", "{\"classId\":0}", "{\"classId\":-1}", "{\"classId\":\"700\"}",
                "{\"classId\":700.0}", "{\"classId\":700,\"extra\":1}", "{\"classId\":700}junk", "{", "[]"
        };
        for (String body : invalidBodies) {
            Response response = browser.send("POST", "/api/integration/session", body,
                    "Bearer user-700001", ORIGIN_WEB, false);
            assertError(response, 400);
            assertNoStore(response);
        }
        assertError(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                null, ORIGIN_WEB, false), 401);
        assertError(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Basic abc", ORIGIN_WEB, false), 401);
        assertError(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer ", ORIGIN_WEB, false), 401);
        assertError(browser.send("GET", "/api/integration/session", null, null, null, true), 401);
    }

    @Test
    void upstreamExpiryInvalidatesSessionAndProtectedRequests() throws Exception {
        CampBrowser browser = new CampBrowser(port);
        assertSuccess(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-700001", ORIGIN_WEB, false),
                700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);
        String cookie = browser.cookie;

        handler = (method, path, authorization) -> "/api/auth/me".equals(path)
                ? new StubResponse(200, "{\"code\":401,\"message\":\"未登录或登录已过期\"}")
                : defaultUpstream(method, path, authorization);
        assertError(browser.send("GET", "/api/integration/session", null, null, null, true), 401);

        handler = CourseWeaveIntegrationControllerTest::defaultUpstream;
        CampBrowser stale = new CampBrowser(port);
        stale.cookie = cookie;
        assertError(stale.send("GET", "/api/integration/session", null, null, null, true), 401);

        CampBrowser protectedBrowser = new CampBrowser(port);
        assertSuccess(protectedBrowser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-700001", ORIGIN_WEB, false),
                700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);
        String protectedCookie = protectedBrowser.cookie;
        handler = (method, path, authorization) -> "/api/auth/me".equals(path)
                ? new StubResponse(401, "{\"code\":401,\"message\":\"请重新登录\"}")
                : defaultUpstream(method, path, authorization);
        assertError(protectedBrowser.send("GET", "/api/courses/1", null, null, null, true), 401);
        handler = CourseWeaveIntegrationControllerTest::defaultUpstream;
        CampBrowser staleProtected = new CampBrowser(port);
        staleProtected.cookie = protectedCookie;
        assertError(staleProtected.send("GET", "/api/courses/1", null, null, null, true), 401);
    }

    @Test
    void upstreamUnavailableIsRetryableAndKeepsSession() throws Exception {
        CampBrowser browser = new CampBrowser(port);
        assertSuccess(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-700001", ORIGIN_WEB, false),
                700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);

        handler = (method, path, authorization) -> new StubResponse(500, "{\"code\":500,\"message\":\"boom\"}");
        assertError(browser.send("GET", "/api/integration/session", null, null, null, true), 503);
        assertError(browser.send("GET", "/api/courses/1", null, null, null, true), 503);

        handler = (method, path, authorization) -> "/api/auth/me".equals(path)
                ? new StubResponse(200, "not-json")
                : defaultUpstream(method, path, authorization);
        assertError(browser.send("GET", "/api/integration/session", null, null, null, true), 503);

        handler = (method, path, authorization) -> "/api/auth/me".equals(path)
                ? new StubResponse(200, "{\"code\":200,\"message\":\"success\",\"data\":{\"id\":700001}}")
                : defaultUpstream(method, path, authorization);
        assertError(browser.send("GET", "/api/integration/session", null, null, null, true), 503);

        handler = CourseWeaveIntegrationControllerTest::defaultUpstream;
        assertSuccess(browser.send("GET", "/api/integration/session", null, null, null, true),
                700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);
        Response protectedGame = browser.send("GET", "/api/courses/1", null, null, null, true);
        assertEquals(200, protectedGame.status());
        assertEquals(200, protectedGame.json().get("code").asInt());
    }

    @Test
    void upstreamRedirectsAreNotFollowedAndTimeoutsAreBounded() throws Exception {
        CampBrowser browser = new CampBrowser(port);
        assertSuccess(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-700001", ORIGIN_WEB, false),
                700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);
        CALLS.clear();

        handler = (method, path, authorization) -> "/api/auth/me".equals(path)
                ? new StubResponse(302, "", Map.of("Location", "http://127.0.0.1:" + UPSTREAM_PORT + "/api/evil"), 0)
                : defaultUpstream(method, path, authorization);
        assertError(browser.send("GET", "/api/integration/session", null, null, null, true), 503);
        assertTrue(CALLS.stream().noneMatch(call -> "/api/evil".equals(call.path())));

        CALLS.clear();
        handler = (method, path, authorization) -> "/api/auth/me".equals(path)
                ? new StubResponse(200, "{\"code\":200,\"message\":\"success\",\"data\":{\"id\":700001,\"userType\":\"STUDENT\"}}",
                Map.of(), 1500)
                : defaultUpstream(method, path, authorization);
        assertError(browser.send("GET", "/api/integration/session", null, null, null, true), 503);
        assertTrue(CALLS.stream().noneMatch(call -> "/api/evil".equals(call.path())));

        handler = CourseWeaveIntegrationControllerTest::defaultUpstream;
        assertSuccess(browser.send("GET", "/api/integration/session", null, null, null, true),
                700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);
    }

    @Test
    void logoutIsIdempotentAndClearsGameSession() throws Exception {
        CampBrowser browser = new CampBrowser(port);
        assertSuccess(browser.send("POST", "/api/integration/session", "{\"classId\":700}",
                "Bearer user-700001", ORIGIN_WEB, false),
                700001L, "7701", "演示同学", "1", "Python 序列基础", 700, 700);
        String cookie = browser.cookie;

        Response logout = browser.send("POST", "/api/integration/logout", null, null, ORIGIN_CAMP, false);
        assertEquals(200, logout.status());
        assertEquals(200, logout.json().get("code").asInt());
        assertEquals("success", logout.json().get("message").asText());
        assertTrue(logout.json().has("data"));
        assertTrue(logout.json().get("data").isNull());
        assertNoStore(logout);
        String cleared = logout.setCookies().stream()
                .filter(value -> value.startsWith("CAMP_SESSION="))
                .findFirst().orElseThrow();
        assertTrue(cleared.toLowerCase(Locale.ROOT).contains("max-age=0"), cleared);
        assertTrue(cleared.contains("Path=/practical-training"), cleared);

        CampBrowser stale = new CampBrowser(port);
        stale.cookie = cookie;
        assertError(stale.send("GET", "/api/integration/session", null, null, null, true), 401);
        Response secondLogout = stale.send("POST", "/api/integration/logout", null, null, ORIGIN_CAMP, false);
        assertEquals(200, secondLogout.status());
        assertEquals(200, secondLogout.json().get("code").asInt());
        assertTrue(secondLogout.json().get("data").isNull());
        Response noCookieLogout = new CampBrowser(port)
                .send("POST", "/api/integration/logout", null, null, ORIGIN_CAMP, false);
        assertEquals(200, noCookieLogout.status());
    }

    @Test
    void localLoginRemainsIndependentFromIntegrationSession() throws Exception {
        CampBrowser browser = new CampBrowser(port);
        Response login = browser.send("POST", "/api/students/login",
                "{\"username\":\"study7701\",\"password\":\"StudyDemo7701\"}", null, null, true);
        assertEquals(200, login.status());
        assertEquals(200, login.json().get("code").asInt());
        assertNotNull(browser.cookie);
        Response game = browser.send("GET", "/api/courses/1", null, null, null, true);
        assertEquals(200, game.status());
        assertEquals(200, game.json().get("code").asInt());
        assertError(browser.send("GET", "/api/integration/session", null, null, null, true), 401);
        Response stillLocal = browser.send("GET", "/api/courses/1", null, null, null, true);
        assertEquals(200, stillLocal.status());
        assertEquals(200, stillLocal.json().get("code").asInt());
    }

    private static void assertSuccess(Response response, long userId, String studentNo, String name,
                                      String courseCode, String courseName, long classId, long courseId) {
        assertEquals(200, response.status(), response.rawBody());
        assertEquals(200, response.json().get("code").asInt());
        assertEquals("success", response.json().get("message").asText());
        JsonNode data = response.json().get("data");
        assertNotNull(data);
        assertEquals(userId, data.get("userId").asLong());
        assertEquals(studentNo, data.get("studentNo").asText());
        assertEquals(name, data.get("name").asText());
        assertEquals("student", data.get("role").asText());
        assertEquals(courseCode, data.get("courseCode").asText());
        assertEquals(courseName, data.get("courseName").asText());
        assertEquals(classId, data.get("classId").asLong());
        assertEquals(courseId, data.get("courseId").asLong());
    }

    private static void assertError(Response response, int status) {
        assertEquals(status, response.status(), response.rawBody());
        assertNotNull(response.json(), response.rawBody());
        assertEquals(status, response.json().get("code").asInt());
        assertTrue(response.json().has("data"));
        assertTrue(response.json().get("data").isNull());
        assertFalse(response.json().get("message").asText().isBlank());
        assertEquals("no-store", response.cacheControl());
    }

    private static void assertNoStore(Response response) {
        assertEquals("no-store", response.cacheControl());
    }

    private record RecordedCall(String method, String path, String authorization) {}

    private record ClassFixture(long id, long courseId, String status) {}

    private record UserFixture(String userType, List<ClassFixture> classes) {}

    private record StubResponse(int status, String body, Map<String, String> headers, long delayMs) {
        StubResponse(int status, String body) {
            this(status, body, Map.of(), 0);
        }
    }

    @FunctionalInterface
    private interface StubHandler {
        StubResponse handle(String method, String path, String authorization);
    }

    private static void serveUpstream(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        CALLS.add(new RecordedCall(method, path, authorization));
        StubResponse response;
        try {
            response = handler.handle(method, path, authorization);
        } catch (RuntimeException ex) {
            response = new StubResponse(500, "{\"code\":500,\"message\":\"stub failure\"}");
        }
        if (response.delayMs() > 0) {
            try {
                Thread.sleep(response.delayMs());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
        byte[] body = response.body() == null ? new byte[0] : response.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json;charset=UTF-8");
        response.headers().forEach((key, value) -> exchange.getResponseHeaders().add(key, value));
        try {
            exchange.sendResponseHeaders(response.status(), body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                try (OutputStream output = exchange.getResponseBody()) {
                    output.write(body);
                }
            }
        } catch (IOException ignored) {
            // The client may have timed out and closed the connection.
        } finally {
            exchange.close();
        }
    }

    private static StubResponse defaultUpstream(String method, String path, String authorization) {
        if (!"GET".equals(method)) {
            return new StubResponse(405, "{\"code\":405,\"message\":\"method not allowed\"}");
        }
        Long userId = userIdFromAuthorization(authorization);
        UserFixture fixture = userId == null ? null : FIXTURES.get(userId);
        if (fixture == null) {
            return new StubResponse(401, "{\"code\":401,\"message\":\"未登录或登录已过期\"}");
        }
        if ("/api/auth/me".equals(path)) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("id", userId);
            data.put("username", "user" + userId);
            data.put("realName", "同学" + userId);
            data.put("userType", fixture.userType());
            return new StubResponse(200, json(Map.of("code", 200, "message", "success", "data", data)));
        }
        if ("/api/classes/student".equals(path)) {
            List<Map<String, Object>> classes = new ArrayList<>();
            for (ClassFixture clazz : fixture.classes()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", clazz.id());
                item.put("courseId", clazz.courseId());
                item.put("status", clazz.status());
                item.put("className", "演示班" + clazz.id());
                item.put("semester", "2026-2027-1");
                classes.add(item);
            }
            return new StubResponse(200, json(Map.of("code", 200, "message", "success", "data", classes)));
        }
        return new StubResponse(404, "{\"code\":404,\"message\":\"not found\"}");
    }

    private static Long userIdFromAuthorization(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer user-")) {
            return null;
        }
        try {
            return Long.valueOf(authorization.substring("Bearer user-".length()));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String json(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private record Response(int status, JsonNode json, String rawBody, List<String> setCookies, String cacheControl) {}

    private static final class CampBrowser {
        private final HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        private final int port;
        private String cookie;

        private CampBrowser(int port) {
            this.port = port;
        }

        private Response send(String method, String path, String body, String bearer,
                              String origin, boolean omitOrigin) throws Exception {
            HttpRequest.Builder builder = HttpRequest.newBuilder(
                            URI.create("http://127.0.0.1:" + port + "/practical-training" + path))
                    .timeout(Duration.ofSeconds(8));
            if (body != null) {
                builder.header("Content-Type", "application/json");
                builder.method(method, HttpRequest.BodyPublishers.ofString(body));
            } else {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            }
            if (!omitOrigin && origin != null) {
                builder.header("Origin", origin);
            }
            if (bearer != null) {
                builder.header("Authorization", bearer);
            }
            if (cookie != null) {
                builder.header("Cookie", cookie);
            }
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            List<String> setCookies = response.headers().allValues("set-cookie");
            for (String value : setCookies) {
                if (value.startsWith("CAMP_SESSION=") || value.startsWith("JSESSIONID=")) {
                    if (value.toLowerCase(Locale.ROOT).contains("max-age=0")) {
                        cookie = null;
                    } else {
                        cookie = value.substring(0, value.indexOf(';'));
                    }
                }
            }
            JsonNode node = null;
            if (response.body() != null && !response.body().isBlank()) {
                try {
                    node = JSON.readTree(response.body());
                } catch (Exception ignored) {
                    node = null;
                }
            }
            return new Response(
                    response.statusCode(),
                    node,
                    response.body(),
                    setCookies,
                    response.headers().firstValue("cache-control").orElse("")
            );
        }
    }
}
