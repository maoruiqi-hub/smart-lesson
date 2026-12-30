package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.*;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.*;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.*;

@ActiveProfiles("test")
@SpringBootTest(properties = "smart-course.catalog-editors=91")
@Transactional
class KnowledgeBindingIntegrationTest {
    private static final String AUTH = "Bearer user-91";
    @Autowired TeachingController teaching;
    @Autowired LessonChanges changes;
    @Autowired ClassroomChecks checks;
    @Autowired ClassStudentRepository members;

    private void student(Long id){
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                id, null, List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))));
    }

    @Test
    void independentRetestIsServerSequencedAndSeparatelyCounted(){
        var room=section();
        var other=section();
        var nodeId=node(0,"匹配次数");
        var time=java.time.LocalDateTime.now().plusDays(12);
        var key=(String)teaching.saveLesson(new TeachingController.Lesson(room,"匹配",time,time.plusMinutes(50),nodeId,null,"",null),null).getData();
        var membership=new ClassStudent();
        membership.setClassId(room);
        membership.setStudentId(210L);
        membership.setJoinedAt(time.minusDays(20));
        membership.setStatus("ACTIVE");
        members.save(membership);
        refresh();
        var draft=new ClassroomChecks.Draft(room,key,1,null,"JOIN",List.of(1,0,2),List.of(0,3,0,1));
        var preview=checks.preview(draft).getData();
        assertThat(preview.first().expected()).isEqualTo(4);
        assertThat(preview.retest().expected()).isEqualTo(6);
        assertThatThrownBy(()->checks.publish(new ClassroomChecks.Publish(draft,"stale"))).hasMessageContaining("再次验题");
        var request=new ClassroomChecks.Publish(draft,preview.stamp());
        String id=checks.publish(request).getData();
        checks.publish(request);
        assertThat(checks.reports(other).getData()).isEmpty();
        assertThatThrownBy(()->checks.close(id,other)).isInstanceOf(BusinessException.class);
        student(211L);
        assertThatThrownBy(()->checks.available(room)).isInstanceOf(BusinessException.class);
        student(210L);
        var card=checks.available(room).getData().get(0);
        assertThat(card.nodeId()).isEqualTo(nodeId);
        assertThat(card.stage()).isEqualTo("FIRST");
        assertThat(card.review()).isNull();
        assertThat(card.hint()).isNull();
        var first=new ClassroomChecks.Answer(room,"FIRST",3,"SURE",true,List.of(1,0,2));
        var retest=new ClassroomChecks.Answer(room,"RETEST",6,"SURE",false,List.of(1,3,1,1));
        assertThatThrownBy(()->checks.answer(id,retest)).hasMessageContaining("阶段");
        assertThatThrownBy(()->checks.answer(id,new ClassroomChecks.Answer(room,"FIRST",4,"SURE",false,null))).hasMessageContaining("过程");
        assertThat(checks.answer(id,first).getData().hint()).isNotBlank();
        assertThatThrownBy(()->checks.answer(id,first)).hasMessageContaining("阶段");
        var next=checks.answer(id,new ClassroomChecks.Answer(room,"SUPPORT",4,"UNSURE",true,List.of(1,1,2))).getData();
        assertThat(next.stage()).isEqualTo("RETEST");
        assertThat(next.hint()).isNull();
        assertThat(next.review()).isNull();
        assertThat(checks.answer(id,retest).getData().retestCorrect()).isTrue();
        assertThatThrownBy(()->checks.answer(id,retest)).hasMessageContaining("阶段");
        teacher();
        var list=checks.reports(room).getData();
        assertThat(list).hasSize(1);
        var report=list.get(0);
        assertThat(report.first().correct()).isZero();
        assertThat(report.support().unsure()).isOne();
        assertThat(report.retest().correct()).isOne();
        assertThat(report.learners().get(0).first().evidence()).isEqualTo("漏留未匹配行");
        assertThat(report.learners().get(0).retest().evidence()).isEqualTo("逐行正确");
        assertThat(report.recovered()).isOne();
        assertThat(report.unanswered()).isZero();
        assertThat(report.examples()).isOne();
        checks.feedback(id,new ClassroomChecks.Feedback(room,"补讲未命中情形"));
        checks.close(id,room);
        student(210L);
        assertThat(checks.available(room).getData().get(0).feedback()).isEqualTo("补讲未命中情形");
        assertThat(checks.available(room).getData().get(0).review()).contains("合计 6 行");
        assertThatThrownBy(()->checks.answer(id,retest)).hasMessageContaining("结束");
    }

    @Test
    void rejectIndistinguishableExamplesAndSameAnswer(){
        var room=section();
        var nodeId=node(0,"数值练习");
        var time=java.time.LocalDateTime.now().plusDays(11);
        var key=(String)teaching.saveLesson(new TeachingController.Lesson(room,"验题",time,time.plusMinutes(30),nodeId,null,"",null),null).getData();
        for(String type:List.of("SUM","UNIQUE","JOIN")){
            var draft=new ClassroomChecks.Draft(room,key,1,null,type,List.of(1,2,3),List.of(1,2,3));
            var p=checks.preview(draft).getData();
            assertThat(p.distinguishable()).isFalse();
            assertThatThrownBy(()->checks.publish(new ClassroomChecks.Publish(draft,p.stamp()))).hasMessageContaining("复测答案");
        }
        for(var bad:List.of(
            new ClassroomChecks.Draft(room,key,1,null,"POSITIVE",List.of(1,0,-2),List.of(1,0,-3,1)),
            new ClassroomChecks.Draft(room,key,1,null,"SUM",List.of(1,2,3),List.of(2,2)),
            new ClassroomChecks.Draft(room,key,1,null,"SUM",List.of(2,3),List.of(3,4)),
            new ClassroomChecks.Draft(room,key,1,null,"UNIQUE",List.of(1,1,2),List.of(4,4,5,6))))
            assertThat(checks.preview(bad).getData().distinguishable()).isFalse();
        var original=new ClassroomChecks.Draft(room,key,1,null,"JOIN",List.of(1,0,2),List.of(0,3,0,1));
        checks.publish(new ClassroomChecks.Publish(original,checks.preview(original).getData().stamp()));
        var reused=new ClassroomChecks.Draft(room,key,1,null,"JOIN",List.of(0,2,2),original.retest());
        var token=checks.preview(reused).getData().stamp();
        assertThatThrownBy(()->checks.publish(new ClassroomChecks.Publish(reused,token))).hasMessageContaining("已用过");
        var flat=new ClassroomChecks.Draft(room,key,1,null,"JOIN",List.of(1,0,1),List.of(0,1,0,1));
        assertThat(checks.preview(flat).getData().distinguishable()).isFalse();
        var negative=new ClassroomChecks.Draft(room,key,1,null,"JOIN",List.of(-1,0),List.of(0,2));
        assertThatThrownBy(()->checks.preview(negative)).hasMessageContaining("为负");
    }

    @Test
    void validateAllLessonsTogetherAndKeepReceipts(){
        var id=section();
        var other=section();
        var start=java.time.LocalDateTime.now().plusDays(20).withSecond(0).withNano(0);
        var picks=new java.util.ArrayList<LessonChanges.Selection>();
        for(int i=0;i<2;i++){
            var when=start.plusDays(i);
            String key=(String)teaching.saveLesson(new TeachingController.Lesson(id,"课次"+i,when,
                when.plusHours(1),null,null,"",null),null).getData();
            picks.add(new LessonChanges.Selection(key,1));
        }
        refresh();
        var single=new LessonChanges.Change(id,List.of(picks.get(0)),1,null);
        var blocked=changes.preview(single).getData();
        assertThatThrownBy(()->changes.confirm(new LessonChanges.Confirmation(single,blocked.stamp()))).hasMessageContaining("冲突");
        assertThatThrownBy(()->changes.preview(new LessonChanges.Change(other,picks,1,null))).hasMessageContaining("刷新");
        var both=new LessonChanges.Change(id,picks,1,null);
        var ticket=new LessonChanges.Confirmation(both,changes.preview(both).getData().stamp());
        changes.confirm(ticket);
        refresh();
        changes.confirm(ticket);
        refresh();
        assertThat(teaching.lessons(id).getData().toString()).contains(start.plusDays(2).toString()).doesNotContain(start.toString());
        assertThat((List<?>)changes.history(id).getData()).hasSize(1);
        assertThat((List<?>)changes.history(other).getData()).isEmpty();
        assertThatThrownBy(()->changes.preview(single)).hasMessageContaining("刷新");
    }
    @Autowired ClassEvidence evidence;
    @Test void partialIsReadOnlyAndClassEvidenceIsTeacherOnly(){
        var room=section();
        var nodeId=node(0,"字典计数");
        var time=java.time.LocalDateTime.now().plusDays(2);
        var key=(String)teaching.saveLesson(new TeachingController.Lesson(room,"字典",time,time.plusMinutes(20),nodeId,null,"",null),null).getData();
        var d=new ClassroomChecks.Draft(room,key,1,null,"DICT",List.of(4,7,4,4,4),List.of(3,2,5,3));
        var p=checks.preview(d).getData();
        var id=checks.publish(new ClassroomChecks.Publish(d,p.stamp())).getData();
        assertThat(evidence.evidence(room).getData().homework()).isEmpty();
        var m=new ClassStudent();m.setClassId(room);m.setStudentId(210L);m.setStatus("ACTIVE");m.setJoinedAt(time.minusDays(5));
        members.save(m);
        student(210L);
        assertThatThrownBy(()->evidence.evidence(room)).isInstanceOf(BusinessException.class);
        var response=checks.answer(id,new ClassroomChecks.Answer(room,"FIRST",4,"UNSURE",true,null,List.of(1,1,2,3,4))).getData();
        assertThat(response.stage()).isEqualTo("SUPPORT");
        teacher();
        checks.feedback(id,new ClassroomChecks.Feedback(room,"继续核对键值"));
        checks.close(id,room);
        student(210L);
        var closed=checks.available(room).getData().get(0);
        assertThat(closed.stage()).isEqualTo("CLOSED");
        assertThat(closed.retestCorrect()).isNull();
        assertThat(closed.review()).doesNotContain("[3, 2, 5, 3]");
        assertThat(closed.feedback()).isEqualTo("继续核对键值");
    }

    @Autowired KnowledgeBindingService binding;
    @Autowired QuestionController questions;
    @Autowired ExamPaperController papers;
    @Autowired TaskController tasks;
    @Autowired ResourceController resources;
    @Autowired VideoController videos;
    @Autowired QuestionRepository bank;
    @Autowired QuestionKnowledgeRepository links;
    @Autowired ExamPaperQuestionRepository items;
    @Autowired CourseChapterRepository chapters;
    @Autowired KnowledgeGraphService graph;
    @Autowired KnowledgeUsageService usage;
    @Autowired PythonCourseService course;
    @Autowired TeachingClassRepository classes;
    @Autowired EntityManager em;

    @BeforeEach
    void teacher() { login(91L); }

    void login(Long id) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                id, null, List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))));
    }

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    private Long node(int chapter, String title) {
        var form = new KnowledgeGraphService.Form();
        form.nodeName = title;
        form.catalogNodeId = chapters.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(course.courseId())
                .get(chapter).getId();
        return graph.save(null, form).getId();
    }

    private Long section() {
        TeachingClass section = new TeachingClass();
        section.setCourseId(course.courseId());
        section.setTeacherId(91L);
        section.setStatus("OPEN");
        section.setSemester("测试学期");
        section.setClassName("隔离测试教学班");
        return classes.save(section).getId();
    }

    private Question create(List<Long> tags) {
        return questions.createQuestion(AUTH, new CreateQuestionRequest(null, null, "SINGLE", "循环题",
                List.of("A", "B"), "A", null, "EASY", BigDecimal.TEN, null, null, tags, 123L)).getData();
    }

    private Question edit(Long id, List<Long> tags) {
        return questions.updateQuestion(AUTH, id, new UpdateQuestionRequest(null, null, "改题干",
                null, "B", null, null, BigDecimal.ONE, null, null, tags)).getData();
    }

    private LearningTask task(Long classId, Long paperId, List<Long> tags) {
        return tasks.createTask(AUTH, new CreateTaskRequest(classId, null, null, "课堂练习",
                paperId == null ? "HOMEWORK" : "EXAM", null, null, tags, paperId, null, null,
                "ONLINE", BigDecimal.TEN, null, false, "PUBLISHED")).getData();
    }

    private ExamPaper paper(Long first, Long second) {
        return papers.createPaper(AUTH, Map.of("paperTitle", "单元测验", "questions",
                List.of(Map.of("id", first, "questionScore", 7), Map.of("id", second, "questionScore", 6)))).getData();
    }

    @Test
    void formalTasksRejectMissingTagsIncludingEmptyDraftTransition(){
        var id=section();
        assertThatThrownBy(()->task(id,null,null)).isInstanceOf(BusinessException.class).hasMessageContaining("至少关联");
        assertThatThrownBy(()->task(id,null,List.of())).isInstanceOf(BusinessException.class).hasMessageContaining("至少关联");
        assertThatThrownBy(()->binding.forTask(null,"[]","PUBLISHED")).isInstanceOf(BusinessException.class);
        assertThat(binding.forTask(null,null,"DRAFT")).isNull();
    }

    @Test
    void lessonsRejectOverlapAndLostUpdatesAcrossRooms(){
        var id=section();
        var start=java.time.LocalDateTime.of(2027,3,1,8,0);
        var first=new TeachingController.Lesson(id,"课堂练习",start,start.plusHours(1),null,null,"试排",null);
        var key=(String)teaching.saveLesson(first,null).getData();
        refresh();
        assertThat(teaching.lessons(id).getData().toString()).contains("课堂练习","2027-03-01T08:00");
        var clash=new TeachingController.Lesson(section(),"另一班",start.plusMinutes(30),start.plusHours(2),null,null,null,null);
        assertThatThrownBy(()->teaching.saveLesson(clash,null)).hasMessageContaining("冲突");
        assertThatThrownBy(()->teaching.saveLesson(first,key)).hasMessageContaining("刷新");
    }

    @Test
    void readingSubtitleReturnsEvidenceWithoutMutatingGraph() throws Exception {
        var id=node(0,"一对多匹配");
        var file=new MockMultipartFile("file","lesson.srt","text/plain",
            "1\n00:01:03,500 --> 00:01:06,000\n一对多匹配会增加行数。".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThat(teaching.inspect(file).getData().toString()).contains("00:01:03,500","一对多匹配会增加行数");
        assertThat(binding.directory().valid(id)).isTrue();
        assertThat(teaching.sources().getData().toString()).isEqualTo("[]");
    }

    @Test void sharingRequiresOptInAndATeachingAssignment() throws Exception {
        var id=node(0,"跨店匹配");
        var other=classes.findById(section()).orElseThrow();
        other.setTeacherId(92L);
        classes.saveAndFlush(other);
        String sharedTicket=null;
        for(boolean share:List.of(false,true)){
            var file=new MockMultipartFile("file",share?"shared.md":"private.md","text/plain",
                "# 跨店匹配".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var data=(Map<?,?>)teaching.preview(file,-1,false,"","auto").getData();
            var json=new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(data);
            String code=json.path("preview").path("nodes").get(0).path("code").asText();
            var pick=new TeachingController.Pick(code,"跨店匹配",id,null,null);
            String ticket=(String)data.get("ticket");
            if(share)sharedTicket=ticket;
            teaching.confirm(new TeachingController.Decision(ticket,List.of(pick),List.of(),share));
        }
        assertThat(teaching.sources().getData().toString()).contains("private.md","shared.md","shared=true");
        login(92L);
        assertThat(teaching.sources().getData().toString()).contains("shared.md","跨店匹配").doesNotContain("private.md","decision");
        String targetTicket=sharedTicket;
        assertThatThrownBy(()->teaching.unshare(targetTicket)).isInstanceOf(BusinessException.class);
        login(93939L);
        assertThat(teaching.sources().getData().toString()).doesNotContain("shared.md","private.md");
        // Original teacher revokes sharing; own import stays visible while other teacher loses access.
        teacher();
        teaching.unshare(targetTicket);
        assertThatThrownBy(()->teaching.unshare(targetTicket)).isInstanceOf(BusinessException.class);
        assertThat(teaching.sources().getData().toString()).contains("shared.md","shared=false");
        login(92L);
        assertThat(teaching.sources().getData().toString()).doesNotContain("shared.md");
    }

    @Autowired TeachingRecordRepository teachingRecords;
    @Test void sourcesQueryCapsReturnedBatchesToRecentLimit() {
        for(int i=0;i<60;i++){
            var row=new TeachingRecord();
            row.teacher=91L;
            row.course=course.courseId();
            row.kind="IMPORT";
            row.recordKey="bulk-"+i;
            row.payload="{\"filename\":\"batch-"+i+".md\",\"method\":\"本地提取\",\"sources\":[]}";
            teachingRecords.save(row);
        }
        var items=(List<?>)teaching.sources().getData();
        assertThat(items).hasSize(TeachingController.MAX_SOURCES);
        assertThat(items.get(0).toString()).contains("batch-59.md");
        assertThat(items.toString()).doesNotContain("batch-0.md");
    }

    @Test void olderSharedBatchesRemainRevocableAndScoped(){
        for(int i=0;i<51;i++){
            var row=new TeachingRecord();
            row.teacher=91L;row.course=course.courseId();row.kind="COURSE_SOURCE";
            row.recordKey="share-"+i;
            row.payload="{\"filename\":\"batch-"+i+".md\",\"sources\":[]}";
            teachingRecords.save(row);
        }
        var first=teaching.sharedSources(null).getData();
        assertThat(first.items()).hasSize(50);
        var last=teaching.sharedSources(first.nextBefore()).getData();
        assertThat(last.items()).extracting(TeachingController.SharedBatch::ticket).containsExactly("share-0");
        assertThat(last.nextBefore()).isNull();
        login(92L);
        assertThat(teaching.sharedSources(null).getData().items()).isEmpty();
        teacher();
        teaching.unshare("share-0");
        assertThat(teaching.sharedSources(first.nextBefore()).getData().items()).isEmpty();
    }

    private void refresh() { em.flush(); em.clear(); }

    @Test
    void generatedPaperExcludesUnlinkedAndForeignClassQuestionsAndStoresOnlyMatchedQuestion() {
        Long a = node(1, "自动组卷用变量"), b = node(2, "自动组卷用条件");
        Long sectionId = section();
        Question legacy = create(List.of(a, b));
        legacy.setCourseId(null);
        legacy.setClassId(sectionId);
        Question foreign = create(List.of(a));
        TeachingClass another = classes.findById(section()).orElseThrow();
        another.setTeacherId(92L);
        foreign.setClassId(another.getId());
        Question unlinked = create(List.of(a));
        links.deleteByQuestionId(unlinked.getId());
        create(List.of(b));
        refresh();
        var missing = questions.listQuestions(AUTH, 1, 10, null, null, null, null,
                null, null, "any", true).getData();
        assertThat(missing.getRecords()).extracting(item -> item.get("id")).containsExactly(unlinked.getId());
        var onePoint = questions.generatePaper(AUTH, new GeneratePaperRequest(null, "按目标分值组卷", "RANDOM",
                BigDecimal.ONE, 45, 1, null, null, null, null, List.of(a), null, null, null, 92L)).getData();
        assertThat(papers.coverage(onePoint.getId()).getData().totalScore()).isEqualByComparingTo("1");
        var generated = questions.generatePaper(AUTH, new GeneratePaperRequest(null, "条件组卷", "RANDOM",
                BigDecimal.TEN, 45, 1, null, null, null, null, List.of(a), null, null, null, 92L)).getData();
        refresh();
        var coverage = papers.coverage(generated.getId()).getData();
        assertThat(coverage.questions()).extracting(PaperKnowledgeService.QuestionCoverage::questionId)
                .containsExactly(legacy.getId());
        assertThat(coverage.hasSnapshot()).isTrue();
        assertThat(coverage.totalScore()).isEqualByComparingTo("10");
        assertThat(coverage.knowledgeCount()).isEqualTo(2);
        assertThatThrownBy(() -> questions.getQuestion(AUTH, foreign.getId())).isInstanceOf(BusinessException.class);
    }

    @Test
    void publishingADraftDefaultsOnlyUnsetTagsAndRetainsExistingDisabledAssociations() {
        Long a = node(1, "保留的停用知识点"), b = node(2, "可以发布的知识点");
        Long classId = section();
        Long historical = create(List.of(a)).getId();
        Long paperId = paper(create(List.of(b)).getId(), create(List.of(b)).getId()).getId();
        var draft = tasks.createTask(AUTH, new CreateTaskRequest(classId, null, null, "待发布",
                "EXAM", null, null, null, paperId, null, null, "ONLINE", BigDecimal.TEN, null, false, "DRAFT")).getData();
        var form = new KnowledgeGraphService.Form();
        form.status = "DISABLED";
        graph.save(a, form);
        refresh();
        var published = tasks.updateTask(AUTH, draft.getId(), new UpdateTaskRequest(null, null, null, null, null,
                null, null, null, null, null, null, null, null, "PUBLISHED")).getData();
        assertThat(KnowledgeBindingService.parse(published.getKnowledgeNodeIdsJson())).containsExactly(b);
        var edited = edit(historical, List.of(a, b));
        assertThat(edited.getKnowledgeNodeIds()).containsExactly(a, b);
        assertThat(edited.getValidKnowledgeNodeIds()).containsExactly(b);
        assertThat(edited.getInvalidKnowledgeNodeIds()).containsExactly(a);
        assertThatThrownBy(() -> create(List.of(a, b))).isInstanceOf(BusinessException.class).hasMessageContaining("停用");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failedLinkValidationRollsBackInsertedQuestionAndAllRelations() {
        long original = bank.count();
        long originalLinks = links.count();
        assertThatThrownBy(() -> create(List.of())).isInstanceOf(BusinessException.class)
                .hasMessageContaining("请至少关联一个知识点");
        assertThatThrownBy(() -> create(List.of(Long.MAX_VALUE))).isInstanceOf(BusinessException.class);
        assertThat(bank.count()).isEqualTo(original);
        assertThat(links.count()).isEqualTo(originalLinks);
    }

    @Test
    void editingPreservesOmittedIdsReplacesExplicitIdsAndSupportsBatchSupplementAndSearch() {
        Long a = node(2, "循环测试甲"), b = node(3, "推导式测试乙"), c = node(2, "判断测试丙");
        Long id = create(List.of(a, b, a, c)).getId();
        Long other = create(List.of(c)).getId();
        refresh();
        assertThat(edit(id, null).getKnowledgeNodeIds()).containsExactly(a, b, c);
        refresh();
        var detail = questions.getQuestion(AUTH, id).getData();
        assertThat(detail.getScore()).isEqualByComparingTo("1");
        assertThat(detail.getKnowledgeNodeNames()).containsExactly("循环测试甲", "推导式测试乙", "判断测试丙");
        assertThat(detail.getCreatedBy()).isEqualTo(91L);
        edit(id, List.of(b, a));
        refresh();
        assertThat(links.findByQuestionId(id)).extracting(QuestionKnowledge::getNodeId).containsExactlyInAnyOrder(a, b);
        var command = new QuestionController.SupplementRequest(List.of(id, other, other), List.of(a, b, b));
        assertThat(questions.supplementKnowledge(command).getData()).containsEntry("updatedCount", 1);
        assertThat(questions.supplementKnowledge(command).getData()).containsEntry("updatedCount", 0);
        refresh();
        var result = questions.listQuestions(AUTH, 1, 1, null, "SINGLE", "EASY", "改题干",
                null, List.of(a, b), "all", false).getData();
        assertThat(result.getTotal()).isOne();
        assertThat(result.getRecords().get(0)).containsEntry("knowledgeNodeIds", List.of(b, a))
                .containsEntry("answeredCount", 0).doesNotContainKey("successRate");
        assertThat(questions.listQuestions(AUTH, 1, 1, null, null, null, null,
                null, List.of(a, c), "any", false).getData().getTotal()).isEqualTo(2L);
        assertThatThrownBy(() -> edit(id, List.of())).isInstanceOf(BusinessException.class);
    }

    @Test
    void paperUsesActualItemScoresOnceAndRetainsSnapshotsAfterEditsAndRenaming() {
        Long a = node(2, "循环覆盖测试"), b = node(3, "容器覆盖测试");
        Long first = create(List.of(a, b)).getId(), second = create(List.of(a)).getId();
        Long paperId = paper(first, second).getId();
        Long classId = section();
        edit(first, List.of(a));
        var form = new KnowledgeGraphService.Form();
        form.nodeName = "已更名的容器测试";
        graph.save(b, form);
        refresh();
        var coverage = papers.coverage(paperId).getData();
        assertThat(coverage.hasSnapshot()).isTrue();
        assertThat(coverage.questionCount()).isEqualTo(2);
        assertThat(coverage.totalScore()).isEqualByComparingTo("13");
        assertThat(coverage.chapterIds()).hasSize(2);
        assertThat(coverage.knowledgeCount()).isEqualTo(2);
        assertThat(coverage.unlinkedQuestionCount()).isZero();
        assertThat(coverage.nodes()).extracting(PaperKnowledgeService.NodeCoverage::questionCount).containsExactly(2, 1);
        assertThat(coverage.nodes().get(1).nodeName()).isEqualTo("已更名的容器测试");
        assertThat(coverage.questions().get(0).knowledgeNodeIds()).containsExactly(a, b);
        var assigned = task(classId, paperId, null);
        assertThat(KnowledgeBindingService.parse(assigned.getKnowledgeNodeIdsJson())).containsExactly(a, b);
        var secondWindow = java.time.LocalDateTime.now().minusMinutes(30);
        var manual = tasks.createTask(AUTH, new CreateTaskRequest(classId, null, null, "第二时段",
                "EXAM", null, null, List.of(a), paperId, secondWindow, secondWindow.plusHours(3),
                "ONLINE", BigDecimal.valueOf(13), null, false, "PUBLISHED")).getData();
        assertThat(KnowledgeBindingService.parse(manual.getKnowledgeNodeIdsJson())).containsExactly(a);
        refresh();
        assertThat(tasks.listTasks(AUTH, classId, null, null, null, 1, 20, List.of(b)).getData().getTotal()).isEqualTo(2);
        assertThat(usage.lookup(course.courseId(), List.of(b)).get(b).counts())
                .isEqualTo(new KnowledgeUsageService.Counts(0, 0, 2, 1));
        form.status = "DISABLED";
        graph.save(b, form);
        assertThat(papers.coverage(paperId).getData().knowledgeCount()).isEqualTo(2);
        assertThatThrownBy(() -> task(classId, paperId, null)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("停用");
    }

    @Test
    void legacyPaperDoesNotInventHistoricalCoverageOrPermitNewPublication() {
        Long a = node(2, "旧卷测试");
        Long paperId = paper(create(List.of(a)).getId(), create(List.of(a)).getId()).getId();
        items.findByPaperIdOrderBySortOrderAsc(paperId).forEach(item -> item.setKnowledgeNodeIdsJson(null));
        refresh();
        var coverage = papers.coverage(paperId).getData();
        assertThat(coverage.hasSnapshot()).isFalse();
        assertThat(coverage.nodes().get(0).questionCount()).isEqualTo(2);
        Long classId = section();
        assertThatThrownBy(() -> task(classId, paperId, null)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("缺少知识点快照");
    }

    @Test
    void resourceVideoAndHomeworkPersistDeduplicatedLinksAndOmittedEditsPreserveThem() {
        Long a = node(4, "函数关联测试"), b = node(4, "返回值关联测试"), classId = section();
        List<Long> tags = List.of(a, b, b);
        var pdf = new MockMultipartFile("file", "lesson.pdf", "application/pdf", "test".getBytes());
        var mp4 = new MockMultipartFile("file", "lesson.mp4", "video/mp4", "test".getBytes());
        Long pdfId = resources.createResource(AUTH, classId, null, null, "讲义", "PDF", null, tags, true, pdf).getData().getId();
        Long videoId = videos.uploadVideo(mp4, classId, null, "视频", null, null, 30, 0, tags).getData().getId();
        Long taskId = task(classId, null, tags).getId();
        create(List.of(a)); create(List.of(a));
        Long first = create(List.of(a, b)).getId();
        Long second = create(List.of(b)).getId();
        paper(first, second);
        refresh();
        resources.updateResource(AUTH, pdfId, new UpdateResourceRequest("新讲义", null, null, null, null,
                null, null, null, null, null));
        videos.updateVideo(videoId, Map.of("title", "修改视频名称"));
        tasks.updateTask(AUTH, taskId, new UpdateTaskRequest(null, "新标题", null, null, null, null, null,
                null, null, null, null, null, null, null));
        refresh();
        assertThat(KnowledgeBindingService.parse(resources.getResource(AUTH, pdfId).getData().getKnowledgeNodeIdsJson()))
                .containsExactly(a, b);
        assertThat(KnowledgeBindingService.parse(videos.getVideo(videoId).getData().getKnowledgeNodeIdsJson()))
                .containsExactly(a, b);
        assertThat(KnowledgeBindingService.parse(tasks.getTask(taskId).getData().getKnowledgeNodeIdsJson()))
                .containsExactly(a, b);
        assertThat(usage.lookup(course.courseId(), List.of(a)).get(a).counts())
                .isEqualTo(new KnowledgeUsageService.Counts(3, 2, 1, 1));
        login(92L);
        assertThat(usage.lookup(course.courseId(), List.of(a)).get(a).counts())
                .isEqualTo(new KnowledgeUsageService.Counts(0, 0, 0, 0));
        assertThatThrownBy(() -> questions.supplementKnowledge(new QuestionController.SupplementRequest(
                List.of(first), List.of(b)))).isInstanceOf(BusinessException.class);
    }
}
