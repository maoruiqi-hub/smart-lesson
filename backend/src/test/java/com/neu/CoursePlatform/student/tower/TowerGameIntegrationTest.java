package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.neu.CoursePlatform.entity.Student;
import com.neu.CoursePlatform.student.StudentStudySchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:game_loop;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver","spring.sql.init.mode=always","spring.sql.init.encoding=UTF-8",
        "spring.sql.init.data-locations=classpath:study-demo.sql,classpath:tower-demo.sql",
        "T62_CURRICULUM_URL=","agentic.mode=mock","app.performance-indexes.enabled=false"})
@AutoConfigureMockMvc
class TowerGameIntegrationTest {
    @DynamicPropertySource static void schema(DynamicPropertyRegistry props) throws Exception {StudentStudySchema.register(props);}
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    final MockHttpSession session=new MockHttpSession();
    final String base="/api/students/7701/tower-run/";
    JsonNode run;
    String url;

    @BeforeEach void setup() throws Exception {
        var user=new Student(); user.setStudentNo("7701");session.setAttribute("student",user);
        run=postJson(base+"v2/runs",json.createObjectNode().put("courseCode","1").put("focusKpId","102"),200);
        url=base+"v2/"+run.get("runId").asText()+"/actions?course_id=1";
    }
    JsonNode postJson(String path,ObjectNode command,int code) throws Exception {
        var result=mvc.perform(post(path).session(session).contentType("application/json").content(json.writeValueAsBytes(command)))
                .andExpect(status().is(code)).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray()).path("data");
    }
    JsonNode game(){return run.path("game");}
    ObjectNode command(String type){
        var f=game().path("fight");
        return json.createObjectNode().put("actionId",UUID.randomUUID().toString()).put("type",type)
                .put("nodeId",run.get("currentNodeId").asText()).put("revision",game().get("revision").asInt())
                .put("evaluationId",f.path("id").asText()).put("questionId",f.path("question").path("questionId").asText());
    }
    void act(String type) throws Exception {run=postJson(url,command(type),200);}
    ObjectNode submit(boolean perfect){
        var c=command("submit"); var answers=c.putArray("answer");
        for(var q:game().get("training").get("questions")) {
            String id=q.get("questionId").asText();
            String key=db.queryForObject("select answer from question where question_id=?",String.class,id);
            answers.addObject().put("questionId",id).put("studentAnswer",!perfect && "901".equals(id)?"C":key);
        }
        return c;
    }
    @Test @Transactional void onlyBoundPerfectDrillClearsAndCanBuyOnce() throws Exception {
        postJson(url,command("submit"),409);
        act("prepare");postJson(url,command("direct"),409);
        var submit=submit(true);run=postJson(url,submit,200);
        assertThat(game().get("gold").asInt()).isEqualTo(15);
        assertThat(postJson(url,submit,200)).isEqualTo(run);
        assertThat(game().get("streak").asInt()).isZero();
        String shop=db.queryForObject("select node_id from student_tower_node where run_id=? and room_type='shop'",String.class,run.get("runId").asText());
        var buy=command("buy").put("nodeId",shop).put("item","light");
        run=postJson(url,buy,200);run=postJson(url,buy,200);
        assertThat(game().get("gold").asInt()).isEqualTo(5);
        assertThat(game().at("/inventory/light").asInt()).isOne();
        postJson(url,buy.put("item","strong"),409);
    }
    @Test @Transactional void shieldIsSpentOnceAndRetryIsFresh() throws Exception {
        act("prepare"); run=postJson(url,submit(false),200);
        assertThat(game().at("/reports/0/turns").size()).isEqualTo(3);
        assertThat(game().at("/reports/0/turns/0/question/questionId").asText()).isEqualTo("901");
        assertThat(game().at("/reports/0/turns/0/answer").asText()).isEqualTo("C");
        assertThat(game().at("/reports/0/turns/0/correct").asBoolean()).isFalse();
        assertThat(game().path("shields").size()).isOne();
        act("enter");assertThat(game().has("pack")).isFalse();
        var turn=command("turn").put("answer","C").put("item","special");
        run=postJson(url,turn,200);run=postJson(url,turn,200);
        assertThat(game().at("/fight/stamina").asInt()).isEqualTo(30);
        assertThat(game().get("shields").size()).isZero();
        assertThat(game().at("/fight/feedback/correct").asBoolean()).isFalse();
        act("advance");act("abandon");act("enter");
        assertThat(game().get("hp").asInt()).isEqualTo(75);
        assertThat(game().get("shields").size()).isZero();
        postJson(url,command("turn").put("answer","A").put("item","special"),409);
    }
    @Test @Transactional void directBonusAfterFailureAndNoRepeatRewards() throws Exception {
        act("direct");act("enter");act("abandon");act("enter");
        String id=run.path("currentNodeId").asText();
        for(int pass=0;pass<2;pass++) {
            if(pass==1)run=postJson(url,command("review").put("nodeId",id),200);
            for(int i=0;i<6;i++) {
                var c=command("turn").put("nodeId",id);
                String answer=db.queryForObject("select answer from question where question_id=?",String.class,c.get("questionId").asText());
                run=postJson(url,c.put("answer",answer),200);
                if(i<5)run=postJson(url,command("advance").put("nodeId",id),200);
            }
            assertThat(game().get("gold").asInt()).isEqualTo(30);
            assertThat(game().get("hp").asInt()).isEqualTo(85);
        }
    }
    @Test @Transactional void exhaustedRunCannotBeReplayedAndReportsSurviveRestart() throws Exception {
        act("direct");
        for (int i=0; i<4; i++) { act("enter"); act("abandon"); }
        assertThat(run.path("status").asText()).isEqualTo("failed");
        assertThat(game().path("hp").asInt()).isZero();
        postJson(url,command("enter"),409);
        var fresh=postJson(base+"v2/runs",json.createObjectNode().put("courseCode","1").put("focusKpId","102"),200);
        assertThat(fresh.path("runId")).isNotEqualTo(run.path("runId"));
        assertThat(fresh.at("/game/hp").asInt()).isEqualTo(100);
        var response=mvc.perform(get(base+"v2/reports?course_id=1").session(session)).andExpect(status().isOk()).andReturn();
        assertThat(json.readTree(response.getResponse().getContentAsByteArray()).path("data").size()).isEqualTo(4);
    }
    @Test void concurrentTurnIsRecordedOnce() throws Exception {
        // Use a distinct student to keep this committed test independent of the rollback tests.
        var other=new Student();other.setStudentNo("7702");session.setAttribute("student",other);
        run=postJson(base.replace("7701","7702")+"v2/runs",json.createObjectNode().put("courseCode","1").put("focusKpId","101"),200);
        url=base.replace("7701","7702")+"v2/"+run.path("runId").asText()+"/actions?course_id=1";
        act("direct");act("enter");var turn=command("turn").put("answer","A");
        var pool=Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(()->postJson(url,turn,200));var second=pool.submit(()->postJson(url,turn,200));
            assertThat(first.get(10,TimeUnit.SECONDS)).isEqualTo(second.get(10,TimeUnit.SECONDS));
            assertThat(db.queryForObject("select count(*) from learning_answer_evidence where source_id=?",Integer.class,turn.path("evaluationId").asText())).isOne();
        } finally {pool.shutdownNow();}
    }
}
