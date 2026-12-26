package com.neu.CoursePlatform.student.tower;
import java.util.List;

import com.neu.CoursePlatform.entity.Student;
import com.neu.CoursePlatform.student.StudentStudySchema;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import java.io.IOException;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:tower_archive;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.sql.init.mode=always",
    "app.performance-indexes.enabled=false"})
@AutoConfigureMockMvc
class TowerArchiveTest {
    @DynamicPropertySource static void schema(DynamicPropertyRegistry props) throws IOException {
        StudentStudySchema.register(props);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired TowerStudyReader studies;

    @Test void archiveDoesNotCreateRunsOrOptions() throws Exception {
        db.update("insert into course(course_code,course_name) values ('1','程序设计'),('01','前导零课程')");
        String url="/api/students/7701/tower-run/latest?course_id=1";
        var session=new MockHttpSession();
        db.update("insert into student(student_no,name) values ('7701','D4')");
        var student=new Student();
        student.setStudentNo("7701");
        session.setAttribute("student",student);
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url.replace("7701","7702")).session(session)).andExpect(status().isForbidden());
        mvc.perform(get(url).session(session)).andExpect(jsonPath("$.code").value(200)).andExpect(jsonPath("$.data").doesNotExist());
        db.update("insert into student_tower_run(run_id,student_no,course_code,version,status,current_node_id) values ('R7','7701','1',1,'active','N4'),('old','7701','1',2,'completed',null)");
        db.update("insert into student_tower_node(node_id,run_id,node_order,row_no,col_no,room_type,status,knowledge_point_id) values ('N4','R7',1,1,1,'elite','available','102')");
        for(int i=0;i<2;i++) mvc.perform(get(url).session(session))
            .andExpect(jsonPath("$.data.runId").value("R7"))
            .andExpect(jsonPath("$.data.nodes[0].nodeId").value("N4"))
            .andExpect(jsonPath("$.data.pendingRewards").isEmpty());
        mvc.perform(get(url.replace("=1","=01")).session(session)).andExpect(jsonPath("$.data").doesNotExist());
        assertThat(db.queryForObject("select count(*) from student_tower_run",Integer.class)).isEqualTo(2);
        assertThat(db.queryForObject("select count(*) from tower_node_option",Integer.class)).isZero();
        db.update("update student_tower_node set status='cleared'");
        db.update("insert into tower_node_option(option_id,run_id,node_id,option_kind,option_code,option_snapshot_json) values ('A','R7','N4','reward','a','{}'),('B','R7','N4','reward','b','{}')");
        mvc.perform(get(url).session(session)).andExpect(jsonPath("$.data.pendingRewards[0].nodeId").value("N4"));
        db.update("update tower_node_option set selected=true where option_id='A'");
        mvc.perform(get(url).session(session)).andExpect(jsonPath("$.data.pendingRewards").isEmpty());
        db.update("update student_tower_run set status='archived' where run_id='R7'");
        mvc.perform(get(url).session(session)).andExpect(jsonPath("$.data.runId").value("old"));
        db.execute("create table if not exists knowledge_relation(course_code varchar,from_knowledge_point_id varchar,to_knowledge_point_id varchar,relation_type varchar)");
        for (String id : List.of("101","102","104","105")) {
            db.update("insert into knowledge_point(knowledge_point_id,course_code,name,importance) values (?,'1',?,1)",id,id);
            db.update("insert into knowledge_mastery(mastery_id,student_no,course_code,knowledge_point_id,mastery_score,updated_at) values (?,'7701','1',?,70,current_timestamp)",id,id);
            db.update("insert into question(question_id,course_code,knowledge_point_id,type,stem,options,answer) values (?,'1',?,'single','test','[1,2]','A')",id,id);
        }
        db.update("insert into question(question_id,course_code,knowledge_point_id,type,stem,options,answer) values ('variant','1','102','single','test','[1,2]','A')");
        db.update("""
            insert into learning_answer_evidence(evidence_id,student_no,course_code,question_id,knowledge_point_id,
                difficulty,attempt_no,first_attempt,correct,source_type,source_id,idempotency_key,formula_version,answered_at)
            values ('err','7701','1','102','102',1,1,true,false,'tower','a','key','v1',current_timestamp)
            """);
        for (String id : List.of("formal-task", "formal-exam")) {
            db.update("insert into question(question_id,course_code,knowledge_point_id,type,stem,options,answer) values (?,'1','102','single','reserved','[1,2]','A')",id);
        }
        db.update("insert into task_question(task_no,question_id) values ('task-1','formal-task')");
        db.update("insert into exam_question(exam_id,question_id) values ('exam-1','formal-exam')");
        assertThat(studies.candidates("7701","1").get("102")).containsExactly("variant","102");
        for (String edge : List.of("101102","101104","102105","104105"))
            db.update("insert into knowledge_relation(course_code,from_knowledge_point_id,to_knowledge_point_id,relation_type) values ('1',?,?,'prerequisite')",edge.substring(0,3),edge.substring(3));
        String prefix="/api/students/7701/tower-run/v2/";
        for(int i=0;i<2;i++) mvc.perform(post(prefix+"runs").session(session).contentType("application/json")
                .content("{\"courseCode\":\"1\",\"focusKpId\":\"105\"}"))
                .andExpect(jsonPath("$.data.rulesVersion").value("journey-1"))
                .andExpect(jsonPath("$.data.nodes.length()").value(1))
                .andExpect(jsonPath("$.data.nodes[0].kpId").value("102"))
                .andExpect(jsonPath("$.data.journey.packs").doesNotExist())
                .andExpect(jsonPath("$.data.journey.seed").doesNotExist());
        mvc.perform(get(prefix+"achievements?course_id=1")).andExpect(status().isUnauthorized());
        mvc.perform(get(prefix.replace("7701","7702")+"achievements?course_id=1").session(session)).andExpect(status().isForbidden());
        mvc.perform(get(prefix+"achievements?course_id=1").session(session)).andExpect(jsonPath("$.data.length()").value(10));
        assertThat(db.queryForObject("select count(*) from student_tower_run where status='active'",Integer.class)).isOne();
        String run = db.queryForObject("select run_id from student_tower_run where status='active'",String.class);
        // A saved pre-journey branch must still honour all prerequisites and support card repair.
        var old=new TowerPlanner().build(studies.read("7701","1"),studies.counts("7701","1"),"105");
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
        db.update("delete from student_tower_node where run_id=?",run);
        db.update("update student_tower_run set ai_snapshot_json=?, current_node_id=? where run_id=?",
                mapper.writeValueAsString(old),old.nodes().get(0).nodeId(),run);
        int index=0;
        for (var room:old.nodes()) db.update("""
            insert into student_tower_node(node_id,run_id,node_order,row_no,col_no,room_type,status,knowledge_point_id)
            values(?,?,?,?,?,?,'locked',?)
            """,room.nodeId(),run,++index,room.row(),room.col(),room.roomType(),room.kpId());
        mvc.perform(get(url).session(session)).andExpect(jsonPath("$.data.rulesVersion").value("0.2"));
        String target = db.queryForObject("select node_id from student_tower_node where run_id=? and knowledge_point_id='105' and room_type='battle'",String.class,run);
        String visit=prefix+run+"/nodes/"+target+"/visit?course_id=1";
        db.update("update student_tower_node set status='cleared' where run_id=? and knowledge_point_id in ('101','104') and room_type='battle'",run);
        mvc.perform(post(visit).session(session)).andExpect(status().isConflict());
        db.update("update student_tower_node set status='cleared' where run_id=? and knowledge_point_id='102' and room_type='battle'",run);
        mvc.perform(post(visit).session(session)).andExpect(jsonPath("$.data.currentNodeId").value(target));
        String battle=prefix+run+"/nodes/"+target+"/";
        var entry=mapper.createObjectNode().put("actionId","enter").put("nodeId",target).put("revision",0);
        var started=mvc.perform(post(battle+"enter?course_id=1").session(session).contentType("application/json")
                .content(entry.toString())).andExpect(jsonPath("$.data.question.answer").doesNotExist())
                .andExpect(jsonPath("$.data.pack").doesNotExist()).andReturn();
        var state=mapper.readTree(started.getResponse().getContentAsString()).get("data");
        var turn=entry.put("revision",1).put("actionId","submit").put("turnIndex",1)
                .put("questionId","105").put("studentAnswer","A")
                .put("evaluationId",state.get("evaluationId").asText()).put("packId",state.get("packId").asText());
        db.update("delete from question where question_id='105'");
        mvc.perform(post(battle+"turns?course_id=1").session(session).contentType("application/json")
                .content(turn.toString())).andExpect(jsonPath("$.code").value(409));
        db.update("insert into question(question_id,course_code,knowledge_point_id,type,stem,options,answer) values ('new105','1','105','multi','replacement','[1,2,3]','A,C')");
        var repair=turn.deepCopy().put("actionId","repair");
        var repaired=mvc.perform(post(battle+"repair?course_id=1").session(session).contentType("application/json")
                .content(repair.toString())).andExpect(jsonPath("$.data.question.questionId").value("new105"))
                .andExpect(jsonPath("$.data.turnIndex").value(1)).andReturn();
        turn.put("packId",mapper.readTree(repaired.getResponse().getContentAsString()).at("/data/packId").asText())
            .put("questionId","new105").put("revision",2).putArray("studentAnswer").add("C").add("A");
        for(int i=0;i<2;i++) mvc.perform(post(battle+"turns?course_id=1").session(session)
                .contentType("application/json").content(turn.toString()))
                .andExpect(jsonPath("$.data.phase").value("settled")).andExpect(jsonPath("$.data.coins").value(15));
        mvc.perform(post(battle+"turns?course_id=1").session(session).contentType("application/json")
                .content(turn.put("actionId","stale").toString())).andExpect(status().isConflict());
        mvc.perform(get(url).session(session)).andExpect(jsonPath("$.data.battle.coins").value(15));
        assertThat(db.queryForObject("select count(*) from learning_answer_evidence where question_id='new105'",Integer.class)).isOne();
        mvc.perform(post("/api/session/logout").session(session)).andExpect(status().isOk());
        assertThat(session.isInvalid()).isTrue();
    }
}
