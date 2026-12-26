package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.agentic.AgenticClient;
import com.neu.CoursePlatform.agentic.AgenticRequest;
import com.neu.CoursePlatform.service.impl.TowerDiagnosisAsyncService;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

/** An optional post-commit projection. No response or retry writes to the battle journal. */
@Service
public class TrialDiagnosis {
    record Request(String evaluation, String course, String point, String type,
                   boolean cleared, List<Battle.Feedback> turns, List<Battle.Card> played) {}
    private final ApplicationEventPublisher events;
    private final AgenticClient client;
    private final TowerDiagnosisAsyncService reports;
    private final ObjectMapper json;
    private final JdbcTemplate db;

    public TrialDiagnosis(ApplicationEventPublisher events, AgenticClient client,
                          TowerDiagnosisAsyncService reports, ObjectMapper json, JdbcTemplate db) {
        this.events=events;
        this.client=client;
        this.reports=reports;
        this.json=json;
        this.db=db;
    }

    private boolean available() {
        return !client.isMockMode() && client.isConfiguredForRealAi();
    }

    void schedule(String course,String point,Battle b) {
        if (b.answers.isEmpty() || !available()) return;
        events.publishEvent(new Request(b.evaluationId,course,point,b.roomType,
                !"failed".equals(b.outcome),List.copyOf(b.answers), List.copyOf(b.pack.subList(0,b.answers.size()))));
    }

    @Async
    @TransactionalEventListener
    public void generate(Request event) throws Exception {
        var request=new AgenticRequest();
        request.setCourseCode(event.course());
        request.setKnowledgePointId(event.point());
        request.setContent("根据已判定回合给出简短针对性的学习建议，返回 summary 和 recommendedAction。");
        var turns=event.turns();
        request.setContext(Map.of("knowledgePointId",event.point(),"roomType",event.type(),
                "cleared",event.cleared(),"correctRate",turns.stream().filter(Battle.Feedback::correct).count()/(double)turns.size(),
                "answers",turns.stream().map(t->Map.of("turnIndex",t.turnIndex(),"stem",t.stem(),"correct",t.correct())).toList()));
        var output=new LinkedHashMap<String,String>();
        output.put("status","failed");
        try {
            var response=reports.diagnose(request);
            if ("success".equals(response.get("aiReportStatus")) && response.get("report") instanceof Map<?,?> body) {
                output.putAll(review(event,body));
            }
        } catch (RuntimeException unavailable) {
            // The upstream exception may include private request data.
            output.put("status","failed");
        }
        db.update("insert into tower_v2_report(evaluation_id,report_json) values (?,?)",
                event.evaluation(),json.writeValueAsString(output));
    }

    // Prefer genuine free-form LLM analysis when present; fall back cleanly to safe turn templates
    // when a provider returns bare turn indices or blank fields.
    static Map<String,String> review(Request event, Map<?,?> selection) {
        var turns=event.turns();
        boolean allCorrect=turns.stream().allMatch(Battle.Feedback::correct);
        var eligible=turns.stream().filter(t -> allCorrect || !t.correct()).toList();
        if (eligible.isEmpty()) return Map.of("status","skipped");

        String rawSummary=selection.get("summary") instanceof String s ? s.strip() : "";
        String rawAction=selection.get("recommendedAction") instanceof String a ? a.strip() : "";
        boolean isBareIndex=rawSummary.matches("\\d+");
        boolean isEnumAction=Set.of("trace","compare","vary","explain").contains(rawAction);

        if (!rawSummary.isBlank() && !isBareIndex) {
            String action = (!rawAction.isBlank() && !isEnumAction)
                    ? rawAction
                    : fallbackAction(rawAction, allCorrect);
            return Map.of("status","success","summary",rawSummary,"action",action);
        }

        var pick=eligible.stream().filter(t->String.valueOf(t.turnIndex()).equals(rawSummary))
                .findFirst().orElse(eligible.get(0));
        var options=event.played().get(turns.indexOf(pick)).options();
        String answer=String.join("、",pick.correctOptionIds().stream()
                .map(id->options.getOrDefault(id,id)).toList());
        String summary="第 "+pick.turnIndex()+" 题"+(allCorrect?"答对了。": "的正确答案是「"+answer+"」。");
        if (answer.isBlank() || answer.length()>65) summary="再看一遍第 "+pick.turnIndex()+" 题。";
        return Map.of("status","success","summary",summary,"action",fallbackAction(rawAction,allCorrect));
    }

    private static String fallbackAction(String key, boolean allCorrect) {
        return switch (key) {
            case "trace" -> "把每一步的结果写下来，看看哪一步最容易出错。";
            case "compare" -> allCorrect ? "试着说说其他选项为什么不合适。" : "对照你的选择，找出两个选项的关键区别。";
            case "vary" -> "换一个条件再做一遍，答案会变吗？";
            default -> "先遮住答案，用自己的话讲一遍解题思路。";
        };
    }

    JsonNode read(Battle b,Timestamp settled) {
        var result=json.createObjectNode();
        if (b.answers.isEmpty()) return result.put("status","skipped");
        var rows=db.queryForList("select report_json from tower_v2_report where evaluation_id=?",String.class,b.evaluationId);
        if (!rows.isEmpty()) {
            try { return json.readTree(rows.get(0)); }
            catch (java.io.IOException invalid) { return result.put("status","failed"); }
        }
        if (!available()) return result.put("status","skipped");
        return result.put("status",settled.toInstant().plusSeconds(90).isAfter(Instant.now())?"pending":"failed");
    }
}
