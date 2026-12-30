package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.dto.ApiRequests.ExamAnswer;
import com.smartcourse.backend.dto.ApiRequests.SubmitExamRequest;
import com.smartcourse.backend.entity.ExamAttempt;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.ExamPaperQuestionRepository;
import com.smartcourse.backend.repository.ExamPaperRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.QuestionKnowledgeRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.service.AiExamGradingService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class QuestionControllerTest {

    @Test
    void listQuestionsOnlyReturnsQuestionsFromCurrentTeacherClasses() {
        QuestionRepository questionRepository = mock(QuestionRepository.class);
        QuestionKnowledgeRepository questionKnowledgeRepository = mock(QuestionKnowledgeRepository.class);
        ExamPaperRepository examPaperRepository = mock(ExamPaperRepository.class);
        ExamPaperQuestionRepository examPaperQuestionRepository = mock(ExamPaperQuestionRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        AiExamGradingService aiExamGradingService = mock(AiExamGradingService.class);
        QuestionController controller = new QuestionController(
                questionRepository,
                questionKnowledgeRepository,
                examPaperRepository,
                examPaperQuestionRepository,
                examAttemptRepository,
                learningTaskRepository,
                teachingClassRepository,
                aiExamGradingService
        );

        TeachingClass teacherClass = new TeachingClass();
        teacherClass.setId(10L);
        teacherClass.setTeacherId(2L);

        Question ownQuestion = new Question();
        ownQuestion.setId(1L);
        ownQuestion.setClassId(10L);
        ownQuestion.setQuestionType("SINGLE");
        ownQuestion.setStem("1+1=");
        ownQuestion.setDifficulty("EASY");
        ownQuestion.setScore(BigDecimal.TEN);
        ownQuestion.setStatus("PUBLISHED");
        ownQuestion.setCreatedBy(2L);

        Question otherTeacherQuestion = new Question();
        otherTeacherQuestion.setId(2L);
        otherTeacherQuestion.setClassId(20L);
        otherTeacherQuestion.setQuestionType("SINGLE");
        otherTeacherQuestion.setStem("2+2=");
        otherTeacherQuestion.setDifficulty("EASY");
        otherTeacherQuestion.setScore(BigDecimal.TEN);
        otherTeacherQuestion.setStatus("PUBLISHED");
        otherTeacherQuestion.setCreatedBy(3L);

        when(teachingClassRepository.findByTeacherIdAndDeletedFalse(2L)).thenReturn(List.of(teacherClass));
        ControllerSecurityFixtures.teacher(controller, 2L, 10L);
        ControllerSecurityFixtures.bindings(controller, questionKnowledgeRepository);
        when(questionRepository.pageForTeacher(org.mockito.ArgumentMatchers.eq(2L), any(), any(), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(ownQuestion, otherTeacherQuestion)));

        ApiResponse<PageResult<Map<String, Object>>> response = controller.listQuestions(
                "Bearer user-2",
                1,
                10,
                null,
                null,
                null
        );

        assertThat(response.getData().getRecords())
                .extracting(item -> item.get("id"))
                .containsExactly(1L);
    }

    @Test
    void submitExamCreatesGradeItemForStudentGrades() {
        QuestionRepository questionRepository = mock(QuestionRepository.class);
        QuestionKnowledgeRepository questionKnowledgeRepository = mock(QuestionKnowledgeRepository.class);
        ExamPaperRepository examPaperRepository = mock(ExamPaperRepository.class);
        ExamPaperQuestionRepository examPaperQuestionRepository = mock(ExamPaperQuestionRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        AiExamGradingService aiExamGradingService = mock(AiExamGradingService.class);
        QuestionController controller = new QuestionController(
                questionRepository,
                questionKnowledgeRepository,
                examPaperRepository,
                examPaperQuestionRepository,
                examAttemptRepository,
                learningTaskRepository,
                teachingClassRepository,
                aiExamGradingService
        );

        ExamPaper paper = new ExamPaper();
        paper.setId(9L);

        LearningTask task = new LearningTask();
        task.setId(15L);
        task.setClassId(3L);
        task.setTaskType("EXAM");
        task.setTotalScore(new BigDecimal("100"));

        Question question = new Question();
        question.setId(21L);
        question.setQuestionType("SINGLE");
        question.setAnswerJson("\"A\"");
        question.setScore(new BigDecimal("10"));

        ExamPaperQuestion paperQuestion = new ExamPaperQuestion();
        paperQuestion.setPaperId(9L);
        paperQuestion.setQuestionId(21L);
        paperQuestion.setQuestionScore(new BigDecimal("10"));
        paperQuestion.setSortOrder(1);

        when(examPaperRepository.findById(9L)).thenReturn(Optional.of(paper));
        when(examAttemptRepository.findByTaskIdAndStudentId(15L, 8L)).thenReturn(Optional.empty());
        when(learningTaskRepository.findById(15L)).thenReturn(Optional.of(task));
        when(examPaperQuestionRepository.findByPaperIdOrderBySortOrderAsc(9L)).thenReturn(List.of(paperQuestion));
        when(questionRepository.findById(21L)).thenReturn(Optional.of(question));
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(invocation -> {
            ExamAttempt saved = invocation.getArgument(0);
            saved.setId(101L);
            return saved;
        });

        ApiResponse<ExamAttempt> response = controller.submitExam(
                9L,
                new SubmitExamRequest(15L, 8L, List.of(new ExamAnswer(21L, "A")))
        );

        assertThat(response.getData().getTotalScore()).isEqualByComparingTo("10");
        assertThat(response.getData().getStatus()).isEqualTo("SUBMITTED");
    }
}
