package com.smartcourse.backend.service;
import com.fasterxml.jackson.databind.JsonNode;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.controller.GradingController;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.common.BusinessException;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.util.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ReviewLedgerIntegrationTest {
    @Autowired TeachingClassRepository classes;
    @Autowired ClassStudentRepository members;
    @Autowired PythonCourseService course;
    @Autowired GradingDesk desk;
    @Autowired GradingController controller;
    @Autowired ReviewLedger ledger;
    @Autowired LearningTaskRepository tasks;
    @Autowired GradingBatch batch;
    @Autowired TransactionTemplate tx;
    @Autowired ExamPublicationRepository publications;
    @Autowired ExamSessionService exams;
    private LearningTask task;
    private TaskSubmission submission;
    private long tid,id,sid;
    private void login(long user,String role){
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user,null,
            List.of(new SimpleGrantedAuthority("ROLE_"+role))));
    }
    @BeforeEach void setup(){
        login(9301,"TEACHER");
        sid=9302;
        var tc=new TeachingClass();
        tc.setTeacherId(9301L);tc.setCourseId(course.courseId());tc.setClassName("验证班");
        tc.setStatus("OPEN");tc.setSemester("春季");tc.setCourseInfoJson("{}");
        long cid=classes.save(tc).getId();
        var m=new ClassStudent();m.setClassId(cid);m.setStudentId(sid);m.setStatus("ACTIVE");m.setJoinedAt(ExamClock.now());members.save(m);
        task=new LearningTask();task.setCreatorId(9301L);task.setClassId(cid);task.setTaskType("HOMEWORK");
        task.setTaskTitle("数据清洗");task.setTotalScore(BigDecimal.valueOf(50));task.setSubmitMethod("TEXT");
        task.setStatus("PUBLISHED");task.setScoreComponent("作业");task.setAllowLateSubmit(false);
        tid=tasks.save(task).getId();
        submission=new TaskSubmission();submission.setTaskId(tid);submission.setStudentId(sid);
        submission.setStatus("SUBMITTED");submission.setSubmitText("清洗数据");submission.setSubmitAt(ExamClock.now().withNano(0));
        id=desk.submissions.saveAndFlush(submission).getId();
    }
    @AfterEach void logout(){SecurityContextHolder.clearContext();}
    @Autowired ClassEvidence evidence;
    @Test void onlyCurrentConfirmedHomeworkCountsOncePerNode(){
        submission.setStatus("GRADED");
        submission.setScore(BigDecimal.TEN);
        desk.submissions.saveAndFlush(submission);
        var node=Map.of("knowledgeNodeId",42,"coverageStatus","PARTIAL");
        var meta=new HashMap<String,Object>();
        meta.put("weighted",10);
        meta.put("review",Map.of("dimensions",Map.of("R",80,"L",60,"K",70,"I",75)));
        meta.put("approved",Map.of("knowledgePoints",List.of(node,node)));
        meta.put("submittedAt",submission.getSubmitAt().minusDays(1).toString());
        ledger.add(task,id,sid,"CONFIRMED",meta);
        meta.put("submittedAt",submission.getSubmitAt().toString());
        ledger.add(task,id,sid,"SUGGESTED",meta);
        task.setKnowledgeNodeIdsJson("[42]");
        tasks.saveAndFlush(task);
        var before=evidence.evidence(task.getClassId()).getData();
        assertTrue(before.homework().isEmpty());
        assertEquals(1,before.manualConfirmed());
        assertEquals(1,before.manualByNode().get(42L));
        ledger.add(task,id,sid,"CONFIRMED",meta);
        var after=evidence.evidence(task.getClassId()).getData();
        var rows=after.homework();
        assertEquals(1,rows.size());
        assertEquals(0,after.manualConfirmed());
        assertTrue(after.manualByNode().isEmpty());
        var counts=rows.get(0).nodes().get(42L);
        assertEquals(BigDecimal.ONE,counts.get("PARTIAL"));
        assertEquals(BigDecimal.ONE,counts.get("KCount"));
        assertEquals(BigDecimal.valueOf(70),counts.get("K"));
    }
    private long suggestion(){
        var w=desk.read(tid,id);
        var value=GradingRules.report(GradingRulesTest.reportJson(),w.input().rubric(),w.input().max(),w.input().blocks(),Map.of(),"正文");
        return ledger.add(task,id,sid,"SUGGESTED",Map.of("version",w.version(),"submittedAt",w.occurrence(),
            "rubric",w.input().rubric(),"value",value)).getId();
    }
    private GradingDesk.Review review(Long advice,BigDecimal score){
        return new GradingDesk.Review(desk.read(tid,id).revision(),advice,Map.of(),score,"教师评语",null,false,null,null);
    }
    private GradingDesk offlineDesk(List<JsonNode> calls){
        var engine=new GradingEngine(desk.engine.router){
            @Override Result run(Input in,java.util.function.Consumer<AiRouter.Meter> usage){
                if(in.local())return new Result(GradingRules.exam(null,in.questions()),null);
                calls.add(AiOutput.object(in.context()));
                var value=in.scene()==AiScene.EXAM?GradingRules.exam(GradingRulesTest.answers(
                        GradingRulesTest.item(12,3,"sum(data)"),GradingRulesTest.item(13,4,"sum(data)")),in.questions()):
                        GradingRules.report(GradingRulesTest.reportJson(),in.rubric(),in.max(),in.blocks(),Map.of(),"正文");
                if(in.interactive())value.put("teacherReply","私有答复"+calls.size());
                return new Result(value,null);
            }
        };
        return new GradingDesk(ledger,engine,desk.submissions,desk.attempts,tx,"uploads");
    }
    private ExamAttempt submitExam(String answer){
        task.setTaskType("EXAM");task.setPaperId(41L);task.setTotalScore(BigDecimal.valueOf(15));
        tasks.saveAndFlush(task);
        var items=new ArrayList<ExamMarking.Item>();
        for(int i=1;i<=3;i++)items.add(new ExamMarking.Item(10L+i,i==1?"SINGLE":"SHORT",
                "求和题 "+i,"[]",i==1?"A":"sum(data)","求和方法","EASY",BigDecimal.valueOf(5),i,List.of(),List.of()));
        var paper=new ExamMarking.Paper(task.getPaperId(),"求和练习","",1,30,task.getTotalScore(),items);
        publications.saveAndFlush(new ExamPublication(task,"exam-"+tid,1,30,3,ExamMarking.encode(paper)));
        var attempt=new ExamAttempt();
        attempt.setPaperId(task.getPaperId());attempt.setStudentId(sid);attempt.setTaskId(tid);
        ExamMarking.submit(attempt,paper,List.of(new ExamMarking.Answer(11L,"A",false),
                new ExamMarking.Answer(12L,answer,false),new ExamMarking.Answer(13L,answer,false)),ExamClock.now().withNano(0));
        id=desk.attempts.saveAndFlush(attempt).getId();
        return attempt;
    }
    @Test void examDialoguePreservesTeacherMarksAndKeepsSubjectiveSubtotalSeparate(){
        var attempt=submitExam("使用 sum(data) 求和");
        var calls=new ArrayList<JsonNode>();
        var local=offlineDesk(calls);
        var initial=local.generateForTeacher(tid,id,false,new GradingDesk.Generation("",desk.read(tid,id).revision(),null));
        long previous=(Long)initial.get("suggestionId");
        assertEquals(2,calls.get(0).at("/questions/0/questionNumber").asInt());
        assertEquals(2,calls.get(0).path("questions").size());
        assertEquals(7,((BigDecimal)initial.get("score")).intValueExact());
        assertNull(attempt.getTotalScore());
        var stale=new GradingDesk.Generation("第 2 题是否漏给分？",desk.read(tid,id).revision(),previous);
        var marks=List.of(new ExamMarking.Mark(12L,BigDecimal.valueOf(5),"老师保留的评语"),
                new ExamMarking.Mark(13L,BigDecimal.valueOf(4),"继续练习"));
        exams.grade(id,new ExamMarking.Grade(marks,false,attempt.getSaveRevision()));
        String manual=attempt.getAnswerJson();
        assertTrue(manual.contains("老师保留的评语"));
        assertEquals(409,assertThrows(BusinessException.class,()->local.generateForTeacher(tid,id,true,stale)).getCode());
        var current=local.generateForTeacher(tid,id,true,new GradingDesk.Generation(stale.teacherNote(),desk.read(tid,id).revision(),previous));
        assertEquals(2,calls.size());
        JsonNode history=calls.get(1).at("/reviewHistory/0");
        assertEquals(7,history.path("score").asInt());
        assertEquals("私有答复1",history.path("teacherReply").asText());
        assertEquals(12,history.at("/questions/0/questionId").asInt());
        assertEquals(3,history.at("/questions/0/score").asInt());
        assertFalse(calls.get(1).toString().contains("老师保留的评语"));
        assertEquals(manual,attempt.getAnswerJson());
        assertNull(attempt.getTotalScore());
        JsonNode rounds=ReviewLedger.JSON.valueToTree(desk.details(tid,id).get("rounds"));
        assertEquals(2,rounds.size());
        assertEquals(stale.teacherNote(),rounds.at("/1/teacherNote").asText());
        assertEquals("私有答复2",rounds.at("/1/teacherReply").asText());
        assertEquals(7,rounds.at("/1/score").asInt());
        controller.review(tid,id,"confirmed",new GradingDesk.Review(desk.read(tid,id).revision(),
                (Long)current.get("suggestionId"),null,null,null,null,true,marks,attempt.getSaveRevision()));
        assertEquals(14,attempt.getTotalScore().intValueExact());
        assertEquals(9,attempt.getSubjectiveScore().intValueExact());
        var approved=ReviewLedger.data(desk.read(tid,id).latest("CONFIRMED")).path("approved");
        assertTrue(approved.has("questions"));
        assertFalse(approved.toString().contains("私有答复"));
        assertFalse(approved.toString().contains(stale.teacherNote()));
        assertThrows(BusinessException.class,()->local.generateForTeacher(tid,id,true,null));
        assertEquals(2,calls.size());
    }
    @Test void emptyExamUsesLocalRulesAndLegacyRoundsRecoverTheirSubtotal(){
        submitExam("");
        var calls=new ArrayList<JsonNode>();
        var local=offlineDesk(calls);
        var w=desk.read(tid,id);
        var old=new LinkedHashMap<>(GradingRules.exam(null,w.input().questions()));
        old.remove("score");
        var prior=ledger.add(task,id,sid,"SUGGESTED",Map.of("version",w.version(),"value",old));
        assertEquals(0,((BigDecimal)local.advice(tid,id,true,false).get("score")).signum());
        assertEquals(1,batch.preview(tid,new GradingBatch.Selection(List.of(id),null)).reused());
        local.generateForTeacher(tid,id,true,new GradingDesk.Generation("",desk.read(tid,id).revision(),prior.getId()));
        assertTrue(calls.isEmpty());
        JsonNode rounds=ReviewLedger.JSON.valueToTree(local.details(tid,id).get("rounds"));
        assertEquals(2,rounds.size());
        assertEquals(0,rounds.at("/0/score").asInt(-1));
        assertEquals("",rounds.at("/1/teacherReply").asText());
        assertTrue(rounds.at("/1/overallComment").asText().contains("未作答"));
    }
    @Test void taskRequirementsApplyToBatchAndIndividualGradingWithoutSharingPersonalNotes(){
        var calls=new ArrayList<JsonNode>();
        var local=offlineDesk(calls);
        var selection=new GradingBatch.Selection(List.of(id),null);
        suggestion();
        assertEquals(1,batch.preview(tid,selection).reused());
        var rubric=ReviewLedger.map(ReviewLedger.JSON.valueToTree(ledger.get(tid)));
        rubric.put("requirements","核对清洗前后的记录数");
        controller.save(tid,rubric);
        var plan=batch.preview(tid,selection);
        assertEquals(1,plan.calls());
        local.generate(tid,id,false,plan.items().get(0).revision());
        assertEquals("核对清洗前后的记录数",calls.get(0).path("requirements").asText());
        assertFalse(calls.get(0).has("teacherNote"));

        var work=local.read(tid,id);
        local.generateForTeacher(tid,id,true,new GradingDesk.Generation("复核第二段",work.revision(),work.suggestion().getId()));
        assertEquals("核对清洗前后的记录数",calls.get(1).path("requirements").asText());
        assertEquals("复核第二段",calls.get(1).path("teacherNote").asText());
        assertEquals("核对清洗前后的记录数",ledger.get(tid).requirements());
    }
    @Test void teacherDialogueKeepsDraftPrivateAndRequiresExplicitConfirmation(){
        var calls=new ArrayList<JsonNode>();
        var local=offlineDesk(calls);
        var first=new GradingDesk.Generation("  ",desk.read(tid,id).revision(),null);
        var initial=local.generateForTeacher(tid,id,false,first);
        long previous=(Long)initial.get("suggestionId");
        assertFalse(initial.containsKey("teacherReply"));
        assertTrue(calls.get(0).path("reviewHistory").isEmpty());
        assertEquals(409,assertThrows(BusinessException.class,()->local.generateForTeacher(tid,id,true,first)).getCode());
        var marks=Map.of("R",BigDecimal.TEN,"L",BigDecimal.TEN,"K",BigDecimal.TEN,"I",BigDecimal.TEN);
        controller.review(tid,id,"draft",new GradingDesk.Review(desk.read(tid,id).revision(),previous,marks,
                BigDecimal.valueOf(5),"保留老师的草稿",null,true,null,null));
        String revision=desk.read(tid,id).revision();
        for(Long wrong:Arrays.asList(null,previous+1)){
            var request=new GradingDesk.Generation("重新检查边界",revision,wrong);
            assertEquals(409,assertThrows(BusinessException.class,()->local.generateForTeacher(tid,id,true,request)).getCode());
        }
        var second=local.generateForTeacher(tid,id,false,new GradingDesk.Generation("  重新检查边界 ",revision,previous));
        long current=(Long)second.get("suggestionId");
        assertNotEquals(previous,current);
        assertEquals(2,calls.size());
        assertEquals("重新检查边界",calls.get(1).path("teacherNote").asText());
        assertEquals("私有答复1",calls.get(1).path("reviewHistory").path(0).path("teacherReply").asText());
        var details=desk.details(tid,id);
        details.remove("history"); // The event timeline includes Java timestamps.
        JsonNode view=ReviewLedger.JSON.valueToTree(details);
        assertEquals(2,view.path("rounds").size());
        assertEquals(previous,view.at("/rounds/0/suggestionId").asLong());
        assertEquals("重新检查边界",view.at("/rounds/1/teacherNote").asText());
        assertEquals("私有答复2",view.at("/rounds/1/teacherReply").asText());
        assertEquals(45,view.at("/rounds/1/score").asInt());
        assertEquals("保留老师的草稿",view.at("/draft/comment").asText());
        assertFalse(view.at("/draft/share").asBoolean(true));
        assertFalse(view.path("suggestion").has("teacherReply"));
        assertNull(submission.getScore());
        assertNull(submission.getTeacherComment());
        controller.review(tid,id,"confirmed",new GradingDesk.Review(view.path("revision").asText(),current,marks,
                BigDecimal.valueOf(5),"教师最终评语",null,true,null,null));
        assertEquals(5,submission.getScore().intValueExact());
        assertEquals("教师最终评语",submission.getTeacherComment());
        var approved=ReviewLedger.data(desk.read(tid,id).latest("CONFIRMED")).path("approved");
        assertTrue(approved.has("dimensions"));
        assertFalse(approved.toString().contains("私有答复"));
        assertFalse(approved.toString().contains("重新检查边界"));
        assertThrows(BusinessException.class,()->local.generateForTeacher(tid,id,true,null));
        login(sid,"STUDENT");
        assertThrows(BusinessException.class,()->desk.history(tid,id,current));
        assertEquals(2,calls.size());
    }
    @Test void legacyAndRejectedRoundsNeverContaminateNewWork(){
        var calls=new ArrayList<JsonNode>();
        var local=offlineDesk(calls);
        long legacy=suggestion();
        assertEquals(legacy,local.generateForTeacher(tid,id,false,new GradingDesk.Generation(null,null,null)).get("suggestionId"));
        var oversized=new GradingDesk.Generation("多".repeat(1001),desk.read(tid,id).revision(),legacy);
        assertEquals(400,assertThrows(BusinessException.class,()->local.generateForTeacher(tid,id,true,oversized)).getCode());
        assertTrue(calls.isEmpty());
        controller.review(tid,id,"rejected",review(legacy,null));
        local.generateForTeacher(tid,id,false,new GradingDesk.Generation("核对知识点",desk.read(tid,id).revision(),null));
        assertTrue(calls.get(0).path("reviewHistory").isEmpty());
        submission.setSubmitText("第二次提交，清洗数据");
        desk.submissions.saveAndFlush(submission);
        assertEquals(List.of(),desk.details(tid,id).get("rounds"));
        task.setStatus("GRADED");
        tasks.saveAndFlush(task);
        assertThrows(BusinessException.class,()->local.generateForTeacher(tid,id,true,null));
        assertEquals(1,calls.size());
    }
    @Test void routeChangePreservesVerifiedLegacyDraftButNotChangedSubmission(){
        var w=desk.read(tid,id);
        var material=ReviewLedger.map(AiOutput.object(w.input().context()));
        material.remove("weights");
        var legacy=GradingDesk.digest(List.of(w.submission(),material,w.input().prompt(),"DIFY","past",w.warning()));
        var value=GradingRules.report(GradingRulesTest.reportJson(),w.input().rubric(),w.input().max(),w.input().blocks(),Map.of(),"正文");
        var event=ledger.add(task,id,sid,"SUGGESTED",Map.of("version",legacy,"submittedAt",w.occurrence(),
            "rubric",w.input().rubric(),"value",value,"meter",new AiRouter.Meter("DIFY","past",1,null)));
        ledger.add(task,id,sid,"DRAFT",Map.of("version",legacy,"rubric",w.input().rubric(),"review",review(event.getId(),null)));
        var view=desk.details(tid,id);
        assertEquals("SUGGESTED",view.get("state"));
        assertNotNull(view.get("draft"));
        assertEquals(1,((List<?>)view.get("rounds")).size());
        assertNull(submission.getScore());
        submission.setSubmitText("不同正文");desk.submissions.saveAndFlush(submission);
        assertEquals("STALE",desk.details(tid,id).get("state"));
        assertNull(desk.details(tid,id).get("draft"));
        assertNotNull(desk.history(tid,id,event.getId()).get("value"));
    }
    @Test void reuseDraftRejectAndResubmit(){
        long first=suggestion();
        assertEquals(first,desk.advice(tid,id,false,false).get("suggestionId"));
        assertEquals(1,batch.preview(tid,new GradingBatch.Selection(List.of(id),null)).reused());
        var draft=review(first,null);
        controller.review(tid,id,"draft",draft);
        assertNotNull(desk.details(tid,id).get("draft"));
        assertThrows(BusinessException.class,()->controller.review(tid,id,"rejected",draft));
        assertNull(submission.getScore());
        controller.review(tid,id,"rejected",review(first,null));
        assertTrue(desk.advice(tid,id,true,false).isEmpty());
        suggestion();submission.setSubmitText("修订后的正文");desk.submissions.saveAndFlush(submission);
        assertTrue(desk.advice(tid,id,true,false).isEmpty());
        assertEquals("STALE",desk.details(tid,id).get("state"));
    }
    @Test void manualConfirmationRequiresCurrentTeacher(){
        var mark=review(null,BigDecimal.TEN);
        login(9303,"TEACHER");
        assertThrows(BusinessException.class,()->desk.details(tid,id));
        login(sid,"STUDENT");
        assertThrows(BusinessException.class,()->desk.details(tid,id));
        login(9301,"TEACHER");
        controller.review(tid,id,"confirmed",mark);
        assertEquals(0,submission.getScore().compareTo(BigDecimal.TEN));
        assertEquals("教师评语",submission.getTeacherComment());
        assertThrows(BusinessException.class,()->controller.review(tid,id,"confirmed",mark));
    }
    @Test void batchRejectsDuplicatesAndInvalidPreview(){
        assertThrows(BusinessException.class,()->batch.preview(tid,new GradingBatch.Selection(List.of(id,id),null)));
        assertThrows(BusinessException.class,()->batch.start(tid,new GradingBatch.Selection(List.of(id),"stale")));
    }
}
