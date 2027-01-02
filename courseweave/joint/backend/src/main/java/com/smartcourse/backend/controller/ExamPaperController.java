package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.service.KnowledgeBindingService;
import com.smartcourse.backend.service.KnowledgeMasteryService;
import com.smartcourse.backend.service.PaperSelection;
import com.smartcourse.backend.service.PaperGenerationService;
import com.smartcourse.backend.service.PaperEditingService;
import org.springframework.web.bind.annotation.PutMapping;
import com.smartcourse.backend.service.TeachingScope;
import com.smartcourse.backend.service.PaperKnowledgeService;
import com.smartcourse.backend.repository.ExamPaperQuestionRepository;
import com.smartcourse.backend.repository.ExamPaperRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.service.AiPaperGenerateService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ExamPaperController {
    @Autowired private PaperEditingService editor;
    @Autowired private PaperGenerationService generation;
    @Autowired private KnowledgeBindingService bindings;
    @Autowired private KnowledgeMasteryService mastery;
    @Autowired private PaperKnowledgeService paperKnowledge;
    @Autowired private com.smartcourse.backend.service.ClassAccess access;
    @Autowired private com.smartcourse.backend.service.PythonCourseService course;
    @Autowired private com.smartcourse.backend.repository.LearningTaskRepository tasks;

    private final ExamPaperRepository examPaperRepository;
    private final ExamPaperQuestionRepository examPaperQuestionRepository;
    private final TeachingClassRepository teachingClassRepository;
    private final AiPaperGenerateService aiPaperGenerateService;

    @Autowired
    public ExamPaperController(
            ExamPaperRepository examPaperRepository,
            ExamPaperQuestionRepository examPaperQuestionRepository,
            QuestionRepository questionRepository,
            TeachingClassRepository teachingClassRepository,
            AiPaperGenerateService aiPaperGenerateService
    ) {
        this.examPaperRepository = examPaperRepository;
        this.examPaperQuestionRepository = examPaperQuestionRepository;
        this.teachingClassRepository = teachingClassRepository;
        this.aiPaperGenerateService = aiPaperGenerateService;
    }

    public ExamPaperController(
            ExamPaperRepository examPaperRepository,
            ExamPaperQuestionRepository examPaperQuestionRepository,
            QuestionRepository questionRepository,
            AiPaperGenerateService aiPaperGenerateService
    ) {
        this(
                examPaperRepository,
                examPaperQuestionRepository,
                questionRepository,
                null,
                aiPaperGenerateService
        );
    }

    public ApiResponse<List<Map<String, Object>>> listPapers(Long classId) {
        return listPapers("Bearer user-" + access.teacherId(), classId, null);
    }

    @org.springframework.transaction.annotation.Transactional
    public ApiResponse<ExamPaper> createPaper(Map<String, Object> body) {
        return createPaper("Bearer user-" + access.teacherId(), body);
    }

    public ApiResponse<Void> deletePaper(Long id) {
        return deletePaper("Bearer user-" + access.teacherId(), id);
    }

    public ApiResponse<List<Map<String, Object>>> listPapers(String authorization, Long classId) {
        return listPapers(authorization, classId, null);
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    @GetMapping("/papers")
    public ApiResponse<List<Map<String, Object>>> listPapers(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) List<Long> knowledgeNodeIds
    ) {
        Long teacherId = parseUserId(authorization);
        Set<Long> teacherClassIds = teacherClassIds(teacherId);
        Long courseId = course.courseId();
        if (classId != null) access.manage(classId);
        List<ExamPaper> papers = examPaperRepository.findByCreatedByAndDeletedFalse(teacherId).stream()
                .filter(p -> !Boolean.TRUE.equals(p.getDeleted()))
                .filter(p -> isTeacherPaper(p, teacherId, courseId, teacherClassIds))
                .filter(p -> classId == null || p.getClassId() == null || classId.equals(p.getClassId()))
                .collect(Collectors.toList());

        return ApiResponse.success(toPaperList(papers, knowledgeNodeIds));
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    @GetMapping("/papers/{id}/coverage")
    public ApiResponse<PaperKnowledgeService.Coverage> coverage(@PathVariable Long id) {
        Long teacherId = access.teacherId();
        Set<Long> classes = access.classIds();
        ExamPaper paper = examPaperRepository.findById(id)
                .filter(p -> !Boolean.TRUE.equals(p.getDeleted()) && isTeacherPaper(p, teacherId, course.courseId(), classes))
                .orElseThrow(() -> new BusinessException(404, "试卷不存在"));
        return ApiResponse.success(paperKnowledge.coverage(paper));
    }

    private List<Map<String, Object>> toPaperList(List<ExamPaper> papers, List<Long> filter) {
        if (papers.isEmpty()) return List.of();
        var items = examPaperQuestionRepository.findByPaperIdInOrderBySortOrderAsc(papers.stream().map(ExamPaper::getId).toList());
        var grouped = items.stream().collect(Collectors.groupingBy(ExamPaperQuestion::getPaperId));
        var linked = paperKnowledge.nodeIds(items);
        var directory = bindings.directory();
        var bank = paperKnowledge.authorizedQuestions(items.stream().map(ExamPaperQuestion::getQuestionId).distinct().toList());
        var publications = tasks.findByPaperIdInAndDeletedFalse(papers.stream().map(ExamPaper::getId).toList())
                .stream().filter(t -> !"DRAFT".equals(t.getStatus()) && "EXAM".equals(t.getTaskType()))
                .filter(t -> access.teacherId().equals(t.getCreatorId()))
                .collect(Collectors.groupingBy(com.smartcourse.backend.entity.LearningTask::getPaperId,Collectors.counting()));
        List<Map<String, Object>> result = new ArrayList<>();
        for (ExamPaper paper : papers) {
            List<ExamPaperQuestion> relations = grouped.getOrDefault(paper.getId(), List.of());
            Set<Long> all = new java.util.LinkedHashSet<>();
            BigDecimal questionTotalScore = BigDecimal.ZERO;
            List<Map<String, Object>> questions = new ArrayList<>();
            for (ExamPaperQuestion rel : relations) {
                Question current = bank.get(rel.getQuestionId());
                if (current != null) {
                    Question question = rel.getQuestionSnapshotJson() == null
                            ? current : paperKnowledge.freeze(rel,current);
                    var ids = linked.getOrDefault(rel.getId(), List.of());
                    all.addAll(ids);
                    LinkedHashMap<String, Object> qm = new LinkedHashMap<>();
                    qm.put("id", question.getId());
                    qm.put("stem", question.getStem());
                    qm.put("deleted", current.getDeleted());
                    qm.put("updatedAt", current.getUpdatedAt());
                    qm.put("status", current.getStatus());
                    qm.put("catalogNodeId", question.getCatalogNodeId());
                    qm.put("knowledgeNodeNames", question.getKnowledgeNodeNames());
                    qm.put("codingLanguage", question.getCodingLanguage());
                    qm.put("knowledgeNodeIds", ids);
                    qm.put("validKnowledgeNodeIds", ids.stream().filter(directory::valid).toList());
                    qm.put("hasSnapshot", rel.getKnowledgeNodeIdsJson() != null);
                    qm.put("questionType", question.getQuestionType());
                    qm.put("difficulty", question.getDifficulty());
                    qm.put("score", question.getScore());
                    qm.put("questionScore", rel.getQuestionScore());
                    qm.put("sortOrder", rel.getSortOrder());
                    qm.put("optionsJson", question.getOptionsJson());
                    qm.put("answerJson", question.getAnswerJson());
                    qm.put("analysis", question.getAnalysis());
                    questions.add(qm);
                    if (rel.getQuestionScore() != null) {
                        questionTotalScore = questionTotalScore.add(rel.getQuestionScore());
                    }
                }
            }

            if (!KnowledgeBindingService.matches(List.copyOf(all), filter)) continue;
            LinkedHashMap<String, Object> pm = new LinkedHashMap<>();
            pm.put("knowledgeNodeIds", all);
            pm.put("validKnowledgeNodeIds", all.stream().filter(directory::valid).toList());
            pm.put("hasSnapshot", !relations.isEmpty() && relations.size() == questions.size()
                    && relations.stream().allMatch(item -> item.getKnowledgeNodeIdsJson() != null));
            pm.put("id", paper.getId());
            pm.put("classId", paper.getClassId());
            pm.put("courseId", paper.getCourseId());
            pm.put("paperTitle", paper.getPaperTitle());
            pm.put("status", paper.getStatus());
            pm.put("revision", paper.getRevision());
            pm.put("instructions", paper.getInstructions());
            pm.put("summaryJson", paper.getSummaryJson());
            pm.put("publicationCount", publications.getOrDefault(paper.getId(),0L));
            pm.put("hasContentSnapshot", !relations.isEmpty() && relations.size() == questions.size() &&
                    relations.stream().allMatch(item -> item.getQuestionSnapshotJson() != null));
            pm.put("generateType", paper.getGenerateType());
            pm.put("totalScore", questionTotalScore.compareTo(BigDecimal.ZERO) > 0 ? questionTotalScore : paper.getTotalScore());
            pm.put("durationMinutes", paper.getDurationMinutes());
            pm.put("ruleJson", paper.getRuleJson());
            pm.put("createdBy", paper.getCreatedBy());
            pm.put("createdAt", paper.getCreatedAt());
            pm.put("updatedAt", paper.getUpdatedAt());
            pm.put("questions", questions);
            result.add(pm);
        }

        return result;
    }

    @org.springframework.transaction.annotation.Transactional
    @PostMapping("/papers")
    public ApiResponse<ExamPaper> createPaper(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body
    ) {
        parseUserId(authorization);
        return ApiResponse.success(editor.save(null,PaperEditingService.parse(body)));
    }

    @PutMapping("/papers/{id}")
    public ApiResponse<ExamPaper> update(@PathVariable Long id, @RequestBody Map<String,Object> body) {
        return ApiResponse.success(editor.save(id,PaperEditingService.parse(body)));
    }

    @PostMapping("/papers/{id}/copy")
    public ApiResponse<ExamPaper> copy(@PathVariable Long id) {
        return ApiResponse.success(editor.copy(id));
    }

    @PostMapping("/papers/generation")
    public ApiResponse<PaperSelection.Result> generate(@RequestBody Map<String,Object> body) {
        return ApiResponse.success(generation.generate(PaperEditingService.parseRules(body)));
    }

    @PostMapping("/papers/ai-generate")
    public ApiResponse<ExamPaper> generateAiPaper(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body
    ) {
        Long teacherId = parseUserId(authorization);
        Long classId = RequestMaps.longValue(body, "classId");
        ensureTeacherClass(classId, teacherId);
        Map<String, Object> request = new LinkedHashMap<>(body);
        request.put("createdBy", teacherId);
        return ApiResponse.success(aiPaperGenerateService.generateCoursePaper(request, course.courseId(), access.classIds()));
    }

    @GetMapping("/papers/ai-weaknesses")
    public ApiResponse<KnowledgeMasteryService.WeaknessAnalysis> aiWeaknesses(@RequestParam Long classId) {
        return ApiResponse.success(mastery.paperWeaknesses(classId));
    }

    @PostMapping("/papers/ai-preview")
    public ApiResponse<AiPaperGenerateService.Preview> previewAiPaper(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body
    ) {
        Long teacherId = parseUserId(authorization);
        Long classId = RequestMaps.longValue(body, "classId");
        ensureTeacherClass(classId, teacherId);
        Map<String, Object> request = new LinkedHashMap<>(body);
        request.put("createdBy", teacherId);
        return ApiResponse.success(aiPaperGenerateService.preview(request, course.courseId(), access.classIds()));
    }

    public record Revision(String previewId, String prompt) {}
    public record Confirmation(String previewId) {}

    @PostMapping("/papers/ai-revise")
    public ApiResponse<AiPaperGenerateService.Preview> reviseAiPaper(@RequestBody Revision body) {
        return ApiResponse.success(aiPaperGenerateService.revise(body.previewId(), body.prompt(),
                access.teacherId(), course.courseId(), access.classIds()));
    }

    @PostMapping("/papers/ai-confirm")
    public ApiResponse<ExamPaper> confirmAiPaper(@RequestBody Confirmation body) {
        return ApiResponse.success(aiPaperGenerateService.confirm(body.previewId(),
                access.teacherId(), course.courseId(), access.classIds()));
    }

    @org.springframework.transaction.annotation.Transactional
    @DeleteMapping("/papers/{id}")
    public ApiResponse<Void> deletePaper(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long id
    ) {
        Long teacherId = parseUserId(authorization);
        bindings.lock();
        Set<Long> teacherClassIds = teacherClassIds(teacherId);
        Long courseId = course.courseId();
        ExamPaper paper = examPaperRepository.findById(id)
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .filter(item -> isTeacherPaper(item, teacherId, courseId, teacherClassIds))
                .orElseThrow(() -> new BusinessException(404, "试卷不存在"));
        if (!tasks.findByPaperIdAndDeletedFalse(id).isEmpty()) throw new BusinessException(409, "试卷已关联任务，不能删除");
        paper.setDeleted(true);
        examPaperRepository.save(paper);
        return ApiResponse.success();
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

    private boolean isTeacherPaper(ExamPaper paper, Long teacherId, Long courseId, Set<Long> teacherClassIds) {
        return TeachingScope.ownsCourseItem(teacherId, courseId, teacherClassIds,
                paper.getCreatedBy(), paper.getCourseId(), paper.getClassId());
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
        return access.teacherId();
    }
}
