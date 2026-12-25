package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.entity.KnowledgeMastery;
import com.neu.CoursePlatform.service.KnowledgeMasteryService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Exercises the real HTTP adapter with a loopback implementation of the course group's contract. */
class CurriculumGatewayTest {
    private final StudySupport support = new StudySupport(mock(JdbcTemplate.class), new ObjectMapper());
    private final KnowledgeMasteryService mastery = mock(KnowledgeMasteryService.class);
    private final CurriculumGateway gateway = new CurriculumGateway(support, null, null, mastery, null, null, null);
    private final Map<String,String> replies = new ConcurrentHashMap<>();
    private final Set<String> requests = ConcurrentHashMap.newKeySet();
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", exchange -> {
            try (exchange) {
                String uri = exchange.getRequestURI().toASCIIString();
                if (!"Bearer test-course".equals(exchange.getRequestHeaders().getFirst("Authorization"))
                        || !"GET".equals(exchange.getRequestMethod()) || !replies.containsKey(uri)) {
                    exchange.sendResponseHeaders(403, -1);
                    return;
                }
                requests.add(uri);
                byte[] body = replies.get(uri).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        ReflectionTestUtils.setField(gateway, "base", "http://127.0.0.1:" + server.getAddress().getPort());
        ReflectionTestUtils.setField(gateway, "token", "test-course");
    }

    @AfterEach void stop() { server.stop(0); }

    @Test
    void linksTheSameGraphToLocalEvidenceAbilitiesAndOpenSegments() {
        replies.put("/api/knowledge-graph?courseCode=P1", """
            {"code":200,"data":{"courseCode":"P1","graphVersion":"v2","nodes":[
              {"knowledgePointId":101,"name":"取值","lessonNo":"L1"},
              {"knowledgePointId":"102","name":"切片"},
              {"knowledgePointId":103,"courseCode":"P2"},{"name":"无ID"}],"edges":[
              {"fromKnowledgePointId":101,"toKnowledgePointId":102,"relationType":"prerequisite"},
              {"fromKnowledgePointId":102,"toKnowledgePointId":103},
              {"fromKnowledgePointId":102,"toKnowledgePointId":101,"courseCode":"P2"}]}}
            """);
        replies.put("/api/ability-map?courseCode=P1", """
            {"code":200,"data":{"abilityPoints":[{"abilityPointId":9,"name":"序列操作"},
              {"abilityPointId":10,"name":"其他课程","courseCode":"P2"},{"name":"无ID"}],
              "mappings":[{"abilityPointId":9,"knowledgePointId":101},{"abilityPointId":9,"knowledgePointId":101},
              {"abilityPointId":9,"knowledgePointId":102,"courseCode":"P2"},{"abilityPointId":9,"knowledgePointId":999}]}}
            """);
        replies.put("/api/resources?courseCode=P1", """
            {"code":200,"data":[{"resourceId":"V1","resourceType":"video","title":"切片","durationSec":180,
              "segments":[{"kpId":102,"startSec":120,"endSec":150},{"kpId":102,"startSec":160,"endSec":199},
                {"kpId":999,"startSec":0,"endSec":15}]},
              {"resourceId":"old","expiresAt":"2001-01-01T00:00:00Z"},{"resourceId":"other","courseCode":"P2"}]}
            """);
        replies.put("/api/courses/P1/lessons", """
            {"code":200,"data":[{"lessonNo":"L1","lessonTitle":"索引","canOpen":false}]}
            """);
        var record = new KnowledgeMastery();
        record.setKnowledgePointId("102");
        record.setMasteryScore(0);
        record.setSourceType("tower");
        when(mastery.listByStudentAndCourse("S1", "P1")).thenReturn(List.of(record));
        var graph = gateway.graph("S1", "P1", Set.of("102"));
        assertEquals("curriculum-api",graph.path("source").asText());
        assertEquals("v2",graph.path("graphVersion").asText());
        assertEquals(2,graph.path("nodes").size());
        assertEquals(1,graph.path("edges").size());
        assertEquals("unknown",graph.at("/nodes/0/state").asText());
        assertEquals("weak",graph.at("/nodes/1/state").asText());
        assertTrue(graph.at("/nodes/1/canDrill").asBoolean());
        assertFalse(graph.at("/nodes/0/canDrill").asBoolean());
        var abilities = gateway.abilityMap("P1",Set.of("101","102"));
        assertEquals(1, abilities.size());
        assertEquals("9",abilities.at("/0/abilityId").asText());
        assertEquals(support.parse("[\"101\"]"),abilities.at("/0/kpIds"));
        var resources = gateway.resources("P1",graph.get("nodes"));
        assertEquals(3,resources.size());
        assertEquals(1,resources.at("/0/segments").size());
        assertEquals(120,resources.at("/0/segments/0/startSec").asInt());
        assertEquals("102",resources.at("/0/kpIds/0").asText());
        assertFalse(resources.at("/1/canOpen").asBoolean(true));
        assertFalse(resources.at("/2/canOpen").asBoolean(true));
        assertEquals("101",resources.at("/2/kpIds/0").asText());
        assertEquals(replies.keySet(),requests);
    }

    @Test
    void rejectsWrongCourseNonSuccessAndMalformedCollections() {
        String graph = "/api/knowledge-graph?courseCode=P1";
        for (String body : List.of("{\"code\":503,\"data\":{}}", "{\"code\":200,\"data\":{\"nodes\":[]}}",
                "{\"code\":200,\"data\":{\"courseCode\":\"P2\",\"nodes\":[],\"edges\":[]}}")) {
            replies.put(graph,body);
            assertEquals(503,assertThrows(StudySupport.Problem.class, () -> gateway.graph("S1","P1",Set.of())).code);
        }
        replies.put("/api/ability-map?courseCode=P1", "{\"code\":200,\"data\":{\"abilityPoints\":[]}}");
        assertThrows(StudySupport.Problem.class, () -> gateway.abilityMap("P1", Set.of()));
        replies.put("/api/resources?courseCode=P1", "{\"code\":200,\"data\":{}}");
        replies.put("/api/courses/P1/lessons", "{\"code\":200,\"data\":[]}");
        assertThrows(StudySupport.Problem.class, () -> gateway.resources("P1", support.array()));
        verifyNoInteractions(mastery);
    }
}
