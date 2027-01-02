package com.smartcourse.backend.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.repository.AiResultRepository;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

final class DifyAdviceProbe {
    private DifyAdviceProbe() {}

    static String run(AiRouter router) throws Exception {
        if (router.provider(AiScene.RECOMMENDATION) != AiRouter.Provider.DIFY) {
            throw new IllegalStateException("ADVICE_REQUIRES_DIFY");
        }
        long classId = 3L, studentId = 9L;
        String topic = "函数参数与返回值";
        var task = new LearningTask();
        task.setId(21L);
        task.setClassId(classId);
        task.setStatus("GRADED");
        task.setTaskTitle(topic + "练习：编写求和函数");
        var tasks = mock(LearningTaskRepository.class);
        when(tasks.findByClassIdAndDeletedFalse(classId)).thenReturn(List.of(task));

        var grade = new GradeItem();
        grade.setClassId(classId);
        grade.setStudentId(studentId);
        grade.setTaskId(task.getId());
        grade.setScore(BigDecimal.valueOf(45));
        grade.setTotalScore(BigDecimal.valueOf(100));
        grade.setOutcome("SCORED");
        var book = mock(GradebookService.class);
        when(book.studentRelease(classId, studentId)).thenReturn(new GradebookService.Released(List.of(grade), null));

        var stats = mock(MasteryMath.Statistics.class);
        when(stats.average()).thenReturn(grade.getScore());
        var dashboard = mock(KnowledgeMasteryService.Dashboard.class);
        var metric = new KnowledgeMasteryService.Metric(11L, topic, 2L, "函数", "P", 1, stats, "");
        when(dashboard.nodes()).thenReturn(List.of(metric));
        var mastery = mock(KnowledgeMasteryService.class);
        when(mastery.dashboard(new KnowledgeMasteryService.Scope(classId, studentId, null))).thenReturn(dashboard);

        var resource = new CourseResource();
        resource.setId(31L);
        resource.setResourceTitle("Python " + topic + "示例讲解");
        resource.setResourceType("VIDEO");
        var resources = mock(CourseResourceRepository.class);
        when(resources.findByClassIdAndDeletedFalse(classId)).thenReturn(List.of(resource));
        var overview = mock(VideoInsights.Overview.class);
        when(overview.meanCoverage()).thenReturn(25.0);
        when(overview.completed()).thenReturn(0);
        var videos = mock(VideoInsights.class);
        when(videos.overview(new VideoInsights.Scope(classId, null, null, studentId, null, null, null, null)))
                .thenReturn(overview);

        var access = mock(ClassAccess.class);
        when(access.userId()).thenReturn(studentId);
        var history = new AiSuggestions(mock(AiResultRepository.class), access);
        var service = new AiLearningRecommendationService(router, history, book, mastery, videos,
                resources, tasks, mock(PythonCourseService.class));
        var result = service.generateRecommendation(classId, studentId);
        checkReference(result.get("resources"), "resourceId", resource.getId());
        checkReference(result.get("tasks"), "taskId", task.getId());
        if (!List.of(topic).equals(result.get("weakPoints"))) {
            throw new IllegalStateException("ADVICE_WEAK_POINT");
        }
        if (!(result.get("actions") instanceof List<?> actions) || actions.isEmpty()) {
            throw new IllegalStateException("ADVICE_ACTIONS");
        }
        return "resources=1 tasks=1 weakPoints=1 actions=" + actions.size();
    }

    private static void checkReference(Object value, String key, Long expected) {
        if (!(value instanceof List<?> rows) || rows.size() != 1
                || !(rows.get(0) instanceof Map<?, ?> row) || !expected.equals(row.get(key))) {
            throw new IllegalStateException("ADVICE_REFERENCE_" + key);
        }
    }
}
