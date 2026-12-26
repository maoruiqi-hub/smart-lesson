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
    "spring.sql.init.schema-locations=classpath:profile-projection-chain-schema.sql,classpath:migration-t62-a.sql,classpath:migration-t62-b.sql",
    "spring.main.allow-bean-definition-overriding=true",
    "app.performance-indexes.enabled=false"})
@Import(TowerDemoTest.Sample.class)
@Transactional
@Sql("/tower-d5.sql")
class TowerDemoTest {
    @TestConfiguration
    static class Sample {
        @Bean BiFunction<String,String,JsonNode> t62StudyV1(ObjectMapper json) {
            return (student,course) -> {
                var source=json.createObjectNode().put("courseCode",course).put("graphVersion","D5");
                var nodes=source.putArray("nodes");
                nodes.addObject().put("kpId","102").put("name","列表切片").put("mastery",55);
                nodes.addObject().put("kpId","103").put("name","列表索引").put("mastery",65);
                return source;
            };
        }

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
    @Autowired JourneyAchievements achievements;

    private JsonNode move(String run,String op,ObjectNode body) throws Exception {
        return json.valueToTree(service.apply("7701","1",run,op,json.treeToValue(body,BattleService.Action.class)));
    }

    @ParameterizedTest @ValueSource(booleans={true,false})
    void placementAndSwitching(boolean perfect) throws Exception {
        db.update("update student_tower_run set status='completed' where run_id='R7'");
        routes.start("7701","1","103");
        String run=db.queryForObject("select run_id from student_tower_run where status='active'",String.class);
        String room=db.queryForObject("select current_node_id from student_tower_run where run_id=?",String.class,run);
        var state=move(run,"enter",mapAction(room,0,"enter"));
        assertThatThrownBy(()->move(run,"difficulty",mapAction(room,1,"easy"))).isInstanceOf(ResponseStatusException.class);
        for(int i=0;i<5;i++) {
            String id=state.at("/question/questionId").asText();
            assertThat(id).isEqualTo("S0"+(i+1));
            var turn=action(state,"turn"+i).put("nodeId",room);
            String answer=db.queryForObject("select answer from question where question_id=?",String.class,id);
            if (answer.contains(",")) turn.putArray("studentAnswer").add("A").add(perfect?"C":"B");
            else turn.put("studentAnswer",perfect?answer:"D");
            state=move(run,"turns",turn);
        }
        assertThat(state.path("phase").asText()).isEqualTo("settled");
        assertThat(state.path("stamina").asInt()).isEqualTo(30);
        assertThat(service.report("7701","1",run,state.path("evaluationId").asText()))
                .containsEntry("placement",true).containsEntry("correctCount",perfect ? 5 : 0);
        var earned=achievements.read("7701","1");
        assertThat(earned.get(0).earnedAt()).isNotNull();
        assertThat(earned.get(1).earnedAt()!=null).isEqualTo(perfect);
        assertThat(achievements.read("7702","1")).allMatch(b->b.earnedAt()==null);
        var choose=action(state,"choose").put("nodeId",room).put("choice","medium");
        assertThatThrownBy(()->move(run,"dismiss",choose)).isInstanceOf(ResponseStatusException.class);
        var map=move(run,"difficulty",choose);
        assertThat(move(run,"difficulty",choose)).isEqualTo(map);
        String raw=db.queryForObject("select ai_snapshot_json from student_tower_run where run_id=?",String.class,run);
        var plan=routes.plan(raw);
        assertThat(plan.journey().firstPerfect()).isEqualTo(perfect);
        assertThat(plan.journey().packs().size()).isBetween(7,9);
        String next=routes.next(run,plan,null);
        int revision=map.path("revision").asInt();
        assertThatThrownBy(()->move(run,"difficulty",mapAction(next,revision,"medium"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->move(run,"enter",mapAction(plan.nodes().get(plan.nodes().size()-1).nodeId(),revision,"skip"))).isInstanceOf(ResponseStatusException.class);
        var switched=move(run,"difficulty",mapAction(next,revision,"hard"));
        assertThat(switched.get("coins")).isEqualTo(map.get("coins"));
        assertThat(db.queryForObject("select count(*) from student_tower_node where run_id=? and room_type in ('battle','boss','elite')",Integer.class,run)).isBetween(10,12);
        assertThat(achievements.read("7701","1")).isEqualTo(earned);
        String second=db.queryForObject("select current_node_id from student_tower_run where run_id=?",String.class,run);
        var entered=move(run,"enter",mapAction(second,switched.path("revision").asInt(),"retry"));
        var failed=move(run,"abandon",action(entered,"leave").put("nodeId",second));
        var back=move(run,"dismiss",action(failed,"back").put("nodeId",second));
        var easy=move(run,"difficulty",mapAction(second,back.path("revision").asInt(),"easy"));
        assertThat(easy.path("life").asInt()).isEqualTo(75);
        assertThat(easy.path("coins").asInt()).isEqualTo(map.path("coins").asInt());
        assertThat(service.report("7701","1",run,failed.path("evaluationId").asText())).containsEntry("outcome","failed");
    }

    @Test void onlyCompletedLearningCountsForThisStudentAndCourse() {
        db.update("insert into t62_study_completion(student_no,course_code,task_no) values ('7701','1','v1')");
        db.update("insert into learning_task(task_no,course_code) values ('hw1','1')");
        db.update("insert into task_submission(submission_id,task_no,student_no,status,submit_time) values ('s1','hw1','7701','submitted',current_timestamp)");
        for (int i=0;i<4;i++) db.update("""
            insert into t62_drill(drill_id,student_no,course_code,kp_id,action_id,digest,question_ids,version_hash,expires_at,finished_at)
            values (?,'7701','1','102',?,'d','[]','v',3000,?)
            ""","d"+i,"a"+i,i==0?null:1000L*i);
        var list=achievements.read("7701","1");
        assertThat(list.stream().filter(b->b.earnedAt()!=null).map(JourneyAchievements.Badge::id).toList())
                .containsExactly("practice","habit","study","task");
        assertThat(list.get(7).earnedAt()).isEqualTo(3000L);
        assertThat(achievements.read("7701","2")).allMatch(b->b.progress()==0);
        assertThat(achievements.read("7702","1")).allMatch(b->b.progress()==0);
    }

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

    @Test void historyIncludesPracticeAndOnlyPlayedCards() throws Exception {
        var state=act("event",event(null));
        var drill=state.get("evaluationId").asText();
        assertThat(service.history("7701","1",1).get("items")).isEqualTo(List.of());
        state=act("turns",action(state,"d1").put("studentAnswer","B"));
        var q2=action(state,"d2");
        q2.putArray("studentAnswer").add("C").add("A");
        state=act("turns",q2);
        state=act("turns",action(state,"d3").put("studentAnswer","A"));
        assertThat(state.get("practiceId").asText()).isEqualTo(drill);
        assertThat(state.get("practiceTurns").size()).isEqualTo(3);
        assertThat(state.at("/practiceTurns/2/correct").asBoolean()).isFalse();
        assertThat(state.path("practiceShield").asText()).isNotBlank();
        assertThat(state.get("question").has("key")).isFalse();
        String id=state.get("evaluationId").asText();
        var settled=act("abandon",action(state,"leave"));
        assertThat(settled.path("shields").size()).isOne();
        var report=json.valueToTree(service.report("7701","1","R7",id));
        assertThat(report.get("turns").size()).isZero();
        assertThat(report.at("/practiceTurns/0/options/B").asText()).isEqualTo("[4, 6]");
        assertThat(report.at("/practiceTurns/0/kpId").asText()).isEqualTo("102");
        assertThat(report.has("pack")).isFalse();
        var history=json.valueToTree(service.history("7701","1",1));
        assertThat(history.get("items").size()).isOne();
        assertThat(history.at("/items/0/evaluationId").asText()).isEqualTo(id);
        assertThat(history.at("/items/0").has("turns")).isFalse();
        assertThat(service.history("7702","1",1).get("items")).isEqualTo(List.of());
        assertThat(service.history("7701","other",1).get("items")).isEqualTo(List.of());
        assertThatThrownBy(()->service.history("7701","1",0)).isInstanceOf(ResponseStatusException.class);
        var back=act("dismiss",action(settled,"back"));
        assertThat(back.at("/strategies/N3").asText()).isEqualTo("drill");
        int rev=back.get("revision").asInt();
        assertThatThrownBy(()->act("event",mapAction("N3",rev,"rush"))).isInstanceOf(ResponseStatusException.class);
        var retry=act("event",mapAction("N3",rev,"drill"));
        assertThat(retry.get("phase").asText()).isEqualTo("answering");
        assertThat(retry.path("shields").size()).isOne();
        assertThat(retry.path("practiceTurns").size()).isZero();
    }

    @Test void newlyReservedExamQuestionCannotBeUsedOrCharged() throws Exception {
        var state=act("event",event(null).put("choice","rush"));
        db.update("insert into exam_question(id,exam_id,question_id) values ('EXQ1','E1','S01')");
        assertThatThrownBy(()->act("turns",action(state,"bad").put("studentAnswer","B")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("题目已变更");
        assertThat(db.queryForObject("select count(*) from learning_answer_evidence",Integer.class)).isZero();
        assertThat(service.view("R7")).containsEntry("stamina",30);
        db.update("insert into question(question_id,course_code,knowledge_point_id,type,stem,options,answer) values ('S99','1','102','single','备用题','[1,2]','A')");
        var fixed=act("repair",action(state,"fix"));
        assertThat(fixed.at("/question/questionId").asText()).isNotEqualTo("S01");
        assertThat(fixed.get("packId").asText()).isNotEqualTo(state.get("packId").asText());
    }

    @Test void preIntegrationInventoryRestoresWithoutExposingOldQuestionPack() throws Exception {
        String saved=db.queryForObject("select ai_snapshot_json from student_tower_run where run_id='R7'",String.class);
        var wrapper=json.createObjectNode();
        wrapper.set("plan",json.readTree(saved));
        var game=wrapper.putObject("game").put("gold",35).put("hp",80);
        game.putObject("inventory").put("light",1).put("strong",2).put("potion",1);
        game.putObject("fight").put("solution","private-answer");
        db.update("update student_tower_run set ai_snapshot_json=? where run_id='R7'",wrapper.toString());
        var view=json.valueToTree(service.view("R7"));
        assertThat(view.get("life").asInt()).isEqualTo(80);
        assertThat(view.get("coins").asInt()).isEqualTo(35);
        assertThat(view.get("shields").size()).isEqualTo(3);
        assertThat(view.toString()).doesNotContain("private-answer");
        assertThat(act("actions",mapAction("N5",0,"use")).get("life").asInt()).isEqualTo(100);
        assertThat(service.view("R7")).containsEntry("potions",0);
    }


    @Test void oldClearedEventWithUnfinishedEliteKeepsItsChoiceAndShieldOnce() throws Exception {
        var saved=json.createObjectNode();
        var plan=(ObjectNode)json.readTree(db.queryForObject("select ai_snapshot_json from student_tower_run where run_id='R7'",String.class));
        plan.remove("focusKpId");
        saved.set("plan",plan);
        var game=saved.putObject("game").put("section",2);
        game.putObject("strategy").put("N4","prepared");
        game.putArray("shields").add("N4");
        db.update("update student_tower_run set ai_snapshot_json=?,current_node_id='N4' where run_id='R7'",saved.toString());
        db.update("update student_tower_node set status='cleared' where node_id='N3'");
        var map=json.valueToTree(routes.snapshot("R7",saved.toString()));
        assertThat(map.path("section").asInt()).isEqualTo(2);
        assertThat(map.at("/nodes/0/status").asText()).isEqualTo("failed");
        assertThat(map.at("/nodes/1/status").asText()).isEqualTo("locked");
        assertThat(db.queryForObject("select status from student_tower_node where node_id='N3'",String.class)).isEqualTo("cleared");
        var state=act("event",mapAction("N3",0,"drill"));
        assertThat(state.path("phase").asText()).isEqualTo("answering");
        assertThat(state.path("shields").path(state.path("practiceShield").asText()).asInt()).isEqualTo(12);
        state=act("abandon",action(state,"failed"));
        state=act("dismiss",action(state,"continue"));
        state=act("event",mapAction("N3",state.path("revision").asInt(),"drill"));
        assertThat(state.path("shields").size()).isOne();
    }

    @Test void nextChapterRetainsProgressAndCanBeAcknowledgedOnlyOnce() throws Exception {
        var raw=(ObjectNode)json.readTree(db.queryForObject("select ai_snapshot_json from student_tower_run where run_id='R7'",String.class));
        var oldRooms=(com.fasterxml.jackson.databind.node.ArrayNode)raw.get("nodes");
        oldRooms.remove(2);
        oldRooms.addObject().put("nodeId","B1").put("kpId","102").put("kpName","列表切片").put("roomType","boss")
                .put("total",8).put("enemyHp",54).putArray("requires").add("N4");
        raw.putArray("remaining").add("列表索引");
        raw.putArray("remainingIds").add("103");
        db.update("update student_tower_run set ai_snapshot_json=?,current_node_id='B1' where run_id='R7'",raw.toString());
        db.update("update student_tower_node set node_id='B1',room_type='boss',knowledge_point_id='102' where node_id='N5'");
        db.update("update student_tower_node set status='cleared' where run_id='R7'");
        var boss=new Battle();
        boss.phase="settled"; boss.outcome="defeated"; boss.coins=25; boss.life=75; boss.potions=1;
        boss.nodeId="B1"; boss.evaluationId="champion"; boss.revision=1; boss.roomType="boss";
        db.update("insert into tower_v2_action(run_id,revision,action_id,evaluation_id,request_json,snapshot_json) values('R7',1,'last','champion','{}',?)",json.writeValueAsString(boss));
        var ack=mapAction("B1",1,"next").put("evaluationId","champion");
        var state=act("dismiss",ack);
        assertThat(act("dismiss",ack)).isEqualTo(state);
        assertThat(state.path("coins").asInt()).isEqualTo(25);
        assertThat(state.path("life").asInt()).isEqualTo(100);
        assertThat(state.path("potions").asInt()).isOne();
        var row=db.queryForMap("select status,ai_snapshot_json,current_node_id from student_tower_run where run_id='R7'");
        assertThat(row.get("status")).isEqualTo("active");
        var next=routes.plan((String)row.get("ai_snapshot_json"));
        assertThat(next.section()).isEqualTo(2);
        assertThat(next.nodes().get(0).kpId()).isEqualTo("103");
        assertThat(row.get("current_node_id")).isEqualTo(next.nodes().get(0).nodeId());
        assertThat(db.queryForObject("select count(*) from student_tower_node where run_id='R7'",Integer.class)).isEqualTo(3+next.nodes().size());
        assertThat(db.queryForObject("select count(*) from student_tower_node where run_id='R7' and status='cleared'",Integer.class)).isEqualTo(3);
    }

    @Test void inventoryCapsAndSingleShieldPerBattleEnforced() throws Exception {
        // Seed 200 coins and open shop on R7
        var rich=new Battle();
        rich.revision=1; rich.coins=200; rich.life=80;
        db.update("insert into tower_v2_action(run_id,revision,action_id,request_json,snapshot_json) values('R7',1,'seed','{}',?)",json.writeValueAsString(rich));
        db.update("insert into student_tower_node(node_id,run_id,node_order,row_no,col_no,room_type,knowledge_point_id,status) values('S1','R7',9,2,2,'shop','102','available')");
        var raw=(ObjectNode)json.readTree(db.queryForObject("select ai_snapshot_json from student_tower_run where run_id='R7'",String.class));
        ((com.fasterxml.jackson.databind.node.ArrayNode)raw.get("nodes")).addObject()
                .put("nodeId","S1").put("kpId","102").put("kpName","商店").put("roomType","shop")
                .put("row",2).put("col",2).put("optional",true).putArray("requires");
        db.update("update student_tower_run set ai_snapshot_json=? where run_id='R7'",raw.toString());

        int rev=1;
        for (int i=1;i<=2;i++) {
            var res=act("actions",mapAction("S1",rev,"potion"));
            rev=res.get("revision").asInt();
            assertThat(res.get("potions").asInt()).isEqualTo(i);
        }
        int capRev=rev;
        assertThatThrownBy(()->act("actions",mapAction("S1",capRev,"potion")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("恢复药已达上限");

        for (int i=1;i<=4;i++) {
            var res=act("actions",mapAction("S1",rev,"weak"));
            rev=res.get("revision").asInt();
            assertThat(res.get("shields").size()).isEqualTo(i);
        }
        int shieldCapRev=rev;
        assertThatThrownBy(()->act("actions",mapAction("S1",shieldCapRev,"strong")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("护盾已达上限");

        // Unlock N5 and enter battle with 4 shields: first turn uses 1 shield -> allowed; second turn tries 2nd shield -> rejected!
        db.update("update student_tower_node set status='cleared' where run_id='R7' and node_id in ('N3','N4')");
        var battle=act("enter",mapAction("N5",rev,null));
        var it=battle.get("shields").fieldNames();
        String firstShield=it.next();
        String secondShield=it.next();
        var t1=act("turns",action(battle,"t1").put("nodeId","N5").put("studentAnswer","B").put("shieldItemId",firstShield));
        assertThat(t1.get("shieldUsed").asBoolean()).isTrue();
        assertThat(t1.get("shields").size()).isEqualTo(3);
        assertThatThrownBy(()->act("turns",action(t1,"t2").put("nodeId","N5").put("studentAnswer","B").put("shieldItemId",secondShield)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("本场战斗已使用过护盾");
    }

    @Test void historyPagesExcludeActiveAndIntermediatePracticeAttempts() throws Exception {
        for (int i=1;i<=45;i++) {
            var saved=new Battle();
            saved.phase=i%2==0?"settled":"answering";
            saved.evaluationId="eval-"+i;
            db.update("insert into tower_v2_action(run_id,revision,action_id,evaluation_id,request_json,snapshot_json) values('R7',?,?,?,'{}',?)",i,"action-"+i,saved.evaluationId,json.writeValueAsString(saved));
        }
        var page1=json.valueToTree(service.history("7701","1",1));
        var page2=json.valueToTree(service.history("7701","1",2));
        assertThat(page1.path("items").size()).isEqualTo(20);
        assertThat(page1.path("hasNext").asBoolean()).isTrue();
        assertThat(page2.path("items").size()).isEqualTo(2);
        assertThat(page2.path("hasNext").asBoolean()).isFalse();
        assertThat(json.valueToTree(service.history("7702","1",1)).path("items").size()).isZero();
    }
}
