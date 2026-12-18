package com.neu.CoursePlatform.controller;

import com.neu.CoursePlatform.common.Auth;
import com.neu.CoursePlatform.common.Result;
import com.neu.CoursePlatform.entity.LearningTask;
import com.neu.CoursePlatform.entity.Student;
import com.neu.CoursePlatform.entity.TaskAssignment;
import com.neu.CoursePlatform.entity.TaskSubmission;
import com.neu.CoursePlatform.service.FileStorageService;
import com.neu.CoursePlatform.service.LearningTaskService;
import com.neu.CoursePlatform.service.TaskAssignmentService;
import com.neu.CoursePlatform.service.TaskSubmissionService;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskSubmissionEmptyQuizTest {

    @Test
    void directEmptyQuizRequestFailsBeforeSubmissionAndAssignmentWrites() {
        TaskSubmissionService submissions = mock(TaskSubmissionService.class);
        LearningTaskService tasks = mock(LearningTaskService.class);
        TaskAssignmentService assignments = mock(TaskAssignmentService.class);
        HttpSession session = mock(HttpSession.class);
        Student student = new Student();
        student.setStudentNo("student-1");
        LearningTask task = new LearningTask();
        task.setTaskNo("task-1");
        task.setTaskType(LearningTaskService.ONLINE_QUIZ_TYPE);

        when(session.getAttribute("student")).thenReturn(student);
        when(tasks.getById("task-1")).thenReturn(task);
        when(assignments.getActiveAssignment("task-1", "student-1")).thenReturn(new TaskAssignment());
        doThrow(new IllegalArgumentException("请至少完成一道题后再提交"))
                .when(submissions).validateSubmissionContent("task-1", "[{\"no\":\"q1\",\"response\":\"\"}]");

        TaskSubmissionController controller = new TaskSubmissionController(
                submissions, tasks, assignments, mock(FileStorageService.class), mock(Auth.class), null);

        Result<String> result = controller.submit(
                "task-1", null, "[{\"no\":\"q1\",\"response\":\"\"}]", null, session);

        assertEquals(500, result.getCode());
        assertEquals("请至少完成一道题后再提交", result.getMsg());
        verify(submissions, never()).submitWithGrading(org.mockito.ArgumentMatchers.any(TaskSubmission.class));
        verify(assignments, never()).markSubmitted("task-1", "student-1");
    }
}
