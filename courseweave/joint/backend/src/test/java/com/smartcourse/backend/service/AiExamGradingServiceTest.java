package com.smartcourse.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.entity.ExamAttempt;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.ExamPaperQuestionRepository;
import com.smartcourse.backend.repository.ExamPaperRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AiExamGradingServiceTest {

    @Test
    void generateSuggestionsUsesWorkflowAndRejectsScoreAboveQuestionMaxScore() {
        DifyGatewayService difyGatewayService = mock(DifyGatewayService.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        ExamPaperRepository examPaperRepository = mock(ExamPaperRepository.class);
        ExamPaperQuestionRepository examPaperQuestionRepository = mock(ExamPaperQuestionRepository.class);
        QuestionRepository questionRepository = mock(QuestionRepository.class);
        AiExamGradingService service = new AiExamGradingService(
                TestAiRouter.router(difyGatewayService), TestAiRouter.history(),
                examAttemptRepository,
                examPaperRepository,
                examPaperQuestionRepository,
                questionRepository
        );
        var scope=mock(TeachingScope.class);
        var task=new com.smartcourse.backend.entity.LearningTask();task.setClassId(3L);
        when(scope.manage(9L)).thenReturn(task);
        ReflectionTestUtils.setField(service,"scope",scope);
        ReflectionTestUtils.setField(service,"publications",mock(ExamPublicationService.class));
        TestAiRouter.set(service, "dify.base-url", "http://localhost/v1");
        TestAiRouter.set(service, "dify.exam-grading-workflow-key", "app-grade-key");

        ExamAttempt attempt = new ExamAttempt();
        attempt.setId(31L);
        attempt.setPaperId(7L);
        attempt.setTaskId(9L);
        attempt.setStudentId(5L);
        attempt.setAnswerJson("""
                [{"questionId":11,"answer":"线性表可顺序存储，便于按下标访问。","objective":false,"maxScore":5}]
                """);
        ExamPaper paper = new ExamPaper();
        paper.setId(7L);
        paper.setPaperTitle("数据结构 AI 智能测试卷");

        ExamPaperQuestion relation = new ExamPaperQuestion();
        relation.setPaperId(7L);
        relation.setQuestionId(11L);
        relation.setQuestionScore(new BigDecimal("5"));
        relation.setSortOrder(1);

        Question question = new Question();
        question.setId(11L);
        question.setQuestionType("SHORT");
        question.setStem("线性表的好处");
        question.setAnswerJson("\"存取速度快，顺序存储结构简单，适合遍历和批量处理。\"");
        question.setAnalysis("围绕随机访问、遍历和结构简单给分。");
        question.setDifficulty("MEDIUM");
        question.setScore(new BigDecimal("5"));
        question.setStatus("PUBLISHED");
        question.setCreatedBy(1L);

        when(examAttemptRepository.findById(31L)).thenReturn(Optional.of(attempt));
        when(examPaperRepository.findById(7L)).thenReturn(Optional.of(paper));
        when(examPaperQuestionRepository.findByPaperIdOrderBySortOrderAsc(7L)).thenReturn(List.of(relation));
        when(questionRepository.findById(11L)).thenReturn(Optional.of(question));
        when(difyGatewayService.runWorkflow(
                eq("http://localhost/v1"),
                eq("app-grade-key"),
                org.mockito.ArgumentMatchers.argThat(inputs ->
                        String.valueOf(inputs.get("system_prompt")).contains("主观题批改助手")
                                && String.valueOf(inputs.get("grading_context")).contains("\"questionId\":11")
                                && String.valueOf(inputs.get("grading_context")).contains("线性表可顺序存储")
                )
        )).thenReturn("""
                {"questions":[{"questionId":11,"score":8,"comment":"覆盖了部分关键点","analysis":"有顺序存储和访问描述"}],
                 "overallComment":"建议教师复核"}
                ""","""
                {"questions":[{"questionId":11,"score":5,"comment":"覆盖了部分关键点","analysis":"有顺序存储和访问描述"}],
                 "overallComment":"建议教师复核"}
                """);

        org.assertj.core.api.Assertions.assertThatThrownBy(()->service.generateSuggestions(31L))
                .isInstanceOf(com.smartcourse.backend.common.BusinessException.class);
        Map<String, Object> result = service.generateSuggestions(31L);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> questions = (List<Map<String, Object>>) result.get("questions");
        assertThat(questions).hasSize(1);
        assertThat(questions.get(0).get("questionId")).isEqualTo(11L);
        assertThat((BigDecimal) questions.get(0).get("score")).isEqualByComparingTo("5");
        assertThat(questions.get(0).get("comment")).isEqualTo("覆盖了部分关键点");
        assertThat(result.get("overallComment")).isEqualTo("建议教师复核");
    }
}
