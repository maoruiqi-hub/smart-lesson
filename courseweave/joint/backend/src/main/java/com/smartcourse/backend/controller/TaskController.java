package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.service.GradePublicationService;
import com.smartcourse.backend.service.ExamClock;
import com.smartcourse.backend.repository.GradeCorrectionRepository;
import com.smartcourse.backend.entity.GradeCorrection;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.dto.ApiRequests.CreateTaskRequest;
import com.smartcourse.backend.dto.ApiRequests.GradeSubmissionRequest;
import com.smartcourse.backend.dto.ApiRequests.SubmitTaskRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateTaskRequest;
import com.smartcourse.backend.entity.ExamAttempt;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.TaskSubmission;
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
import com.smartcourse.backend.service.ClassAccess;
import com.smartcourse.backend.service.KnowledgeBindingService;
import com.smartcourse.backend.service.PaperKnowledgeService;
import com.smartcourse.backend.service.PythonCourseService;
import com.smartcourse.backend.service.TeachingScope;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class TaskController {
    @org.springframework.beans.factory.annotation.Autowired
    private com.smartcourse.backend.service.VideoStudyService videoStudy;
    @Autowired private ClassAccess access;
    @Autowired private GradePublicationService gradePublication;
    @Autowired private GradeCorrectionRepository corrections;
    @Autowired private com.smartcourse.backend.service.ExamPublicationService publications;
    @Autowired private com.smartcourse.backend.service.ExamSessionService examSessions;
    @Autowired private KnowledgeBindingService bindings;
    @Autowired private PaperKnowledgeService paperKnowledge;
    @Autowired private TeachingScope scope;
    @Autowired private PythonCourseService course;

    private final LearningTaskRepository learningTaskRepository;
    private final TaskSubmissionRepository taskSubmissionRepository;
    private final GradeItemRepository gradeItemRepository;
    private final ClassStudentRepository classStudentRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final ExamPaperRepository examPaperRepository;
    private final ExamPaperQuestionRepository examPaperQuestionRepository;
    private final QuestionRepository questionRepository;
    private final TeachingClassRepository teachingClassRepository;
    @org.springframework.beans.factory.annotation.Autowired private com.smartcourse.backend.service.ReviewLedger ledger;
    @org.springframework.beans.factory.annotation.Autowired
    private com.smartcourse.backend.service.GradingDesk gradingDesk;
    @org.springframework.beans.factory.annotation.Value("${ai.grading.legacy-dify:false}")
    private boolean legacyDify;
    private final AiHomeworkGradingService aiHomeworkGradingService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public TaskController(
            LearningTaskRepository learningTaskRepository,
            TaskSubmissionRepository taskSubmissionRepository,
            GradeItemRepository gradeItemRepository,
            ClassStudentRepository classStudentRepository,
            ExamAttemptRepository examAttemptRepository,
            ExamPaperRepository examPaperRepository,
            ExamPaperQuestionRepository examPaperQuestionRepository,
            QuestionRepository questionRepository,
            TeachingClassRepository teachingClassRepository,
            AiHomeworkGradingService aiHomeworkGradingService
    ) {
        this.learningTaskRepository = learningTaskRepository;
        this.taskSubmissionRepository = taskSubmissionRepository;
        this.gradeItemRepository = gradeItemRepository;
        this.classStudentRepository = classStudentRepository;
        this.examAttemptRepository = examAttemptRepository;
        this.examPaperRepository = examPaperRepository;
        this.examPaperQuestionRepository = examPaperQuestionRepository;
        this.questionRepository = questionRepository;
        this.teachingClassRepository = teachingClassRepository;
        this.aiHomeworkGradingService = aiHomeworkGradingService;
    }

    public ApiResponse<LearningTask> createTask(CreateTaskRequest request) {
        return ApiResponse.success(saveTask(request, request.creatorId(), request.knowledgeNodeIds()));
    }

    public ApiResponse<PageResult<LearningTask>> listTasks(
            Long classId,
            String taskType,
            String status,
            String keyword,
            Integer page,
            Integer pageSize
    ) {
        String safeKeyword = keyword == null ? "" : keyword.trim();
        List<LearningTask> records = learningTaskRepository.findAll().stream()
                .filter(task -> !Boolean.TRUE.equals(task.getDeleted()))
                .filter(task -> classId == null || classId.equals(task.getClassId()))
                .filter(task -> taskType == null || taskType.isBlank() || taskType.equals(task.getTaskType()))
                .filter(task -> status == null || status.isBlank() || status.equals(task.getStatus()))
                .filter(task -> safeKeyword.isBlank()
                        || task.getTaskTitle().contains(safeKeyword)
                        || (task.getDescription() != null && task.getDescription().contains(safeKeyword)))
                .toList();
        return ApiResponse.success(new PageResult<>(records, page, pageSize, (long) records.size()));
    }

    public ApiResponse<LearningTask> updateTask(Long taskId, UpdateTaskRequest request) {
        LearningTask task = learningTaskRepository.findById(taskId)
                .orElseThrow(() -> new BusinessException(4001, "任务不存在"));
        applyTaskUpdate(task, request, request.knowledgeNodeIds());
        return ApiResponse.success(learningTaskRepository.save(task));
    }

    public ApiResponse<Void> deleteTask(Long taskId) {
        LearningTask task = learningTaskRepository.findById(taskId)
                .orElseThrow(() -> new BusinessException(4001, "任务不存在"));
        if ("GRADED".equals(task.getStatus()) || !gradeItemRepository.findByTaskId(taskId).isEmpty())
            throw new BusinessException(409,"已有成绩的任务不可删除");
        task.setDeleted(true);
        learningTaskRepository.save(task);
        return ApiResponse.success();
    }

    @Transactional
    @PostMapping("/tasks")
    public ApiResponse<LearningTask> createTask(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody CreateTaskRequest request
    ) {
        Long teacherId = access.teacherId();
        if ("GRADED".equals(request.status())) throw new BusinessException(409,"请通过成绩发布确认操作");
        bindings.lock();
        access.manage(request.classId());
        scope.validateLinks(request.taskType(), request.paperId(), request.catalogNodeId(), request.resourceIds());
        List<Long> selected = bindings.optional(request.knowledgeNodeIds(), null);
        if (request.paperId() != null && !"DRAFT".equals(request.status())) {
            List<Long> coverage = paperKnowledge.publishing(request.paperId());
            if (selected == null) selected = coverage;
        }
        selected = bindings.forTask(selected, null, request.status());
        LearningTask task = saveTask(request, teacherId, selected);
        if(request.gradingRubric()!=null) ledger.save(task.getId(),ledger.decode(request.gradingRubric()));
        if (task.getPaperId() != null) publications.attach(task);
        return ApiResponse.success(task);
    }

    private LearningTask saveTask(CreateTaskRequest request, Long creatorId, List<Long> selected) {
        LearningTask task = new LearningTask();
        task.setClassId(request.classId());
        task.setCatalogNodeId(request.catalogNodeId());
        task.setPaperId(request.paperId());
        task.setCreatorId(creatorId);
        task.setTaskTitle(request.taskTitle());
        task.setTaskType(request.taskType());
        if ("VIDEO".equals(request.taskType()) && request.videoThreshold()!=null) {
            if(request.videoThreshold()<1 || request.videoThreshold()>100 ||
                    request.resourceIds()==null || request.resourceIds().isEmpty())
                throw new BusinessException(400,"视频任务须关联视频，达标要求为 1 至 100");
            videoStudy.validateAssignment(request.resourceIds());
            task.setVideoThreshold(request.videoThreshold());
        }
        task.setDescription(request.description());
        task.setResourceIdsJson(RequestMaps.json(request.resourceIds()));
        task.setKnowledgeNodeIdsJson(RequestMaps.json(selected));
        task.setStartAt(request.startAt());
        task.setDeadlineAt(request.deadlineAt());
        task.setSubmitMethod(request.submitMethod());
        task.setTotalScore(request.totalScore());
        task.setScoreComponent(request.scoreComponent());
        task.setAllowLateSubmit(Boolean.TRUE.equals(request.allowLateSubmit()));
        task.setStatus(request.status() == null ? "PUBLISHED" : request.status());
        return learningTaskRepository.save(task);
    }

    public ApiResponse<PageResult<LearningTask>> listTasks(String authorization, Long classId, String taskType,
            String status, String keyword, Integer page, Integer pageSize) {
        return listTasks(authorization, classId, taskType, status, keyword, page, pageSize, null);
    }

    @Transactional(readOnly = true)
    @GetMapping("/tasks")
    public ApiResponse<PageResult<LearningTask>> listTasks(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) String taskType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) List<Long> knowledgeNodeIds
    ) {
        if (classId != null) access.read(classId);
        List<Long> ids = classId == null ? List.copyOf(access.classIds()) : List.of(classId);
        String safeKeyword = keyword == null ? "" : keyword.trim();
        List<LearningTask> records = learningTaskRepository.findByClassIdInAndDeletedFalse(ids).stream()
                .filter(task -> ids.contains(task.getClassId()))
                .filter(scope::visible)
                .filter(task -> taskType == null || taskType.isBlank() || taskType.equals(task.getTaskType()))
                .filter(task -> status == null || status.isBlank() || status.equals(task.getStatus()))
                .filter(task -> safeKeyword.isBlank()
                        || task.getTaskTitle().contains(safeKeyword)
                        || (task.getDescription() != null && task.getDescription().contains(safeKeyword)))
                .toList();
        if (knowledgeNodeIds != null && !knowledgeNodeIds.isEmpty()) {
            var paperIds = records.stream().map(LearningTask::getPaperId).filter(java.util.Objects::nonNull).distinct().toList();
            var matched = paperKnowledge.matchingPapers(paperIds, knowledgeNodeIds);
            records = records.stream().filter(task ->
                    KnowledgeBindingService.matches(task.getKnowledgeNodeIdsJson(), knowledgeNodeIds)
                            || task.getPaperId() != null && matched.contains(task.getPaperId())).toList();
        }
        return ApiResponse.success(new PageResult<>(records, page, pageSize, (long) records.size()));
    }

    @Transactional
    @PostMapping("/tasks/{taskId}/submissions")
    public ApiResponse<TaskSubmission> submitTask(@PathVariable Long taskId, @RequestBody SubmitTaskRequest request) {
        learningTaskRepository.lockTask(taskId);
        LearningTask task = scope.read(taskId);
        Long studentId = scope.submitting(task, request.studentId(), null);
        if(task.getVideoThreshold()!=null) throw new BusinessException(409,"视频学习由服务器根据有效覆盖率记录，无需手工提交");
        if ("HOMEWORK".equals(task.getTaskType())) {
            boolean text = request.submitText() != null && !request.submitText().isBlank();
            boolean file = request.submitFileUrl() != null && !request.submitFileUrl().isBlank();
            if ("仅上传文件".equals(task.getSubmitMethod()) && (!file || text))
                throw new BusinessException(400,"该作业仅接收文件，请上传附件");
            if ("仅填写文字".equals(task.getSubmitMethod()) && (!text || file))
                throw new BusinessException(400,"该作业仅接收文字，请填写作答内容");
        }
        TaskSubmission submission = taskSubmissionRepository.findByTaskIdAndStudentId(taskId, studentId)
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .orElseGet(TaskSubmission::new);
        submission.setTaskId(taskId);
        submission.setStudentId(studentId);
        submission.setScore(null);
        submission.setGradedAt(null);
        submission.setGradedBy(null);
        submission.setTeacherComment(null);
        submission.setSubmitText(request.submitText());
        String attachment = request.submitFileUrl();
        if (attachment != null && !attachment.isBlank() && !attachment.equals(submission.getSubmitFileUrl())
                && !attachment.matches("/uploads/users/" + studentId + "/[0-9]{4}/[0-9]{2}/[a-f0-9]{32}(?:[.][a-zA-Z0-9]+)?")) {
            throw new BusinessException(400, "请重新上传本人的作业附件");
        }
        submission.setSubmitFileUrl(attachment);
        submission.setSubmitFileName(request.submitFileName());
        submission.setSubmitAt(LocalDateTime.now());
        if (isCompletionReviewTask(task)) {
            applyCompletionFullScore(task, submission);
        } else {
            submission.setStatus(isLate(task) ? "LATE" : "SUBMITTED");
        }
        TaskSubmission saved = taskSubmissionRepository.save(submission);
        updateTaskReviewStatus(task);
        return ApiResponse.success(submissionReceipt(saved));
    }

    private static TaskSubmission submissionReceipt(TaskSubmission s) {
        var receipt = new TaskSubmission();
        receipt.setId(s.getId());
        receipt.setTaskId(s.getTaskId());
        receipt.setStudentId(s.getStudentId());
        receipt.setSubmitAt(s.getSubmitAt());
        receipt.setSubmitText(s.getSubmitText());
        receipt.setSubmitFileUrl(s.getSubmitFileUrl());
        receipt.setSubmitFileName(s.getSubmitFileName());
        receipt.setStatus(s.getStatus());
        return receipt;
    }

    @Transactional(readOnly = true)
    @GetMapping("/tasks/{taskId}/submissions")
    public ApiResponse<List<TaskSubmission>> listSubmissions(@PathVariable Long taskId) {
        LearningTask task = scope.read(taskId);
        if (access.isTeacher()) return ApiResponse.success(taskSubmissionRepository.findByTaskIdAndDeletedFalse(taskId));
        List<TaskSubmission> mine = taskSubmissionRepository.findByTaskIdAndStudentId(taskId, access.studentId())
                .filter(s -> !Boolean.TRUE.equals(s.getDeleted())).stream().toList();
        return ApiResponse.success(mine.stream().map(sub -> {
            var receipt=submissionReceipt(sub);
            GradeItem released=publishedSource(task,sub.getStudentId(),sub.getId());
            if (released!=null) {
                receipt.setScore(released.getScore());
                receipt.setGradedAt(released.getGradedAt());
                if (sub.getScore()!=null && released.getScore().compareTo(sub.getScore())==0)
                    receipt.setTeacherComment(sub.getTeacherComment());
            }
            return receipt;
        }).toList());
    }

    private GradeItem publishedSource(LearningTask task, Long student, Long source) {
        if (!"GRADED".equals(task.getStatus()) || source == null) return null;
        var grades=gradeItemRepository.findByClassIdAndStudentId(task.getClassId(),student);
        return com.smartcourse.backend.service.GradeSource.official(grades,List.of(task),task.getClassId()).stream()
                .filter(g -> student.equals(g.getStudentId()) && source.equals(g.getSourceId()))
                .filter(com.smartcourse.backend.service.GradeSource::valid).findFirst().orElse(null);
    }

    @Transactional(readOnly = true)
    @GetMapping("/tasks/{taskId}/exam-attempts")
    public ApiResponse<List<ExamAttempt>> listExamAttempts(@PathVariable Long taskId) {
        LearningTask task = scope.read(taskId);
        if (access.isTeacher()) return ApiResponse.success(examAttemptRepository.findByTaskIdOrderBySubmittedAtDesc(taskId));
        return ApiResponse.success(examAttemptRepository.findByTaskIdAndStudentId(taskId, access.studentId())
                .map(a -> {
                    GradeItem official=publishedSource(task,a.getStudentId(),a.getId());
                    boolean matches=official!=null && a.getTotalScore()!=null && official.getScore().compareTo(a.getTotalScore())==0;
                    return studentAttempt(a,matches);
                }).stream().toList());
    }
    static ExamAttempt studentAttempt(ExamAttempt source, LearningTask task) {
        return studentAttempt(source, "GRADED".equals(task.getStatus()));
    }

    private static ExamAttempt studentAttempt(ExamAttempt source, boolean published) {
        ExamAttempt result = new ExamAttempt();
        if (published) {
            result.setObjectiveScore(source.getObjectiveScore());
            result.setSubjectiveScore(source.getSubjectiveScore());
            result.setTotalScore(source.getTotalScore());
        }
        result.setId(source.getId());
        result.setStudentId(source.getStudentId());
        result.setTaskId(source.getTaskId());
        result.setPaperId(source.getPaperId());
        result.setStatus(published || source.getSubmittedAt() == null ? source.getStatus() : "SUBMITTED");
        result.setStartedAt(source.getStartedAt());
        result.setSubmittedAt(source.getSubmittedAt());
        if (!published) return result;
        try {
            var mapper = new ObjectMapper();
            var answers = mapper.readTree(source.getAnswerJson());
            if (answers != null && answers.isArray()) {
                for (var answer : answers) {
                    if (answer.isObject()) ((com.fasterxml.jackson.databind.node.ObjectNode) answer)
                            .retain("questionId","answer","maxScore","objective","score","correct");
                }
                result.setAnswerJson(mapper.writeValueAsString(answers));
            }
        } catch (java.io.IOException | IllegalArgumentException ignored) {
            result.setAnswerJson("[]");
        }
        return result;
    }

    @Transactional
    @PutMapping("/submissions/{submissionId}/grade")
    public ApiResponse<TaskSubmission> gradeSubmission(
            @PathVariable Long submissionId,
            @RequestBody GradeSubmissionRequest request
    ) {
        learningTaskRepository.lockForGrading(submissionId);
        TaskSubmission submission = taskSubmissionRepository.findById(submissionId)
                .orElseThrow(() -> new BusinessException(4003, "提交记录不存在"));
        LearningTask task = scope.manage(submission.getTaskId());
        if (Boolean.TRUE.equals(submission.getDeleted())) throw ClassAccess.denied();
        access.studentIn(task.getClassId(), submission.getStudentId());
        if ("GRADED".equals(task.getStatus())) throw new BusinessException(409,"成绩已发布，请使用成绩更正");
        if ("DRAFT".equals(task.getStatus()) || "EXAM".equals(task.getTaskType()))
            throw new BusinessException(409,"当前任务不允许按作业批改");
        GradePublicationService.validateMark(request.score(),task.getTotalScore());
        if (request.teacherComment()!=null && request.teacherComment().length()>2000)
            throw new BusinessException(400,"评语不能超过 2000 字");
        auditDraft(submission,request.score(),request.teacherComment());
        submission.setScore(request.score());
        submission.setTeacherComment(request.teacherComment());
        submission.setGradedBy(access.teacherId());
        submission.setGradedAt(LocalDateTime.now());
        submission.setStatus("GRADED");
        TaskSubmission saved = taskSubmissionRepository.save(submission);

        updateTaskReviewStatus(task);

        return ApiResponse.success(saved);
    }

    private void auditDraft(TaskSubmission previous, BigDecimal score, String comment) {
        if (previous.getScore()!=null && (previous.getScore().compareTo(score)!=0
                || !java.util.Objects.equals(previous.getTeacherComment(),comment))) {
            corrections.save(new GradeCorrection(previous.getTaskId(),previous.getStudentId(),access.teacherId(),null,
                    previous.getScore(),score,previous.getScore(),score,previous.getTeacherComment(),comment,ExamClock.now()));
        }
    }

    @org.springframework.web.bind.annotation.GetMapping("/submissions/{submissionId}/ai-grade")
    public ApiResponse<Map<String,Object>> savedAiGradeHomeworkSubmission(@PathVariable Long submissionId){
        return aiGradeHomeworkSubmission(submissionId);
    }

    @PostMapping("/submissions/{submissionId}/ai-grade")
    public ApiResponse<Map<String, Object>> aiGradeHomeworkSubmission(@PathVariable Long submissionId) {
        TaskSubmission submission = taskSubmissionRepository.findById(submissionId)
                .filter(s -> !Boolean.TRUE.equals(s.getDeleted())).orElseThrow(ClassAccess::denied);
        access.studentIn(scope.manage(submission.getTaskId()).getClassId(), submission.getStudentId());
        if(gradingDesk!=null&&(!legacyDify||!gradingDesk.usesDify(false))){
            var web=(org.springframework.web.context.request.ServletRequestAttributes)
                    org.springframework.web.context.request.RequestContextHolder.currentRequestAttributes();
            var req=web.getRequest();
            return ApiResponse.success(gradingDesk.advice(submission.getTaskId(),submissionId,
                    !"POST".equals(req.getMethod()),"true".equals(req.getParameter("regenerate"))));
        }
        return ApiResponse.success(aiHomeworkGradingService.generateSuggestion(submissionId));
    }

    @Transactional
    @PostMapping("/tasks/{taskId}/missing-grade")
    public ApiResponse<TaskSubmission> gradeMissingSubmission(
            @PathVariable Long taskId,
            @RequestBody Map<String, Object> body
    ) {
        learningTaskRepository.lockTask(taskId);
        LearningTask task = scope.manage(taskId);
        if ("GRADED".equals(task.getStatus()) || "DRAFT".equals(task.getStatus()) ||
                task.getDeadlineAt()==null || ExamClock.now().isBefore(task.getDeadlineAt()))
            throw new BusinessException(409,"仅可在作业截止后、发布成绩前录入缺交成绩");
        Long studentId = RequestMaps.longValue(body, "studentId");
        if (studentId == null) {
            throw new BusinessException(4002, "学生 ID 不能为空");
        }
        BigDecimal score = RequestMaps.decimal(body, "score");
        access.manage(task.getClassId());
        access.studentIn(task.getClassId(), studentId);
        if ("EXAM".equals(task.getTaskType())) throw new BusinessException(409,"考试缺交由发布成绩时统一处理");
        Long gradedBy = access.teacherId();
        TaskSubmission submission = taskSubmissionRepository.findByTaskIdAndStudentId(taskId, studentId)
                .orElseGet(TaskSubmission::new);
        if (submission.getSubmitAt() != null || examAttemptRepository.findByTaskIdAndStudentId(taskId, studentId).isPresent()) {
            throw new BusinessException(409, "已有提交，不能按缺交处理");
        }
        submission.setTaskId(taskId);
        submission.setStudentId(studentId);
        submission.setSubmitText(null);
        submission.setSubmitFileUrl(null);
        submission.setSubmitFileName(null);
        submission.setSubmitAt(null);
        GradePublicationService.validateMark(score,task.getTotalScore());
        auditDraft(submission,score,"未提交，按教师设置记分");
        submission.setScore(score);
        submission.setTeacherComment("未提交，按教师设置记分");
        submission.setGradedBy(gradedBy);
        submission.setGradedAt(LocalDateTime.now());
        submission.setStatus("GRADED");
        TaskSubmission saved = taskSubmissionRepository.save(submission);
        updateTaskReviewStatus(task);
        return ApiResponse.success(saved);
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    @PostMapping("/tasks/{taskId}/publish-grades")
    public ApiResponse<LearningTask> publishTaskGrades(@PathVariable Long taskId) {
        access.teacherId();
        learningTaskRepository.lockTask(taskId);
        LearningTask task = scope.manage(taskId);
        gradePublication.publish(new GradePublicationService.Request(List.of(taskId),null));
        return ApiResponse.success(task);
    }

    private void updateTaskReviewStatus(LearningTask task) {
        if ("GRADED".equals(task.getStatus())) {
            return;
        }
        LocalDateTime deadline = task.getDeadlineAt();
        if (deadline == null || LocalDateTime.now().isBefore(deadline)) {
            task.setStatus("PUBLISHED");
            learningTaskRepository.save(task);
            return;
        }
        if (isCompletionReviewTask(task)) {
            task.setStatus("READY_TO_PUBLISH");
            learningTaskRepository.save(task);
            return;
        }
        List<TaskSubmission> submissions = taskSubmissionRepository.findByTaskIdAndDeletedFalse(task.getId());
        List<ExamAttempt> attempts = examAttemptRepository.findByTaskIdOrderBySubmittedAtDesc(task.getId());
        boolean hasPendingSubmission = submissions.stream()
                .anyMatch(item -> item.getStudentId() != null && !"GRADED".equals(item.getStatus()));
        boolean hasPendingAttempt = attempts.stream()
                .anyMatch(item -> item.getStudentId() != null && !"GRADED".equals(item.getStatus()));
        task.setStatus(hasPendingSubmission || hasPendingAttempt ? "PUBLISHED" : "READY_TO_PUBLISH");
        learningTaskRepository.save(task);
    }

    private boolean isCompletionReviewTask(LearningTask task) {
        String type = task.getTaskType();
        return "CHECKIN".equals(type) || "READING".equals(type) || "VIDEO".equals(type);
    }

    private void applyCompletionFullScore(LearningTask task, TaskSubmission submission) {
        BigDecimal fullScore = task.getTotalScore() == null ? BigDecimal.ZERO : task.getTotalScore();
        submission.setScore(fullScore);
        submission.setTeacherComment("系统按完成情况自动给满分");
        submission.setGradedAt(LocalDateTime.now());
        submission.setStatus("GRADED");
    }

    private boolean isLate(LearningTask task) {
        return task.getDeadlineAt() != null && LocalDateTime.now().isAfter(task.getDeadlineAt());
    }

    @Transactional(readOnly = true)
    @GetMapping("/tasks/{taskId}")
    public ApiResponse<LearningTask> getTask(@PathVariable Long taskId) {
        return ApiResponse.success(scope.read(taskId));
    }


    @Transactional(readOnly = true)
    @GetMapping("/tasks/{taskId}/exam-paper")
    public ApiResponse<Map<String, Object>> getTaskExamPaper(@PathVariable Long taskId) {
        LearningTask task = scope.read(taskId);
        if (!"EXAM".equals(task.getTaskType()) || task.getPaperId() == null) {
            throw new BusinessException(5003, "当前任务暂无关联试卷");
        }
        var frozen = publications.frozen(task);
        if (frozen.isPresent()) return ApiResponse.success(examSessions.details(task, frozen.get()));
        ExamPaper paper = examPaperRepository.findById(task.getPaperId())
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .orElseThrow(() -> new BusinessException(5003, "当前任务关联的试卷不存在或已删除"));
        boolean includeSolutions = access.isTeacher();
        var relations = examPaperQuestionRepository.findByPaperIdOrderBySortOrderAsc(paper.getId());
        List<Map<String, Object>> questions = relations.stream()
                .map(paperQuestion -> {
                    Question question = questionRepository.findById(paperQuestion.getQuestionId())
                            .orElseThrow(() -> new BusinessException(5001, "题目不存在"));
                    LinkedHashMap<String, Object> item = new LinkedHashMap<>();
                    item.put("id", question.getId());
                    item.put("hasSnapshot", paperQuestion.getKnowledgeNodeIdsJson() != null);
                    item.put("knowledgeNodeIds", KnowledgeBindingService.parse(paperQuestion.getKnowledgeNodeIdsJson()));
                    item.put("questionType", question.getQuestionType());
                    item.put("stem", question.getStem());
                    item.put("optionsJson", question.getOptionsJson());
                    if (includeSolutions) {
                        item.put("answerJson", question.getAnswerJson());
                        item.put("analysis", question.getAnalysis());
                    }
                    item.put("difficulty", question.getDifficulty());
                    item.put("score", question.getScore());
                    item.put("questionScore", paperQuestion.getQuestionScore());
                    item.put("sortOrder", paperQuestion.getSortOrder());
                    return item;
                })
                .collect(Collectors.toList());

        java.math.BigDecimal paperTotalScore = relations.stream()
                .map(ExamPaperQuestion::getQuestionScore)
                .filter(score -> score != null)
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);

        LinkedHashMap<String, Object> result = new LinkedHashMap<>();
        result.put("id", paper.getId());
        result.put("classId", task.getClassId());
        result.put("courseId", paper.getCourseId());
        result.put("taskId", task.getId());
        result.put("taskTitle", task.getTaskTitle());
        result.put("catalogNodeId", task.getCatalogNodeId());
        teachingClassRepository.findById(task.getClassId())
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .ifPresent(teachingClass -> {
                    Map<String, Object> courseInfo = course.courseInfo(teachingClass);
                    result.put("className", teachingClass.getClassName());
                    result.put("courseName", courseInfo.getOrDefault("courseName", teachingClass.getClassName()));
                    result.put("chapterName", resolveChapterName(courseInfo, task.getCatalogNodeId()));
                });
        result.put("paperTitle", paper.getPaperTitle());
        result.put("generateType", paper.getGenerateType());
        result.put("totalScore", paperTotalScore.compareTo(java.math.BigDecimal.ZERO) > 0 ? paperTotalScore : paper.getTotalScore());
        result.put("durationMinutes", paper.getDurationMinutes());
        result.put("questions", questions);
        return ApiResponse.success(result);
    }

    private String resolveChapterName(Map<String, Object> courseInfo, Long catalogNodeId) {
        if (catalogNodeId == null) {
            return "整门课程";
        }
        Object catalogNodes = courseInfo.get("catalogNodes");
        if (!(catalogNodes instanceof List<?> nodes)) {
            return "整门课程";
        }
        for (Object node : nodes) {
            if (!(node instanceof Map<?, ?> item)) {
                continue;
            }
            Object id = item.get("id");
            boolean matched = id instanceof Number number
                    ? catalogNodeId.equals(number.longValue())
                    : catalogNodeId.toString().equals(String.valueOf(id));
            if (matched) {
                Object title = item.get("title");
                return title == null || String.valueOf(title).isBlank() ? "整门课程" : String.valueOf(title);
            }
        }
        return "整门课程";
    }

    @Transactional
    @PutMapping("/tasks/{taskId}")
    public ApiResponse<LearningTask> updateTask(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long taskId,
            @RequestBody UpdateTaskRequest request
    ) {
        bindings.lock();
        learningTaskRepository.lockTask(taskId);
        LearningTask task = scope.manage(taskId);
        if ("GRADED".equals(task.getStatus()) || "GRADED".equals(request.status()))
            throw new BusinessException(409,"已发布成绩的任务不可更改，发布请使用成绩管理");
        if ("EXAM".equals(task.getTaskType()) && !"DRAFT".equals(task.getStatus()))
            throw new BusinessException(409,"已发布考试不可编辑，请通过试卷另行发布");
        String type = request.taskType() == null ? task.getTaskType() : request.taskType();
        Long paperId = "EXAM".equals(type) && request.paperId() == null ? task.getPaperId() : request.paperId();
        scope.validateLinks(type, paperId, request.catalogNodeId(), request.resourceIds());
        if(task.getVideoThreshold()!=null){
            if(!"VIDEO".equals(type)) throw new BusinessException(409,"已设置进度条件的视频任务不能更改类型");
            if(request.resourceIds()!=null) videoStudy.validateAssignment(request.resourceIds());
        }
        if (!java.util.Objects.equals(paperId, task.getPaperId()) &&
                !examAttemptRepository.findByTaskIdOrderBySubmittedAtDesc(taskId).isEmpty()) {
            throw new BusinessException(409, "已有答卷，不能更换试卷");
        }
        List<Long> selected = bindings.optional(request.knowledgeNodeIds(), task.getKnowledgeNodeIdsJson());
        String status = request.status() == null ? task.getStatus() : request.status();
        boolean newExam = !java.util.Objects.equals(paperId, task.getPaperId()) || !"EXAM".equals(task.getTaskType());
        boolean publishing = "PUBLISHED".equals(status) && !"PUBLISHED".equals(task.getStatus());
        if (paperId != null && !"DRAFT".equals(status) && (newExam || publishing || "DRAFT".equals(task.getStatus()))) {
            List<Long> coverage = paperKnowledge.publishing(paperId);
            // Only default an unset field. An explicitly empty selection is the teacher's choice.
            if (selected == null && task.getKnowledgeNodeIdsJson() == null) selected = coverage;
        }
        selected = bindings.forTask(selected, task.getKnowledgeNodeIdsJson(), status);
        applyTaskUpdate(task, request, selected);
        task.setPaperId(paperId);
        if (paperId != null) publications.attach(task);
        var saved=learningTaskRepository.save(task);
        if(request.gradingRubric()!=null) ledger.save(taskId,ledger.decode(request.gradingRubric()));
        return ApiResponse.success(saved);
    }

    private void applyTaskUpdate(LearningTask task, UpdateTaskRequest request, List<Long> selected) {
        // A complete edit may clear the chapter. A title-only update must keep it.
        if (request.catalogNodeId() != null || request.taskType() != null) task.setCatalogNodeId(request.catalogNodeId());
        if (request.taskTitle() != null) {
            task.setTaskTitle(request.taskTitle());
        }
        if (request.taskType() != null) {
            task.setTaskType(request.taskType());

        }
        if (request.description() != null) {
            task.setDescription(request.description());
        }
        if (request.resourceIds() != null) {
            task.setResourceIdsJson(RequestMaps.json(request.resourceIds()));
        }
        if (selected != null) {
            task.setKnowledgeNodeIdsJson(RequestMaps.json(selected));
        }
        if (request.startAt() != null) {
            task.setStartAt(request.startAt());
        }
        if (request.deadlineAt() != null) {
            task.setDeadlineAt(request.deadlineAt());
        }
        if (request.submitMethod() != null) {
            task.setSubmitMethod(request.submitMethod());
        }
        if (request.totalScore() != null) {
            task.setTotalScore(request.totalScore());
        }
        if (request.scoreComponent() != null) {
            task.setScoreComponent(request.scoreComponent());
        }
        if (request.allowLateSubmit() != null) {
            task.setAllowLateSubmit(request.allowLateSubmit());
        }
        if (request.status() != null) {
            task.setStatus(request.status());
        }
    }

    @Transactional
    @DeleteMapping("/tasks/{taskId}")
    public ApiResponse<Void> deleteTask(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long taskId
    ) {
        learningTaskRepository.lockTask(taskId);
        LearningTask task = scope.manage(taskId);
        if ("GRADED".equals(task.getStatus()) || !gradeItemRepository.findByTaskId(taskId).isEmpty())
            throw new BusinessException(409,"已有成绩的任务不可删除");
        if ("EXAM".equals(task.getTaskType()) && !"DRAFT".equals(task.getStatus()))
            throw new BusinessException(409,"已发布考试不可删除");
        task.setDeleted(true);
        learningTaskRepository.save(task);
        return ApiResponse.success();
    }

}
