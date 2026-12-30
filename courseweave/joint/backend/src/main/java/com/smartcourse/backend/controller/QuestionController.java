package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.dto.ApiRequests.CreateQuestionRequest;
import com.smartcourse.backend.dto.ApiRequests.GeneratePaperRequest;
import com.smartcourse.backend.dto.ApiRequests.SubmitExamRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateQuestionRequest;
import java.util.LinkedHashMap;
import com.smartcourse.backend.entity.ExamAttempt;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.service.KnowledgeBindingService;
import com.smartcourse.backend.service.QuestionRules;
import com.smartcourse.backend.service.TeachingScope;
import java.util.HashMap;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.ExamPaperQuestionRepository;
import com.smartcourse.backend.repository.ExamPaperRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.QuestionKnowledgeRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.service.AiExamGradingService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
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
public class QuestionController {
    @Autowired private com.smartcourse.backend.service.ClassAccess access;
    @Autowired private com.smartcourse.backend.service.PythonCourseService course;
    @Autowired private com.smartcourse.backend.service.TeachingScope scope;

    private final QuestionRepository questionRepository;
    @Autowired private KnowledgeBindingService bindings;
    private final ExamPaperRepository examPaperRepository;
    private final ExamPaperQuestionRepository examPaperQuestionRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final LearningTaskRepository learningTaskRepository;
    private final TeachingClassRepository teachingClassRepository;
    @org.springframework.beans.factory.annotation.Autowired
    private com.smartcourse.backend.service.GradingDesk gradingDesk;
    @org.springframework.beans.factory.annotation.Value("${ai.grading.legacy-dify:false}")
    private boolean legacyDify;
    private final AiExamGradingService aiExamGradingService;

    @Autowired
    public QuestionController(
            QuestionRepository questionRepository,
            QuestionKnowledgeRepository questionKnowledgeRepository,
            ExamPaperRepository examPaperRepository,
            ExamPaperQuestionRepository examPaperQuestionRepository,
            ExamAttemptRepository examAttemptRepository,
            LearningTaskRepository learningTaskRepository,
            TeachingClassRepository teachingClassRepository,
            AiExamGradingService aiExamGradingService
    ) {
        this.questionRepository = questionRepository;
        this.examPaperRepository = examPaperRepository;
        this.examPaperQuestionRepository = examPaperQuestionRepository;
        this.examAttemptRepository = examAttemptRepository;
        this.learningTaskRepository = learningTaskRepository;
        this.teachingClassRepository = teachingClassRepository;
        this.aiExamGradingService = aiExamGradingService;
    }

    public QuestionController(
            QuestionRepository questionRepository,
            QuestionKnowledgeRepository questionKnowledgeRepository,
            ExamPaperRepository examPaperRepository,
            ExamPaperQuestionRepository examPaperQuestionRepository,
            ExamAttemptRepository examAttemptRepository,
            LearningTaskRepository learningTaskRepository,
            AiExamGradingService aiExamGradingService
    ) {
        this(
                questionRepository,
                questionKnowledgeRepository,
                examPaperRepository,
                examPaperQuestionRepository,
                examAttemptRepository,
                learningTaskRepository,
                null,
                aiExamGradingService
        );
    }

    public ApiResponse<Question> createQuestion(CreateQuestionRequest request) {
        return createQuestion("Bearer user-" + request.createdBy(), request);
    }

    public ApiResponse<PageResult<Map<String, Object>>> listQuestions(
            Integer page,
            Integer pageSize,
            Long classId,
            String questionType,
            String difficulty
    ) {
        return listQuestions("Bearer user-0", page, pageSize, classId, questionType, difficulty);
    }

    public ApiResponse<ExamPaper> generatePaper(GeneratePaperRequest request) {
        return generatePaper("Bearer user-" + request.createdBy(), request);
    }

    public ApiResponse<Question> getQuestion(Long questionId) {
        return getQuestion("Bearer user-0", questionId);
    }

    public ApiResponse<Question> updateQuestion(Long questionId, UpdateQuestionRequest request) {
        return updateQuestion("Bearer user-0", questionId, request);
    }

    public ApiResponse<Void> deleteQuestion(Long questionId) {
        return deleteQuestion("Bearer user-0", questionId);
    }

    @org.springframework.transaction.annotation.Transactional
    @PostMapping("/questions")
    public ApiResponse<Question> createQuestion(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody CreateQuestionRequest request
    ) {
        Long teacherId = parseUserId(authorization);
        bindings.lock();
        ensureTeacherClass(request.classId(), teacherId);
        Question question = new Question();
        if (teachingClassRepository != null) {
            access.chapter(request.catalogNodeId());
            question.setCourseId(course.courseId());
        } else {
            question.setClassId(request.classId());
        }
        question.setCatalogNodeId(request.catalogNodeId());
        question.setQuestionType(request.questionType());
        question.setStem(request.stem());
        question.setOptionsJson(RequestMaps.json(request.options()));
        question.setAnswerJson(RequestMaps.json(request.answer()));
        question.setAnalysis(request.analysis());
        question.setDifficulty(request.difficulty());
        question.setScore(request.score());
        question.setCodingLanguage(request.codingLanguage());
        question.setJudgeConfigJson(request.testCases());
        question.setStatus("PUBLISHED");
        question.setCreatedBy(teacherId);
        QuestionRules.prepare(question);
        Question saved = questionRepository.save(question);

        bindings.saveQuestion(saved, request.knowledgeNodeIds(), true);
        return ApiResponse.success(saved);
    }

    public ApiResponse<PageResult<Map<String, Object>>> listQuestions(
            String authorization, Integer page, Integer pageSize, Long classId, String questionType, String difficulty
    ) {
        return listQuestions(authorization, page, pageSize, classId, questionType, difficulty,
                null, null, null, "any", false);
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    @GetMapping("/questions")
    public ApiResponse<PageResult<Map<String, Object>>> listQuestions(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) String questionType,
            @RequestParam(required = false) String difficulty,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long catalogNodeId,
            @RequestParam(required = false) List<Long> knowledgeNodeIds,
            @RequestParam(defaultValue = "any") String match,
            @RequestParam(defaultValue = "false") boolean unlinked
    ) {
        Long teacherId = parseUserId(authorization);
        ensureTeacherClass(classId, teacherId);
        Set<Long> teacherClassIds = teacherClassIds(teacherId);
        Long courseId = course.courseId();
        if (page < 1 || pageSize < 1 || !("all".equalsIgnoreCase(match) || "any".equalsIgnoreCase(match))) {
            throw new BusinessException(400, "分页或知识点匹配方式无效。");
        }
        String term = keyword == null ? "" : keyword.trim().toLowerCase(java.util.Locale.ROOT);
        // Web workspaces load their catalogue in pages. Bind tags and usage for this page only.
        if (teachingClassRepository != null && classId == null && catalogNodeId == null && term.isBlank()
                && (questionType == null || questionType.isBlank()) && (difficulty == null || difficulty.isBlank())
                && (knowledgeNodeIds == null || knowledgeNodeIds.isEmpty()) && !unlinked) {
            var result = questionRepository.pageForTeacher(teacherId, courseId, teacherClassIds,
                    org.springframework.data.domain.PageRequest.of(page - 1, pageSize));
            List<Question> rows = result.getContent().stream()
                    .filter(q -> isTeacherQuestion(q, teacherId, courseId, teacherClassIds)).toList();
            bindings.displayQuestions(rows);
            return questionPage(page, pageSize, rows, teacherClassIds, result.getTotalElements());
        }
        List<Question> candidates = ownedQuestions(teacherId).stream()
                .filter(q -> !Boolean.TRUE.equals(q.getDeleted()))
                .filter(q -> isTeacherQuestion(q, teacherId, courseId, teacherClassIds))
                .filter(q -> classId == null || q.getClassId() == null || classId.equals(q.getClassId()))
                .filter(q -> questionType == null || questionType.isBlank() || questionType.equalsIgnoreCase(q.getQuestionType()))
                .filter(q -> difficulty == null || difficulty.isBlank() || difficulty.equalsIgnoreCase(q.getDifficulty()))
                .sorted((a, b) -> Long.compare(b.getId(), a.getId()))
                .filter(q -> term.isBlank() || q.getStem() != null && q.getStem().toLowerCase(java.util.Locale.ROOT).contains(term))
                .toList();
        var directory = bindings.directory();
        var linked = bindings.questionNodes(candidates.stream().map(Question::getId).toList());
        candidates.forEach(q -> directory.display(q, linked.getOrDefault(q.getId(), List.of())));
        List<Question> filtered = candidates.stream()
                .filter(q -> catalogNodeId == null || catalogNodeId.equals(q.getCatalogNodeId())
                        || q.getKnowledgeNodeIds().stream().map(directory.byId()::get)
                        .anyMatch(node -> node != null && catalogNodeId.equals(node.getCatalogNodeId())))
                .filter(q -> !unlinked || q.getValidKnowledgeNodeIds().isEmpty())
                .filter(q -> knowledgeNodeIds == null || ("all".equalsIgnoreCase(match)
                        ? q.getKnowledgeNodeIds().containsAll(knowledgeNodeIds)
                        : KnowledgeBindingService.matches(q.getKnowledgeNodeIds(), knowledgeNodeIds)))
                .toList();
        List<Question> slice = filtered.stream().skip((long) (page - 1) * pageSize).limit(pageSize).toList();
        return questionPage(page, pageSize, slice, teacherClassIds, filtered.size());
    }

    private ApiResponse<PageResult<Map<String, Object>>> questionPage(int page, int pageSize, List<Question> slice,
                                                                     Set<Long> teacherClassIds, long total) {
        var stats = questionStats(slice, teacherClassIds);
        List<Map<String, Object>> records = slice.stream().map(q -> toQuestionListItem(q, stats.get(q.getId()))).toList();
        return ApiResponse.success(new PageResult<>(records, page, pageSize, total));
    }

    private Map<String, Object> toQuestionListItem(Question question, QuestionStats stats) {
        LinkedHashMap<String, Object> item = new LinkedHashMap<>();
        item.put("id", question.getId());
        item.put("bankCode", question.getBankCode());
        item.put("paperCount", stats.papers);
        item.put("classId", question.getClassId());
        item.put("courseId", question.getCourseId());
        item.put("knowledgeNodeIds", question.getKnowledgeNodeIds());
        item.put("knowledgeNodeNames", question.getKnowledgeNodeNames());
        item.put("validKnowledgeNodeIds", question.getValidKnowledgeNodeIds());
        item.put("invalidKnowledgeNodeIds", question.getInvalidKnowledgeNodeIds());
        item.put("catalogNodeId", question.getCatalogNodeId());
        item.put("questionType", question.getQuestionType());
        item.put("stem", question.getStem());
        item.put("optionsJson", question.getOptionsJson());
        item.put("answerJson", question.getAnswerJson());
        item.put("analysis", question.getAnalysis());
        item.put("difficulty", question.getDifficulty());
        item.put("score", question.getScore());
        item.put("codingLanguage", question.getCodingLanguage());
        item.put("judgeConfigJson", question.getJudgeConfigJson());
        item.put("status", question.getStatus());
        item.put("createdBy", question.getCreatedBy());
        item.put("createdAt", question.getCreatedAt());
        item.put("updatedAt", question.getUpdatedAt());
        item.put("usageCount", stats.taskIds.size());
        item.put("answeredCount", stats.answered);
        if (stats.answered > 0) item.put("successRate", Math.round(stats.correct * 100f / stats.answered));
        return item;
    }

    private static final class QuestionStats {
        final Set<Long> taskIds = new java.util.HashSet<>();
        int papers;
        int answered;
        int correct;
    }

    private Map<Long, QuestionStats> questionStats(List<Question> questions, Set<Long> classes) {
        Map<Long, QuestionStats> stats = new HashMap<>();
        questions.forEach(q -> stats.put(q.getId(), new QuestionStats()));
        if (stats.isEmpty()) return stats;
        var byPaper = examPaperQuestionRepository.findByQuestionIdIn(stats.keySet()).stream()
                .collect(Collectors.groupingBy(ExamPaperQuestion::getPaperId));
        if (byPaper.isEmpty()) return stats;
        if (teachingClassRepository != null) {
            Long teacher = access.teacherId();
            Long cid = course.courseId();
            for (var paper : examPaperRepository.findAllById(byPaper.keySet())) {
                if (Boolean.TRUE.equals(paper.getDeleted()) || !TeachingScope.ownsCourseItem(teacher,cid,classes,
                        paper.getCreatedBy(),paper.getCourseId(),paper.getClassId())) continue;
                byPaper.get(paper.getId()).stream().map(ExamPaperQuestion::getQuestionId).distinct()
                        .forEach(id -> stats.get(id).papers++);
            }
        }
        if (classes.isEmpty()) return stats;
        Map<Long, Long> taskPapers = new HashMap<>();
        for (var task : learningTaskRepository.findByPaperIdInAndDeletedFalse(byPaper.keySet())) {
            if (!classes.contains(task.getClassId()) || !isPublishedTask(task)) continue;
            taskPapers.put(task.getId(), task.getPaperId());
            for (var item : byPaper.get(task.getPaperId())) stats.get(item.getQuestionId()).taskIds.add(task.getId());
        }
        if (taskPapers.isEmpty()) return stats;
        for (var attempt : examAttemptRepository.findByTaskIdIn(taskPapers.keySet())) {
            if (attempt.getAnswerJson() == null || !attempt.getPaperId().equals(taskPapers.get(attempt.getTaskId()))) continue;
            for (var answer : parseAttemptAnswerItems(attempt.getAnswerJson())) {
                QuestionStats row = stats.get(longValue(answer.get("questionId")));
                if (row == null || !row.taskIds.contains(attempt.getTaskId())) continue;
                Boolean correct = recordedResult(answer);
                if (correct == null) continue;
                row.answered++;
                if (correct) row.correct++;
            }
        }
        return stats;
    }

    private boolean isPublishedTask(LearningTask task) {
        if (task == null || Boolean.TRUE.equals(task.getDeleted())) {
            return false;
        }
        String status = task.getStatus();
        return status != null && !status.isBlank() && !"DRAFT".equalsIgnoreCase(status);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> parseAttemptAnswerItems(String answerJson) {
        try {
            Object value = new com.fasterxml.jackson.databind.ObjectMapper().readValue(answerJson, Object.class);
            if (value instanceof List<?> list) {
                return list.stream()
                        .filter(Map.class::isInstance)
                        .map(item -> (Map<String, Object>) item)
                        .toList();
            }
        } catch (Exception ignored) {
        }
        return List.of();
    }

    private Boolean recordedResult(Map<String, Object> answer) {
        Object correct = answer.get("correct");
        if (correct instanceof Boolean value) {
            return value;
        }
        BigDecimal score = decimalValue(answer.get("score"));
        BigDecimal maxScore = decimalValue(answer.get("maxScore"));
        if (score == null || maxScore == null || maxScore.signum() <= 0) return null;
        return score.compareTo(maxScore) >= 0;
    }

    private Long longValue(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private BigDecimal decimalValue(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return new BigDecimal(text);
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    @org.springframework.transaction.annotation.Transactional
    @PostMapping("/exam-papers/generate")
    public ApiResponse<ExamPaper> generatePaper(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody GeneratePaperRequest request
    ) {
        Long teacherId = parseUserId(authorization);
        bindings.lock();
        ensureTeacherClass(request.classId(), teacherId);
        Set<Long> teacherClassIds = teacherClassIds(teacherId);
        Long courseId = course.courseId();
        List<Question> questions = ownedQuestions(teacherId).stream()
                .filter(question -> !Boolean.TRUE.equals(question.getDeleted()))
                .filter(question -> isTeacherQuestion(question, teacherId, courseId, teacherClassIds))
                .filter(question -> request.classId() == null || question.getClassId() == null
                        || request.classId().equals(question.getClassId()))
                .collect(Collectors.toCollection(ArrayList::new));
        bindings.restrictCandidates(questions, request.knowledgeNodeIds());
        return ApiResponse.success(com.smartcourse.backend.service.PaperGenerationService.legacy(
                request, questions, teacherId, teachingClassRepository == null ? null : courseId,
                examPaperRepository, examPaperQuestionRepository));
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.smartcourse.backend.service.ExamSessionService examSessions;

    @PostMapping("/exam-papers/{paperId}/attempts")
    public ApiResponse<ExamAttempt> submitStudentExam(@PathVariable Long paperId, @RequestBody SubmitExamRequest request) {
        ExamAttempt attempt = examSessions.submitLegacy(paperId, request);
        return ApiResponse.success(TaskController.studentAttempt(attempt, scope.read(request.taskId())));
    }

    // Compatibility for package-local callers. HTTP submissions always use the versioned session above.
    ApiResponse<ExamAttempt> submitExam(Long paperId, SubmitExamRequest request) {
        examPaperRepository.findById(paperId)
                .filter(p -> !Boolean.TRUE.equals(p.getDeleted()) && !"DRAFT".equals(p.getGenerateType()))
                .orElseThrow(() -> new BusinessException(404, "数据不存在"));
        Long taskId = request.taskId();
        Long studentId = request.studentId();
        examAttemptRepository.findByTaskIdAndStudentId(taskId, studentId)
                .ifPresent(existing -> {
                    throw new BusinessException(5004, "测验已提交");
                });

        List<Map<String, Object>> answerResults = buildAnswerResults(paperId, request.answers());

        BigDecimal objectiveScore = answerResults.stream().map(row -> (BigDecimal)row.get("score"))
                .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        ExamAttempt attempt = new ExamAttempt();
        attempt.setPaperId(paperId);
        attempt.setTaskId(taskId);
        attempt.setStudentId(studentId);
        attempt.setAnswerJson(RequestMaps.json(answerResults));
        attempt.setStartedAt(LocalDateTime.now());
        attempt.setSubmittedAt(LocalDateTime.now());
        attempt.setObjectiveScore(objectiveScore);
        attempt.setSubjectiveScore(BigDecimal.ZERO);
        attempt.setTotalScore(objectiveScore);
        attempt.setStatus("SUBMITTED");
        ExamAttempt saved = examAttemptRepository.save(attempt);
        updateExamTaskReviewStatus(taskId);

        return ApiResponse.success(saved);
    }

    @PutMapping("/exam-attempts/{attemptId}/grade")
    public ApiResponse<ExamAttempt> gradeExamAttempt(@PathVariable Long attemptId,
            @RequestBody com.smartcourse.backend.service.ExamMarking.Grade body) {
        return ApiResponse.success(examSessions.grade(attemptId,body));
    }

    @org.springframework.web.bind.annotation.GetMapping("/exam-attempts/{attemptId}/ai-grade")
    public ApiResponse<Map<String,Object>> savedAiGradeExamAttempt(@PathVariable Long attemptId){
        return aiGradeExamAttempt(attemptId);
    }

    @PostMapping("/exam-attempts/{attemptId}/ai-grade")
    public ApiResponse<Map<String, Object>> aiGradeExamAttempt(@PathVariable Long attemptId) {
        requireReviewAccess(examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new BusinessException(404, "答卷不存在")));
        if(gradingDesk!=null&&(!legacyDify||!gradingDesk.usesDify(true))){
            var web=(org.springframework.web.context.request.ServletRequestAttributes)
                    org.springframework.web.context.request.RequestContextHolder.currentRequestAttributes();
            var req=web.getRequest();
            return ApiResponse.success(gradingDesk.advice(examAttemptRepository.taskForAttempt(attemptId).orElseThrow(com.smartcourse.backend.service.ClassAccess::denied),attemptId,
                    !"POST".equals(req.getMethod()),"true".equals(req.getParameter("regenerate"))));
        }
        return ApiResponse.success(aiExamGradingService.generateSuggestions(attemptId));
    }

    private void requireReviewAccess(ExamAttempt attempt) {
        var task = scope.manage(attempt.getTaskId());
        access.studentIn(task.getClassId(), attempt.getStudentId());
        if (attempt.getSubmittedAt() == null) throw new BusinessException(409, "尚未交卷，不能批改");
        if (!"EXAM".equals(task.getTaskType()) || !attempt.getPaperId().equals(task.getPaperId())) {
            throw new BusinessException(409, "答卷与当前任务不匹配");
        }
    }

    private void updateExamTaskReviewStatus(Long taskId) {
        learningTaskRepository.findById(taskId).ifPresent(task -> {
            if ("GRADED".equals(task.getStatus())) {
                return;
            }
            if (task.getDeadlineAt() == null || LocalDateTime.now().isBefore(task.getDeadlineAt())) {
                task.setStatus("PUBLISHED");
                learningTaskRepository.save(task);
                return;
            }
            boolean hasPendingAttempt = examAttemptRepository.findByTaskIdOrderBySubmittedAtDesc(taskId).stream()
                    .anyMatch(attempt -> attempt.getStudentId() != null && !"GRADED".equals(attempt.getStatus()));
            task.setStatus(hasPendingAttempt ? "PUBLISHED" : "READY_TO_PUBLISH");
            learningTaskRepository.save(task);
        });
    }

    private List<Map<String, Object>> buildAnswerResults(Long paperId, List<com.smartcourse.backend.dto.ApiRequests.ExamAnswer> answers) {
        java.util.Map<Long, String> rawAnswerMap = new java.util.HashMap<>();
        if (answers != null) {
            for (com.smartcourse.backend.dto.ApiRequests.ExamAnswer answer : answers) {
                rawAnswerMap.put(answer.questionId(), answer.answer() == null ? "" : answer.answer());
            }
        }
        List<Map<String, Object>> results = new ArrayList<>();
        for (ExamPaperQuestion paperQuestion : examPaperQuestionRepository.findByPaperIdOrderBySortOrderAsc(paperId)) {
            Question question = questionRepository.findById(paperQuestion.getQuestionId()).orElse(null);
            if (question == null) {
                continue;
            }
            String type = question.getQuestionType();
            String studentAnswer = rawAnswerMap.getOrDefault(question.getId(), "");
            boolean objective = "SINGLE".equalsIgnoreCase(type) || "MULTIPLE".equalsIgnoreCase(type) || "FILL".equalsIgnoreCase(type) || "JUDGE".equalsIgnoreCase(type);
            boolean correct = objective && !studentAnswer.isBlank() && com.smartcourse.backend.service.ExamMarking.correct(type, question.getAnswerJson(), studentAnswer);
            BigDecimal maxScore = paperQuestion.getQuestionScore() == null ? BigDecimal.ZERO : paperQuestion.getQuestionScore();

            LinkedHashMap<String, Object> item = new LinkedHashMap<>();
            item.put("questionId", question.getId());
            item.put("answer", studentAnswer);
            item.put("maxScore", maxScore);
            item.put("objective", objective);
            if (objective) {
                item.put("correct", correct);
                item.put("score", correct ? maxScore : BigDecimal.ZERO);
            }
            results.add(item);
        }
        return results;
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    @GetMapping("/questions/{questionId}")
    public ApiResponse<Question> getQuestion(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long questionId
    ) {
        Long teacherId = parseUserId(authorization);
        Question question = findTeacherQuestion(questionId, teacherId);
        bindings.displayQuestions(List.of(question));
        return ApiResponse.success(question);
    }

    @org.springframework.transaction.annotation.Transactional
    @PutMapping("/questions/{questionId}")
    public ApiResponse<Question> updateQuestion(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long questionId,
            @RequestBody UpdateQuestionRequest request
    ) {
        Long teacherId = parseUserId(authorization);
        bindings.lock();
        Question question = findTeacherQuestion(questionId, teacherId);
        requirePersonal(question);
        if (teachingClassRepository != null) access.chapter(request.catalogNodeId());
        if (request.catalogNodeId() != null) question.setCatalogNodeId(request.catalogNodeId());
        if (request.questionType() != null) {
            question.setQuestionType(request.questionType());
        }
        if (request.stem() != null) {
            question.setStem(request.stem());
        }
        if (request.options() != null) {
            question.setOptionsJson(RequestMaps.json(request.options()));
        }
        if (request.answer() != null) {
            question.setAnswerJson(RequestMaps.json(request.answer()));
        }
        if (request.analysis() != null) {
            question.setAnalysis(request.analysis());
        }
        if (request.difficulty() != null) {
            question.setDifficulty(request.difficulty());
        }
        if (request.score() != null) {
            question.setScore(request.score());
        }
        if (request.codingLanguage() != null) {
            question.setCodingLanguage(request.codingLanguage());
        }
        if (request.testCases() != null) {
            question.setJudgeConfigJson(request.testCases());
        }
        QuestionRules.prepare(question);
        bindings.saveQuestion(question, request.knowledgeNodeIds(), false);
        return ApiResponse.success(questionRepository.save(question));
    }

    public record SupplementRequest(List<Long> questionIds, List<Long> knowledgeNodeIds) {}

    @org.springframework.transaction.annotation.Transactional
    @PutMapping("/questions/knowledge/batch")
    public ApiResponse<Map<String, Integer>> supplementKnowledge(@RequestBody SupplementRequest request) {
        Long teacherId = access.teacherId();
        bindings.lock();
        if (request.questionIds() == null || request.questionIds().isEmpty()
                || request.questionIds().stream().anyMatch(id -> id == null || id < 1)) {
            throw new BusinessException(400, "请先选择题目。");
        }
        List<Long> ids = request.questionIds().stream().distinct().toList();
        var classes = access.classIds();
        Long courseId = course.courseId();
        var owned = questionRepository.findAllById(ids);
        if (owned.size() != ids.size() || owned.stream().anyMatch(q -> Boolean.TRUE.equals(q.getDeleted())
                || q.getBankCode()!=null || !isTeacherQuestion(q, teacherId, courseId, classes))) throw com.smartcourse.backend.service.ClassAccess.denied();
        return ApiResponse.success(Map.of("updatedCount", bindings.supplement(ids, request.knowledgeNodeIds())));
    }

    @org.springframework.transaction.annotation.Transactional
    @DeleteMapping("/questions/{questionId}")
    public ApiResponse<Void> deleteQuestion(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long questionId
    ) {
        Long teacherId = parseUserId(authorization);
        bindings.lock();
        Question question = findTeacherQuestion(questionId, teacherId);
        requirePersonal(question);
        question.setDeleted(true);
        questionRepository.save(question);
        return ApiResponse.success();
    }

    private Question findTeacherQuestion(Long questionId, Long teacherId) {
        Set<Long> teacherClassIds = teacherClassIds(teacherId);
        Long courseId = course.courseId();
        return questionRepository.findById(questionId)
                .filter(question -> !Boolean.TRUE.equals(question.getDeleted()))
                .filter(question -> isTeacherQuestion(question, teacherId, courseId, teacherClassIds))
                .orElseThrow(() -> new BusinessException(5001, "题目不存在"));
    }

    private List<Question> ownedQuestions(Long teacherId) {
        if (teachingClassRepository == null) return questionRepository.findAll();
        var questions = new ArrayList<>(questionRepository.findByCreatedByAndDeletedFalse(teacherId));
        questions.addAll(questionRepository.findByCourseIdAndBankCodeIsNotNullAndDeletedFalse(course.courseId()));
        return questions;
    }

    private static void requirePersonal(Question q) {
        if (q.getBankCode()!=null) throw new BusinessException(403, "公共题目为只读，请复制到个人题库后修改");

    }

    private boolean isTeacherQuestion(Question question, Long teacherId, Long courseId, Set<Long> teacherClassIds) {
        if (teachingClassRepository == null) {
            return true;
        }
        return QuestionRules.readable(question,teacherId,courseId,teacherClassIds);
    }

    private void ensureTeacherClass(Long classId, Long teacherId) {
        if (classId == null) {
            return;
        }
        if (teachingClassRepository == null) {
            return;
        }
        access.manage(classId);
    }

    private Set<Long> teacherClassIds(Long teacherId) {
        if (teachingClassRepository == null) {
            return Set.of();
        }
        return access.classIds();
    }

    private Long parseUserId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer user-")) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        return Long.valueOf(authorization.substring("Bearer user-".length()));
    }
}
