package com.smartcourse.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.StudentProfile;
import com.smartcourse.backend.entity.TaskSubmission;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.GradeItemRepository;
import com.smartcourse.backend.repository.KnowledgeNodeRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TaskSubmissionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.test.util.ReflectionTestUtils;

class AiLearningRecommendationServiceTest {

    @Test
    void generateRecommendationUsesDifyWorkflowAndParsesResult() {
        DifyGatewayService difyGatewayService = mock(DifyGatewayService.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        TaskSubmissionRepository taskSubmissionRepository = mock(TaskSubmissionRepository.class);
        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        CourseResourceRepository courseResourceRepository = mock(CourseResourceRepository.class);
        KnowledgeNodeRepository knowledgeNodeRepository = mock(KnowledgeNodeRepository.class);
        var book=mock(GradebookService.class);
        var mastery=mock(KnowledgeMasteryService.class);
        var videos=mock(VideoInsights.class);
        AiLearningRecommendationService service=new AiLearningRecommendationService(
                TestAiRouter.router(difyGatewayService),TestAiRouter.history(),book,mastery,videos,
                courseResourceRepository,learningTaskRepository,mock(PythonCourseService.class));
        TestAiRouter.set(service, "dify.base-url", "http://localhost/v1");
        TestAiRouter.set(service, "dify.learning-recommendation-workflow-key", "app-recommend-key");

        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(3L);
        teachingClass.setClassName("Python 1 班");
        teachingClass.setCourseInfoJson("{\"courseName\":\"Python程序设计\"}");
        User student = new User();
        student.setId(9L);
        student.setRealName("张三");
        student.setUsername("student001");
        StudentProfile profile = new StudentProfile();
        profile.setStudentNo("2026001");
        LearningTask task = task(21L, "函数基础练习", "HOMEWORK", "100");
        GradeItem grade = grade(21L, "58", "100");
        TaskSubmission submission = new TaskSubmission();
        submission.setTaskId(21L);
        submission.setStudentId(9L);
        submission.setScore(new BigDecimal("58"));
        submission.setTeacherComment("函数参数理解不完整");
        CourseResource resource = new CourseResource();
        resource.setId(31L);
        resource.setResourceTitle("函数基础讲解视频");
        resource.setResourceType("VIDEO");

        task.setStatus("PUBLISHED");
        var stats=mock(MasteryMath.Statistics.class);
        when(stats.average()).thenReturn(BigDecimal.valueOf(58));
        var dashboard=mock(KnowledgeMasteryService.Dashboard.class);
        var metric=new KnowledgeMasteryService.Metric(1,"函数定义与调用",2,"函数","P",1,stats,"");
        when(dashboard.nodes()).thenReturn(List.of(metric));
        when(mastery.dashboard(ArgumentMatchers.any())).thenReturn(dashboard);
        when(videos.overview(ArgumentMatchers.any())).thenReturn(mock(VideoInsights.Overview.class));
        when(book.studentRelease(3L,9L)).thenReturn(new GradebookService.Released(List.of(grade),null));
        when(teachingClassRepository.findById(3L)).thenReturn(Optional.of(teachingClass));
        when(userRepository.findByIdAndDeletedFalse(9L)).thenReturn(Optional.of(student));
        when(studentProfileRepository.findByUserIdAndDeletedFalse(9L)).thenReturn(Optional.of(profile));
        when(learningTaskRepository.findByClassIdAndDeletedFalse(3L)).thenReturn(List.of(task));
        when(gradeItemRepository.findByClassIdAndStudentId(3L, 9L)).thenReturn(List.of(grade));
        when(taskSubmissionRepository.findByTaskIdAndStudentId(21L, 9L)).thenReturn(Optional.of(submission));
        when(courseResourceRepository.findByClassIdAndDeletedFalse(3L)).thenReturn(List.of(resource));
        when(knowledgeNodeRepository.findByCourseIdAndDeletedFalse(3L)).thenReturn(List.of());
        when(difyGatewayService.runWorkflow(
                eq("http://localhost/v1"),
                eq("app-recommend-key"),
                ArgumentMatchers.argThat(inputs ->
                        String.valueOf(inputs.get("system_prompt")).contains("个性化学习内容推荐")
                                && !String.valueOf(inputs.get("recommendation_context")).contains("张三")
                                && String.valueOf(inputs.get("recommendation_context")).contains("函数基础练习")
                                && String.valueOf(inputs.get("recommendation_context")).contains("函数基础讲解视频")
                )
        )).thenReturn("""
                {
                  "summary": "函数基础掌握较弱",
                  "priority": "先复习函数参数与返回值",
                  "weakPoints": ["函数定义与调用"],
                  "resources": [{"resourceId":31,"title":"函数基础讲解视频","type":"VIDEO","reason":"覆盖薄弱点"}],
                  "tasks": [{"taskId":21,"title":"函数基础练习","reason":"低分任务建议订正"}],
                  "actions": ["观看函数基础讲解视频", "订正函数基础练习"]
                }
                """);

        Map<String, Object> result = service.generateRecommendation(3L, 9L);

        assertThat(result.get("summary")).isEqualTo("函数基础掌握较弱");
        assertThat(result.get("resources").toString()).contains("函数基础讲解视频");
        assertThat(result.get("tasks").toString()).contains("函数基础练习");
    }

    private static LearningTask task(Long id, String title, String type, String totalScore) {
        LearningTask task = new LearningTask();
        task.setId(id);
        task.setClassId(3L);
        task.setCreatorId(1L);
        task.setTaskTitle(title);
        task.setTaskType(type);
        task.setSubmitMethod("ONLINE");
        task.setTotalScore(new BigDecimal(totalScore));
        task.setStatus("PUBLISHED");
        task.setAllowLateSubmit(true);
        return task;
    }

    private static GradeItem grade(Long taskId, String score, String totalScore) {
        GradeItem grade = new GradeItem();
        grade.setClassId(3L);
        grade.setStudentId(9L);
        grade.setTaskId(taskId);
        grade.setSourceType("TASK");
        grade.setScore(new BigDecimal(score));
        grade.setTotalScore(new BigDecimal(totalScore));
        grade.setWeight(BigDecimal.ONE);
        return grade;
    }
}
