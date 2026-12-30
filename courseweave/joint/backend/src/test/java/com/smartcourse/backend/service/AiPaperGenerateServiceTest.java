package com.smartcourse.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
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
import com.smartcourse.backend.repository.QuestionKnowledgeRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class AiPaperGenerateServiceTest {

    @Test
    void generatePaperUsesDifyWorkflowAndPersistsSelectedQuestions() {
        DifyGatewayService difyGatewayService = mock(DifyGatewayService.class);
        QuestionRepository questionRepository = mock(QuestionRepository.class);
        QuestionKnowledgeRepository questionKnowledgeRepository = mock(QuestionKnowledgeRepository.class);
        ExamPaperRepository examPaperRepository = mock(ExamPaperRepository.class);
        ExamPaperQuestionRepository examPaperQuestionRepository = mock(ExamPaperQuestionRepository.class);
        AiPaperGenerateService service = new AiPaperGenerateService(
                TestAiRouter.router(difyGatewayService),
                questionRepository,
                questionKnowledgeRepository,
                examPaperRepository,
                examPaperQuestionRepository
        );
        TestAiRouter.set(service, "dify.base-url", "http://localhost/v1");
        ReflectionTestUtils.setField(service,"transactions",new org.springframework.transaction.support.TransactionTemplate(
                mock(org.springframework.transaction.PlatformTransactionManager.class)));
        ReflectionTestUtils.setField(service, "bindings", mock(KnowledgeBindingService.class));
        ReflectionTestUtils.setField(service, "entityManager", mock(jakarta.persistence.EntityManager.class));
        PaperKnowledgeService paperKnowledge = mock(PaperKnowledgeService.class);
        when(paperKnowledge.snapshots(List.of(11L, 12L))).thenReturn(Map.of(11L, List.of(5L), 12L, List.of(6L)));
        ReflectionTestUtils.setField(service, "paperKnowledge", paperKnowledge);
        TestAiRouter.set(service, "dify.paper-generate-workflow-key", "app-paper-key");

        Question single = question(11L, "SINGLE", "EASY", "Python 中定义函数的关键字是？", "5");
        Question fill = question(12L, "FILL", "MEDIUM", "Python 列表下标从几开始？", "5");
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

        ExamPaper paper = service.generatePaper(Map.of(
                "classId", 3,
                "paperTitle", "Python 基础测试",
                "durationMinutes", 60,
                "createdBy", 8,
                "questionTypeCounts", Map.of("single", 1, "fill", 1),
                "difficultyRatios", Map.of("easy", 0.5, "medium", 0.5, "hard", 0)
        ));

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

    @Test void rankedPaperKeepsTeacherRulesAndRejectsInventedIdsBeforeSave(){
        var router=mock(AiRouter.class);
        var bank=mock(QuestionRepository.class);
        var papers=mock(ExamPaperRepository.class);
        var links=mock(ExamPaperQuestionRepository.class);
        var service=new AiPaperGenerateService(router,bank,mock(QuestionKnowledgeRepository.class),papers,links);
        ReflectionTestUtils.setField(service,"transactions",new org.springframework.transaction.support.TransactionTemplate(
                mock(org.springframework.transaction.PlatformTransactionManager.class)));
        ReflectionTestUtils.setField(service,"bindings",mock(KnowledgeBindingService.class));
        ReflectionTestUtils.setField(service,"entityManager",mock(jakarta.persistence.EntityManager.class));
        var tags=mock(PaperKnowledgeService.class);
        ReflectionTestUtils.setField(service,"paperKnowledge",tags);
        var questions=List.of(question(11L,"SINGLE","MEDIUM","甲","5"),question(12L,"SINGLE","MEDIUM","乙","5"),
                question(13L,"SINGLE","MEDIUM","丙","5"));
        questions.forEach(q->ReflectionTestUtils.setField(q,"validKnowledgeNodeIds",List.of(5L)));
        when(bank.findByClassIdAndDeletedFalse(3L)).thenReturn(questions);
        when(tags.snapshots(List.of(13L,11L))).thenReturn(Map.of(13L,List.of(5L),11L,List.of(5L)));
        when(papers.save(any())).thenAnswer(x->x.getArgument(0));
        when(router.generate(eq(AiScene.PAPER),any(),any()))
            .thenReturn("{\"order\":[999]}","{\"order\":[11,11]}","{\"order\":[13,11]}");
        Map<String,Object> rules=Map.of("classId",3,"createdBy",8,"paperTitle","小测","durationMinutes",15,
                "questionTypeCounts",Map.of("single",2,"short",0),"difficultyRatios",Map.of("medium",1),"totalScore",10.01);
        for(int i=0;i<2;i++)org.assertj.core.api.Assertions.assertThatThrownBy(()->service.generatePaper(rules))
            .isInstanceOf(com.smartcourse.backend.common.BusinessException.class);
        org.mockito.Mockito.verifyNoInteractions(papers,links);
        var paper=service.generatePaper(rules);
        assertThat(paper.getTotalScore()).isEqualByComparingTo("10.01");
        assertThat(paper.getDurationMinutes()).isEqualTo(15);
        assertThat(paper.getPaperTitle()).isEqualTo("小测");
        var captor=ArgumentCaptor.forClass(ExamPaperQuestion.class);
        verify(links,org.mockito.Mockito.times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(ExamPaperQuestion::getQuestionId).containsExactly(13L,11L);
    }

    @Test void publicBankIsExplicitCourseScopedReadOnlyAndDeduplicated(){
        var repo=mock(QuestionRepository.class);
        var service=new AiPaperGenerateService(mock(AiRouter.class),repo,mock(QuestionKnowledgeRepository.class),
            mock(ExamPaperRepository.class),mock(ExamPaperQuestionRepository.class));
        ReflectionTestUtils.setField(service,"bindings",mock(KnowledgeBindingService.class));
        var personal=question(1L,"SINGLE","MEDIUM","A","5");
        var other=question(2L,"SINGLE","MEDIUM","B","5");
        other.setCreatedBy(9L);
        var bank=new java.util.ArrayList<Question>();
        for(long i=3;i<=10;i++){
            var q=question(i,"SINGLE","MEDIUM","Q"+i,"5");
            q.setBankCode("PY");
            q.setCourseId(i==8?999L:700L);
            q.setClassId(i==9?3L:null);
            q.setDeleted(i==10);
            bank.add(q);
        }
        when(repo.findByCreatedByAndDeletedFalse(8L)).thenReturn(List.of(personal,other,bank.get(0)));
        when(repo.findByCourseIdAndBankCodeIsNotNullAndDeletedFalse(700L)).thenReturn(bank);
        var classes=java.util.Set.of(3L);
        assertThat(service.loadCandidateQuestions(Map.of(),null,List.of(),700L,8L,classes))
            .extracting(Question::getId).containsExactly(1L);
        assertThat(service.loadCandidateQuestions(Map.of("includePublic",true,"questionTypeCounts",Map.of("single",5)),
            null,List.of(),700L,8L,classes)).extracting(Question::getId).containsExactly(1L,3L,4L,5L,6L,7L);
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
