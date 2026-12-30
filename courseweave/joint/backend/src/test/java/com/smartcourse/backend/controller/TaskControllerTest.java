package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.ExamPaperQuestionRepository;
import com.smartcourse.backend.repository.ExamPaperRepository;
import com.smartcourse.backend.repository.GradeItemRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import com.smartcourse.backend.repository.TaskSubmissionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.service.AiHomeworkGradingService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class TaskControllerTest {

    @Test
    void listTasksOnlyReturnsTasksFromCurrentTeacherClasses() {
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        TaskSubmissionRepository taskSubmissionRepository = mock(TaskSubmissionRepository.class);
        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        ExamPaperRepository examPaperRepository = mock(ExamPaperRepository.class);
        ExamPaperQuestionRepository examPaperQuestionRepository = mock(ExamPaperQuestionRepository.class);
        QuestionRepository questionRepository = mock(QuestionRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        AiHomeworkGradingService aiHomeworkGradingService = mock(AiHomeworkGradingService.class);
        TaskController controller = new TaskController(
                learningTaskRepository,
                taskSubmissionRepository,
                gradeItemRepository,
                classStudentRepository,
                examAttemptRepository,
                examPaperRepository,
                examPaperQuestionRepository,
                questionRepository,
                teachingClassRepository,
                aiHomeworkGradingService
        );

        TeachingClass teacherClass = new TeachingClass();
        teacherClass.setId(10L);
        teacherClass.setTeacherId(2L);

        LearningTask ownTask = task(1L, 10L, 2L, "当前老师任务");
        LearningTask otherTeacherTask = task(2L, 20L, 3L, "其他老师任务");

        when(teachingClassRepository.findByTeacherIdAndDeletedFalse(2L)).thenReturn(List.of(teacherClass));
        ControllerSecurityFixtures.tasks(controller, learningTaskRepository, 2L, 8L);
        when(learningTaskRepository.findByClassIdInAndDeletedFalse(List.of(10L))).thenReturn(List.of(ownTask, otherTeacherTask));

        ApiResponse<PageResult<LearningTask>> response = controller.listTasks(
                "Bearer user-2",
                null,
                null,
                null,
                null,
                1,
                10
        );

        assertThat(response.getData().getRecords())
                .extracting(LearningTask::getId)
                .containsExactly(1L);
    }

    private LearningTask task(Long id, Long classId, Long creatorId, String title) {
        LearningTask task = new LearningTask();
        task.setId(id);
        task.setClassId(classId);
        task.setCreatorId(creatorId);
        task.setTaskTitle(title);
        task.setTaskType("HOMEWORK");
        task.setSubmitMethod("TEXT");
        task.setTotalScore(BigDecimal.TEN);
        task.setAllowLateSubmit(false);
        task.setStatus("PUBLISHED");
        task.setDeadlineAt(LocalDateTime.now().plusDays(1));
        return task;
    }
}
