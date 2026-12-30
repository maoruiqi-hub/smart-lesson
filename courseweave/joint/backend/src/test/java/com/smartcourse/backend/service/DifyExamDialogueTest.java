package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static com.smartcourse.backend.service.GradingRules.*;
import static com.smartcourse.backend.service.GradingRulesTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** No HTTP client or database. Exercise the production two-turn contract through the real router. */
class DifyExamDialogueTest {
    private static final class Capture extends DifyGatewayService {
        final List<String> contexts = new ArrayList<>();
        Capture() { super(null); }
        @Override public String runWorkflow(String base, String key, Map<String,Object> inputs) {
            contexts.add((String) inputs.get("grading_context"));
            assertFalse(((String) inputs.get("system_prompt")).contains("元组示例和不可变性的说明是否足够"));
            var awards = List.of(
                Map.of("name", "列表可变性与示例", "maxScore", 5, "score", 5, "reason", "列表可变", "issue", "无", "evidence", "列表可变"),
                Map.of("name", "元组可变性与示例", "maxScore", 5, "score", 5, "reason", "元组不可变", "issue", "无", "evidence", "元组不可变"));
            return ReviewLedger.encode(Map.of("questions", List.of(Map.of(
                "questionId", 92001, "gradingPoints", awards, "comment", "示例充分", "analysis", "分别说明了可变性",
                "reviewFlags", List.of(), "missingPoints", List.of(), "improvements", List.of())),
                "overallComment", "表达清楚", "score", 999,
                "teacherReply", contexts.size()==1 ? "两项均可核实" : "元组说明充分，维持评分"));
        }
    }

    @Test void followUpUsesRealFirstRoundAndTrustedSubtotal() {
        var capture = new Capture();
        var env = new MockEnvironment().withProperty("ai.provider", "DIFY")
                .withProperty("dify.exam-grading-workflow-key", "offline");
        var identity = new ClassAccess(null,null,null) {
            @Override public Long userId() { return 1L; }
        };
        var engine = new GradingEngine(new AiRouter(env,identity,capture,null));
        var first = GradingEngine.interactive(DifySceneSmoke.examSample(), "", List.of());
        var result = engine.run(first);
        assertTrue(DifySceneSmoke.verifyExam(first, result).contains("score=10/10"));
        var followUp = DifySceneSmoke.examFollowUp(result);
        var updated = engine.run(followUp);
        assertTrue(DifySceneSmoke.verifyExam(followUp, updated).contains("teacherReply=ok"));
        assertEquals("元组说明充分，维持评分", updated.value().get("teacherReply"));
        assertEquals(2,capture.contexts.size());
        var initial = AiOutput.object(capture.contexts.get(0));
        var revised = AiOutput.object(capture.contexts.get(1));
        assertEquals("", initial.get("teacherNote").textValue());
        assertTrue(revised.path("teacherNote").asText().contains("第 1 题"));
        assertEquals(initial.get("questions"), revised.get("questions"));
        assertEquals("两项均可核实", revised.at("/reviewHistory/0/teacherReply").asText());
        assertEquals(10, revised.at("/reviewHistory/0/score").asInt());
        assertEquals("示例充分", revised.at("/reviewHistory/0/questions/0/comment").asText());
    }

    @Test void completePaperNumbersSurviveFilteringAndPartialAnswersStayLocal() {
        var q = new QuestionInput(42L,"SHORT","如何求和？","sum","说明","相加",BigDecimal.valueOf(5),
                List.of(),List.of(),List.of(),8);
        var questions = List.of(question(21,""),q,question(45,"求和"));
        var base = GradingEngine.examInput(questions,defaults(),BigDecimal.valueOf(100));
        assertFalse(base.context().contains("questionNumber"));
        assertFalse(base.context().contains("teacherNote"));
        var input = GradingEngine.interactive(base,"复查第 8 题",List.of(Map.of("score",5,
                "questions", List.of(Map.of("questionId",21,"score",0,"comment","未作答"),
                Map.of("questionId",42,"score",5,"comment","合理")))));
        var root = AiOutput.object(input.context());
        assertEquals(2,root.path("questions").size());
        assertEquals(8,root.at("/questions/0/questionNumber").asInt());
        assertEquals(42,root.at("/questions/0/questionId").asInt());
        assertEquals(1,root.at("/reviewHistory/0/questions").size());
        var response = ReviewLedger.map(AiOutput.object(answers(item(45,4,"求和"),item(42,3,"相加"))));
        response.put("teacherReply","第 8 题未说明迭代过程。");
        var value = exam(ReviewLedger.encode(response),questions,true);
        assertEquals(BigDecimal.valueOf(7),value.get("score"));
        assertEquals(0,ReviewLedger.JSON.valueToTree(value).at("/questions/0/score").asInt());
        assertFalse(exam(ReviewLedger.encode(response),questions).containsKey("teacherReply"));
        assertThrows(BusinessException.class,()->exam(answers(item(42,3,"相加")),questions,true));
        response.put("questions",List.of(item(42,3,"复查第 8 题"),item(45,4,"求和")));
        assertThrows(BusinessException.class,()->exam(ReviewLedger.encode(response),questions,true));
    }

    @Test void blankSubmissionsNeverReachTheModelAndPrivateRepliesAreValidated() {
        var empty = GradingEngine.examInput(List.of(question(9," ")),defaults(),BigDecimal.TEN);
        var input = GradingEngine.interactive(empty,"请复核",List.of());
        var result = GradingSmoke.engine("",null).run(input);
        assertEquals("LOCAL",result.meter().provider());
        assertEquals(BigDecimal.ZERO,result.value().get("score"));
        assertFalse(result.value().containsKey("teacherReply"));
        var submitted = List.of(question(9,"求和"));
        var response = ReviewLedger.map(AiOutput.object(answers(item(9,4,"求和"))));
        assertThrows(BusinessException.class,()->exam(ReviewLedger.encode(response),submitted,true));
        for(var reply: List.of(" ","文".repeat(801),"<script>")){
            response.put("teacherReply",reply);
            assertThrows(BusinessException.class,()->exam(ReviewLedger.encode(response),submitted,true));
        }
    }
}
