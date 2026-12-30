package com.smartcourse.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.BusinessException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AiChatServiceTest {

    @Test
    void chatAndKnowledgeDraftUseConfiguredAiEndpoint() throws Exception {
        StubAiServer server = new StubAiServer();
        server.enqueue(200, "{\"choices\":[{\"message\":{\"content\":\"chat ok\"}}]}");
        server.enqueue(200, "{\"choices\":[{\"message\":{\"content\":\"graph ok\"}}]}");

        try {
            AiChatService service = serviceFor(server.baseUrl());

            assertThat(service.chat("hello", "student context")).isEqualTo("chat ok");
            assertThat(service.generateKnowledgeGraphDraft("course context")).isEqualTo("graph ok");

            assertThat(server.requests).hasSize(2);
            assertThat(server.requests.get(0)).contains("test-model", "hello", "student context");
            assertThat(server.requests.get(1)).contains("course context");
        } finally {
            server.stop();
        }
    }

    @Test
    void chatReportsHttpFailuresAndEmptyChoices() throws Exception {
        StubAiServer server = new StubAiServer();
        server.enqueue(503, "{\"error\":\"busy\"}");
        server.enqueue(200, "{\"choices\":[]}");

        try {
            AiChatService service = serviceFor(server.baseUrl());

            assertThatThrownBy(() -> service.chat("hello", null))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("HTTP 503");
            assertThatThrownBy(() -> service.chat("hello", null))
                    .isInstanceOf(BusinessException.class);
        } finally {
            server.stop();
        }
    }

    @Test
    void chatAndKnowledgeDraftReportConnectionFailures() {
        AiChatService service = serviceFor("http://127.0.0.1:1/v1");

        assertThatThrownBy(() -> service.chat("hello", null))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.generateKnowledgeGraphDraft("course context"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void chatStreamEmitsChunksAndReportsParseFailures() throws Exception {
        StubAiServer server = new StubAiServer();
        server.enqueue(200, """
                data: {"choices":[{"delta":{"content":"A"}}]}

                data: {"choices":[{"delta":{"content":"B"}}]}

                data: [DONE]

                """);
        server.enqueue(200, """
                data: {"choices":[]}

                data: [DONE]

                """);
        server.enqueue(200, "data: {bad json}\n\n");
        server.enqueue(500, "broken");

        try {
            AiChatService service = serviceFor(server.baseUrl());
            List<String> chunks = new ArrayList<>();

            service.chatStream("hello", "ctx", chunks::add);
            assertThat(chunks).containsExactly("A", "B");

            List<String> emptyChunks = new ArrayList<>();
            assertThatThrownBy(()->service.chatStream("hello", "ctx", emptyChunks::add)).isInstanceOf(BusinessException.class);
            assertThat(emptyChunks).isEmpty();

            assertThatThrownBy(() -> service.chatStream("hello", "ctx", chunk -> { }))
                    .isInstanceOf(BusinessException.class);
            assertThatThrownBy(() -> service.chatStream("hello", "ctx", chunk -> { }))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("HTTP 500");
        } finally {
            server.stop();
        }
    }

    @Test
    void chatStreamReportsConnectionFailures() {
        AiChatService service = serviceFor("http://127.0.0.1:1/v1");

        assertThatThrownBy(() -> service.chatStream("hello", "ctx", chunk -> { }))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void chatMethodsReportInterruptedRequests() {
        AiChatService service = serviceFor("http://127.0.0.1:1/v1");

        assertInterruptedFailure(() -> service.chat("hello", null));
        assertInterruptedFailure(() -> service.generateKnowledgeGraphDraft("course context"));
        assertInterruptedFailure(() -> service.chatStream("hello", "ctx", chunk -> { }));
    }

    @Test
    void chatUsesDifyGatewayWhenDifyAppKeyIsConfigured() {
        DifyGatewayService difyGatewayService = mock(DifyGatewayService.class);
        AiChatService service = new AiChatService(TestAiRouter.router(difyGatewayService));

        TestAiRouter.set(service, "dify.api-key", "app-test-key");
        TestAiRouter.set(service, "dify.base-url", "http://localhost/v1");

        when(difyGatewayService.chat(
                eq("http://localhost/v1"),
                eq("app-test-key"),
                argThat(prompt -> prompt != null && !prompt.contains("student context")),
                argThat(query->query.contains("student context")&&query.contains("help me"))
        )).thenReturn("dify reply");

        String reply = service.chat("help me", "student context");

        assertThat(reply).isEqualTo("dify reply");
        verify(difyGatewayService).chat(
                eq("http://localhost/v1"),
                eq("app-test-key"),
                argThat(prompt -> prompt != null && !prompt.contains("student context")),
                argThat(query->query.contains("student context")&&query.contains("help me"))
        );
    }

    @Test
    void generateKnowledgeGraphDraftUsesDifyGatewayWhenDifyAppKeyIsConfigured() {
        DifyGatewayService difyGatewayService = mock(DifyGatewayService.class);
        AiChatService service = new AiChatService(TestAiRouter.router(difyGatewayService));

        TestAiRouter.set(service, "dify.api-key", "app-test-key");
        TestAiRouter.set(service, "dify.base-url", "http://localhost/v1");

        when(difyGatewayService.chat(
                eq("http://localhost/v1"),
                eq("app-test-key"),
                anyString(),
                eq("course context")
        )).thenReturn("{\"nodes\":[],\"edges\":[]}");

        String draft = service.generateKnowledgeGraphDraft("course context");

        assertThat(draft).contains("\"nodes\"");
        verify(difyGatewayService).chat(
                eq("http://localhost/v1"),
                eq("app-test-key"),
                anyString(),
                eq("course context")
        );
    }

    @Test
    void generateKnowledgeGraphDraftPrefersDifyWorkflowWhenWorkflowKeyIsConfigured() {
        DifyGatewayService difyGatewayService = mock(DifyGatewayService.class);
        AiChatService service = new AiChatService(TestAiRouter.router(difyGatewayService));

        TestAiRouter.set(service, "dify.api-key", "app-chat-key");
        TestAiRouter.set(service, "dify.knowledge-graph-workflow-key", "app-workflow-key");
        TestAiRouter.set(service, "dify.base-url", "http://localhost/v1");

        when(difyGatewayService.runWorkflow(
                eq("http://localhost/v1"),
                eq("app-workflow-key"),
                argThat(inputs -> "course context".equals(inputs.get("course_context"))
                        && String.valueOf(inputs.get("system_prompt")).contains("JSON"))
        )).thenReturn("{\"nodes\":[],\"edges\":[]}");

        String draft = service.generateKnowledgeGraphDraft("course context");

        assertThat(draft).isEqualTo("{\"nodes\":[],\"edges\":[]}");
        verify(difyGatewayService).runWorkflow(
                eq("http://localhost/v1"),
                eq("app-workflow-key"),
                argThat(inputs -> "course context".equals(inputs.get("course_context"))
                        && String.valueOf(inputs.get("system_prompt")).contains("JSON"))
        );
    }

    @Test
    void generateCourseCatalogDraftPrefersDifyWorkflowWhenWorkflowKeyIsConfigured() {
        DifyGatewayService difyGatewayService = mock(DifyGatewayService.class);
        AiChatService service = new AiChatService(TestAiRouter.router(difyGatewayService));

        TestAiRouter.set(service, "dify.api-key", "app-chat-key");
        TestAiRouter.set(service, "dify.course-catalog-workflow-key", "app-catalog-workflow-key");
        TestAiRouter.set(service, "dify.base-url", "http://localhost/v1");

        when(difyGatewayService.runWorkflow(
                eq("http://localhost/v1"),
                eq("app-catalog-workflow-key"),
                argThat(inputs -> "catalog context".equals(inputs.get("catalog_context"))
                        && String.valueOf(inputs.get("system_prompt")).contains("JSON"))
        )).thenReturn("{\"nodes\":[]}");

        String draft = service.generateCourseCatalogDraft("catalog context");

        assertThat(draft).isEqualTo("{\"nodes\":[]}");
        verify(difyGatewayService).runWorkflow(
                eq("http://localhost/v1"),
                eq("app-catalog-workflow-key"),
                argThat(inputs -> "catalog context".equals(inputs.get("catalog_context"))
                        && String.valueOf(inputs.get("system_prompt")).contains("JSON"))
        );
    }

    private AiChatService serviceFor(String baseUrl) {
        AiChatService service = new AiChatService(TestAiRouter.router(mock(DifyGatewayService.class)));
        TestAiRouter.set(service, "ai.api-key", "test-key");
        TestAiRouter.set(service, "ai.base-url", baseUrl);
        TestAiRouter.set(service, "ai.model", "test-model");
        TestAiRouter.set(service, "dify.api-key", "");
        TestAiRouter.set(service, "dify.knowledge-graph-workflow-key", "");
        TestAiRouter.set(service, "dify.course-catalog-workflow-key", "");
        return service;
    }

    private void assertInterruptedFailure(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable) {
        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(callable).isInstanceOf(BusinessException.class);
        } finally {
            Thread.interrupted();
        }
    }

    private static final class StubAiServer {
        private final HttpServer server;
        private final Queue<Response> responses = new ArrayDeque<>();
        private final List<String> requests = new ArrayList<>();

        private StubAiServer() throws IOException {
            this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            this.server.createContext("/v1/chat/completions", this::handle);
            this.server.start();
        }

        private String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        }

        private void enqueue(int status, String body) {
            responses.add(new Response(status, body));
        }

        private void handle(HttpExchange exchange) throws IOException {
            requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            Response response = responses.remove();
            byte[] body = response.body().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(response.status(), body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        }

        private void stop() {
            server.stop(0);
        }
    }

    private record Response(int status, String body) {
    }
}
