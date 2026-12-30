package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Pure offline contract checks. The fake gateway has no HTTP client. */
class DifyReportSmokeTest {
    private static final class Capture extends DifyGatewayService {
        private final String quote;
        private String reply;
        int attempts;
        Map<String, Object> payload;

        Capture(String quote) {
            super(null);
            this.quote = quote;
        }

        @Override
        public String runWorkflow(String base, String key, Map<String, Object> inputs) {
            assertEquals("http://127.0.0.1/v1", base);
            attempts++;
            payload = inputs;
            var dimensions = GradingRules.CODES.stream().map(code -> Map.of(
                    "dimensionCode", code, "score", 80, "reason", "边界清晰",
                    "strengths", "有空列表测试", "issues", "无", "improvement", "无", "evidence", quote)).toList();
            var result = new java.util.LinkedHashMap<String,Object>(Map.of(
                    "dimensions", dimensions, "overallComment", "覆盖了零和重复值",
                    "knowledgePoints", List.of(Map.of("knowledgeNodeId", 1, "coverageStatus", "CORRECT",
                            "suggestion", "换一组数据再验证", "evidence", "列表推导式筛选正数")),
                    "strengths", List.of(), "issues", List.of(), "improvements", List.of(), "reviewFlags", List.of()));
            if (reply != null) result.put("teacherReply", reply);
            return ReviewLedger.encode(result);
        }
    }

    @Test void exportedInputsMatchTheSingleProductionRequest() {
        var input = DifyReportSmoke.sample();
        var capture = new Capture("空列表返回零");
        var result = DifyReportSmoke.engine("offline", capture).run(input);
        assertEquals(1, capture.attempts);
        assertEquals(DifyReportSmoke.inputs(input), capture.payload);
        assertNull(input.file());
        assertEquals(new BigDecimal("40.00"), DifyReportSmoke.verify(input, result));
    }

    @Test void unverifiedEvidenceDoesNotCauseAnotherRequest() {
        var capture = new Capture("虚构的实验结果");
        var engine = DifyReportSmoke.engine("offline", capture);
        var error = assertThrows(BusinessException.class, () -> engine.run(DifyReportSmoke.sample()));
        assertEquals(502, error.getCode());
        assertEquals(1, capture.attempts);
    }

    @Test void interactiveFollowUpUsesTheActualPreviousReplyAndTrustedScore() {
        var capture = new Capture("空列表返回零");
        capture.reply = "描述了空列表的结果，但没有说明零值的判断条件。";
        var first = DifyReportSmoke.firstRound();
        var result = DifyReportSmoke.engine("offline", capture).run(first);
        assertEquals(DifyReportSmoke.inputs(first), capture.payload);
        assertEquals(capture.reply, result.value().get("teacherReply"));
        assertEquals(new BigDecimal("40.00"), DifyReportSmoke.verify(first, result));

        var second = DifyReportSmoke.followUp(first, result);
        var context = AiOutput.object(second.context());
        assertEquals(capture.reply, context.at("/reviewHistory/0/teacherReply").asText());
        assertEquals(40, context.at("/reviewHistory/0/score").asInt());
        assertEquals(4, context.at("/reviewHistory/0/dimensions").size());
        assertEquals("边界清晰", context.at("/reviewHistory/0/dimensions/0/reason").asText());
        assertEquals(AiOutput.object(first.context()).path("submitText"), context.path("submitText"));
        assertNotEquals(context.path("teacherNote"), context.at("/reviewHistory/0/teacherNote"));
        capture.reply = "重复项逐个计数，维持原有评分。";
        var updated = DifyReportSmoke.engine("offline", capture).run(second);
        assertEquals(DifyReportSmoke.inputs(second), capture.payload);
        assertEquals(capture.reply, updated.value().get("teacherReply"));
        assertEquals(2, capture.attempts);
    }

    @Test void replyIsRequiredOnlyForInteractiveGradesAndCannotServeAsEvidence() {
        var input = DifyReportSmoke.firstRound();
        var capture = new Capture("空列表返回零");
        for (var reply : java.util.Arrays.asList(null, "", " ", "回".repeat(801), "<script>")) {
            capture.reply = reply;
            assertThrows(BusinessException.class, () -> DifyReportSmoke.engine("offline", capture).run(input));
        }
        assertEquals(5, capture.attempts);
        var invented = new Capture("请重点看");
        invented.reply = "请重点看";
        assertThrows(BusinessException.class, () -> DifyReportSmoke.engine("offline", invented).run(input));
        capture.reply = "内部回复";
        var batch = DifyReportSmoke.engine("offline", capture).run(DifyReportSmoke.sample());
        assertFalse(batch.value().containsKey("teacherReply"));
    }

    @Test void roundsStayBoundedAndCannotAlterOriginalSubmissionOrItsVersion() {
        var base = DifyReportSmoke.sample();
        var rows = new java.util.ArrayList<Map<String,Object>>();
        for (int i=0;i<6;i++) rows.add(Map.of("score", i, "teacherNote", "点评",
                "teacherReply", "回".repeat(800), "teacherId", 1234, "suggestionId", i));
        var context = AiOutput.object(GradingEngine.interactive(base, "  请复核  ", rows).context());
        var history = context.path("reviewHistory");
        assertEquals(3, history.size());
        assertEquals(3, history.at("/0/score").asInt());
        assertEquals(5, history.at("/2/score").asInt());
        assertEquals(500, history.at("/2/teacherReply").asText().length());
        assertFalse(history.get(0).has("teacherId"));
        assertFalse(history.get(0).has("suggestionId"));
        assertEquals("请复核", context.path("teacherNote").asText());
        assertFalse(AiOutput.object(base.context()).has("teacherNote"));
        assertThrows(BusinessException.class, () -> GradingEngine.interactive(base, "问".repeat(1001), rows));
        var first = GradingEngine.interactive(base, "初评", rows);
        assertThrows(BusinessException.class, () -> GradingEngine.interactive(first, "追问", rows));
    }

    @Test void originalTextIsNeverTruncatedToMakeSpaceForTeacherComments() {
        var text = "文".repeat(23000);
        var base = GradingEngine.reportInput("题目", "要求", GradingRules.defaults(), BigDecimal.TEN, Map.of(),
                List.of(new AiDocuments.Block("p", text)), null);
        var row = Map.<String,Object>of("score", 8, "teacherReply", "回".repeat(300));
        var input = GradingEngine.interactive(base, "", List.of(row, row, row));
        assertTrue(input.context().length() <= AiScene.HOMEWORK.input);
        var context = AiOutput.object(input.context());
        assertEquals(text, context.at("/submitText/0/text").asText());
        assertTrue(context.path("reviewHistory").size() >= 1 && context.path("reviewHistory").size() < 3);
        assertThrows(BusinessException.class, () -> GradingEngine.interactive(base, "问".repeat(1000), List.of()));
    }
}
