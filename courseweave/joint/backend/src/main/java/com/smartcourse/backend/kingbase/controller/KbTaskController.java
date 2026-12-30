package com.smartcourse.backend.kingbase.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.service.ClassAccess;
import com.smartcourse.backend.service.GradePublicationService;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.CreateTaskRequest;
import com.smartcourse.backend.dto.ApiRequests.SubmitTaskRequest;
import com.smartcourse.backend.dto.ApiRequests.GradeSubmissionRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateTaskRequest;
import com.smartcourse.backend.kingbase.entity.KbLearningTask;
import com.smartcourse.backend.kingbase.entity.KbTaskSubmission;
import com.smartcourse.backend.kingbase.repository.KbLearningTaskRepository;
import com.smartcourse.backend.kingbase.repository.KbTaskSubmissionRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "金仓-学习任务管理")
@org.springframework.context.annotation.Profile("kingbase & !test")
@RestController
@RequestMapping("/api/kb")
public class KbTaskController {

    private final ClassAccess access;
    private final KbLearningTaskRepository taskRepository;
    private final KbTaskSubmissionRepository submissionRepository;

    public KbTaskController(KbLearningTaskRepository taskRepository,
                            KbTaskSubmissionRepository submissionRepository, ClassAccess access) {
        this.access = access;
        this.taskRepository = taskRepository;
        this.submissionRepository = submissionRepository;
    }

    @Operation(summary = "创建任务")
    @PostMapping("/tasks")
    public ApiResponse<KbLearningTask> createTask(@RequestBody CreateTaskRequest request) {
        KbLearningTask task = new KbLearningTask();
        task.setClassId(request.classId());
        access.manage(request.classId());
        task.setCreatorId(access.teacherId());
        task.setTaskTitle(request.taskTitle());
        task.setTaskType(request.taskType());
        task.setDescription(request.description());
        task.setStartAt(request.startAt());
        task.setDeadlineAt(request.deadlineAt());
        task.setSubmitMethod(request.submitMethod());
        task.setTotalScore(request.totalScore());
        task.setAllowLateSubmit(Boolean.TRUE.equals(request.allowLateSubmit()));
        task.setStatus(request.status());
        return ApiResponse.success(taskRepository.save(task));
    }

    private KbLearningTask authorized(Long taskId, boolean manage) {
        var task = taskRepository.findById(taskId).filter(t -> !Boolean.TRUE.equals(t.getDeleted()))
                .orElseThrow(ClassAccess::denied);
        var group = manage ? access.manage(task.getClassId()) : access.read(task.getClassId());
        if (!group.getTeacherId().equals(task.getCreatorId()) ||
                (!access.isTeacher() && "DRAFT".equals(task.getStatus()))) throw ClassAccess.denied();
        return task;
    }

    @Operation(summary = "查询任务列表")
    @GetMapping("/tasks")
    public ApiResponse<List<KbLearningTask>> listTasks(
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) String taskType,
            @RequestParam(required = false) String status) {
        List<KbLearningTask> tasks;
        if (classId != null) {
            tasks = taskRepository.findByClassIdAndDeletedFalse(classId);
        } else {
            tasks = taskRepository.findAll().stream()
                    .filter(t -> !Boolean.TRUE.equals(t.getDeleted()))
                    .toList();
        }
        if (taskType != null && !taskType.isBlank()) {
            tasks = tasks.stream()
                    .filter(t -> taskType.equals(t.getTaskType()))
                    .toList();
        }
        if (status != null && !status.isBlank()) {
            tasks = tasks.stream()
                    .filter(t -> status.equals(t.getStatus()))
                    .toList();
        }
        var allowed = access.classIds();
        return ApiResponse.success(tasks.stream().filter(t -> allowed.contains(t.getClassId()))
                .filter(t -> access.isTeacher() ? access.teacherId().equals(t.getCreatorId())
                        : !"DRAFT".equals(t.getStatus()) && access.read(t.getClassId()).getTeacherId().equals(t.getCreatorId()))
                .toList());
    }

    @Operation(summary = "获取任务详情")
    @GetMapping("/tasks/{taskId}")
    public ApiResponse<KbLearningTask> getTask(@PathVariable Long taskId) {
        KbLearningTask task = authorized(taskId, false);
        return ApiResponse.success(task);
    }

    @Operation(summary = "更新任务")
    @PutMapping("/tasks/{taskId}")
    public ApiResponse<KbLearningTask> updateTask(@PathVariable Long taskId,
                                                   @RequestBody UpdateTaskRequest request) {
        KbLearningTask task = authorized(taskId, true);
        if (request.taskTitle() != null) task.setTaskTitle(request.taskTitle());
        if (request.taskType() != null) task.setTaskType(request.taskType());
        if (request.description() != null) task.setDescription(request.description());
        if (request.startAt() != null) task.setStartAt(request.startAt());
        if (request.deadlineAt() != null) task.setDeadlineAt(request.deadlineAt());
        if (request.submitMethod() != null) task.setSubmitMethod(request.submitMethod());
        if (request.totalScore() != null) task.setTotalScore(request.totalScore());
        if (request.allowLateSubmit() != null) task.setAllowLateSubmit(request.allowLateSubmit());
        if (request.status() != null) task.setStatus(request.status());
        return ApiResponse.success(taskRepository.save(task));
    }

    @Operation(summary = "删除任务（软删除）")
    @DeleteMapping("/tasks/{taskId}")
    public ApiResponse<Void> deleteTask(@PathVariable Long taskId) {
        KbLearningTask task = authorized(taskId, true);
        task.setDeleted(true);
        taskRepository.save(task);
        return ApiResponse.success();
    }

    @Operation(summary = "提交任务")
    @PostMapping("/tasks/{taskId}/submissions")
    public ApiResponse<KbTaskSubmission> submitTask(@PathVariable Long taskId,
                                                     @RequestBody SubmitTaskRequest request) {
        KbLearningTask task = authorized(taskId, false);
        var now = LocalDateTime.now();
        if (!"PUBLISHED".equals(task.getStatus()) || task.getStartAt()!=null && now.isBefore(task.getStartAt())
                || task.getDeadlineAt()!=null && now.isAfter(task.getDeadlineAt()) && !Boolean.TRUE.equals(task.getAllowLateSubmit()))
            throw new BusinessException(409, "当前任务不允许提交");
        KbTaskSubmission submission = new KbTaskSubmission();
        submission.setTaskId(taskId);
        submission.setStudentId(access.self(request.studentId()));
        if (request.submitFileUrl()!=null && !request.submitFileUrl().isBlank() &&
                !request.submitFileUrl().matches("/uploads/users/"+submission.getStudentId()+"/[0-9]{4}/[0-9]{2}/[a-f0-9]{32}([.][a-zA-Z0-9]+)?"))
            throw new BusinessException(400, "请重新上传本人附件");
        submission.setSubmitText(request.submitText());
        submission.setSubmitFileUrl(request.submitFileUrl());
        submission.setSubmitFileName(request.submitFileName());
        submission.setSubmitAt(LocalDateTime.now());
        boolean isLate = task.getDeadlineAt() != null && LocalDateTime.now().isAfter(task.getDeadlineAt());
        submission.setStatus(isLate ? "LATE" : "SUBMITTED");
        return ApiResponse.success(submissionRepository.save(submission));
    }

    @Operation(summary = "查询任务的提交列表")
    @GetMapping("/tasks/{taskId}/submissions")
    public ApiResponse<List<KbTaskSubmission>> listSubmissions(@PathVariable Long taskId) {
        authorized(taskId, true);
        return ApiResponse.success(submissionRepository.findByTaskIdAndDeletedFalse(taskId));
    }

    @Operation(summary = "批改提交")
    @PutMapping("/submissions/{submissionId}/grade")
    public ApiResponse<KbTaskSubmission> gradeSubmission(@PathVariable Long submissionId,
                                                          @RequestBody GradeSubmissionRequest request) {
        KbTaskSubmission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new BusinessException(4003, "提交记录不存在"));
        if (Boolean.TRUE.equals(submission.getDeleted())) throw ClassAccess.denied();
        var task = authorized(submission.getTaskId(), true);
        access.studentIn(task.getClassId(), submission.getStudentId());
        if ("GRADED".equals(task.getStatus())) throw new BusinessException(409,"成绩已发布");
        GradePublicationService.validateMark(request.score(),task.getTotalScore());
        submission.setScore(request.score());
        submission.setTeacherComment(request.teacherComment());
        submission.setGradedBy(access.teacherId());
        submission.setGradedAt(LocalDateTime.now());
        submission.setStatus("GRADED");
        return ApiResponse.success(submissionRepository.save(submission));
    }
}
