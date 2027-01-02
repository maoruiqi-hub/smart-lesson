package com.smartcourse.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.controller.ExamPaperController;
import com.smartcourse.backend.controller.ExamPaperController.Confirmation;
import com.smartcourse.backend.controller.ExamPaperController.Revision;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.KnowledgeMasteryService.WeakPoint;
import com.smartcourse.backend.service.KnowledgeMasteryService.WeaknessAnalysis;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ActiveProfiles("test")
@SpringBootTest(properties = "smart-course.catalog-editors=91")
@Transactional
class AiPaperFlowIntegrationTest {
    private static final String AUTH = "Bearer user-91";
    private static final ObjectMapper JSON = new ObjectMapper();
    @Autowired ExamPaperController controller;
    @Autowired QuestionRepository bank;
    @Autowired ExamPaperRepository papers;
    @Autowired ExamPaperQuestionRepository items;
    @Autowired TeachingClassRepository classes;
    @Autowired PythonCourseService course;
    @Autowired CourseChapterRepository chapters;
    @Autowired KnowledgeGraphService graph;
    @Autowired KnowledgeBindingService bindings;
    @Autowired PythonKnowledgeInitializer knowledge;
    @Autowired QuestionBankService sharedBank;
    @MockitoBean AiRouter router;
    @MockitoBean KnowledgeMasteryService mastery;
    private Long classId, chapter, target, other;
    private JsonNode context;

    @BeforeEach void setup() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                91L,null,List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))));
        var group = new TeachingClass();
        group.setCourseId(course.courseId());
        group.setTeacherId(91L);
        group.setClassName("不应发送给模型的班名");
        group.setSemester("测试");
        group.setStatus("OPEN");
        classId = classes.save(group).getId();
        chapter = chapters.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(course.courseId()).get(0).getId();
        target = topic("专项测试列表切片");
        other = topic("专项测试字典遍历");
        when(mastery.paperWeaknesses(classId)).thenReturn(new WeaknessAnalysis(classId,group.getClassName(),2,
                List.of(new WeakPoint(target,"专项测试列表切片",BigDecimal.valueOf(43),12,8,false))));
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    private Long topic(String name) {
        var form = new KnowledgeGraphService.Form();
        form.catalogNodeId = chapter;
        form.nodeName = name;
        return graph.save(null,form).getId();
    }

    private Long question(Long node, String code, Long author) {
        Question q = new Question();
        q.setCourseId(course.courseId());
        q.setCatalogNodeId(chapter);
        q.setCreatedBy(author);
        q.setBankCode(code);
        q.setQuestionType("FILL");
        q.setStem("给出表达式的结果 ____");
        q.setDifficulty("EASY");
        q.setScore(BigDecimal.TEN);
        q.setAnswerJson("\"保密答案\"");
        q.setStatus("PUBLISHED");
        bank.save(q);
        bindings.saveQuestion(q,List.of(node),true);
        return q.getId();
    }

    private Map<String,Object> request(String mode) {
        var request = new LinkedHashMap<String,Object>();
        request.put("focusMode",mode);
        request.put("createdBy",999);
        request.put("paperTitle","巩固练习");
        request.put("durationMinutes",30);
        request.put("totalScore",10);
        request.put("questionTypeCounts",Map.of("fill",1));
        request.put("difficultyRatios",Map.of("easy",1));
        if ("CLASS_WEAKNESS".equals(mode)) request.put("classId",classId);
        return request;
    }

    private void choose(Long questionId) {
        when(router.generate(eq(AiScene.PAPER),anyString(),anyString())).thenAnswer(invocation -> {
            context = JSON.readTree(invocation.<String>getArgument(2));
            return JSON.writeValueAsString(Map.of("paperTitle","巩固练习","durationMinutes",30,
                    "questions",List.of(Map.of("questionId",questionId,"questionScore",10))));
        });
    }

    @Test void revisionsUseTheLastPreviewAndOnlyConfirmCreatesOnePaper() {
        Long first = question(other,null,91L);
        for (int i=0; i<15; i++) question(other,null,91L);
        Long replacement = question(target,null,91L);
        Long last = question(target,null,91L);
        long before = papers.count(), relations = items.count();
        choose(first);
        var original = controller.previewAiPaper(AUTH,request("BALANCED")).getData();
        assertThat(original.questions()).singleElement().satisfies(q -> {
            assertThat(q.id()).isEqualTo(first);
            assertThat(q.stem()).contains("表达式");
            assertThat(q.answerJson()).contains("保密答案");
            assertThat(q.knowledgeNodeNames()).containsExactly("专项测试字典遍历");
        });
        assertThat(papers.count()).isEqualTo(before);
        assertThat(items.count()).isEqualTo(relations);
        choose(replacement);
        var revised = controller.reviseAiPaper(new Revision(original.previewId(),"  换成列表切片题  ")).getData();
        assertThat(context.path("revisionPrompt").asText()).isEqualTo("换成列表切片题");
        assertThat(context.at("/suggestedQuestions/0/questionId").asLong()).isEqualTo(first);
        assertThat(context.toString()).doesNotContain("保密答案","createdBy","classId");
        assertThat(revised.questions().get(0).id()).isEqualTo(replacement);
        assertThatThrownBy(() -> controller.confirmAiPaper(new Confirmation(original.previewId())))
                .isInstanceOf(BusinessException.class);
        choose(last);
        var finalPreview = controller.reviseAiPaper(new Revision(revised.previewId(),"换一道同知识点的题")).getData();
        assertThat(context.at("/suggestedQuestions/0/questionId").asLong()).isEqualTo(replacement);
        assertThat(context.at("/previousPrompts/0").asText()).isEqualTo("换成列表切片题");
        assertThat(papers.count()).isEqualTo(before);
        assertThat(items.count()).isEqualTo(relations);

        clearInvocations(router);
        var confirm = new Confirmation(finalPreview.previewId());
        var saved = controller.confirmAiPaper(confirm).getData();
        assertThat(saved.getPaperTitle()).isEqualTo(finalPreview.paperTitle());
        assertThat(saved.getTotalScore()).isEqualByComparingTo(finalPreview.totalScore());
        assertThat(items.findByPaperIdOrderBySortOrderAsc(saved.getId())).singleElement().satisfies(row -> {
            assertThat(row.getQuestionId()).isEqualTo(last);
            assertThat(row.getQuestionScore()).isEqualByComparingTo(finalPreview.questions().get(0).questionScore());
        });
        assertThatThrownBy(() -> controller.confirmAiPaper(confirm)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(router);
        assertThat(papers.count()).isEqualTo(before + 1);
        assertThat(items.count()).isEqualTo(relations + 1);
    }

    @Test void failedRevisionKeepsThePreviewAndAnotherTeacherCannotUseIt() {
        Long first = question(other,null,91L);
        Long foreign = question(target,null,92L);
        choose(first);
        var id = controller.previewAiPaper(AUTH,request("BALANCED")).getData().previewId();
        var confirm = new Confirmation(id);
        var revise = new Revision(id,"换第 1 题");
        var owner = SecurityContextHolder.getContext().getAuthentication();
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                92L,null,List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))));
        assertThatThrownBy(() -> controller.reviseAiPaper(revise)).hasMessageContaining("无权");
        assertThatThrownBy(() -> controller.confirmAiPaper(confirm)).hasMessageContaining("无权");
        SecurityContextHolder.getContext().setAuthentication(owner);
        for (String prompt : List.of("  ", "字".repeat(301)))
            assertThatThrownBy(() -> controller.reviseAiPaper(new Revision(id,prompt))).hasMessageContaining("300");
        choose(foreign);
        assertThatThrownBy(() -> controller.reviseAiPaper(revise)).isInstanceOf(BusinessException.class);
        var saved = controller.confirmAiPaper(confirm).getData();
        assertThat(items.findByPaperIdOrderBySortOrderAsc(saved.getId()).get(0).getQuestionId()).isEqualTo(first);
    }

    @Test void confirmationRejectsQuestionContentChangedSincePreview() {
        Long first = question(other,null,91L);
        choose(first);
        var preview = controller.previewAiPaper(AUTH,request("BALANCED")).getData();
        var changed = bank.findById(first).orElseThrow();
        changed.setStem("新题干 ____");
        bank.saveAndFlush(changed);
        long before = papers.count();
        assertThatThrownBy(() -> controller.confirmAiPaper(new Confirmation(preview.previewId())))
                .hasMessageContaining("已变化");
        assertThat(papers.count()).isEqualTo(before);
    }

    @Test void classEvidenceComesFromGradesAndCanSelectALatePublicQuestion() throws Exception {
        for (int i = 0; i < 15; i++) question(other,null,91L);
        Long expected = question(target,"FOCUS-TEST",92L);
        Long foreign = question(target,null,92L);
        var request = request("CLASS_WEAKNESS");
        request.put("includePublic", true);
        request.put("weakPoints",List.of(Map.of("nodeId",other,"name","伪造数据")));
        request.put("minPriorityCount",0);
        request.put("focusText"," 侧重负步长 ");
        choose(expected);
        var preview = controller.previewAiPaper(AUTH,request).getData();
        var paper = controller.confirmAiPaper(new Confirmation(preview.previewId())).getData();
        verify(mastery).paperWeaknesses(classId);
        assertThat(context.path("weakPoints").get(0).path("average").asInt()).isEqualTo(43);
        assertThat(context.path("priorityQuestionIds").toString()).isEqualTo("[" + expected + "]");
        assertThat(context.path("minPriorityCount").asInt()).isOne();
        assertThat(context.path("focusText").asText()).isEqualTo("侧重负步长");
        assertThat(context.toString()).doesNotContain("伪造数据","不应发送给模型的班名","保密答案","classId","createdBy");
        context.path("candidateQuestions").forEach(row -> assertThat(row.path("questionId").asLong()).isNotEqualTo(foreign));
        assertThat(paper.getCreatedBy()).isEqualTo(91L);
        assertThat(paper.getClassId()).isNull();
        assertThat(paper.getRuleJson()).doesNotContain("伪造数据").contains("CLASS_WEAKNESS");
        assertThat(items.findByPaperIdOrderBySortOrderAsc(paper.getId())).singleElement().satisfies(row -> {
            assertThat(row.getQuestionId()).isEqualTo(expected);
            assertThat(row.getKnowledgeNodeIdsJson()).isEqualTo("[" + target + "]");
            assertThat(row.getQuestionSnapshotJson()).contains("专项测试列表切片");
        });
    }

    @Test void teacherTextPrioritizesNamedNodesAndRejectsAnUnfocusedAnswer() {
        Long wrong = question(other,null,91L);
        Long preferred = question(target,null,91L);
        var request = request("TEACHER_FOCUS");
        request.put("focusText","重点练习列表切片");
        choose(wrong);
        long before = papers.count();
        assertThatThrownBy(() -> controller.previewAiPaper(AUTH,request)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("重点题量");
        assertThat(papers.count()).isEqualTo(before);
        assertThat(context.path("suggestedQuestionIds").get(0).asLong()).isEqualTo(preferred);
        assertThat(context.path("candidateQuestions").get(0).path("knowledgeNodeNames").get(0).asText())
                .isEqualTo("专项测试列表切片");
        choose(preferred);
        var preview = controller.previewAiPaper(AUTH,request).getData();
        var paper = controller.confirmAiPaper(new Confirmation(preview.previewId())).getData();
        assertThat(paper.getRuleJson()).contains("TEACHER_FOCUS","重点练习列表切片");
        verifyNoInteractions(mastery);
    }

    @Test void defaultFourteenQuestionPaperCanFocusOnListsAndDictionariesInTheCourseBank() throws Exception {
        knowledge.initialize();
        assertThat(sharedBank.initialize().added()).isEqualTo(300);
        var request = request("TEACHER_FOCUS");
        request.put("focusText","重点考查列表切片和字典遍历，侧重判断代码输出。");
        request.put("includePublic", true);
        request.put("durationMinutes",60);
        request.put("totalScore",100);
        request.put("questionTypeCounts",Map.of("single",6,"multiple",2,"fill",4,"short",2));
        request.put("difficultyRatios",Map.of("easy",0.4,"medium",0.4,"hard",0.2));
        request.put("knowledgeNodeIds",List.of());
        when(router.generate(eq(AiScene.PAPER),anyString(),anyString())).thenAnswer(invocation -> {
            context = JSON.readTree(invocation.<String>getArgument(2));
            assertThat(context.toString().length()).isLessThanOrEqualTo(AiScene.PAPER.input);
            var rows = context.path("suggestedQuestions");
            assertThat(rows.size()).isEqualTo(14);
            assertThat(invocation.<String>getArgument(1)).contains("恰好有 14 项").endsWith(rows.toString())
                    .doesNotContain((String)request.get("focusText"),"不应发送给模型的班名");
            assertThat(context.path("candidateQuestions").get(0).has("score")).isFalse();
            assertThat(context.toString()).doesNotContain("answerJson", "analysis");
            return JSON.writeValueAsString(Map.of("paperTitle","巩固练习","durationMinutes",60,"questions",rows));
        });
        var preview = controller.previewAiPaper(AUTH,request).getData();
        var paper = controller.confirmAiPaper(new Confirmation(preview.previewId())).getData();
        assertThat(paper.getTotalScore()).isEqualByComparingTo("100");
        assertThat(context.path("minPriorityCount").asInt()).isEqualTo(8);
        var saved = items.findByPaperIdOrderBySortOrderAsc(paper.getId());
        assertThat(saved).hasSize(14);
        int targeted = 0;
        for (var row : saved) {
            var names = JSON.readTree(row.getQuestionSnapshotJson()).path("knowledgeNodeNames");
            if (names.toString().matches(".*(列表|切片|字典).*")) targeted++;
        }
        assertThat(targeted).isGreaterThanOrEqualTo(8);
    }

    @Test void invalidPointsOrExtraQuestionsCannotBeSavedEvenWhenATemplateWasProvided() {
        var first = question(target,null,91L);
        var second = question(other,null,91L);
        var request = request("BALANCED");
        long before = papers.count();
        for (var invalid : List.of(
                List.of(Map.of("questionId",first,"questionScore",8)),
                List.of(Map.of("questionId",first,"questionScore",5),Map.of("questionId",second,"questionScore",5)))) {
            when(router.generate(eq(AiScene.PAPER),anyString(),anyString())).thenReturn(ReviewLedger.encode(
                    Map.of("paperTitle","巩固练习","durationMinutes",30,"questions",invalid)));
            assertThatThrownBy(() -> controller.previewAiPaper(AUTH,request)).isInstanceOf(BusinessException.class);
            assertThat(papers.count()).isEqualTo(before);
        }
    }

    @Test void emptyEvidenceScopeConflictAndInvalidPreferencesStopBeforeModelCall() {
        var request = request("CLASS_WEAKNESS");
        request.put("knowledgeNodeIds",List.of(other));
        assertThatThrownBy(() -> controller.previewAiPaper(AUTH,request)).hasMessageContaining("未包含");
        request.remove("knowledgeNodeIds");
        when(mastery.paperWeaknesses(classId)).thenReturn(new WeaknessAnalysis(classId,"A",0,List.of()),
                new WeaknessAnalysis(classId,"A",2,List.of()));
        assertThatThrownBy(() -> controller.previewAiPaper(AUTH,request)).hasMessageContaining("暂无有效");
        assertThatThrownBy(() -> controller.previewAiPaper(AUTH,request)).hasMessageContaining("暂无明显");
        request.remove("classId");
        assertThatThrownBy(() -> controller.previewAiPaper(AUTH,request)).hasMessageContaining("教学班");
        request.put("focusMode","TEACHER_FOCUS");
        request.put("focusText","  ");
        assertThatThrownBy(() -> controller.previewAiPaper(AUTH,request)).hasMessageContaining("请输入");
        request.put("focusText","字".repeat(301));
        assertThatThrownBy(() -> controller.previewAiPaper(AUTH,request)).hasMessageContaining("300");
        request.put("focusMode","UNKNOWN");
        request.remove("focusText");
        assertThatThrownBy(() -> controller.previewAiPaper(AUTH,request)).hasMessageContaining("方向无效");
        verifyNoInteractions(router);
    }
}
