package com.smartcourse.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.repository.ExamPaperQuestionRepository;
import com.smartcourse.backend.repository.ExamPaperRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class AiPaperPreviewTest {

    @Test
    void difySelectionIsOnlyPersistedOnConfirmation() {
        DifyGatewayService difyGatewayService = mock(DifyGatewayService.class);
        QuestionRepository questionRepository = mock(QuestionRepository.class);
        ExamPaperRepository examPaperRepository = mock(ExamPaperRepository.class);
        ExamPaperQuestionRepository examPaperQuestionRepository = mock(ExamPaperQuestionRepository.class);
        AiPaperGenerateService service = new AiPaperGenerateService(
                TestAiRouter.router(difyGatewayService),
                questionRepository,
                mock(KnowledgeMasteryService.class),
                examPaperRepository,
                examPaperQuestionRepository
        );
        TestAiRouter.set(service, "dify.base-url", "http://localhost/v1");
        ReflectionTestUtils.setField(service,"transactions",new org.springframework.transaction.support.TransactionTemplate(
                mock(org.springframework.transaction.PlatformTransactionManager.class)));
        ReflectionTestUtils.setField(service, "bindings", mock(KnowledgeBindingService.class));
        ReflectionTestUtils.setField(service, "entityManager", mock(jakarta.persistence.EntityManager.class));
        PaperKnowledgeService paperKnowledge = mock(PaperKnowledgeService.class);
        ReflectionTestUtils.setField(service, "paperKnowledge", paperKnowledge);
        TestAiRouter.set(service, "dify.paper-generate-workflow-key", "app-paper-key");

        Question single = question(11L, "SINGLE", "EASY", "Python 中定义函数的关键字是？", "5");
        Question fill = question(12L, "FILL", "MEDIUM", "Python 列表下标从几开始？", "5");
        single.displayKnowledge(List.of(5L), List.of("函数定义"), List.of(5L), List.of());
        fill.displayKnowledge(List.of(6L), List.of("列表"), List.of(6L), List.of());
        when(paperKnowledge.prepare(List.of(11L, 12L))).thenReturn(Map.of(
                11L,new PaperKnowledgeService.Prepared(List.of(5L),PaperKnowledgeService.capture(single),null),
                12L,new PaperKnowledgeService.Prepared(List.of(6L),PaperKnowledgeService.capture(fill),null)));
        when(questionRepository.findByClassIdAndDeletedFalse(3L)).thenReturn(List.of(single, fill));
        when(difyGatewayService.runWorkflow(
                eq("http://localhost/v1"),
                eq("app-paper-key"),
                org.mockito.ArgumentMatchers.argThat(inputs ->
                        String.valueOf(inputs.get("system_prompt")).contains("你是智能组卷助手")
                                && String.valueOf(inputs.get("paper_context")).contains("\"questionId\":11")
                                && String.valueOf(inputs.get("paper_context")).contains("\"single\":1")
                )
        )).thenReturn("""
                {
                  "paperTitle": "Python 基础 AI 测试卷",
                  "durationMinutes": 45,
                  "questions": [
                    {"questionId": 11, "questionScore": 5, "reason": "覆盖函数基础"},
                    {"questionId": 12, "questionScore": 5, "reason": "覆盖列表基础"}
                  ]
                }
                """);
        when(examPaperRepository.save(any(ExamPaper.class))).thenAnswer(invocation -> {
            ExamPaper paper = invocation.getArgument(0);
            paper.setId(99L);
            return paper;
        });

        var preview = service.preview(Map.of(
                "classId", 3,
                "paperTitle", "Python 基础测试",
                "durationMinutes", 60,
                "createdBy", 8,
                "questionTypeCounts", Map.of("single", 1, "fill", 1),
                "difficultyRatios", Map.of("easy", 0.5, "medium", 0.5, "hard", 0)
        ), null, Set.of(3L));

        org.mockito.Mockito.verifyNoInteractions(examPaperRepository, examPaperQuestionRepository);
        assertThat(preview.durationMinutes()).isEqualTo(60);
        assertThat(preview.questions()).extracting(AiPaperGenerateService.PreviewQuestion::id).containsExactly(11L, 12L);
        ExamPaper paper = service.confirm(preview.previewId(), 8L, null, Set.of(3L));
        assertThat(paper.getId()).isEqualTo(99L);
        assertThat(paper.getPaperTitle()).isEqualTo("Python 基础 AI 测试卷");
        assertThat(paper.getGenerateType()).isEqualTo("AI");
        assertThat(paper.getTotalScore()).isEqualByComparingTo("10");
        ArgumentCaptor<ExamPaperQuestion> relationCaptor = ArgumentCaptor.forClass(ExamPaperQuestion.class);
        verify(examPaperQuestionRepository, org.mockito.Mockito.times(2)).save(relationCaptor.capture());
        assertThat(relationCaptor.getAllValues())
                .extracting(ExamPaperQuestion::getQuestionId)
                .containsExactly(11L, 12L);
        assertThat(relationCaptor.getAllValues()).extracting(ExamPaperQuestion::getKnowledgeNodeIdsJson)
                .containsExactly("[5]", "[6]");
    }

    @Test
    void oneQuestionCanUseTheOtherValidRoundingToReachTheWeakPoint() {
        var easy = tagged(1,"SINGLE","EASY",5);
        var medium = tagged(2,"SINGLE","MEDIUM",6);
        Map<String,Object> rules = Map.of("questionTypeCounts",Map.of("single",1),
                "difficultyRatios",Map.of("easy",0.5,"medium",0.5));
        var plan = AiPaperPlan.prepare(weakness(), List.of(easy,medium),
                new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(rules),List.of());
        assertThat(plan.suggestedQuestionIds()).containsExactly(2L);
        assertThat(plan.minPriorityCount()).isOne();
        AiPaperGenerateService.validate(rules,List.of(new AiPaperGenerateService.SelectedQuestion(2L,BigDecimal.TEN)),
                plan.candidates());
    }

    @Test
    void focusKeepsBothPriorityQuestionsWhenTheFirstWouldBlockTheSecond() {
        var pool = List.of(tagged(1,"SINGLE","EASY",6), tagged(2,"SINGLE","MEDIUM",6),
                tagged(3,"FILL","EASY",6), tagged(4,"FILL","MEDIUM",5));
        var rules = new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(Map.of(
                "questionTypeCounts",Map.of("single",1,"fill",1),"difficultyRatios",Map.of("easy",0.5,"medium",0.5)));
        var teacher = new AiPaperFocus(AiPaperFocus.Mode.TEACHER_FOCUS, "重点考查切片", List.of());
        for (var focus : List.of(weakness(),teacher)) {
            var plan = AiPaperPlan.prepare(focus,pool,rules,List.of());
            assertThat(plan.suggestedQuestionIds()).containsExactly(2L,3L);
            assertThat(plan.minPriorityCount()).isEqualTo(2);
            assertThatThrownBy(() -> plan.check(List.of(
                    new AiPaperGenerateService.SelectedQuestion(1L,BigDecimal.TEN),
                    new AiPaperGenerateService.SelectedQuestion(4L,BigDecimal.TEN))))
                    .hasMessageContaining("重点题量");
        }
    }

    @Test
    void prioritiesCannotConsumeTheOnlyDifficultyAvailableForAnotherType() {
        var blocked = tagged(1,"SINGLE","EASY",6);
        var feasible = tagged(2,"SINGLE","MEDIUM",6);
        var fill = tagged(3,"FILL","EASY",5);
        var other = tagged(4,"SINGLE","MEDIUM",5);
        var rules = new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(Map.of(
                "questionTypeCounts",Map.of("single",1,"fill",1),"difficultyRatios",Map.of("easy",0.5,"medium",0.5)));
        var plan = AiPaperPlan.prepare(weakness(),List.of(blocked,feasible,fill),rules,List.of());
        assertThat(plan.suggestedQuestionIds()).containsExactlyInAnyOrder(2L,3L);
        assertThat(plan.minPriorityCount()).isOne();
        assertThatThrownBy(() -> AiPaperPlan.prepare(weakness(),List.of(blocked,other,fill),rules,List.of()))
                .hasMessageContaining("冲突");
        assertThatThrownBy(() -> AiPaperPlan.prepare(weakness(),List.of(other,fill),rules,List.of()))
                .hasMessageContaining("薄弱点");
    }

    @Test
    void revisionKeepsTheCurrentOrderAndReservesAlternativesWithinTheWorkflowLimit() {
        var pool = new java.util.ArrayList<Question>();
        for (long i = 1; i <= 120; i++) pool.add(tagged(i, "SINGLE", "EASY", 5));
        pool.add(tagged(121,"FILL","HARD",6));
        pool.add(tagged(122,"FILL","HARD",6));
        var plan = new AiPaperPlan(new AiPaperFocus(AiPaperFocus.Mode.BALANCED,"",List.of()),
                pool.subList(0,100),List.of(),0,List.of());
        var rows = new java.util.ArrayList<AiPaperGenerateService.SelectedQuestion>();
        rows.add(new AiPaperGenerateService.SelectedQuestion(121L, BigDecimal.ONE));
        for (long i = 1; i <= 93; i++) rows.add(new AiPaperGenerateService.SelectedQuestion(i, BigDecimal.ONE));
        var revision = plan.forRevision(pool,rows,"换第 1 题",List.of());
        assertThat(revision.candidates()).hasSize(100);
        assertThat(revision.candidates()).extracting(Question::getId).startsWith(121L,1L,2L).contains(122L,94L);
        assertThat(revision.suggestedQuestionIds()).containsExactlyElementsOf(rows.stream()
                .map(AiPaperGenerateService.SelectedQuestion::questionId).toList());
    }

    @Test
    void suggestedScoresAreExactEvenWhenBankScoresDoNotAddUpToTheTarget() throws Exception {
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var pool = List.of(question(1L,"SINGLE","EASY","函数","4"),
                question(2L,"FILL","MEDIUM","列表","5"),question(3L,"SHORT","HARD","参数","15"));
        var plan = new AiPaperPlan(new AiPaperFocus(AiPaperFocus.Mode.BALANCED,"",List.of()),
                pool,List.of(),0,List.of(2L,1L,3L));
        for (var total : List.of("24","100","100.01","0.03","1","2999.99","3000")) {
            Map<String,Object> rules = Map.of("totalScore",new BigDecimal(total));
            var input = AiPaperGenerateService.buildPaperInput(rules,plan);
            var context = json.readTree(input.context());
            assertThat(input.prompt()).contains("恰好有 3 项");
            assertThat(json.readTree(input.prompt().substring(input.prompt().lastIndexOf('\n') + 1)))
                    .isEqualTo(context.path("suggestedQuestions"));
            var result = json.createObjectNode().set("questions",context.path("suggestedQuestions"));
            var rows = AiPaperGenerateService.parseSelectedQuestions(result,pool);
            assertThat(rows).extracting(AiPaperGenerateService.SelectedQuestion::questionId).containsExactly(2L,1L,3L);
            AiPaperGenerateService.validate(rules,rows,pool);
            if (total.equals("24")) assertThat(rows).extracting(AiPaperGenerateService.SelectedQuestion::questionScore)
                    .containsExactly(BigDecimal.valueOf(5),BigDecimal.valueOf(4),BigDecimal.valueOf(15));
        }
        for (var invalid : List.of("0.02","3000.01"))
            assertThatThrownBy(() -> plan.scoredTemplate(json.valueToTree(new BigDecimal(invalid))))
                    .hasMessageContaining("调整总分");
        var oldContext = json.readTree(AiPaperGenerateService.buildPaperInput(Map.of(),plan).context());
        assertThat(oldContext.has("suggestedQuestions")).isFalse();
        assertThat(oldContext.at("/candidateQuestions/0/score").asInt()).isEqualTo(4);
    }

    private static AiPaperFocus weakness() {
        return new AiPaperFocus(AiPaperFocus.Mode.CLASS_WEAKNESS,"",List.of(
                new KnowledgeMasteryService.WeakPoint(6,"切片",BigDecimal.valueOf(35),10,7,false)));
    }

    private static Question tagged(long id,String type,String difficulty,long nodeId) {
        var q = question(id,type,difficulty,"表达式结果","10");
        q.displayKnowledge(List.of(nodeId),List.of(nodeId == 6 ? "切片" : "函数"),List.of(nodeId),List.of());
        return q;
    }

    private static Question question(Long id, String type, String difficulty, String stem, String score) {
        Question question = new Question();
        question.setId(id);
        question.setClassId(3L);
        question.setQuestionType(type);
        question.setDifficulty(difficulty);
        question.setStem(stem);
        question.setScore(new BigDecimal(score));
        question.setOptionsJson("[]");
        question.setAnswerJson("\"A\"");
        question.setAnalysis("解析");
        question.setStatus("ACTIVE");
        question.setCreatedBy(8L);
        return question;
    }
}
