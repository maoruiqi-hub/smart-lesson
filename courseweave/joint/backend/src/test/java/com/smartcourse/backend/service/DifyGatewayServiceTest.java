package com.smartcourse.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartcourse.backend.common.BusinessException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class DifyGatewayServiceTest {

    @Test
    void chatSendsDifyChatRequestAndReturnsAnswer() throws Exception {
        AtomicReference<String> authorizationHeader = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat-messages", exchange -> {
            authorizationHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(readRequestBody(exchange));
            writeJson(exchange, """
                    {
                      "answer": "你好，我可以帮你分析学习情况。"
                    }
                    """);
        });
        server.start();

        try {
            DifyGatewayService service = new DifyGatewayService(HttpClient.newHttpClient());

            String answer = service.chat(
                    "http://localhost:" + server.getAddress().getPort() + "/v1",
                    "app-test-key",
                    "你是文枢学习助手。请结合课程上下文回答。",
                    "你会干啥"
            );

            assertThat(answer).isEqualTo("你好，我可以帮你分析学习情况。");
            assertThat(authorizationHeader.get()).isEqualTo("Bearer app-test-key");
            assertThat(requestBody.get()).contains("你是文枢学习助手。请结合课程上下文回答。");
            assertThat(requestBody.get()).contains("用户问题");
            assertThat(requestBody.get()).contains("你会干啥");
            assertThat(requestBody.get()).contains("\"response_mode\":\"blocking\"");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void chatStripsThinkBlockFromAnswer() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat-messages", exchange -> writeJson(exchange, """
                {
                  "answer": "<think>先分析一下用户意图</think>你好！我是文枢智慧课程平台的学习助手。"
                }
                """));
        server.start();

        try {
            DifyGatewayService service = new DifyGatewayService(HttpClient.newHttpClient());

            String answer = service.chat(
                    "http://localhost:" + server.getAddress().getPort() + "/v1",
                    "app-test-key",
                    "你是文枢学习助手。",
                    "你好"
            );

            assertThat(answer).isEqualTo("你好！我是文枢智慧课程平台的学习助手。");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void runWorkflowSendsInputsAndReturnsTextOutput() throws Exception {
        AtomicReference<String> authorizationHeader = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/workflows/run", exchange -> {
            authorizationHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(readRequestBody(exchange));
            writeJson(exchange, """
                    {
                      "workflow_run_id": "run-1",
                      "task_id": "task-1",
                      "data": {
                        "status": "succeeded",
                        "outputs": {
                          "result": "{\\"nodes\\":[],\\"edges\\":[]}"
                        }
                      }
                    }
                    """);
        });
        server.start();

        try {
            DifyGatewayService service = new DifyGatewayService(HttpClient.newHttpClient());

            String result = service.runWorkflow(
                    "http://localhost:" + server.getAddress().getPort() + "/v1",
                    "app-workflow-key",
                    Map.of("course_context", "课程主题：数据结构")
            );

            assertThat(result).isEqualTo("{\"nodes\":[],\"edges\":[]}");
            assertThat(authorizationHeader.get()).isEqualTo("Bearer app-workflow-key");
            assertThat(requestBody.get()).contains("\"course_context\":\"课程主题：数据结构\"");
            assertThat(requestBody.get()).contains("\"response_mode\":\"blocking\"");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void failedWorkflowDisconnectReportsNetworkErrorWithoutRetryOrRawDetails() throws Exception {
        BusinessException error = workflowFailure("""
                {"data":{"status":"failed","error":"HTTP node private-detail: Server disconnected without sending a response."}}
                """);
        assertThat(error.getCode()).isEqualTo(503);
        assertThat(error.getMessage()).isEqualTo(AiErrors.network().getMessage());
    }

    @Test
    void failedWorkflowValidationStillReportsFormatErrorWithoutRawDetails() throws Exception {
        BusinessException error = workflowFailure("""
                {"data":{"status":"failed","error":"AssertionError: private-detail"}}
                """);
        assertThat(error.getCode()).isEqualTo(502);
        assertThat(error.getMessage()).isEqualTo(AiErrors.invalid().getMessage());
    }

    @Test
    void missingWorkflowResultStillReportsFormatError() throws Exception {
        BusinessException error = workflowFailure("""
                {"data":{"status":"succeeded","outputs":{}}}
                """);
        assertThat(error.getCode()).isEqualTo(502);
        assertThat(error.getMessage()).isEqualTo(AiErrors.invalid().getMessage());
    }

    private static BusinessException workflowFailure(String response) throws IOException {
        AtomicInteger requests = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/workflows/run", exchange -> {
            requests.incrementAndGet();
            readRequestBody(exchange);
            writeJson(exchange, response);
        });
        server.start();
        try {
            DifyGatewayService service = new DifyGatewayService(
                    HttpClient.newBuilder().proxy(ProxySelector.of(null)).build());
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
            BusinessException error = assertThrows(BusinessException.class,
                    () -> service.runWorkflow(baseUrl, "app-workflow-key", Map.of()));
            assertThat(requests.get()).isEqualTo(1);
            assertThat(error.getMessage()).doesNotContain("private-detail", "Server disconnected");
            return error;
        } finally {
            server.stop(0);
        }
    }

    private static String readRequestBody(HttpExchange exchange) throws IOException {
        return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static void writeJson(HttpExchange exchange, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, response.length);
        try (OutputStream outputStream = exchange.getResponseBody()) {
            outputStream.write(response);
        }
    }
}
