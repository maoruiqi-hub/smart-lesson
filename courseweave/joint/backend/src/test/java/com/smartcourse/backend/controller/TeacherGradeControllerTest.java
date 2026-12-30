package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.GradeItemRepository;
import com.smartcourse.backend.repository.KnowledgeNodeRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TaskSubmissionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.service.AiLearningRecommendationService;
import com.smartcourse.backend.service.ClassAccess;
import com.smartcourse.backend.service.GradebookService;
import com.smartcourse.backend.service.KnowledgeMasteryService;
import static org.mockito.ArgumentMatchers.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TeacherGradeControllerTest {

    @SuppressWarnings("unchecked")
    static TeacherGradeController adapter(TeachingClassRepository classes, ClassStudentRepository members,
            UserRepository users, LearningTaskRepository tasks, GradeItemRepository grades,
            AiLearningRecommendationService ai) {
        var access=mock(ClassAccess.class);
        when(access.isTeacher()).thenReturn(true);
        when(access.read(anyLong())).thenReturn(new TeachingClass());
        var em=mock(EntityManager.class);
        TypedQuery<GradebookService.Submission> work=mock(TypedQuery.class);
        when(em.createQuery(anyString(),eq(GradebookService.Submission.class))).thenReturn(work);
        when(work.setParameter(anyString(),any(Object.class))).thenReturn(work);
        TypedQuery<com.smartcourse.backend.entity.StudentProfile> profiles=mock(TypedQuery.class);
        when(em.createQuery(anyString(),eq(com.smartcourse.backend.entity.StudentProfile.class))).thenReturn(profiles);
        when(profiles.setParameter(anyString(),any(Object.class))).thenReturn(profiles);
        var book=new GradebookService(access,grades,tasks,members,users,em,null,null);
        var mastery=mock(KnowledgeMasteryService.class);
        when(mastery.export(any(),isNull(),isNull(),eq(false))).thenReturn(
                new KnowledgeMasteryService.Export("",List.of(),List.of()));
        return new TeacherGradeController(classes,tasks,ai,book,mastery);
    }

    @Test
    void courseStatsIncludeCourseMetadataFromTeachingClass() {
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        TaskSubmissionRepository taskSubmissionRepository = mock(TaskSubmissionRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        KnowledgeNodeRepository knowledgeNodeRepository = mock(KnowledgeNodeRepository.class);
        AiLearningRecommendationService aiLearningRecommendationService = mock(AiLearningRecommendationService.class);
        TeacherGradeController controller = adapter(teachingClassRepository,classStudentRepository,
                userRepository,learningTaskRepository,gradeItemRepository,aiLearningRecommendationService);

        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(10L);
        teachingClass.setTeacherId(2L);
        teachingClass.setClassName("软件2401");
        teachingClass.setSemester("2025-2026学年春季学期");
        teachingClass.setCourseInfoJson("""
                {"courseName":"高等数学","courseCode":"MATH-001","department":"数学学院","examType":"考试"}
                """);

        when(teachingClassRepository.findByTeacherIdAndDeletedFalse(2L)).thenReturn(List.of(teachingClass));
        when(classStudentRepository.findByClassIdAndDeletedFalse(10L)).thenReturn(List.of());
        when(learningTaskRepository.findByClassIdAndDeletedFalse(10L)).thenReturn(List.of());

        ApiResponse<List<Map<String, Object>>> response = controller.getCourseStats("Bearer user-2");

        assertThat(response.getData()).hasSize(1);
        assertThat(response.getData().get(0))
                .containsEntry("name", "高等数学")
                .containsEntry("code", "MATH-001")
                .containsEntry("department", "数学学院")
                .containsEntry("semester", "2025-2026学年春季学期")
                .containsEntry("examType", "考试");
    }
}
