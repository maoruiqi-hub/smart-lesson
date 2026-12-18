package com.neu.CoursePlatform.controller;

import com.neu.CoursePlatform.common.Auth;
import com.neu.CoursePlatform.common.QuestionVersionConflictException;
import com.neu.CoursePlatform.common.Result;
import com.neu.CoursePlatform.entity.LearningTask;
import com.neu.CoursePlatform.entity.TaskSubmission;
import com.neu.CoursePlatform.service.FileStorageService;
import com.neu.CoursePlatform.service.LearningTaskService;
import com.neu.CoursePlatform.service.TaskAssignmentService;
import com.neu.CoursePlatform.service.TaskSubmissionService;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaskSubmissionControllerConflictTest {

    @Test
    void gradeDetailMapsQuestionVersionConflictToClientHandledResponse() {
        TaskSubmissionService submissions = mock(TaskSubmissionService.class);
        LearningTaskService tasks = mock(LearningTaskService.class);
        Auth auth = mock(Auth.class);
        HttpSession session = mock(HttpSession.class);
        TaskSubmission submission = new TaskSubmission();
        submission.setSubmissionId("1048");
        submission.setTaskNo("1002");
        LearningTask task = new LearningTask();
        task.setTaskNo("1002");
        task.setCourseCode("1");

        when(submissions.getById("1048")).thenReturn(submission);
        when(tasks.getById("1002")).thenReturn(task);
        when(auth.canModifyCourse(session, "1")).thenReturn(true);
        when(submissions.buildGradeDetail("1048"))
                .thenThrow(new QuestionVersionConflictException("1002", "1048", "1081"));

        TaskSubmissionController controller = new TaskSubmissionController(
                submissions, tasks, mock(TaskAssignmentService.class), mock(FileStorageService.class), auth, null);

        Result<Map<String, Object>> result = controller.gradeDetail("1048", session);

        assertEquals(409, result.getCode());
        assertEquals("答案包含不属于当前测验的题目：1081", result.getMsg());
    }
}
