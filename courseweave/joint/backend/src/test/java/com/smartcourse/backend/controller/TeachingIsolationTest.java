package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.config.UploadAccessInterceptor;
import com.smartcourse.backend.dto.ApiRequests.GradeSubmissionRequest;
import com.smartcourse.backend.dto.ApiRequests.SubmitTaskRequest;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TeachingIsolationTest {
    final TeachingClassRepository classes = mock(TeachingClassRepository.class);
    final ClassStudentRepository members = mock(ClassStudentRepository.class);
    final LearningTaskRepository tasks = mock(LearningTaskRepository.class);
    final TaskSubmissionRepository submissions = mock(TaskSubmissionRepository.class);
    final ExamAttemptRepository attempts = mock(ExamAttemptRepository.class);
    final ExamPaperRepository papers = mock(ExamPaperRepository.class);
    final ExamPaperQuestionRepository items = mock(ExamPaperQuestionRepository.class);
    final QuestionRepository questions = mock(QuestionRepository.class);
    final GradeItemRepository grades = mock(GradeItemRepository.class);
    final PythonCourseService course = mock(PythonCourseService.class);
    final ClassAccess access = new ClassAccess(classes, members, course);
    final TeachingScope scope = new TeachingScope(access, course, tasks, papers, mock(CourseResourceRepository.class));
    final TaskController controller = new TaskController(tasks, submissions, grades, members, attempts, papers,
            items, questions, classes, mock(AiHomeworkGradingService.class));
    final LearningTask task = new LearningTask();

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(controller, "access", access);
        ReflectionTestUtils.setField(controller, "scope", scope);
        ReflectionTestUtils.setField(controller, "course", course);
        TeachingClass tc = new TeachingClass();
        tc.setId(23L);
        tc.setTeacherId(11L);
        tc.setCourseId(48L);
        tc.setStatus("OPEN");
        when(course.active(tc)).thenReturn(true);
        when(course.courseId()).thenReturn(48L);
        when(classes.findById(23L)).thenReturn(Optional.of(tc));
        ClassStudent member = new ClassStudent();
        member.setClassId(23L);
        member.setStudentId(33L);
        member.setStatus("ACTIVE");
        when(members.findByClassIdAndStudentIdAndDeletedFalse(23L, 33L)).thenReturn(Optional.of(member));
        task.setId(78L);
        task.setClassId(23L);
        task.setTaskType("HOMEWORK");
        task.setTotalScore(BigDecimal.valueOf(100));
        task.setStatus("PUBLISHED");
        when(tasks.findById(78L)).thenReturn(Optional.of(task));
        when(tasks.findByClassIdInAndDeletedFalse(List.of(23L))).thenReturn(List.of(task));
    }

    void as(Long id, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(id, null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void disallowsAnotherTeacherAndUnenrolledStudent() {
        as(12L, "TEACHER");
        assertThatThrownBy(() -> controller.publishTaskGrades(78L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.getTask(78L)).isInstanceOf(BusinessException.class);
        as(34L, "STUDENT");
        assertThatThrownBy(() -> controller.listSubmissions(78L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.listExamAttempts(78L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.getTask(78L)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(grades, submissions, attempts);
        verify(tasks, never()).save(any());
    }

    @Test
    void studentCanReadOnlyTheirOwnWorkAndNoReadPersistsChanges() {
        as(33L, "STUDENT");
        TaskSubmission mine = new TaskSubmission();
        mine.setStudentId(33L);
        when(submissions.findByTaskIdAndStudentId(78L, 33L)).thenReturn(Optional.of(mine));
        assertThat(controller.getTask(78L).getData()).isSameAs(task);
        assertThat(controller.listSubmissions(78L).getData()).extracting(TaskSubmission::getStudentId).containsExactly(33L);
        controller.listExamAttempts(78L);
        verify(attempts).findByTaskIdAndStudentId(78L, 33L);
        verify(attempts, never()).findByTaskIdOrderBySubmittedAtDesc(any());
        verify(submissions, never()).findByTaskIdAndDeletedFalse(any());
        assertThatThrownBy(() -> controller.submitTask(78L, new SubmitTaskRequest(34L, "text", null, null)))
                .isInstanceOf(BusinessException.class);
        task.setStatus("DRAFT");
        assertThat(controller.listTasks("", 23L, null, null, null, 1, 20).getData().getRecords()).isEmpty();
        assertThatThrownBy(() -> controller.getTask(78L)).isInstanceOf(BusinessException.class);
        assertThat(task.getStatus()).isEqualTo("DRAFT");
        verify(tasks, never()).save(any());
        verify(submissions, never()).save(any());
        verifyNoInteractions(grades);
    }

    @Test
    void reviewerMustOwnClassAndSubmittedReviewerIdIsIgnored() {
        TaskSubmission submission = new TaskSubmission();
        submission.setTaskId(78L);
        submission.setStudentId(33L);
        when(submissions.findById(61L)).thenReturn(Optional.of(submission));
        when(submissions.save(submission)).thenReturn(submission);
        var grade = new GradeSubmissionRequest(BigDecimal.TEN, "已复核", 999L);
        as(12L, "TEACHER");
        assertThatThrownBy(() -> controller.gradeSubmission(61L, grade)).isInstanceOf(BusinessException.class);
        as(33L, "STUDENT");
        assertThatThrownBy(() -> controller.gradeSubmission(61L, grade)).isInstanceOf(BusinessException.class);
        verify(submissions, never()).save(any());
        as(11L, "TEACHER");
        assertThat(controller.gradeSubmission(61L, grade).getData().getGradedBy()).isEqualTo(11L);
    }

    @Test
    void examMustMatchTaskAndSolutionsAreWithheldWhileOpen() {
        as(33L, "STUDENT");
        task.setTaskType("EXAM");
        assertThatThrownBy(() -> controller.getTaskExamPaper(78L)).isInstanceOf(BusinessException.class);
        task.setPaperId(17L);
        assertThatThrownBy(() -> scope.submitting(task, 33L, 18L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> scope.submitting(task, 33L, null)).isInstanceOf(BusinessException.class);
        ExamPaper paper = new ExamPaper();
        paper.setId(17L);
        when(papers.findById(17L)).thenReturn(Optional.of(paper));
        ExamPaperQuestion item = new ExamPaperQuestion();
        item.setQuestionId(92L);
        item.setQuestionScore(BigDecimal.TEN);
        when(items.findByPaperIdOrderBySortOrderAsc(17L)).thenReturn(List.of(item));
        Question question = new Question();
        question.setId(92L);
        question.setAnswerJson("secret-answer");
        question.setAnalysis("secret-reason");
        when(questions.findById(92L)).thenReturn(Optional.of(question));
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "publications", mock(com.smartcourse.backend.service.ExamPublicationService.class));
        assertThat(controller.getTaskExamPaper(78L).getData().toString())
                .contains("classId=23").doesNotContain("answerJson", "analysis", "secret-answer", "secret-reason");
        as(11L, "TEACHER");
        assertThat(controller.getTaskExamPaper(78L).getData().toString()).contains("secret-answer", "secret-reason");
    }

    @Test
    void pendingImagesArePrivateAndAttachmentsFollowTheSubmission() {
        UserRepository users = mock(UserRepository.class);
        var media = new UploadAccessInterceptor(access, scope, submissions, mock(CourseResourceRepository.class),
                mock(CourseVideoRepository.class), users, course);
        String path = "/uploads/users/33/2026/08/aa1234.jpg";
        var request = new MockHttpServletRequest("GET", path);
        var response = new MockHttpServletResponse();
        as(33L, "STUDENT");
        assertThat(media.preHandle(request, response, this)).isTrue();
        as(34L, "STUDENT");
        assertThatThrownBy(() -> media.preHandle(request, response, this)).isInstanceOf(BusinessException.class);
        when(users.existsByAvatarUrlAndDeletedFalse(path)).thenReturn(true);
        assertThat(media.preHandle(request, response, this)).isTrue();

        TaskSubmission submission = new TaskSubmission();
        submission.setTaskId(78L);
        submission.setStudentId(33L);
        when(submissions.findBySubmitFileUrl(path)).thenReturn(List.of(submission));
        assertThatThrownBy(() -> media.preHandle(request, response, this)).isInstanceOf(BusinessException.class);
        as(12L, "TEACHER");
        assertThatThrownBy(() -> media.preHandle(request, response, this)).isInstanceOf(BusinessException.class);
        as(11L, "TEACHER");
        assertThat(media.preHandle(request, response, this)).isTrue();
    }

    @Test
    void noTeacherMayAssignAnotherTeachersPrivatePaper() {
        as(11L, "TEACHER");
        ExamPaper paper = new ExamPaper();
        paper.setCourseId(48L);
        paper.setCreatedBy(12L);
        when(papers.findById(17L)).thenReturn(Optional.of(paper));
        assertThatThrownBy(() -> scope.validateLinks("EXAM", 17L, null, null)).isInstanceOf(BusinessException.class);
        paper.setCreatedBy(11L);
        assertThatCode(() -> scope.validateLinks("EXAM", 17L, null, null)).doesNotThrowAnyException();
    }
}
