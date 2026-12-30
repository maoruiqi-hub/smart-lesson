package com.smartcourse.backend.controller;

import com.smartcourse.backend.service.ClassAccess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.entity.ExamAttempt;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.service.GradebookService;
import com.smartcourse.backend.service.GradebookService.ExamScore;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import static org.mockito.ArgumentMatchers.*;
import com.smartcourse.backend.repository.GradeItemRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.service.AiLearningRecommendationService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GradeControllerTest {

    @SuppressWarnings("unchecked")
    static GradeController controller(GradeItemRepository grades, LearningTaskRepository tasks, ClassAccess access,
                                      AiLearningRecommendationService ai, List<Long> users, List<ExamAttempt> exams) {
        when(access.read(anyLong())).thenReturn(new TeachingClass());
        ClassStudentRepository members = mock(ClassStudentRepository.class);
        when(members.findByClassIdAndDeletedFalse(anyLong())).thenReturn(users.stream().map(id -> {
            var student = new ClassStudent();
            student.setStudentId(id);
            student.setStatus("ACTIVE");
            return student;
        }).toList());
        EntityManager em = mock(EntityManager.class);
        TypedQuery<ExamScore> query = mock(TypedQuery.class);
        when(em.createQuery(anyString(), eq(ExamScore.class))).thenReturn(query);
        when(query.setParameter(anyString(), any(Object.class))).thenReturn(query);
        when(query.getResultList()).thenReturn(exams.stream().map(a -> new ExamScore(a.getId(),a.getTaskId(),
                a.getPaperId(),a.getStudentId(),a.getSubmittedAt(),a.getTotalScore())).toList());
        var book = new GradebookService(access,grades,tasks,members,null,em,null,null);
        return new GradeController(book,null,null,null,ai,access);
    }

    @Test
    void listGradesIncludesExamAttemptsWithoutPersistedGradeItems() {
        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        AiLearningRecommendationService aiLearningRecommendationService = mock(AiLearningRecommendationService.class);
        ClassAccess gradeAccess = mock(ClassAccess.class);
        when(gradeAccess.isTeacher()).thenReturn(true);

        LearningTask task = new LearningTask();
        task.setId(15L);
        task.setClassId(3L);
        task.setTaskType("EXAM");
        task.setStatus("GRADED");
        task.setPaperId(22L);
        task.setTotalScore(new BigDecimal("100"));

        ExamAttempt attempt = new ExamAttempt();
        attempt.setId(101L);
        attempt.setTaskId(15L);
        attempt.setPaperId(22L);
        attempt.setStatus("GRADED");
        attempt.setStudentId(8L);
        attempt.setTotalScore(new BigDecimal("86"));
        attempt.setSubmittedAt(LocalDateTime.of(2026, 7, 1, 22, 0));

        when(gradeItemRepository.findByClassIdAndStudentId(3L, 8L)).thenReturn(List.of());
        when(learningTaskRepository.findByClassIdAndDeletedFalse(3L)).thenReturn(List.of(task));
        GradeController controller = controller(gradeItemRepository,learningTaskRepository,gradeAccess,
                aiLearningRecommendationService,List.of(8L),List.of(attempt));

        ApiResponse<PageResult<GradeItem>> response = controller.listGrades(3L, 8L, 1, 50);

        assertThat(response.getData().getRecords()).hasSize(1);
        GradeItem grade = response.getData().getRecords().get(0);
        assertThat(grade.getTaskId()).isEqualTo(15L);
        assertThat(grade.getSourceType()).isEqualTo("EXAM");
        assertThat(grade.getSourceId()).isEqualTo(101L);
        assertThat(grade.getScore()).isEqualByComparingTo("86");
        assertThat(grade.getTotalScore()).isEqualByComparingTo("100");
    }

    @Test
    void summaryIncludesSyntheticExamGrades() {
        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        AiLearningRecommendationService aiLearningRecommendationService = mock(AiLearningRecommendationService.class);
        ClassAccess gradeAccess = mock(ClassAccess.class);
        when(gradeAccess.isTeacher()).thenReturn(true);

        LearningTask task = new LearningTask();
        task.setId(15L);
        task.setClassId(3L);
        task.setTaskType("EXAM");
        task.setStatus("GRADED");
        task.setPaperId(22L);
        task.setTotalScore(new BigDecimal("100"));

        ExamAttempt attempt = new ExamAttempt();
        attempt.setId(101L);
        attempt.setTaskId(15L);
        attempt.setPaperId(22L);
        attempt.setStatus("GRADED");
        attempt.setStudentId(8L);
        attempt.setTotalScore(new BigDecimal("86"));
        attempt.setSubmittedAt(LocalDateTime.of(2026, 7, 1, 22, 0));

        when(gradeItemRepository.findByClassId(3L)).thenReturn(List.of());
        when(learningTaskRepository.findByClassIdAndDeletedFalse(3L)).thenReturn(List.of(task));
        GradeController controller = controller(gradeItemRepository,learningTaskRepository,gradeAccess,
                aiLearningRecommendationService,List.of(8L),List.of(attempt));

        ApiResponse<Map<String, Object>> response = controller.summary(3L);

        assertThat(response.getData())
                .containsEntry("count", 1)
                .containsEntry("averageScore", new BigDecimal("86.00"))
                .containsEntry("maxScore", new BigDecimal("86.00"))
                .containsEntry("minScore", new BigDecimal("86.00"));
    }

    @Test
    void generateStudentRecommendationDelegatesToAiLearningRecommendationService() {
        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        AiLearningRecommendationService aiLearningRecommendationService = mock(AiLearningRecommendationService.class);
        ClassAccess gradeAccess = mock(ClassAccess.class);
        when(gradeAccess.isTeacher()).thenReturn(true);
        GradeController controller = controller(gradeItemRepository,learningTaskRepository,gradeAccess,
                aiLearningRecommendationService,List.of(8L),List.of());
        Map<String, Object> recommendation = Map.of(
                "summary", "函数基础需要加强",
                "priority", "先补函数参数与返回值",
                "weakPoints", List.of("参数与返回值")
        );
        when(aiLearningRecommendationService.generateRecommendation(3L, 8L)).thenReturn(recommendation);

        ApiResponse<Map<String, Object>> response = controller.generateStudentRecommendation(Map.of(
                "classId", 3L,
                "studentId", 8L
        ));

        assertThat(response.getData()).isEqualTo(recommendation);
    }
}
