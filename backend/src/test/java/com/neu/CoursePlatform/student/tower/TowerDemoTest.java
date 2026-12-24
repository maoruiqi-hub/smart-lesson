package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.BiFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:tower_d5;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.sql.init.mode=always",
    "spring.sql.init.schema-locations=classpath:profile-projection-chain-schema.sql,classpath:migration-t62-a.sql",
    "spring.main.allow-bean-definition-overriding=true",
    "app.performance-indexes.enabled=false"})
@Import(TowerDemoTest.Sample.class)
@Transactional
@Sql("/tower-d5.sql")
class TowerDemoTest {
    @TestConfiguration
    static class Sample {
        @Bean BiFunction<String,String,JsonNode> t62DrillV1(ObjectMapper json) {
            return (student,id) -> {
                if ("missing".equals(id)) return null;
                return json.createObjectNode().put("attemptId",id)
                    .put("studentNo","other".equals(id)?"7702":"7701")
                    .put("courseCode","1").put("runId","R7")
                    .put("nodeId","wrongNode".equals(id)?"N5":"N4").put("kpId","102")
                    .put("total",3).put("correctCount","low".equals(id)?1:2)
                    .put("finishedAt",OffsetDateTime.now().minusMinutes("expired".equals(id)?30:1).toString());
            };
        }
    }
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired BattleService service;

    @BeforeEach void prepare() {
        db.update("insert into student(student_no,name) values ('7701','D5')");
        db.update("update student_tower_run set created_at=? where run_id='R7'",
            java.sql.Timestamp.from(OffsetDateTime.now().minusMinutes(10).toInstant()));
    }

    JsonNode act(String op, ObjectNode body) throws Exception {
        return json.valueToTree(service.apply("7701","1","R7",op,json.treeToValue(body,BattleService.Action.class)));
    }

    ObjectNode event(String id) {
        return json.createObjectNode().put("nodeId","N3").put("revision",0)
            .put("actionId","start").put("choice","drill").put("attemptId",id);
    }

    ObjectNode action(JsonNode state, String id) {
        return json.createObjectNode().put("nodeId","N4").put("actionId",id)
            .put("revision",state.get("revision").asLong()).put("evaluationId",state.get("evaluationId").asText())
            .put("packId",state.get("packId").asText()).put("turnIndex",state.path("turnIndex").asInt())
            .put("questionId",state.at("/question/questionId").asText());
    }

    @ParameterizedTest @ValueSource(strings={"other","wrongNode","missing","expired",""})
    void invalidReceipt(String id) {
        assertThatThrownBy(()->act("event",event(id))).isInstanceOf(ResponseStatusException.class);
        assertThat(db.queryForObject("select count(*) from tower_v2_action",Integer.class)).isZero();
    }

    @Test void receiptCannotBeSpentTwice() throws Exception {
        var b=act("event",event("D9"));
        assertThat(b.get("shields").size()).isOne();
        assertThat(act("event",event("D9"))).isEqualTo(b);
        var lost=act("abandon",action(b,"leave"));
        var map=act("dismiss",action(lost,"back"));
        db.update("update tower_v2_action set created_at=?",java.sql.Timestamp.from(OffsetDateTime.now().minusMinutes(5).toInstant()));
        var replay=event("D9").put("actionId","again").put("revision",map.get("revision").asLong());
        assertThatThrownBy(()->act("event",replay)).isInstanceOf(ResponseStatusException.class);
        assertThat(db.queryForObject("select count(*) from tower_v2_action where receipt_id='D9'",Integer.class)).isOne();
    }

    @ParameterizedTest @ValueSource(booleans={true,false})
    void sameWrongAnswerAtElevenStamina(boolean shield) throws Exception {
        var state=act("event",event(shield?"D9":"low"));
        assertThat(state.get("shields").size()).isEqualTo(shield?1:0);
        // Prepare only the boundary condition, then use the production judge and evidence writer.
        var raw=db.queryForObject("select snapshot_json from tower_v2_action where revision=1",String.class);
        var snapshot=json.readValue(raw,Battle.class);
        snapshot.stamina=11;
        db.update("update tower_v2_action set snapshot_json=? where revision=1",json.writeValueAsString(snapshot));
        var body=action(state,"wrong").put("studentAnswer","A");
        if (shield) body.put("shieldItemId",state.get("shields").fieldNames().next());
        var result=act("turns",body);
        assertThat(act("turns",body)).isEqualTo(result);
        assertThat(result.get("stamina").asInt()).isEqualTo(shield?11:0);
        assertThat(result.get("life").asInt()).isEqualTo(shield?100:75);
        assertThat(result.at("/answers/0/shieldAbsorbed").asInt()).isEqualTo(shield?12:0);
        assertThat(result.get("shields").size()).isZero();
        assertThat(db.queryForObject("select count(*) from learning_answer_evidence where question_id='S01' and correct=false",Integer.class)).isOne();
    }

    @Test void rushSettlementAndReportAreIndependent() throws Exception {
        var state=act("event",event(null).put("choice","rush"));
        var evaluation=state.get("evaluationId").asText();
        assertThatThrownBy(()->service.report("7701","1","R7",evaluation)).isInstanceOf(ResponseStatusException.class);
        for(String answer:List.of("B","AC","C","A","C","AD")) {
            var turn=action(state,"turn"+state.get("turnIndex"));
            if (answer.length()==1) turn.put("studentAnswer",answer);
            else turn.putArray("studentAnswer").add("A").add(answer.substring(1));
            state=act("turns",turn);
            assertThat(act("turns",turn)).isEqualTo(state);
        }
        assertThat(state.get("coins").asInt()).isEqualTo(30);
        assertThat(state.get("correctCount").asInt()).isEqualTo(6);
        assertThat(state.at("/gold/rush").asInt()).isEqualTo(10);
        assertThat(state.at("/gold/kill").asInt()).isEqualTo(5);
        var report=service.report("7701","1","R7",evaluation);
        assertThat(report).containsEntry("dealt",42);
        assertThatThrownBy(()->service.report("7702","1","R7",evaluation)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->service.report("7701","2","R7",evaluation)).isInstanceOf(ResponseStatusException.class);
        act("dismiss",action(state,"back"));
        assertThat(service.report("7701","1","R7",evaluation)).isEqualTo(report);
        assertThat(service.view("R7")).containsEntry("coins",30);
        assertThat(db.queryForObject("select count(*) from learning_answer_evidence",Integer.class)).isEqualTo(6);
        assertThat(db.queryForObject("select count(*) from tower_v2_action where turn_index=6",Integer.class)).isOne();
    }

    @Autowired TowerRoutes routes;

    ObjectNode mapAction(String node, int revision, String choice) {
        return json.createObjectNode().put("nodeId",node).put("revision",revision)
                .put("actionId",choice+revision).put("choice",choice);
    }

    @Test @Sql({"/tower-d5.sql","/tower-d6.sql"})
    void stockAndRestAreTransactional() throws Exception {
        var buy=mapAction("S",1,"potion");
        var bought=act("actions",buy);
        assertThat(act("actions",buy)).isEqualTo(bought);
        assertThat(bought.get("potions").asInt()).isOne();
        assertThat(bought.get("coins").asInt()).isEqualTo(35);
        assertThat(bought.get("life").asInt()).isEqualTo(50);
        var use=mapAction("S",2,"use");
        assertThat(act("actions",use).get("life").asInt()).isEqualTo(70);
        assertThat(act("actions",use).get("potions").asInt()).isZero();
        assertThatThrownBy(()->act("actions",mapAction("S",3,"use"))).isInstanceOf(IllegalArgumentException.class);
        var rest=mapAction("R",3,"rest");
        assertThat(act("actions",rest).get("life").asInt()).isEqualTo(90);
        assertThat(act("actions",rest).get("life").asInt()).isEqualTo(90);
        assertThatThrownBy(()->act("actions",mapAction("R",4,"rest"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->act("actions",mapAction("R",4,"weak"))).isInstanceOf(IllegalArgumentException.class);
        act("actions",mapAction("S",4,"strong"));
        var bag=act("actions",mapAction("S",5,"weak"));
        assertThat(bag.get("coins").asInt()).isEqualTo(5);
        assertThat(bag.get("shields").size()).isEqualTo(2);
        assertThatThrownBy(()->act("actions",mapAction("S",6,"weak"))).isInstanceOf(IllegalArgumentException.class);
        assertThat(service.view("R7")).containsEntry("coins",5);
    }

    @Test @Sql({"/tower-d5.sql","/tower-d6.sql"})
    void reviewPreservesRunAndWritesSeparateEvidence() throws Exception {
        act("actions",mapAction("S",1,"strong"));
        var state=act("review",mapAction("N5",2,"review"));
        assertThat(state.get("review").asBoolean()).isTrue();
        var shield=state.get("shields").fieldNames().next();
        var invalid=action(state,"bad").put("nodeId","N5").put("shieldItemId",shield).put("studentAnswer","B");
        assertThatThrownBy(()->act("turns",invalid)).isInstanceOf(ResponseStatusException.class);
        for(String choice:List.of("B","B","A")) {
            var turn=action(state,"r"+state.get("revision")).put("nodeId","N5");
            if ("multi".equals(state.at("/question/type").asText())) turn.putArray("studentAnswer").add(choice);
            else turn.put("studentAnswer",choice);
            state=act("turns",turn);
        }
        assertThat(state.get("outcome").asText()).isEqualTo("failed");
        var map=act("dismiss",action(state,"return").put("nodeId","N5"));
        assertThat(map.get("life").asInt()).isEqualTo(50);
        assertThat(map.get("coins").asInt()).isEqualTo(35);
        assertThat(map.get("winStreak").asInt()).isEqualTo(2);
        assertThat(map.get("shields").has(shield)).isTrue();
        assertThat(db.queryForObject("select status from student_tower_node where node_id='N5'",String.class)).isEqualTo("cleared");
        assertThat(db.queryForObject("select count(*) from learning_answer_evidence where source_type='tower_review'",Integer.class)).isEqualTo(3);
        var again=act("review",mapAction("N5",map.get("revision").asInt(),"review"));
        assertThat(again.at("/question/questionId").asText()).isEqualTo("I04");
    }

    @Test @Sql({"/tower-d5.sql","/tower-d6.sql"})
    void losingLastLifeResetsOnlyGameResources() throws Exception {
        var map=act("actions",mapAction("S",1,"weak"));
        for(int i=0;i<2;i++) {
            var b=act("event",mapAction("N3",map.get("revision").asInt(),"rush"));
            if (i==0) b=act("turns",action(b,"wrong").put("studentAnswer","A"));
            else assertThat(b.at("/question/questionId").asText()).isEqualTo("S02");
            map=act("abandon",action(b,"leave"+i));
            if (i==0) map=act("dismiss",action(map,"back"));
        }
        assertThat(map.get("life").asInt()).isZero();
        routes.start("7701","1",null);
        routes.start("7701","1",null);
        String id=db.queryForObject("select run_id from student_tower_run where status='active'",String.class);
        assertThat(service.view(id)).containsEntry("life",100).containsEntry("coins",0).containsEntry("potions",0);
        assertThat(service.view(id).get("shields")).isEqualTo(java.util.Map.of());
        assertThat(db.queryForObject("select count(*) from learning_answer_evidence where correct=false",Integer.class)).isOne();
        assertThat(db.queryForObject("select room_type from student_tower_node where run_id=? and status='available'",String.class,id)).isEqualTo("battle");
    }

    @Test void exhaustedPoolFallsBackToOriginalWithoutInventingQuestions() throws Exception {
        db.update("delete from question where knowledge_point_id='102' and question_id>'S04'");
        var b=act("event",mapAction("N3",0,"rush"));
        assertThat(b.get("maxEnemyHp").asInt()).isEqualTo(28);
        b=act("turns",action(b,"miss").put("studentAnswer","A"));
        b=act("abandon",action(b,"leave"));
        b=act("dismiss",action(b,"back"));
        db.update("delete from question where knowledge_point_id='102' and question_id<>'S01'");
        b=act("event",mapAction("N3",b.get("revision").asInt(),"rush"));
        assertThat(b.at("/question/questionId").asText()).isEqualTo("S01");
        b=act("abandon",action(b,"leave2"));
        b=act("dismiss",action(b,"back2"));
        db.update("delete from question where knowledge_point_id='102'");
        var start=mapAction("N3",b.get("revision").asInt(),"rush");
        assertThatThrownBy(()->act("event",start)).isInstanceOf(IllegalArgumentException.class);
        assertThat(service.view("R7")).containsEntry("life",50).containsEntry("phase","map");
    }
}
