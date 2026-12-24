package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.entity.Student;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.function.BiFunction;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
        "spring.datasource.url=jdbc:h2:mem:study_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver","spring.sql.init.mode=always",
        "spring.sql.init.data-locations=classpath:study-demo.sql","app.performance-indexes.enabled=false",
        "T62_CURRICULUM_URL=","agentic.mode=mock"
})
@AutoConfigureMockMvc
@Transactional
class StudyIntegrationTest {
    @DynamicPropertySource
    static void schema(DynamicPropertyRegistry props) throws Exception {
        // H2 requires DEFAULT before PRIMARY KEY and does not implement filtered indexes.
        String source=new ClassPathResource("schema-kingbase.sql").getContentAsString(StandardCharsets.UTF_8)
                .replaceAll("PRIMARY KEY DEFAULT (CAST\\(nextval\\([^\\n]+? AS VARCHAR\\(64\\)\\))","DEFAULT $1 PRIMARY KEY")
                .replaceAll("(?is)CREATE UNIQUE INDEX IF NOT EXISTS [^;]+?\\sWHERE status = '(?:published|active)';","");
        var file=Files.createTempFile("study-test-", ".sql");
        Files.writeString(file,source);
        file.toFile().deleteOnExit();
        props.add("spring.sql.init.schema-locations",()->file.toUri()+",classpath:migration-t62-b.sql");
    }

    @Autowired MockMvc mvc;
    @Autowired org.apache.ibatis.session.SqlSession sessionCache;

    // Simulate an independent teacher request while the test keeps a rollback transaction.
    private void teacherUpdate(String sql) {
        db.update(sql);
        sessionCache.clearCache();
    }
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired StudyEvents events;
    @Autowired StudyTasks tasks;
    @Autowired DrillService drills;
    @Autowired @Qualifier("t62StudyV1") BiFunction<String,String,JsonNode> study;
    @Autowired @Qualifier("t62DrillV1") BiFunction<String,String,JsonNode> receipt;
    final MockHttpSession session=new MockHttpSession();

    @BeforeEach void login(){
        Student user=new Student();
        user.setStudentNo("7701");
        session.setAttribute("student",user);
    }

    @Test void graphAndSession() throws Exception {
        var data=study.apply("7701","1");
        assertTrue(data.path("unavailable").isEmpty());
        assertEquals(4,data.path("nodes").size());
        assertEquals("mastered",data.at("/nodes/0/state").asText());
        assertEquals("weak",data.at("/nodes/1/state").asText());
        assertEquals("unknown",data.at("/nodes/2/state").asText());
        assertEquals("learning",data.at("/nodes/3/state").asText());
        assertEquals(2,data.at("/abilities/0/kpIds").size());
        assertEquals(3,data.path("edges").size());
        assertEquals(3,data.path("resources").size());
        assertEquals(4,data.path("tasks").size());
        assertTrue(study.apply("7702","1").path("tasks").isEmpty());
        mvc.perform(get("/api/student/study?courseCode=1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/student/study?courseCode=1&studentId=7702").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.tasks.length()").value(4));
        mvc.perform(get("/api/student/study/tasks/501/questions").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].answer").doesNotExist());
    }

    @Test void webSnapshotAdvertisesOnlyAvailableTowerRoutes() throws Exception {
        mvc.perform(get("/api/student/study?courseCode=1").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.towerLookupAvailable").isBoolean());
    }

    @Test void reportsMissingMigrationWithoutExposingSql() {
        var error = new org.springframework.jdbc.BadSqlGrammarException("query",
                "select * from t62_study_completion", new java.sql.SQLException("test", "42P01"));
        var reply = controller.missingSchema(error);
        assertEquals(503, reply.getStatusCode().value());
        assertTrue(reply.getBody().getMsg().contains("migration-t62-b.sql"));
        var other = new org.springframework.jdbc.BadSqlGrammarException("query",
                "select * from course", new java.sql.SQLException("test", "42P01"));
        assertThrows(org.springframework.jdbc.BadSqlGrammarException.class, () -> controller.missingSchema(other));
    }

    @Autowired StudyController controller;

    @Test void optInMigrationCanRunTwiceWithoutReplacingCourseOrBindings() throws Exception {
        var migrate = new StudyConfiguration().initializeStudyTables(db.getDataSource());
        migrate.run(null);
        migrate.run(null);
        assertEquals(2, db.queryForObject("select count(*) from t62_study_binding where course_code='1'", Integer.class));
        assertEquals(4, study.apply("7701","1").path("tasks").size());
    }

    @Test void emptyQuizAndInvalidAttachmentDoNotSpendAttempts() throws Exception {
        teacherUpdate("delete from task_question where task_no='501'");
        mvc.perform(get("/api/student/study/tasks/501/questions").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isArray()).andExpect(jsonPath("$.data").isEmpty());
        teacherUpdate("update learning_task set attachment_formats='pdf，.docx' where task_no='502'");
        mvc.perform(multipart("/api/tasks/502/submit").file(new org.springframework.mock.web.MockMultipartFile(
                        "file","notes.txt","text/plain","notes".getBytes(StandardCharsets.UTF_8)))
                        .param("submissionKey","file-1").session(session))
                .andExpect(jsonPath("$.msg").value(org.hamcrest.Matchers.containsString("不允许的文件格式")));
        assertEquals(0,tasks.detail("7701","502").path("attempts").asInt());
        assertEquals(0,db.queryForObject("select count(*) from t62_submission_key",Integer.class));
    }

    @Test void taskRetryAndReturn() throws Exception {
        var before=study.apply("7701","1");
        String url="/api/tasks/502/submit";
        for (int i=0;i<2;i++) mvc.perform(multipart(url).param("content","text").param("submissionKey","same").session(session))
                .andExpect(jsonPath("$.code").value(200));
        mvc.perform(multipart(url).param("content","different").param("submissionKey","same").session(session))
                .andExpect(jsonPath("$.code").value(409));
        assertEquals(1,tasks.detail("7701","502").path("attempts").asInt());
        assertNotEquals(before.path("evidenceVersion"),study.apply("7701","1").path("evidenceVersion"));
        MockHttpSession instructor=new MockHttpSession();
        var teacher=new com.neu.CoursePlatform.entity.Teacher();
        teacher.setRole("admin");
        instructor.setAttribute("teacher",teacher);
        String id=tasks.detail("7701","502").at("/records/0/submissionId").asText();
        mvc.perform(put("/api/submissions/"+id).session(instructor).contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("status","returned","feedback","more"))))
                .andExpect(jsonPath("$.code").value(200));
        assertEquals("returned",tasks.detail("7701","502").path("state").asText());
        mvc.perform(multipart(url).param("content","text2").param("submissionKey","next").session(session))
                .andExpect(jsonPath("$.code").value(200));
        assertEquals("submitted",tasks.detail("7701","502").path("state").asText());
        teacherUpdate("update task_submission set status='graded',score=0 where task_no='502' and attempt_number=2");
        assertEquals(0,tasks.detail("7701","502").at("/records/0/score").asInt(-1));
        teacherUpdate("update learning_task set max_attempts=2 where task_no='502'");
        assertFalse(tasks.detail("7701","502").path("canSubmit").asBoolean());
        teacherUpdate("update task_assignment set status='cancelled' where task_no='502'");
        assertThrows(StudySupport.Problem.class,()->tasks.detail("7701","502"));
    }

    @Test void distinguishCancelledFromUnassignedWithoutExposingOtherStudents() {
        teacherUpdate("update task_assignment set status='cancelled' where task_no='502'");
        var cancelled=assertThrows(StudySupport.Problem.class,()->tasks.detail("7701","502"));
        var absent=assertThrows(StudySupport.Problem.class,()->tasks.detail("7702","502"));
        assertEquals(403,cancelled.code);
        assertEquals(403,absent.code);
        assertTrue(cancelled.getMessage().contains("撤销"));
        assertTrue(absent.getMessage().contains("未获分配"));
        assertFalse(absent.getMessage().contains("撤销"));
    }

    @Test void noHandInForMaterialsAndLateRules() throws Exception {
        mvc.perform(multipart("/api/tasks/503/submit").param("content","watched").session(session))
                .andExpect(jsonPath("$.code").value(500));
        teacherUpdate("update learning_task set deadline=timestamp '2020-01-01 00:00:00' where task_no='502'");
        assertFalse(tasks.detail("7701","502").path("canSubmit").asBoolean());
        teacherUpdate("update learning_task set allow_late=1 where task_no='502'");
        assertTrue(tasks.detail("7701","502").path("canSubmit").asBoolean());
        teacherUpdate("update learning_task set status='closed' where task_no='502'");
        assertFalse(tasks.detail("7701","502").path("canSubmit").asBoolean());
    }

    @Test void threePassesBothPlayersAndNoDoubleCount(){
        var time=OffsetDateTime.now().minusMinutes(5);
        for (String kind:List.of("upload","lesson")) {
            List<StudyEvents.Item> items=new ArrayList<>();
            for(int i=0;i<6;i++){
                int start=120+i%2*15;
                items.add(new StudyEvents.Item(kind+i,"play_span",start,start+15,1,15000,time.plusSeconds(i*15)));
            }
            var batch=new StudyEvents.Batch("1",kind,kind.equals("lesson")?"8":"701","s",null,items);
            var result=events.record("7701",batch);
            assertEquals(30,result.path("uniqueSec").asDouble());
            assertEquals(2,result.at("/replayWindows/0/replays").asInt());
            assertEquals(120,result.at("/replayWindows/0/startSec").asInt());
            assertEquals(90000,result.path("activeMs").asLong());
            assertEquals(0,events.record("7701",batch).path("added").asInt());
        }
        var behavior=study.apply("7701","1").path("behavior");
        assertEquals(2,behavior.size());
        for (var row:behavior){
            assertEquals(3,row.path("passes").asInt());
            assertEquals(2,row.path("replays").asInt());
            assertEquals("102",row.path("kpId").asText());
        }
        assertEquals("pending",tasks.detail("7701","503").path("state").asText());
    }

    @Test void completionDoesNotCreateSubmissions(){
        var now=OffsetDateTime.now();
        events.record("7701",new StudyEvents.Batch("1","upload","701","s",null,
            List.of(new StudyEvents.Item("p","play_span",0,162,2,81000,now))));
        events.record("7701",new StudyEvents.Batch("1","upload","702","r",null,
            List.of(new StudyEvents.Item("o","open",0,0,0,0,now),new StudyEvents.Item("r","finish_reading",0,0,0,0,now))));
        for (var task:List.of("503","504")) assertEquals("completed",tasks.detail("7701",task).path("state").asText());
        assertEquals(0,db.queryForObject("select count(*) from task_submission",Integer.class));
    }

    @Test void invalidSpans(){
        assertThrows(StudySupport.Problem.class,()->Playback.validate(new Playback.Event("s","play_span",120,270,1,15000,1),300,true));
        assertThrows(StudySupport.Problem.class,()->Playback.validate(new Playback.Event("s","play_span",170,190,1,20000,1),180,true));
        var e=List.of(new Playback.Event("s","play_span",0,30,1,30000,1),new Playback.Event("s","play_span",0,30,2,15000,2));
        var summary=Playback.summarize(e,json.createObjectNode(),0);
        assertEquals(30,summary.uniqueSec());
        assertEquals(45000,summary.activeMs());
    }

    @Test void drillReceiptAndReplay(){
        var start=new DrillService.Start("1","102","R7","N4",null,"go");
        var packet=drills.start("7701",start);
        assertEquals(packet,drills.start("7701",start));
        assertFalse(packet.at("/questions/0").has("answer"));
        var data=new DrillService.Submit("answer",List.of(new DrillService.Answer("901",json.valueToTree("A")),
                new DrillService.Answer("902",json.valueToTree("B")),new DrillService.Answer("903",json.valueToTree("0"))));
        String id=packet.get("drillId").asText();
        var record=drills.submit("7701",id,data);
        assertEquals(2,record.get("correctCount").asInt());
        assertEquals("N4",record.path("nodeId").asText());
        assertEquals("R7",record.path("runId").asText());
        assertEquals(record,drills.submit("7701",id,data));
        String attempt=record.get("attemptId").asText();
        assertNull(receipt.apply("7702",attempt));
        assertEquals(record,receipt.apply("7701",attempt));
        assertEquals(3,db.queryForObject("select count(*) from learning_answer_evidence where source_type='study_drill'",Integer.class));
        assertEquals(0,db.queryForObject("select count(*) from task_submission",Integer.class));
    }

    @Test void wrongUserOrMissingPool(){
        var packet=drills.start("7701",new DrillService.Start("1","102",null,null,null,"a1"));
        String id=packet.path("drillId").asText();
        assertThrows(StudySupport.Problem.class,()->drills.submit("7702",id,new DrillService.Submit("a2",List.of())));
        db.update("delete from t62_practice_question where question_id not in ('901','902')");
        assertThrows(StudySupport.Problem.class,()->drills.start("7701",new DrillService.Start("1","102",null,null,null,"a3")));
    }

    @Test void protectedMaterialsAndQuizAnswers() throws Exception {
        mvc.perform(get("/api/questions/907").session(session)).andExpect(jsonPath("$.data.answer").doesNotExist());
        mvc.perform(get("/api/resources/701/preview").session(session))
                .andExpect(jsonPath("$.data.previewUrl").value("/api/resources/701/stream"));
        mvc.perform(get("/api/resources/701/stream")).andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/tasks/501/submit").session(session).param("submissionKey","q1")
                .param("content",json.writeValueAsString(List.of(Map.of("no","907","response","A")))))
                .andExpect(jsonPath("$.code").value(200));
        mvc.perform(get("/api/students/7701/mistakes?courseCode=1").session(session))
                .andExpect(jsonPath("$.data.wrongList.length()").value(1))
                .andExpect(jsonPath("$.data.wrongList[0].correctAnswer").doesNotExist());
    }

    @Test void wrongQuestionAndChangedDrillAreRejected() {
        var packet=drills.start("7701",new DrillService.Start("1","102","R7","N4",null,"d"));
        String id=packet.path("drillId").asText();
        var answer=new DrillService.Answer("901",json.valueToTree("A"));
        var duplicate=new DrillService.Submit("q",List.of(answer,answer,answer));
        assertThrows(StudySupport.Problem.class,()->drills.submit("7701",id,duplicate));
        teacherUpdate("update question set stem='new' where question_id='901'");
        assertThrows(StudySupport.Problem.class,()->drills.submit("7701",id,duplicate));
        assertEquals(0,db.queryForObject("select count(*) from learning_answer_evidence where source_type='study_drill'",Integer.class));
    }
}
