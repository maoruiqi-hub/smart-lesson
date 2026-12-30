package com.smartcourse.backend.controller;

import tools.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.CreateQuestionRequest;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.*;
import com.smartcourse.backend.service.ExamMarking.*;
import com.smartcourse.backend.service.ExamPublicationService.*;
import com.smartcourse.backend.service.ExamSessionService.Save;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;

@ActiveProfiles("test")
@SpringBootTest(properties = "smart-course.catalog-editors=91")
@Transactional
class ExamFlowIntegrationTest {
    @Autowired ExamSessionService exams;
    @Autowired ExamPublicationService publication;
    @Autowired QuestionController questions;
    @Autowired ExamPaperController papers;
    @Autowired TaskController tasks;
    @Autowired CourseChapterRepository chapters;
    @Autowired KnowledgeGraphService graph;
    @Autowired PythonCourseService course;
    @Autowired TeachingClassRepository classes;
    @Autowired ClassStudentRepository members;
    @Autowired ExamAttemptRepository attempts;
    @Autowired GradeItemRepository grades;
    @Autowired KnowledgeMasteryService mastery;
    @Autowired EntityManager em;
    @Autowired ObjectMapper json;
    private static final String AUTH = "Bearer user-91";
    private Long classId, first, second, pid;
    private int revision;
    private final LocalDateTime now = ExamClock.now().withNano(0);

    void login(long id, String role) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                id, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    Long section(long owner,long sid) {
        var section = new TeachingClass();
        section.setCourseId(course.courseId());
        section.setTeacherId(owner);
        section.setStatus("OPEN");
        section.setSemester("考试测试学期");
        section.setClassName("考试测试班" + sid);
        var id = classes.save(section).getId();
        var member = new ClassStudent();
        member.setClassId(id);
        member.setStudentId(sid);
        member.setJoinedAt(now.minusDays(1));
        member.setStatus("ACTIVE");
        members.save(member);
        return id;
    }

    @BeforeEach void prepare() {
        login(91,"TEACHER");
        classId = section(91,501);
        var form = new KnowledgeGraphService.Form();
        form.nodeName = "单元测验循环知识";
        form.catalogNodeId = chapters.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(course.courseId()).get(0).getId();
        var tags = List.of(graph.save(null,form).getId());
        first = questions.createQuestion(AUTH, new CreateQuestionRequest(null,null,"SINGLE","选择循环表达式",
                List.of("A. for","B. print"),"A","客观解析","EASY",BigDecimal.TEN,null,null,tags,91L)).getData().getId();
        second = questions.createQuestion(AUTH, new CreateQuestionRequest(null,null,"SHORT","如何退出循环",
                null,"break","主观评分要点","EASY",BigDecimal.TEN,null,null,tags,91L)).getData().getId();
        var paper = papers.createPaper(AUTH,Map.of("paperTitle","章节测试","questions",List.of(
                Map.of("id",first,"questionScore",7), Map.of("id",second,"questionScore",8)))).getData();
        pid = paper.getId();
        revision = paper.getRevision();
    }

    Target slot(Long id) { return new Target(id,now.minusMinutes(2),now.plusHours(1)); }
    Publish request(Target... slots) {
        return new Publish(revision,"flow-2026-01","Python 练习","请仔细作答",20,true,"考试",List.of(slots),null,null);
    }
    void refresh() { em.flush(); em.clear(); }

    @Test void publishesTogetherAndRedactsStudentProjectionThroughGradePublication() throws Exception {
        var query = request(slot(classId),slot(section(91,502)));
        var ids = publication.publish(pid,query);
        assertThat(publication.publish(pid,query)).containsExactlyInAnyOrderElementsOf(ids);
        assertThat(publication.history(pid)).hasSize(2);
        var id = ids.get(0);
        var original = em.find(Question.class,first);
        original.setStem("后来修改的题干");
        original.setAnswerJson("\"B\"");
        original.setDeleted(true);
        refresh();
        login(501,"STUDENT");
        var attempt = exams.start(id);
        refresh();
        assertThat(attempt.questions()).hasSize(2);
        assertThat(json.writeValueAsString(attempt)).contains("选择循环表达式")
                .doesNotContain("后来修改","break","analysis","answerJson","主观评分要点","客观解析");
        assertThat(json.writeValueAsString(tasks.getTaskExamPaper(id).getData())).doesNotContain("analysis","answerJson","break");
        var answers = List.of(new Answer(first,"A",true),new Answer(second,"使用跳出语句",false));
        var draft = exams.save(id,new Save(attempt.attemptId(),attempt.revision(),answers),false);
        refresh();
        assertThat(exams.start(id).answers()).isEqualTo(answers);
        assertThat(exams.start(id).expiresAt()).isEqualToIgnoringNanos(attempt.expiresAt());
        assertThat(attempts.findById(attempt.attemptId()).orElseThrow().getSubmittedAt()).isNull();
        var submit = new Save(draft.attemptId(),draft.revision(),answers);
        var done = exams.save(id,submit,true);
        assertThat(done.questions()).isEmpty();
        assertThat(exams.save(id,submit,true).revision()).isEqualTo(done.revision());
        refresh();
        assertThat(tasks.listExamAttempts(id).getData().get(0).getObjectiveScore()).isNull();
        assertThat(json.writeValueAsString(tasks.listExamAttempts(id))).doesNotContain("answerJson");
        login(91,"TEACHER");
        assertThat(json.writeValueAsString(tasks.getTaskExamPaper(id).getData())).contains("主观评分要点");
        assertThat(tasks.listExamAttempts(ids.get(1)).getData()).isEmpty();
        var scored = exams.grade(done.attemptId(),new Grade(List.of(new Mark(second,new BigDecimal("6.5"),"教师评语")),true,done.revision()));
        assertThat(scored.getObjectiveScore()).isEqualByComparingTo("7");
        assertThat(scored.getTotalScore()).isEqualByComparingTo("13.5");
        Long gradeId = tasks.publishTaskGrades(id).getData().getId();
        tasks.publishTaskGrades(id);
        assertThat(grades.findByTaskIdAndStudentId(gradeId,501L).orElseThrow().getScore()).isEqualByComparingTo("13.5");
        login(501,"STUDENT");
        assertThat(tasks.listExamAttempts(id).getData().get(0).getAnswerJson()).doesNotContain("教师评语","主观评分要点");
    }

    @Test void lateRequestCanOnlyFinalizeSavedAnswers() {
        var id = publication.publish(pid,request(slot(classId))).get(0);
        login(501,"STUDENT");
        var start = exams.start(id);
        var draft = exams.save(id,new Save(start.attemptId(),0,List.of(new Answer(first,"B",false))),false);
        attempts.findById(start.attemptId()).orElseThrow().setStartedAt(now.minusMinutes(21));
        refresh();
        var result = exams.save(id,new Save(draft.attemptId(),draft.revision(),List.of(new Answer(first,"A",false))),true);
        refresh();
        var a = attempts.findById(start.attemptId()).orElseThrow();
        assertThat(result.questions()).isEmpty();
        assertThat(a.getObjectiveScore()).isEqualByComparingTo("0");
        assertThat(a.getSubmittedAt()).isEqualTo(now.minusMinutes(1));
        assertThatThrownBy(() -> exams.start(id)).isInstanceOf(BusinessException.class);
    }

    @Test void crossClassAndStaleUpdatesAreDenied() {
        var id = publication.publish(pid,request(slot(classId))).get(0);
        login(701,"STUDENT");
        assertThatThrownBy(() -> exams.start(id)).isInstanceOf(BusinessException.class);
        login(501,"STUDENT");
        var start = exams.start(id);
        exams.save(id,new Save(start.attemptId(),0,List.of()),false);
        assertThatThrownBy(() -> exams.save(id,new Save(start.attemptId(),0,List.of()),true))
                .isInstanceOf(BusinessException.class).hasMessageContaining("已在其他页面");
    }

    @Test void validatesEveryClassBeforeInsert() {
        Long foreign = section(92,503);
        assertThatThrownBy(() -> publication.publish(pid,request(slot(classId),slot(foreign))))
                .isInstanceOf(BusinessException.class);
        assertThat(publication.history(pid)).isEmpty();
    }

    @Autowired GradePublicationService gradesPublisher;
    @Autowired GradeReviewService reviews;
    @Autowired LearningTaskRepository taskRepository;
    @Autowired TaskSubmissionRepository submissions;
    @Autowired GradeCorrectionRepository corrections;

    private void assertMastery(Long taskId, Long student, String expected) throws java.io.IOException {
        var all = new KnowledgeMasteryService.Scope(classId,null,taskId);
        var report = mastery.dashboard(all);
        var node = report.nodes().stream().filter(n -> n.name().equals("单元测验循环知识")).findFirst().orElseThrow();
        assertThat(node.stats().average()).isEqualByComparingTo(expected);
        assertThat(node.stats().questionCount()).isEqualTo(2);
        assertThat(report.chapters().stream().filter(c -> c.id()==node.chapterId()).findFirst().orElseThrow()
                .stats().average()).isEqualByComparingTo(expected);
        var heat = mastery.matrix(all,null,null,1,12);
        assertThat(heat.rows().get(0).cells().get(node.id()).mastery()).isEqualByComparingTo(expected);
        var individual = new KnowledgeMasteryService.Scope(classId,student,taskId);
        assertThat(mastery.detail(individual,node.id()).node().stats().average()).isEqualByComparingTo(expected);
        for (boolean byChapter : List.of(false,true)) {
            var export = mastery.export(all,node.chapterId(),null,byChapter);
            long id = byChapter ? node.chapterId() : node.id();
            int col = 3 + export.metrics().stream().map(KnowledgeMasteryService.Metric::id).toList().indexOf(id);
            assertThat(col).isGreaterThanOrEqualTo(3);
            var bytes = MasteryWorkbook.write(export,byChapter);
            try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
                var cell = workbook.getSheetAt(0).getRow(1).getCell(col);
                assertThat(cell.getNumericCellValue()).isCloseTo(new BigDecimal(expected).movePointLeft(2).doubleValue(),
                        within(0.0000001));
                assertThat(cell.getCellStyle().getDataFormatString()).isEqualTo("0.00%");
            }
        }
    }

    @Test void correctionKeepsAnswersPublicGradeAndHistoryInSync() throws Exception {
        // Mastery reports join active class membership to a real student record.
        User student = new User();
        student.setUsername("mastery-correction");
        student.setRealName("更正验证学生");
        student.setUserType("STUDENT");
        student.setStatus("ACTIVE");
        student.setPasswordHash("disabled");
        em.persist(student);
        Long sid = student.getId();
        members.findByClassIdAndStudentId(classId,501L).orElseThrow().setStudentId(sid);
        refresh();
        Long taskId=publication.publish(pid,request(slot(classId))).get(0);
        login(sid,"STUDENT");
        var opened=exams.start(taskId);
        var submitted=exams.save(taskId,new Save(opened.attemptId(),opened.revision(),List.of(
                new Answer(first,"A",false),new Answer(second,"跳出",false))),true);
        login(91,"TEACHER");
        var check=gradesPublisher.preview(List.of(taskId)).get(0);
        assertThat(check.pending()).isOne();
        assertThat(check.publishable()).isZero();
        assertThat(attempts.findById(opened.attemptId()).orElseThrow().getTotalScore()).isNull();
        exams.grade(opened.attemptId(),new Grade(List.of(new Mark(second,new BigDecimal("5"),"先批阅")),true,submitted.revision()));
        gradesPublisher.publish(new GradePublicationService.Request(List.of(taskId,taskId),null));
        refresh();
        var before=reviews.review(taskId,sid);
        assertThat(before.score()).isEqualByComparingTo("12");
        assertMastery(taskId,sid,"80");
        var after=reviews.correct(new GradeReviewService.Change(taskId,sid,before.version(),"复核答案",
                second,new BigDecimal("8"),"合理答案"));
        assertThat(after.version()).isEqualTo(before.version()+1);
        assertThat(after.questions().get(1).comment()).isEqualTo("合理答案");
        assertThat(after.history()).singleElement().satisfies(h -> {
            assertThat(h.getTeacherId()).isEqualTo(91L);
            assertThat(h.getOldScore()).isEqualByComparingTo("5");
            assertThat(h.getNewScore()).isEqualByComparingTo("8");
            assertThat(h.getOldTotal()).isEqualByComparingTo("12");
            assertThat(h.getNewTotal()).isEqualByComparingTo("15");
        });
        refresh();
        assertThat(grades.findByTaskId(taskId)).singleElement().satisfies(g -> {
            assertThat(g.getScore()).isEqualByComparingTo("15");
            assertThat(g.getPublishedAt()).isNotNull();
            assertThat(g.getCorrectedAt()).isNotNull();
        });
        var modified=attempts.findById(opened.attemptId()).orElseThrow();
        assertThat(modified.getSubjectiveScore()).isEqualByComparingTo("8");
        assertThat(modified.getTotalScore()).isEqualByComparingTo("15");
        assertThat(modified.getAnswerJson()).contains("合理答案","knowledgeNodeIds");
        assertMastery(taskId,sid,"100");
        var objective=reviews.correct(new GradeReviewService.Change(taskId,sid,after.version(),"更正客观题",
                first,new BigDecimal("4.50"),"部分得分"));
        assertThat(objective.score()).isEqualByComparingTo("12.50");
        assertThat(objective.history()).hasSize(2);
        assertMastery(taskId,sid,"83.33");
        assertThatThrownBy(()->reviews.correct(new GradeReviewService.Change(taskId,sid,before.version(),
                "旧页面",second,BigDecimal.ONE,null))).isInstanceOf(BusinessException.class);
        // Changing the live bank must not rewrite published stems, scoring or node evidence.
        Question edited = em.find(Question.class,first);
        edited.setStem("变更后的题干");
        edited.setAnswerJson("\"B\"");
        assertThat(em.createQuery("delete from QuestionKnowledge k where k.questionId=:id")
                .setParameter("id",first).executeUpdate()).isPositive();
        refresh();
        assertMastery(taskId,sid,"83.33");
        login(sid,"STUDENT");
        var own = new KnowledgeMasteryService.Scope(classId,null,taskId);
        var node = mastery.dashboard(own).nodes().stream().filter(n -> n.stats().valid()>0).findFirst().orElseThrow();
        var detail = mastery.detail(own,node.id());
        assertThat(detail.relatedQuestions()).isEmpty();
        assertThat(detail.answers()).hasSize(2).allMatch(a -> a.evidence().equals("PUBLICATION"));
        assertThat(json.writeValueAsString(detail)).contains("选择循环表达式")
                .doesNotContain("变更后的题干","answerJson","主观评分要点","客观解析");
        assertThatThrownBy(()->mastery.dashboard(new KnowledgeMasteryService.Scope(classId,sid+1,taskId)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->mastery.matrix(own,null,null,1,12)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->mastery.export(own,null,null,false)).isInstanceOf(BusinessException.class);
    }

    private LearningTask homework(Long classId) {
        LearningTask t=new LearningTask();
        t.setTaskTitle("函数作业");
        t.setClassId(classId);
        t.setCreatorId(91L);
        t.setTaskType("HOMEWORK");
        t.setStatus("PUBLISHED");
        t.setStartAt(now.minusDays(10));
        t.setDeadlineAt(now.minusDays(1));
        t.setSubmitMethod("TEXT");
        t.setScoreComponent("作业");
        t.setTotalScore(BigDecimal.TEN);
        t.setAllowLateSubmit(false);
        return taskRepository.save(t);
    }

    @Test void batchDoesNotWritePartialGradesAndRequiresAnExplicitAbsencePolicy() {
        LearningTask a=homework(classId), b=homework(section(91,502));
        var ids=List.of(a.getId(),b.getId());
        long before=grades.count();
        var pending=new TaskSubmission();
        pending.setTaskId(b.getId());
        pending.setStudentId(502L);
        pending.setStatus("SUBMITTED");
        pending.setSubmitAt(now.minusDays(2));
        submissions.save(pending);
        refresh();
        var checks=gradesPublisher.preview(ids);
        assertThat(checks.get(0).missing()).isOne();
        assertThat(checks.get(1).pending()).isOne();
        assertThat(grades.count()).isEqualTo(before);
        assertThatThrownBy(()->gradesPublisher.publish(new GradePublicationService.Request(ids,"ZERO")))
                .isInstanceOf(BusinessException.class);
        assertThat(grades.count()).isEqualTo(before);
        assertThat(taskRepository.findById(a.getId()).orElseThrow().getStatus()).isEqualTo("PUBLISHED");
        assertThatThrownBy(()->tasks.publishTaskGrades(a.getId())).isInstanceOf(BusinessException.class);
    }

    @Test void keepsActualZeroDistinctFromAbsentHomeworkAndExemptionAndProtectsUnreleasedFeedback() {
        var zero=homework(classId);
        var missing=homework(section(91,502));
        var exempt=homework(section(91,503));
        var upload=new TaskSubmission();
        upload.setTaskId(zero.getId());
        upload.setStudentId(501L);
        upload.setStatus("SUBMITTED");
        upload.setSubmitAt(now.minusDays(2));
        submissions.save(upload);
        tasks.gradeSubmission(upload.getId(),new com.smartcourse.backend.dto.ApiRequests.GradeSubmissionRequest(
                BigDecimal.ZERO,"请检查缩进",1234L));
        refresh();
        login(501,"STUDENT");
        var hidden=tasks.listSubmissions(zero.getId()).getData().get(0);
        assertThat(hidden.getScore()).isNull();
        assertThat(hidden.getTeacherComment()).isNull();
        login(91,"TEACHER");
        var batch=new GradePublicationService.Request(List.of(zero.getId(),missing.getId()),"ZERO");
        gradesPublisher.publish(batch);
        gradesPublisher.publish(batch);
        gradesPublisher.publish(new GradePublicationService.Request(List.of(exempt.getId()),"EXEMPT"));
        refresh();
        assertThat(grades.findByTaskId(zero.getId())).singleElement().satisfies(g -> {
            assertThat(g.getOutcome()).isEqualTo("SCORED");
            assertThat(g.getScore()).isEqualByComparingTo("0");
            assertThat(g.getSourceId()).isEqualTo(upload.getId());
        });
        assertThat(grades.findByTaskId(missing.getId()).get(0).getOutcome()).isEqualTo("MISSING");
        assertThat(grades.findByTaskId(exempt.getId()).get(0).getOutcome()).isEqualTo("EXEMPT");
        login(501,"STUDENT");
        assertThat(tasks.listSubmissions(zero.getId()).getData().get(0).getTeacherComment()).isEqualTo("请检查缩进");
        login(91,"TEACHER");
        var result=reviews.correct(new GradeReviewService.Change(zero.getId(),501L,0,"核实上传内容",null,
                BigDecimal.TEN,"补充说明已核对"));
        assertThat(result.score()).isEqualByComparingTo("10");
        assertThat(result.history().get(0).getOldScore()).isEqualByComparingTo("0");
        assertThatThrownBy(()->tasks.gradeSubmission(upload.getId(),new com.smartcourse.backend.dto.ApiRequests.GradeSubmissionRequest(
                BigDecimal.ZERO,"覆盖更正",91L))).isInstanceOf(BusinessException.class);
    }

    @Test void deniesForeignClassPreviewAndStudentReview() {
        var task=homework(classId);
        login(92,"TEACHER");
        assertThatThrownBy(()->gradesPublisher.preview(List.of(task.getId()))).isInstanceOf(BusinessException.class);
        login(501,"STUDENT");
        assertThatThrownBy(()->reviews.review(task.getId(),501L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->gradesPublisher.publish(new GradePublicationService.Request(List.of(task.getId()),"ZERO")))
                .isInstanceOf(BusinessException.class);
    }
}
