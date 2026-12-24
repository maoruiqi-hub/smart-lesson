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
                   boolean cleared, List<Battle.Feedback> turns) {}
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
                !"failed".equals(b.outcome),List.copyOf(b.answers)));
    }

    @Async
    @TransactionalEventListener
    public void generate(Request event) throws Exception {
        var request=new AgenticRequest();
        request.setCourseCode(event.course());
        request.setKnowledgePointId(event.point());
        request.setContent("根据已判定回合给出简短的学习建议，返回 summary 和 recommendedAction。");
        var turns=event.turns();
        request.setContext(Map.of("knowledgePointId",event.point(),"roomType",event.type(),
                "cleared",event.cleared(),"correctRate",turns.stream().filter(Battle.Feedback::correct).count()/(double)turns.size(),
                "answers",turns.stream().map(t->Map.of("stem",t.stem(),"correct",t.correct())).toList()));
        var output=new LinkedHashMap<String,String>();
        output.put("status","failed");
        try {
            var response=reports.diagnose(request);
            if ("success".equals(response.get("aiReportStatus")) && response.get("report") instanceof Map<?,?> body) {
                if (body.get("summary") instanceof String text && !text.isBlank()) {
                    output.put("summary",text);
                    output.put("status","success");
                }
                if (body.get("recommendedAction") instanceof String action) output.put("action",action);
            }
        } catch (RuntimeException unavailable) {
            // The upstream exception may include private request data.
            output.put("status","failed");
        }
        db.update("insert into tower_v2_report(evaluation_id,report_json) values (?,?)",
                event.evaluation(),json.writeValueAsString(output));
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
