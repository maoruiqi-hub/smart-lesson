package com.neu.CoursePlatform.student.guide;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.agentic.AgenticClient;
import com.neu.CoursePlatform.agentic.AgenticRequest;
import com.neu.CoursePlatform.agentic.AgenticResponse;
import com.neu.CoursePlatform.student.guide.service.GuideModelClient;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GuideModelClientTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private List<GuideModels.FocusRecommendation> candidates() {
        GuideModels.ActionStep s0 = new GuideModels.ActionStep("s0", "resource", "upload", "701", 120, 150, "102", null, "片段");
        GuideModels.ActionStep s1 = new GuideModels.ActionStep("s1", "drill", "knowledge", "102", null, null, "102", null, "练三题");
        GuideModels.FocusRecommendation f = new GuideModels.FocusRecommendation("rec-1", "102", "列表切片", "rule",
                57.5, "规则理由", List.of("grade:82", "task:503", "video:701:120"), List.of(s0, s1),
                new GuideModels.AlternativeAction("alt", "task", "task", "503", null, null, "102", "503"),
                "规则检查", "pending", null, null);
        return List.of(f);
    }

    private Map<String, Object> validData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("kpId", "102");
        data.put("hypothesis", "视频回看集中但任务未提交");
        data.put("evidenceIds", List.of("grade:82", "video:701:120"));
        data.put("actionIds", List.of("s1"));
        data.put("reason", "先巩固薄弱环节");
        data.put("check", "练完确认掌握度");
        return data;
    }

    @Test
    void mockModeNeverCallsModelAndNeverLabelsAi() {
        AgenticClient client = mock(AgenticClient.class);
        when(client.isMockMode()).thenReturn(true);
        GuideModelClient mc = new GuideModelClient(client, mapper);
        GuideModels.ModelOutcome outcome = mc.analyze(candidates(), Map.of("courseCode", "1"));
        assertFalse(outcome.success());
        assertEquals("unavailable", outcome.failureCategory());
        verify(client, never()).invoke(any(), any());
    }

    @Test
    void acceptsWhitelistedResultAndUsesServerFacts() {
        AgenticClient client = mock(AgenticClient.class);
        when(client.isMockMode()).thenReturn(false);
        when(client.isConfiguredForRealAi()).thenReturn(true);
        when(client.invoke(eq("student-guide"), any(AgenticRequest.class)))
                .thenReturn(new AgenticResponse(true, validData(), "ok"));
        GuideModelClient mc = new GuideModelClient(client, mapper);
        GuideModels.ModelOutcome outcome = mc.analyze(candidates(), Map.of("courseCode", "1", "targetKpId", "102"));
        assertTrue(outcome.success());
        assertNotNull(outcome.focus());
        assertEquals("llm", outcome.focus().source());
        assertEquals("列表切片", outcome.focus().kpName());
        assertEquals(57.5, outcome.focus().priority(), 0.0001);
        assertEquals(1, outcome.focus().steps().size());
        assertEquals("s1", outcome.focus().steps().get(0).stepId());
        assertEquals("规则理由", outcome.focus().reason());
        assertEquals("视频回看集中但任务未提交", outcome.hypothesis());
        assertEquals("succeeded", outcome.focus().modelStatus());
        assertNull(outcome.focus().failureCategory());
    }

    @Test
    void acceptsResultStringJson() {
        AgenticClient client = mock(AgenticClient.class);
        when(client.isMockMode()).thenReturn(false);
        when(client.isConfiguredForRealAi()).thenReturn(true);
        Map<String, Object> wrapped = new LinkedHashMap<>();
        wrapped.put("result", "```json\n{\"kpId\":\"102\",\"hypothesis\":\"h\",\"evidenceIds\":[\"grade:82\"],\"actionIds\":[\"s0\",\"s1\"],\"reason\":\"r\",\"check\":\"c\"}\n```");
        when(client.invoke(eq("student-guide"), any(AgenticRequest.class)))
                .thenReturn(new AgenticResponse(true, wrapped, "ok"));
        GuideModels.ModelOutcome outcome = new GuideModelClient(client, mapper).analyze(candidates(), Map.of());
        assertTrue(outcome.success());
        assertEquals(2, outcome.focus().steps().size());
    }

    @Test
    void rejectsUnknownKpIdAndUnknownAction() {
        AgenticClient client = mock(AgenticClient.class);
        when(client.isMockMode()).thenReturn(false);
        when(client.isConfiguredForRealAi()).thenReturn(true);
        GuideModelClient mc = new GuideModelClient(client, mapper);

        Map<String, Object> badKp = validData();
        badKp.put("kpId", "999");
        when(client.invoke(eq("student-guide"), any(AgenticRequest.class)))
                .thenReturn(new AgenticResponse(true, badKp, "ok"));
        assertEquals("hallucinated_id", mc.analyze(candidates(), Map.of()).failureCategory());

        Map<String, Object> badAction = validData();
        badAction.put("actionIds", List.of("s9"));
        when(client.invoke(eq("student-guide"), any(AgenticRequest.class)))
                .thenReturn(new AgenticResponse(true, badAction, "ok"));
        assertEquals("invalid_action", mc.analyze(candidates(), Map.of()).failureCategory());

        Map<String, Object> badEvidence = validData();
        badEvidence.put("evidenceIds", List.of("grade:999"));
        when(client.invoke(eq("student-guide"), any(AgenticRequest.class)))
                .thenReturn(new AgenticResponse(true, badEvidence, "ok"));
        assertEquals("hallucinated_id", mc.analyze(candidates(), Map.of()).failureCategory());
    }

    @Test
    void rejectsTooLongTextAndNonJson() {
        AgenticClient client = mock(AgenticClient.class);
        when(client.isMockMode()).thenReturn(false);
        when(client.isConfiguredForRealAi()).thenReturn(true);
        GuideModelClient mc = new GuideModelClient(client, mapper);

        Map<String, Object> longText = validData();
        longText.put("hypothesis", "长".repeat(161));
        when(client.invoke(eq("student-guide"), any(AgenticRequest.class)))
                .thenReturn(new AgenticResponse(true, longText, "ok"));
        assertEquals("invalid_structure", mc.analyze(candidates(), Map.of()).failureCategory());

        when(client.invoke(eq("student-guide"), any(AgenticRequest.class)))
                .thenReturn(new AgenticResponse(true, Map.of("result", "not json"), "ok"));
        assertEquals("invalid_json", mc.analyze(candidates(), Map.of()).failureCategory());

        when(client.invoke(eq("student-guide"), any(AgenticRequest.class)))
                .thenReturn(new AgenticResponse(true, Map.of("mock", true), "ok"));
        assertEquals("mock", mc.analyze(candidates(), Map.of()).failureCategory());
    }

    private static void assertNotNull(Object value) {
        org.junit.jupiter.api.Assertions.assertNotNull(value);
    }

    @Test
    void evidenceForAnotherCandidateCannotExplainTheChosenTopic() {
        var client = mock(AgenticClient.class);
        when(client.isConfiguredForRealAi()).thenReturn(true);
        var data = validData();
        data.put("evidenceIds", List.of("grade:other"));
        when(client.invoke(eq("student-guide"), any())).thenReturn(new AgenticResponse(true, data, "ok"));
        var second = new GuideModels.FocusRecommendation("rec-1", "103", "遍历", "rule", 45.0,
                "原因", List.of("grade:other"), List.of(), null, "自测", "pending", null, null);
        var result = new GuideModelClient(client, mapper).analyze(List.of(candidates().get(0), second), Map.of());
        assertFalse(result.success());
        assertEquals("hallucinated_id", result.failureCategory());
    }
}
