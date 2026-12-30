package com.neu.CoursePlatform.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.entity.Student;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Verifies that disabled or broken linkage configuration only disables the integration. */
class CourseWeaveUnavailableTest {
    private final ObjectMapper json = new ObjectMapper();

    @TempDir
    Path tempDir;

    private CourseWeaveIntegrationController controller(CourseWeaveIntegrationProperties props) {
        CourseWeaveBindings bindings = new CourseWeaveBindings(props, json);
        CourseWeaveClient client = new CourseWeaveClient(props, json);
        CourseWeaveIntegrationService service =
                new CourseWeaveIntegrationService(props, bindings, client, null, null);
        return new CourseWeaveIntegrationController(service, props, json, "/practical-training");
    }

    private CourseWeaveIntegrationProperties properties(boolean enabled, String bindingsFile, String baseUrl) {
        CourseWeaveIntegrationProperties props = new CourseWeaveIntegrationProperties();
        props.setEnabled(enabled);
        props.setBindingsFile(bindingsFile);
        props.setBaseUrl(baseUrl);
        return props;
    }

    private MockHttpServletRequest exchangeRequest(String body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/integration/session");
        request.addHeader("Origin", "http://127.0.0.1:5173");
        request.addHeader("Authorization", "Bearer user-700001");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    private void assertUnavailable(ResponseEntity<CourseWeaveIntegrationController.Envelope> response,
                                   MockHttpSession existing) throws Exception {
        assertEquals(503, response.getStatusCode().value());
        CourseWeaveIntegrationController.Envelope body = response.getBody();
        assertNotNull(body);
        assertEquals(503, body.getCode());
        assertFalse(body.getMessage().isBlank());
        assertNull(body.getData());
        assertEquals("no-store", response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL));
        assertFalse(existing.isInvalid());
    }

    @Test
    void disabledIntegrationReturns503WithoutDestroyingLocalSession() throws Exception {
        CourseWeaveIntegrationController controller = controller(properties(false, null, null));
        MockHttpServletRequest create = exchangeRequest("{\"classId\":700}");
        MockHttpSession session = (MockHttpSession) create.getSession(true);
        session.setAttribute("teacher", new Object());
        ResponseEntity<CourseWeaveIntegrationController.Envelope> response = controller.createSession(create);
        assertUnavailable(response, session);
        assertNotNull(session.getAttribute("teacher"));

        MockHttpServletRequest verifyWithoutSession = new MockHttpServletRequest("GET", "/api/integration/session");
        ResponseEntity<CourseWeaveIntegrationController.Envelope> noSessionResponse =
                controller.getSession(verifyWithoutSession);
        assertEquals(503, noSessionResponse.getStatusCode().value());
        assertEquals(503, noSessionResponse.getBody().getCode());
        assertNull(noSessionResponse.getBody().getData());

        MockHttpServletRequest verify = new MockHttpServletRequest("GET", "/api/integration/session");
        MockHttpSession verifySession = (MockHttpSession) verify.getSession(true);
        Student student = new Student();
        student.setStudentNo("7701");
        verifySession.setAttribute("student", student);
        verifySession.setAttribute(CourseWeaveSession.ATTRIBUTE,
                new CourseWeaveSession(700001, 700, 700, "7701", "1", "token"));
        ResponseEntity<CourseWeaveIntegrationController.Envelope> verifyResponse = controller.getSession(verify);
        assertUnavailable(verifyResponse, verifySession);

        MockHttpServletRequest logout = new MockHttpServletRequest("POST", "/api/integration/logout");
        logout.addHeader("Origin", "http://127.0.0.1:3000");
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ResponseEntity<CourseWeaveIntegrationController.Envelope> logoutResponse =
                controller.logout(logout, servletResponse);
        assertEquals(200, logoutResponse.getStatusCode().value());
        assertEquals(200, logoutResponse.getBody().getCode());
        assertEquals("success", logoutResponse.getBody().getMessage());
        assertNull(logoutResponse.getBody().getData());
        String cookie = servletResponse.getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(cookie);
        assertTrue(cookie.startsWith("JSESSIONID="));
        assertTrue(cookie.contains("Max-Age=0"));
        assertTrue(cookie.contains("Path=/practical-training"));
    }

    @Test
    void missingBindingsAndInvalidBaseUrlReturn503() throws Exception {
        String validBindings = tempDir.resolve("bindings.json").toAbsolutePath().toString();
        Files.writeString(Path.of(validBindings), """
                {"bindings":[{"userId":700001,"classId":700,"courseId":700,"studentNo":"7701","courseCode":"1"}]}
                """);

        CourseWeaveIntegrationController missingBindings =
                controller(properties(true, tempDir.resolve("absent.json").toAbsolutePath().toString(),
                        "http://127.0.0.1:8080"));
        MockHttpServletRequest missingRequest = exchangeRequest("{\"classId\":700}");
        MockHttpSession missingSession = (MockHttpSession) missingRequest.getSession(true);
        assertUnavailable(missingBindings.createSession(missingRequest), missingSession);

        String[] badUrls = {
                null,
                "",
                "ftp://127.0.0.1:8080",
                "http://user:secret@127.0.0.1:8080",
                "http://127.0.0.1:8080/prefix",
                "http://127.0.0.1:8080?x=1",
                "not-a-url"
        };
        for (String badUrl : badUrls) {
            CourseWeaveIntegrationController controller = controller(properties(true, validBindings, badUrl));
            MockHttpServletRequest request = exchangeRequest("{\"classId\":700}");
            MockHttpSession session = (MockHttpSession) request.getSession(true);
            assertUnavailable(controller.createSession(request), session);
        }
    }
}
