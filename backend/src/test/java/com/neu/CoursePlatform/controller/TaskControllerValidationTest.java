package com.neu.CoursePlatform.controller;

import com.neu.CoursePlatform.common.Auth;
import com.neu.CoursePlatform.common.Result;
import com.neu.CoursePlatform.entity.LearningTask;
import com.neu.CoursePlatform.service.FileStorageService;
import com.neu.CoursePlatform.service.LearningTaskService;
import com.neu.CoursePlatform.service.StudentService;
import com.neu.CoursePlatform.service.TaskAssignmentService;
import com.neu.CoursePlatform.service.TaskSubmissionService;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskControllerValidationTest {
    @Mock LearningTaskService taskService;
    @Mock FileStorageService fileStorageService;
    @Mock TaskSubmissionService submissionService;
    @Mock StudentService studentService;
    @Mock TaskAssignmentService assignmentService;
    @Mock Auth auth;
    @Mock HttpSession session;

    private TaskController controller;

    @BeforeEach
    void setUp() {
        controller = new TaskController(taskService, fileStorageService, submissionService,
                studentService, assignmentService, auth);
    }

    @Test
    void blankDescriptionAndZeroScoreAreRejectedWithoutSaving() {
        when(auth.canModifyCourse(session, "1")).thenReturn(true);

        Result<String> result = add("task", "homework", "   ", "online", 0, 1);

        assertEquals(500, result.getCode());
        verify(taskService, never()).save(any());
    }

    @Test
    void invalidMaxAttemptsIsRejectedWithoutSaving() {
        when(auth.canModifyCourse(session, "1")).thenReturn(true);

        Result<String> result = add("task", "homework", "description", "online", 10, 0);

        assertEquals(500, result.getCode());
        verify(taskService, never()).save(any());
    }

    @Test
    void failedSaveDoesNotReturnSuccessOrTaskNumber() {
        when(auth.canModifyCourse(session, "1")).thenReturn(true);
        when(taskService.save(any())).thenReturn(false);

        Result<String> result = add("task", "homework", "description", "online", 10, 1);

        assertEquals(500, result.getCode());
        assertNull(result.getData());
    }

    @Test
    void successfulSaveReturnsGeneratedTaskNumberExactlyOnce() {
        when(auth.canModifyCourse(session, "1")).thenReturn(true);
        when(taskService.save(any())).thenAnswer(invocation -> {
            LearningTask task = invocation.getArgument(0);
            task.setTaskNo("T-001");
            return true;
        });

        Result<String> result = add(" task ", " homework ", " description ", " online ", 10, 20);

        assertEquals(200, result.getCode());
        assertEquals("T-001", result.getData());
        verify(taskService).save(any());
    }

    private Result<String> add(String taskName, String taskType, String description,
                               String submitMethod, int score, int maxAttempts) {
        return controller.add("1", taskName, null, null, taskType, description,
                null, submitMethod, score, null, "published", 0, maxAttempts,
                null, null, session);
    }
}
