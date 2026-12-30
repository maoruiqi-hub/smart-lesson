package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.CourseVideo;
import com.smartcourse.backend.entity.ExamAttempt;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.VideoLearningLog;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.CourseVideoRepository;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.GradeItemRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.QaMessageRepository;
import com.smartcourse.backend.repository.QaQuestionRepository;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TaskSubmissionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.repository.VideoLearningLogRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class StudentControllerTest {

    @Test
    void getContinueLearningReturnsLatestVideoProgress() {
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        CourseResourceRepository courseResourceRepository = mock(CourseResourceRepository.class);
        CourseVideoRepository courseVideoRepository = mock(CourseVideoRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        TaskSubmissionRepository taskSubmissionRepository = mock(TaskSubmissionRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        VideoLearningLogRepository videoLearningLogRepository = mock(VideoLearningLogRepository.class);
        QaQuestionRepository qaQuestionRepository = mock(QaQuestionRepository.class);
        QaMessageRepository qaMessageRepository = mock(QaMessageRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
        StudentController controller = new StudentController(
                classStudentRepository,
                teachingClassRepository,
                courseResourceRepository,
                courseVideoRepository,
                learningTaskRepository,
                taskSubmissionRepository,
                examAttemptRepository,
                gradeItemRepository,
                videoLearningLogRepository,
                qaQuestionRepository,
                qaMessageRepository,
                userRepository,
                studentProfileRepository
        );

        ClassStudent relation = new ClassStudent();
        relation.setClassId(10L);
        relation.setStudentId(1L);

        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(10L);
        teachingClass.setClassName("软件2301班");
        teachingClass.setSemester("2026 春季");
        teachingClass.setCourseInfoJson("{\"courseName\":\"Python 程序设计\"}");

        CourseVideo video = new CourseVideo();
        video.setId(30L);
        video.setClassId(10L);
        video.setTitle("函数的参数传递");
        video.setChapterTitle("第 4 章 函数与模块");
        video.setDurationSeconds(1000);
        video.setSortOrder(1);

        VideoLearningLog log = new VideoLearningLog();
        log.setVideoId(30L);
        log.setStudentId(1L);
        log.setWatchedSeconds(680);
        log.setEventAt(LocalDateTime.of(2026, 6, 29, 9, 0));

        when(classStudentRepository.findByStudentIdAndDeletedFalse(1L)).thenReturn(List.of(relation));
        when(teachingClassRepository.findById(10L)).thenReturn(Optional.of(teachingClass));
        when(courseVideoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(10L)).thenReturn(List.of(video));
        when(videoLearningLogRepository.findByStudentId(1L)).thenReturn(List.of(log));
        when(videoLearningLogRepository.findByVideoIdAndStudentId(30L, 1L)).thenReturn(List.of(log));

        ApiResponse<Map<String, Object>> response = controller.getContinueLearning("Bearer user-1");

        assertThat(response.getData())
                .containsEntry("classId", 10L)
                .containsEntry("videoId", 30L)
                .containsEntry("courseName", "Python 程序设计")
                .containsEntry("chapterTitle", "第 4 章 函数与模块")
                .containsEntry("lastLearn", "函数的参数传递")
                .containsEntry("progress", 68)
                .containsEntry("link", "/student/courses/10/lessons/30");
    }

    @Test
    void getWeeklyOverviewReturnsLearningStats() {
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        CourseResourceRepository courseResourceRepository = mock(CourseResourceRepository.class);
        CourseVideoRepository courseVideoRepository = mock(CourseVideoRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        TaskSubmissionRepository taskSubmissionRepository = mock(TaskSubmissionRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        VideoLearningLogRepository videoLearningLogRepository = mock(VideoLearningLogRepository.class);
        QaQuestionRepository qaQuestionRepository = mock(QaQuestionRepository.class);
        QaMessageRepository qaMessageRepository = mock(QaMessageRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
        StudentController controller = new StudentController(
                classStudentRepository,
                teachingClassRepository,
                courseResourceRepository,
                courseVideoRepository,
                learningTaskRepository,
                taskSubmissionRepository,
                examAttemptRepository,
                gradeItemRepository,
                videoLearningLogRepository,
                qaQuestionRepository,
                qaMessageRepository,
                userRepository,
                studentProfileRepository
        );

        VideoLearningLog todayLog = new VideoLearningLog();
        todayLog.setStudentId(1L);
        todayLog.setWatchedSeconds(1800);
        todayLog.setEventAt(LocalDateTime.now());

        VideoLearningLog yesterdayLog = new VideoLearningLog();
        yesterdayLog.setStudentId(1L);
        yesterdayLog.setWatchedSeconds(900);
        yesterdayLog.setEventAt(LocalDateTime.now().minusDays(1));

        when(videoLearningLogRepository.findByStudentId(1L)).thenReturn(List.of(todayLog, yesterdayLog));

        ApiResponse<Map<String, Object>> response = controller.getWeeklyOverview("Bearer user-1");

        assertThat(response.getData())
                .containsEntry("continuousStudyDays", 2)
                .containsKey("generatedAt");
        assertThat((Double) response.getData().get("weeklyStudyHours")).isGreaterThan(0.0);
        assertThat((Long) response.getData().get("studyDaysThisWeek")).isGreaterThanOrEqualTo(1L);
    }

    @Test
    void getReportCountsExamAttemptsAsCompletedTasks() {
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        CourseResourceRepository courseResourceRepository = mock(CourseResourceRepository.class);
        CourseVideoRepository courseVideoRepository = mock(CourseVideoRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        TaskSubmissionRepository taskSubmissionRepository = mock(TaskSubmissionRepository.class);
        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        VideoLearningLogRepository videoLearningLogRepository = mock(VideoLearningLogRepository.class);
        QaQuestionRepository qaQuestionRepository = mock(QaQuestionRepository.class);
        QaMessageRepository qaMessageRepository = mock(QaMessageRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        StudentController controller = new StudentController(
                classStudentRepository,
                teachingClassRepository,
                courseResourceRepository,
                courseVideoRepository,
                learningTaskRepository,
                taskSubmissionRepository,
                examAttemptRepository,
                gradeItemRepository,
                videoLearningLogRepository,
                qaQuestionRepository,
                qaMessageRepository,
                userRepository,
                studentProfileRepository
        );

        ClassStudent relation = new ClassStudent();
        relation.setClassId(10L);
        relation.setStudentId(1L);

        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(10L);
        teachingClass.setClassName("软件2301班");

        LearningTask examTask = new LearningTask();
        examTask.setId(99L);
        examTask.setClassId(10L);
        examTask.setTaskType("EXAM");

        ExamAttempt examAttempt = new ExamAttempt();
        examAttempt.setTaskId(99L);
        examAttempt.setStudentId(1L);
        examAttempt.setTotalScore(new BigDecimal("88"));
        examAttempt.setStatus("SUBMITTED");
        examAttempt.setSubmittedAt(LocalDateTime.now());

        GradeItem gradeItem = new GradeItem();
        gradeItem.setStudentId(1L);
        gradeItem.setTaskId(99L);
        gradeItem.setScore(new BigDecimal("88"));
        gradeItem.setTotalScore(new BigDecimal("100"));
        gradeItem.setWeight(BigDecimal.ONE);

        when(classStudentRepository.findByStudentIdAndDeletedFalse(1L)).thenReturn(List.of(relation));
        when(teachingClassRepository.findById(10L)).thenReturn(Optional.of(teachingClass));
        when(learningTaskRepository.findByClassIdInAndDeletedFalse(List.of(10L))).thenReturn(List.of(examTask));
        when(taskSubmissionRepository.findByStudentIdAndDeletedFalse(1L)).thenReturn(List.of());
        when(examAttemptRepository.findByStudentId(1L)).thenReturn(List.of(examAttempt));
        when(gradeItemRepository.findByStudentId(1L)).thenReturn(List.of(gradeItem));
        when(videoLearningLogRepository.findByStudentId(1L)).thenReturn(List.of());

        var book=mock(com.smartcourse.backend.service.GradebookService.class);
        when(book.studentSummary(10L,1L)).thenReturn(new com.smartcourse.backend.service.GradebookService.Summary(
                gradeItem.getScore(),null,BigDecimal.TEN,1));
        org.springframework.test.util.ReflectionTestUtils.setField(controller,"gradebook",book);
        ApiResponse<Map<String, Object>> response = controller.getReport("Bearer user-1");
        org.mockito.Mockito.verify(book).studentSummary(10L,1L);

        assertThat(response.getData())
                .containsEntry("totalTasks", 1)
                .containsEntry("completedTasks", 1)
                .containsEntry("gradedCount", 1L);
        assertThat(response.getData().get("averageScore")).isEqualTo(new BigDecimal("88.0"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void getCourseOutlineIncludesCatalogFieldsForLearningNavigation() {
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        CourseResourceRepository courseResourceRepository = mock(CourseResourceRepository.class);
        CourseVideoRepository courseVideoRepository = mock(CourseVideoRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        TaskSubmissionRepository taskSubmissionRepository = mock(TaskSubmissionRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        VideoLearningLogRepository videoLearningLogRepository = mock(VideoLearningLogRepository.class);
        QaQuestionRepository qaQuestionRepository = mock(QaQuestionRepository.class);
        QaMessageRepository qaMessageRepository = mock(QaMessageRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
        StudentController controller = new StudentController(
                classStudentRepository,
                teachingClassRepository,
                courseResourceRepository,
                courseVideoRepository,
                learningTaskRepository,
                taskSubmissionRepository,
                examAttemptRepository,
                gradeItemRepository,
                videoLearningLogRepository,
                qaQuestionRepository,
                qaMessageRepository,
                userRepository,
                studentProfileRepository
        );

        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(10L);
        teachingClass.setClassName("高等数学");
        teachingClass.setCourseInfoJson("{\"catalogNodes\":[{\"id\":7,\"title\":\"第一章 函数与极限\",\"published\":true}]}");

        CourseVideo video = new CourseVideo();
        video.setId(30L);
        video.setClassId(10L);
        video.setTitle("函数极限");
        video.setChapterTitle("第一章 函数与极限");
        video.setDurationSeconds(600);

        CourseResource resource = new CourseResource();
        resource.setId(40L);
        resource.setClassId(10L);
        resource.setResourceTitle("极限课件");
        resource.setResourceType("PPT");
        resource.setCatalogNodeId(7L);
        resource.setFileName("limit.pptx");
        resource.setFileSize(1024L);
        resource.setSortOrder(1);

        LearningTask task = new LearningTask();
        task.setId(50L);
        task.setClassId(10L);
        task.setTaskTitle("极限小测");
        task.setTaskType("EXAM");
        task.setCatalogNodeId(7L);

        when(teachingClassRepository.findById(10L)).thenReturn(Optional.of(teachingClass));
        when(courseVideoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(10L)).thenReturn(List.of(video));
        when(courseResourceRepository.findByClassIdAndDeletedFalse(10L)).thenReturn(List.of(resource));
        when(learningTaskRepository.findByClassIdAndDeletedFalse(10L)).thenReturn(List.of(task));
        when(videoLearningLogRepository.findByVideoIdAndStudentId(30L, 1L)).thenReturn(List.of());
        when(taskSubmissionRepository.findByTaskIdAndStudentId(50L, 1L)).thenReturn(Optional.empty());

        ApiResponse<Map<String, Object>> response = controller.getCourseOutline("Bearer user-1", 10L);

        List<Map<String, Object>> resources = (List<Map<String, Object>>) response.getData().get("resources");
        List<Map<String, Object>> tasks = (List<Map<String, Object>>) response.getData().get("tasks");
        assertThat(resources.get(0))
                .containsEntry("catalogNodeId", 7L)
                .containsEntry("chapterTitle", "第一章 函数与极限");
        assertThat(tasks.get(0)).containsEntry("catalogNodeId", 7L);
    }
}
