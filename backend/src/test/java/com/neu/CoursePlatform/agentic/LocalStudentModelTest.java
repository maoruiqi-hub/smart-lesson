package com.neu.CoursePlatform.agentic;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class LocalStudentModelTest {
    private final ObjectMapper json = new ObjectMapper();
    private final RestTemplate http = new RestTemplate();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(http).build();
    private final LocalStudentModel model = new LocalStudentModel(http,json,8189,"test-lesson");

    private void reply(String answer, String reason) throws Exception {
        String body = json.writeValueAsString(Map.of("choices", List.of(Map.of("finish_reason",reason,
                "message",Map.of("content",answer)))));
        server.expect(requestTo("http://127.0.0.1:8189/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION,"Bearer test-lesson"))
                .andRespond(withSuccess(body,MediaType.APPLICATION_JSON));
    }

    private AgenticRequest guide(String target) {
        AgenticRequest request = new AgenticRequest();
        request.setContext(Map.of("localTopic","列表切片", "input", Map.of(
            "targetKpId", target, "localNote", "切片不包含终点。",
            "candidates", List.of(Map.of("kpId","B","evidenceIds",List.of("task:1")),
                                   Map.of("kpId","A","evidenceIds",List.of("grade:1","video:2:120"))),
            "actions", List.of(Map.of("kpId","B","stepId","s2","type","task"),
                Map.of("kpId","A","stepId","s1","type","resource"),
                Map.of("kpId","A","stepId","alt","type","map")))));
        return request;
    }

    @Test void onlyReturnsEvidenceAndStepsForChosenPoint() throws Exception {
        reply("""
                {"concept":"c0","method":"trace","kpId":"B","actionIds":["s2"]}
                """, "stop");
        var response = model.invoke("student-guide",guide("A"));
        assertTrue(response.isSuccess());
        assertEquals("A",response.getData().get("kpId"));
        assertEquals(List.of("s1"),response.getData().get("actionIds"));
        assertEquals(List.of("grade:1","video:2:120"),response.getData().get("evidenceIds"));
        server.verify();
    }

    @Test void refusesUnknownCandidateUnsupportedCapabilityAndEmptyQuestionsWithoutModelCalls() {
        assertFalse(model.invoke("student-guide",guide("missing")).isSuccess());
        assertFalse(model.invoke("assign-grade",guide("A")).isSuccess());
        assertFalse(model.invoke("qa",guide("A")).isSuccess());
        assertFalse(new LocalStudentModel(http,json,0,"").invoke("student-guide",guide("A")).isSuccess());
        server.verify();
    }

    @Test void fallbackOnInvalidFieldsOverlongTextTruncationAndServerError() throws Exception {
        reply("{}","stop");
        reply("{\"hypothesis\":\"" + "x".repeat(161) + "\",\"check\":\"?\"}","stop");
        reply("{\"hypothesis\":\"a\",\"check\":\"?\"}","length");
        server.expect(requestTo("http://127.0.0.1:8189/v1/chat/completions")).andRespond(withServerError());
        for (int i=0; i<4; i++) {
            var response = model.invoke("student-guide",guide("A"));
            assertFalse(response.isSuccess());
            assertTrue(response.getData().isEmpty());
            assertFalse(response.getMessage().contains("test-lesson"));
        }
        server.verify();
    }

    @Test void answerAndBattleUseDistinctOutputs() throws Exception {
        reply("取下标 1、2、3。","stop");
        reply("{\"summary\":\"1\",\"recommendedAction\":\"vary\"}","stop");
        var req = new AgenticRequest();
        req.setContent("a[1:4] 取哪些位置？");
        req.setContext(Map.of("knowledgePoint","切片","knowledgeNote","左闭右开"));
        assertEquals("取下标 1、2、3。",model.invoke("qa",req).getData().get("answer"));
        req.setContext(Map.of("correctRate",1.0,"answers",List.of(Map.of("correct",true,"stem","a[1:4]"))));
        var report = model.invoke("tower-diagnosis-report",req);
        assertEquals("vary",report.getData().get("recommendedAction"));
        assertFalse(report.getData().containsKey("answer"));
        server.verify();
    }

    @Test void preservesTheTeachersActualCheckWhenAnExampleIsProvided() throws Exception {
        reply("{\"concept\":\"c0\",\"method\":\"compare\",\"hypothesis\":\"取到8和9\"}","stop");
        var request=guide("A");
        var input=json.valueToTree(request.getContext()).deepCopy();
        ((com.fasterxml.jackson.databind.node.ObjectNode)input.path("input")).put("localNote",
                "不含终点。想一想：a = [6, 7, 8, 9]，a[1:3] 会取到 9 吗？");
        request.setContext(Map.of("input",input.path("input")));
        var result=model.invoke("student-guide",request);
        assertEquals("a = [6, 7, 8, 9]，a[1:3] 会取到 9 吗？",result.getData().get("check"));
        assertTrue(result.getData().get("hypothesis").toString().contains("并排写下来"));
        assertFalse(result.getData().toString().contains("取到8和9"));
        server.verify();
    }

    @Test void cannotInventAResourceOrAnUnobservedReplay() throws Exception {
        reply("{\"concept\":\"c0\",\"method\":\"predict\"}","stop");
        reply("{\"concept\":\"unrelated\",\"method\":\"trace\"}","stop");
        assertFalse(model.invoke("student-guide",guide("A")).isSuccess());
        assertFalse(model.invoke("student-guide",guide("A")).isSuccess());
        server.verify();
    }
}
