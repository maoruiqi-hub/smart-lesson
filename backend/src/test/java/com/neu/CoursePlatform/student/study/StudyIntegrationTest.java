package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.entity.Student;
import com.neu.CoursePlatform.student.StudentStudySchema;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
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
        StudentStudySchema.register(props);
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

    @Test void growthCountsActiveDaysOnceAndOnlyScoresFirstAttempts() throws Exception {
        String url="/api/student/study/growth?courseCode=1";
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/student/study/growth?courseCode=missing").session(session)).andExpect(status().isNotFound());
        db.update("update learning_answer_evidence set first_attempt=false where evidence_id='e101'");
        db.update("update learning_answer_evidence set answered_at=dateadd('day',-7,current_timestamp) where evidence_id='e104'");
        // A second source may mark the same question as first again. Only the earliest result counts.
        db.update("""
                insert into learning_answer_evidence(evidence_id,student_no,course_code,question_id,knowledge_point_id,
                    difficulty,attempt_no,first_attempt,correct,source_type,source_id,idempotency_key,formula_version,answered_at)
                select 'replay',student_no,course_code,question_id,knowledge_point_id,difficulty,1,true,true,
                    'tower_review','another-run','another-key',formula_version,answered_at
                from learning_answer_evidence where evidence_id='e102'
                union all
                select 'cross-week',student_no,course_code,question_id,knowledge_point_id,difficulty,1,true,true,
                    'tower','new-run','new-key',formula_version,current_timestamp
                from learning_answer_evidence where evidence_id='e104'
                """);
        db.update("insert into t62_study_completion(student_no,course_code,task_no,finished_at) values " +
                "('7701','1','503',current_timestamp),('7701','1','504',dateadd('day',-6,current_timestamp))," +
                "('7701','other','505',dateadd('day',-4,current_timestamp))");
        mvc.perform(get(url+"&studentNo=7702").session(session))
                .andExpect(jsonPath("$.data.days.length()").value(7))
                .andExpect(jsonPath("$.data.days[0].active").value(true))
                .andExpect(jsonPath("$.data.days[6].active").value(true))
                .andExpect(jsonPath("$.data.days[?(@.active == true)]").value(org.hamcrest.Matchers.hasSize(2)))
                .andExpect(jsonPath("$.data.answers").value(4))
                .andExpect(jsonPath("$.data.firstAttempts").value(1))
                .andExpect(jsonPath("$.data.firstCorrect").value(0));
        ((Student)session.getAttribute("student")).setStudentNo("7702");
        mvc.perform(get(url+"&studentNo=7701").session(session))
                .andExpect(jsonPath("$.data.days[?(@.active == true)]").isEmpty())
                .andExpect(jsonPath("$.data.answers").value(0))
                .andExpect(jsonPath("$.data.firstAttempts").value(0));
    }

    @Test void mixedRoleSessionCannotReadStudentStudyData() throws Exception {
        MockHttpSession mixed=new MockHttpSession();
        Student user=new Student();
        user.setStudentNo("7701");
        mixed.setAttribute("student",user);
        var teacher=new com.neu.CoursePlatform.entity.Teacher();
        teacher.setRole("teacher");
        mixed.setAttribute("teacher",teacher);
        mvc.perform(get("/api/student/study?courseCode=1").session(mixed))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.msg").value("请使用学生账号"));
        mvc.perform(get("/api/student/study/tasks?courseCode=1").session(mixed))
                .andExpect(status().isForbidden());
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

    @Autowired StudyController controller;
    @Autowired org.springframework.context.ApplicationContext context;

    @Test void studyTableMigrationIsOptInAndIdempotent() throws Exception {
        assertFalse(context.containsBean("initializeStudyTables"));
        var migrate = new StudyConfiguration().initializeStudyTables(db.getDataSource());
        migrate.run(null);
        migrate.run(null);
        assertEquals(2, db.queryForObject("select count(*) from t62_study_binding where course_code='1'", Integer.class));
        assertEquals(4, study.apply("7701", "1").path("tasks").size());
    }

    @Test void reportsMissingStudyTablesAsFriendly503WithoutExposingSql() {
        var error = new org.springframework.jdbc.BadSqlGrammarException("query",
                "select * from t62_study_completion", new java.sql.SQLException("test", "42P01"));
        var reply = controller.missingSchema(error);
        assertEquals(503, reply.getStatusCode().value());
        assertTrue(reply.getBody().getMsg().contains("migration-t62-b.sql"));
        assertFalse(reply.getBody().getMsg().contains("t62_study_completion"));
        var other = new org.springframework.jdbc.BadSqlGrammarException("query",
                "select * from course", new java.sql.SQLException("test", "42P01"));
        assertThrows(org.springframework.jdbc.BadSqlGrammarException.class, () -> controller.missingSchema(other));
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
        assertEquals("text",tasks.detail("7701","502").at("/records/0/content").asText());
        assertTrue(tasks.list("7701","1",java.util.Set.of()).findValues("content").isEmpty());
        assertThrows(StudySupport.Problem.class, () -> tasks.detail("7702","502"));
        mvc.perform(multipart(url).param("content","text2").param("submissionKey","next").session(session))
                .andExpect(jsonPath("$.code").value(200));
        assertEquals("submitted",tasks.detail("7701","502").path("state").asText());
        assertEquals("text2",tasks.detail("7701","502").at("/records/0/content").asText());
        assertEquals("text",tasks.detail("7701","502").at("/records/1/content").asText());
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
        assertEquals("2",record.at("/results/2/solution").asText());
        assertEquals("0",record.at("/results/2/studentAnswer").asText());
        assertEquals(packet.at("/questions/2/stem"), record.at("/results/2/stem"));
        assertFalse(packet.at("/questions/2").has("solution"));
        assertEquals(record,drills.start("7701",start));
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
    @Autowired BountyService bounties;

    private BountyService.Claim daily() {
        return new BountyService.Claim("1","102",bounties.board("7701","1").path("day").asText());
    }

    @Test void personalizedTasksPreserveHistoryAndMixedTopics() throws Exception {
        teacherUpdate("update knowledge_mastery set mastery_score=90 where knowledge_point_id='102' and student_no='7701'");
        teacherUpdate("update learning_task set knowledge_points='[\"102\",\"104\"]' where task_no='501'");
        teacherUpdate("update learning_task set knowledge_points='[\"102\",\"missing\"]' where task_no='502'");
        var rows=study.apply("7701","1").path("tasks");
        assertEquals(2,rows.size());
        assertEquals(2,tasks.list("7701","1",Set.of()).size());
        assertTrue(bounties.board("7701","1").path("items").isEmpty());
        assertEquals(4,db.queryForObject("select count(*) from task_assignment where student_no='7701'",Integer.class));
        assertEquals("503",tasks.detail("7701","503").path("taskNo").asText());
    }

    @Test void registeringAwardsTheContestMedalImmediatelyAndOnlyOnce() throws Exception {
        String api="/api/student/bounties/contests/python-sprint/register?courseCode=1";
        mvc.perform(post(api)).andExpect(status().isUnauthorized());
        mvc.perform(post(api).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contests[0].registeredAt").isNumber())
                .andExpect(jsonPath("$.data.badges[0].medalTitle").value("星火杯先锋"))
                .andExpect(jsonPath("$.data.badges[0].contestId").value("python-sprint"));
        var initial=bounties.board("7701","1");
        assertEquals(1,initial.path("badges").size());
        assertEquals(initial.at("/contests/0/registeredAt"),initial.at("/badges/0/earnedAt"));
        assertEquals(0,initial.path("points").asInt());
        assertEquals(0,db.queryForObject("select count(*) from t62_drill",Integer.class));
        assertTrue(bounties.board("7702","1").path("badges").isEmpty());
        var both=bounties.register("7701","1","python-creative");
        assertEquals(2,both.path("badges").size());
        assertEquals("创想之羽",both.at("/badges/1/medalTitle").asText());
        teacherUpdate("update t62_contest set closes_at=DATEADD('HOUR',-1,CURRENT_TIMESTAMP),medal_title='新奖章' where contest_id='python-sprint'");
        var retry=bounties.register("7701","1","python-sprint");
        assertEquals(initial.at("/badges/0"),retry.at("/badges/0"));
        assertEquals(2,db.queryForObject("select count(*) from t62_contest_registration",Integer.class));
        assertThrows(StudySupport.Problem.class,()->bounties.register("7702","1","python-sprint"));
    }

    @Test void contestWindowsAndCourseScopeAreCheckedOnTheServer() throws Exception {
        String api="/api/student/bounties/contests/python-sprint/register?courseCode=";
        teacherUpdate("insert into course(course_code,course_name) values ('2','其他课程')");
        mvc.perform(post(api+"2").session(session)).andExpect(status().isNotFound());
        teacherUpdate("update t62_contest set opens_at=DATEADD('HOUR',1,CURRENT_TIMESTAMP)");
        mvc.perform(post(api+"1").session(session)).andExpect(status().isConflict());
        teacherUpdate("update t62_contest set opens_at=DATEADD('DAY',-1,CURRENT_TIMESTAMP),closes_at=DATEADD('HOUR',-1,CURRENT_TIMESTAMP)");
        mvc.perform(post(api+"1").session(session)).andExpect(status().isConflict());
        assertTrue(bounties.board("7701","1").path("badges").isEmpty());
        assertEquals(0,db.queryForObject("select count(*) from t62_contest_registration",Integer.class));
    }

    @Test void bountyUsesOneTimedPacketAndOneReward() throws Exception {
        mvc.perform(get("/api/student/bounties?courseCode=1")).andExpect(status().isUnauthorized());
        var claim=daily();
        var first=bounties.claim("7701",claim);
        assertEquals(5,first.path("points").asInt());
        String drill=first.at("/items/0/drillId").asText();
        assertEquals(drill,bounties.claim("7701",claim).at("/items/0/drillId").asText());
        assertTrue(drills.resumeBounty("7701","1",drill).at("/questions/0/answer").isMissingNode());
        assertThrows(StudySupport.Problem.class,()->drills.resumeBounty("7702","1",drill));
        assertThrows(StudySupport.Problem.class,()->drills.resumeBounty("7701","2",drill));
        var data=new DrillService.Submit("ace",List.of(new DrillService.Answer("901",json.valueToTree("A")),
                new DrillService.Answer("902",json.valueToTree("B")),new DrillService.Answer("903",json.valueToTree("2"))));
        var record=drills.submit("7701",drill,data);
        assertEquals(25,record.at("/bounty/bonus").asInt());
        assertEquals("flame",record.at("/bounty/medal").asText());
        assertEquals(record.toString(),drills.submit("7701",drill,data).toString());
        var result=bounties.board("7701","1");
        assertEquals(30,result.path("points").asInt());
        assertEquals(1,result.path("badges").size());
        assertEquals("won",result.at("/items/0/status").asText());
        assertEquals(0,bounties.board("7702","1").path("points").asInt());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints={1,2})
    void onlyPerfectScoresEarnMedals(int score) {
        String drill=bounties.claim("7701",daily()).at("/items/0/drillId").asText();
        var answers=List.of(new DrillService.Answer("901",json.valueToTree("A")),
                new DrillService.Answer("902",json.valueToTree(score==2?"B":"A")),
                new DrillService.Answer("903",json.valueToTree("99")));
        var record=drills.submit("7701",drill,new DrillService.Submit("partial",answers));
        assertEquals(score,record.path("correctCount").asInt());
        assertEquals(score==2?25:0,record.at("/bounty/bonus").asInt());
        var board=bounties.board("7701","1");
        assertEquals(score==2?30:5,board.path("points").asInt());
        assertEquals(score==2?"won":"lost",board.at("/items/0/status").asText());
        assertTrue(board.path("badges").isEmpty());
    }

    @Test void lateClaimAndExpiryNeverGrantClearPoints() {
        var offer=daily();
        assertThrows(StudySupport.Problem.class,()->bounties.claim("7701",new BountyService.Claim("1","102","2000-01-01")));
        String drill=bounties.claim("7701",offer).at("/items/0/drillId").asText();
        db.update("update t62_drill set expires_at=1 where drill_id=?",drill);
        db.update("update t62_bounty set expires_at=1 where drill_id=?",drill);
        assertThrows(StudySupport.Problem.class,()->drills.resumeBounty("7701","1",drill));
        var board=bounties.claim("7701",offer);
        assertEquals("expired",board.at("/items/0/status").asText());
        assertEquals(5,board.path("points").asInt());
        assertTrue(board.path("badges").isEmpty());
    }
}
