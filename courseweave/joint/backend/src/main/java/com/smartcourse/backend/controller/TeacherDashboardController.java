package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.ExamClock;
import org.springframework.transaction.annotation.Transactional;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "教师端-工作台")
@RestController
@RequestMapping("/api/teacher/dashboard")
public class TeacherDashboardController {
    @org.springframework.beans.factory.annotation.Autowired
    private com.smartcourse.backend.service.PythonCourseService course;

    public ApiResponse<Map<String,Object>> getOverview(String auth) { return getOverview(auth,null,null); }

    private final TeachingClassRepository teachingClassRepository;
    private final ClassStudentRepository classStudentRepository;
    private final LearningTaskRepository learningTaskRepository;
    private final TaskSubmissionRepository taskSubmissionRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final CourseResourceRepository courseResourceRepository;

    public TeacherDashboardController(
            TeachingClassRepository teachingClassRepository,
            ClassStudentRepository classStudentRepository,
            LearningTaskRepository learningTaskRepository,
            TaskSubmissionRepository taskSubmissionRepository,
            ExamAttemptRepository examAttemptRepository,
            CourseResourceRepository courseResourceRepository
    ) {
        this.teachingClassRepository = teachingClassRepository;
        this.classStudentRepository = classStudentRepository;
        this.learningTaskRepository = learningTaskRepository;
        this.taskSubmissionRepository = taskSubmissionRepository;
        this.examAttemptRepository = examAttemptRepository;
        this.courseResourceRepository = courseResourceRepository;
    }

    @Operation(summary = "获取工作台概览数据")
    @GetMapping("/overview")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> getOverview(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @org.springframework.web.bind.annotation.RequestParam(required=false) Long classId,
            @org.springframework.web.bind.annotation.RequestParam(required=false) String semester
    ) {
        Long teacherId = parseUserId(authorization);
        List<TeachingClass> classes = teachingClassRepository.findByTeacherIdAndDeletedFalse(teacherId).stream()
                .filter(tc -> !"IMPORTED".equals(tc.getClassType()) && (course == null || course.active(tc)))
                .filter(tc -> classId == null || tc.getId().equals(classId))
                .filter(tc -> semester == null || semester.isBlank() || semester.equals(tc.getSemester()))
                .toList();

        Set<Long> people = new HashSet<>();
        int weekly = 0, finished = 0, pending = 0, ready = 0;
        LocalDateTime now = ExamClock.now();
        LocalDateTime monday = now.toLocalDate().with(java.time.DayOfWeek.MONDAY).atStartOfDay();
        LocalDateTime nextMonday = monday.plusWeeks(1);
        List<Map<String,Object>> tasks = new ArrayList<>();
        for (TeachingClass tc : classes) {
            Set<Long> enrolled = classStudentRepository.findByClassIdAndDeletedFalse(tc.getId()).stream()
                    .filter(m -> "ACTIVE".equals(m.getStatus())).map(ClassStudent::getStudentId)
                    .filter(Objects::nonNull).collect(Collectors.toSet());
            people.addAll(enrolled);
            for (LearningTask task : learningTaskRepository.findByClassIdAndDeletedFalse(tc.getId())) {
                if ("DRAFT".equals(task.getStatus())) continue;
                Progress progress = progress(task, enrolled);
                String status = statusLabel(task, progress, enrolled.size(), now);
                if ("待批改".equals(status)) pending++;
                if ("待发布".equals(status)) ready++;
                LocalDateTime due = task.getDeadlineAt();
                if (due != null && !due.isBefore(monday) && due.isBefore(nextMonday)) {
                    weekly += enrolled.size();
                    finished += progress.submitted();
                }
                Map<String,Object> item = new LinkedHashMap<>();
                item.put("id",task.getId());
                item.put("className",tc.getClassName());
                item.put("semester",tc.getSemester());
                item.put("title",task.getTaskTitle());
                item.put("createdAt",task.getCreatedAt());
                item.put("status",status);
                item.put("deadline",due == null ? "无截止日期" : due.format(DateTimeFormatter.ofPattern("MM-dd HH:mm")));
                item.put("submitted",progress.submitted());
                item.put("total",enrolled.size());
                item.put("rate",enrolled.isEmpty() ? null : Math.round(100.0 * progress.submitted() / enrolled.size()));
                tasks.add(item);
            }
        }
        tasks.sort(Comparator.comparing((Map<String,Object> task) -> (LocalDateTime)task.get("createdAt"),
                Comparator.nullsLast(Comparator.reverseOrder())));
        var cards = List.of(
                Map.of("label","教学班","value",String.valueOf(classes.size()),"unit","个"),
                Map.of("label","学生总人数","value",String.valueOf(people.size()),"unit","人"),
                Map.of("label","待批改任务","value",String.valueOf(pending),"unit","项"),
                Map.of("label","本周到期任务提交率","value",weekly==0 ? "—" : String.valueOf(Math.round(finished*100.0/weekly)),
                        "unit",weekly==0 ? "" : "%","submitted",finished,"expected",weekly));
        return ApiResponse.success(Map.of("kpiCards",cards,"recentTasks",tasks,"todoCount",pending,"readyCount",ready));
    }

    private record Progress(int submitted, boolean needsReview, boolean inProgress) {}

    private static final Set<String> IGNORED_ATTEMPTS = Set.of("VOID", "REPLACED", "PRACTICE", "CANCELLED");

    private Progress progress(LearningTask task, Set<Long> enrolled) {
        Map<Long, Boolean> graded = new HashMap<>();
        boolean inProgress = false;
        if ("EXAM".equals(task.getTaskType())) {
            for (ExamAttempt a : examAttemptRepository.findByTaskIdOrderBySubmittedAtDesc(task.getId())) {
                if (!enrolled.contains(a.getStudentId()) || IGNORED_ATTEMPTS.contains(Objects.toString(a.getStatus(), ""))) continue;
                if (a.getSubmittedAt() == null || "IN_PROGRESS".equals(a.getStatus())) {
                    inProgress = true;
                    continue;
                }
                // Attempts are newest first. Count at most one answer per enrolled student.
                graded.putIfAbsent(a.getStudentId(), "GRADED".equals(a.getStatus()) && a.getTotalScore() != null);
            }
        } else {
            boolean automatic = isCompletionReviewTask(task);
            for (TaskSubmission s : taskSubmissionRepository.findByTaskIdAndDeletedFalse(task.getId())) {
                if (!enrolled.contains(s.getStudentId()) || s.getSubmitAt() == null
                        || "MISSING".equals(s.getStatus()) || "NOT_SUBMITTED".equals(s.getStatus())) continue;
                graded.put(s.getStudentId(), automatic || ("GRADED".equals(s.getStatus()) && s.getScore() != null));
            }
        }
        return new Progress(graded.size(), graded.containsValue(false), inProgress);
    }

    private String statusLabel(LearningTask task, Progress progress, int expected, LocalDateTime now) {
        if ("GRADED".equals(task.getStatus())) return "已完成";
        if (task.getStartAt() != null && now.isBefore(task.getStartAt())) return "待进行";
        if (progress.needsReview()) return "待批改";
        boolean closed = task.getDeadlineAt() != null && !now.isBefore(task.getDeadlineAt());
        if (progress.inProgress()) return closed ? "待结算" : "进行中";
        if (progress.submitted() > 0 && (closed || progress.submitted() == expected)) return "待发布";
        return closed ? "已截止" : "进行中";
    }

    private boolean isCompletionReviewTask(LearningTask task) {
        String type = task.getTaskType();
        return "CHECKIN".equals(type) || "READING".equals(type) || "VIDEO".equals(type);
    }

    private Long parseUserId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer user-")) {
            throw new com.smartcourse.backend.common.BusinessException(401, "未登录或登录已过期");
        }
        return Long.valueOf(authorization.substring("Bearer user-".length()));
    }
}
