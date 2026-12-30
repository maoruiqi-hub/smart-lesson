package com.smartcourse.backend.controller;

import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.ExamClock;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.*;

class TeacherDashboardControllerTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 30, 12, 0);
    private static final LocalDateTime MONDAY = NOW.toLocalDate().with(DayOfWeek.MONDAY).atStartOfDay();
    private final TeachingClassRepository classes = mock(TeachingClassRepository.class);
    private final ClassStudentRepository members = mock(ClassStudentRepository.class);
    private final LearningTaskRepository tasks = mock(LearningTaskRepository.class);
    private final TaskSubmissionRepository work = mock(TaskSubmissionRepository.class);
    private final ExamAttemptRepository exams = mock(ExamAttemptRepository.class);
    private final TeacherDashboardController controller = new TeacherDashboardController(
            classes, members, tasks, work, exams, mock(CourseResourceRepository.class));

    @BeforeEach
    void roster() {
        when(classes.findByTeacherIdAndDeletedFalse(7L)).thenReturn(List.of(group(1), group(2)));
        when(members.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of(
                member(1, 11, "ACTIVE"), member(1, 12, "ACTIVE"), member(1, 13, "ACTIVE"),
                member(1, 14, "INACTIVE"), member(1, 15, "PENDING")));
        when(members.findByClassIdAndDeletedFalse(2L)).thenReturn(List.of(
                member(2, 11, "ACTIVE"), member(2, 16, "ACTIVE")));
    }

    @Test
    void countsValidSubmissionsForTasksDueThisWeekAndUsesTheSameStatusesForRowsAndCards() {
        var tuesday = MONDAY.plusDays(1);
        when(tasks.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of(
                task(1, "HOMEWORK", "GRADED", MONDAY),
                task(2, "HOMEWORK", "PUBLISHED", tuesday),
                task(3, "EXAM", "PUBLISHED", tuesday),
                task(4, "EXAM", "PUBLISHED", tuesday),
                task(5, "HOMEWORK", "DRAFT", tuesday),
                task(6, "HOMEWORK", "PUBLISHED", MONDAY.plusWeeks(1)),
                task(7, "HOMEWORK", "GRADED", MONDAY.minusSeconds(1)),
                task(8, "EXAM", "PUBLISHED", MONDAY.minusSeconds(1))));
        when(work.findByTaskIdAndDeletedFalse(1L)).thenReturn(List.of(submission(1, 11, "GRADED")));
        when(work.findByTaskIdAndDeletedFalse(2L)).thenReturn(List.of(
                submission(2, 11, "SUBMITTED"), submission(2, 12, "SUBMITTED"),
                submission(2, 13, "NOT_SUBMITTED"), submission(2, 14, "SUBMITTED")));
        when(exams.findByTaskIdOrderBySubmittedAtDesc(3L)).thenReturn(List.of(
                attempt(3, 11, "VOID"), attempt(3, 12, "REPLACED")));
        when(exams.findByTaskIdOrderBySubmittedAtDesc(8L)).thenReturn(List.of(attempt(8, 13, "IN_PROGRESS")));
        when(exams.findByTaskIdOrderBySubmittedAtDesc(4L)).thenReturn(List.of(
                attempt(4, 11, "GRADED"), attempt(4, 12, "PRACTICE"), attempt(4, 13, "CANCELLED")));

        var data = overview(1L);
        var cards = rows(data, "kpiCards");
        assertThat(cards).extracting(c -> c.get("value")).containsExactly("1", "3", "1", "33");
        assertThat(cards.get(3)).containsEntry("submitted", 4).containsEntry("expected", 12);
        var list = rows(data, "recentTasks");
        assertThat(list).hasSize(7).allSatisfy(row -> assertThat(row).containsEntry("total", 3));
        assertThat(list).extracting(t -> t.get("id"), t -> t.get("status"), t -> t.get("submitted"))
                .containsExactlyInAnyOrder(
                        tuple(1L, "已完成", 1), tuple(2L, "待批改", 2), tuple(3L, "已截止", 0),
                        tuple(4L, "待发布", 1), tuple(6L, "进行中", 0), tuple(7L, "已完成", 0),
                        tuple(8L, "待结算", 0));
        assertThat(data).containsEntry("todoCount", 1).containsEntry("readyCount", 1);
    }

    @Test
    void deduplicatesAcrossClassesAndDoesNotShowZeroPercentForAnEmptyWeek() {
        var cards = rows(overview(null), "kpiCards");
        assertThat(cards).extracting(c -> c.get("value")).containsExactly("2", "4", "0", "—");
        assertThat(cards.get(3)).containsEntry("submitted", 0).containsEntry("expected", 0);
    }

    private Map<String, Object> overview(Long classId) {
        try (var clock = mockStatic(ExamClock.class)) {
            clock.when(ExamClock::now).thenReturn(NOW);
            return controller.getOverview("Bearer user-7", classId, "2026-1").getData();
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rows(Map<String, Object> data, String key) {
        return (List<Map<String, Object>>) data.get(key);
    }

    private static TeachingClass group(long id) {
        var group = new TeachingClass();
        group.setId(id);
        group.setTeacherId(7L);
        group.setCourseId(1L);
        group.setClassType("COURSE");
        group.setClassName("Python " + id);
        group.setSemester("2026-1");
        return group;
    }

    private static ClassStudent member(long group, long id, String status) {
        var member = new ClassStudent();
        member.setClassId(group);
        member.setStudentId(id);
        member.setStatus(status);
        return member;
    }

    private static LearningTask task(long id, String type, String status, LocalDateTime due) {
        var task = new LearningTask();
        task.setId(id);
        task.setClassId(1L);
        task.setTaskType(type);
        task.setTaskTitle("Task " + id);
        task.setStatus(status);
        task.setTotalScore(BigDecimal.valueOf(100));
        task.setDeadlineAt(due);
        if ("EXAM".equals(type)) task.setPaperId(id);
        return task;
    }

    private static TaskSubmission submission(long task, long student, String status) {
        var submission = new TaskSubmission();
        submission.setTaskId(task);
        submission.setStudentId(student);
        submission.setStatus(status);
        submission.setSubmitAt(MONDAY.minusHours(1));
        if ("GRADED".equals(status)) submission.setScore(BigDecimal.TEN);
        return submission;
    }

    private static ExamAttempt attempt(long task, long student, String status) {
        var attempt = new ExamAttempt();
        attempt.setTaskId(task);
        attempt.setPaperId(task);
        attempt.setStudentId(student);
        attempt.setStatus(status);
        attempt.setSubmittedAt(MONDAY);
        if ("GRADED".equals(status)) attempt.setTotalScore(BigDecimal.TEN);
        return attempt;
    }
}
