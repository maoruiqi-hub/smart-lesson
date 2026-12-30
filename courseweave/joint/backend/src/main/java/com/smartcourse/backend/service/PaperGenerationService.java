package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.GeneratePaperRequest;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.PaperSelection.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaperGenerationService {
    private final QuestionRepository bank;
    private final ExamPaperRepository papers;
    private final ExamPaperQuestionRepository items;
    private final CourseChapterRepository chapters;
    private final KnowledgeBindingService bindings;
    private final PythonCourseService course;
    private final ClassAccess access;

    public PaperGenerationService(QuestionRepository bank, ExamPaperRepository papers, ExamPaperQuestionRepository items,
                                  CourseChapterRepository chapters, KnowledgeBindingService bindings,
                                  PythonCourseService course, ClassAccess access) {
        this.bank = bank;
        this.papers = papers;
        this.items = items;
        this.chapters = chapters;
        this.bindings = bindings;
        this.course = course;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public Result generate(Rules rules) {
        Long teacher = access.teacherId(), cid = course.courseId();
        Set<Long> classes = access.classIds();
        if (!Set.of("PUBLIC","PRIVATE","ALL").contains(rules.source())) throw invalid("题库范围无效。");
        for (var ids : List.of(rules.catalogNodeIds(), rules.knowledgeNodeIds(), rules.requiredNodeIds(),
                rules.excludedPaperIds(), rules.excludedQuestionIds(), rules.lockedQuestionIds())) {
            if (ids.stream().anyMatch(id -> id == null || id < 1)) throw invalid("条件包含无效的数据库编号。");
        }
        var excluded = new HashSet<Long>();
        if (!rules.excludedPaperIds().isEmpty()) {
            var found = papers.findAllById(rules.excludedPaperIds());
            if (found.size() != new HashSet<>(rules.excludedPaperIds()).size() || found.stream().anyMatch(p ->
                    Boolean.TRUE.equals(p.getDeleted()) || !TeachingScope.ownsCourseItem(teacher,cid,classes,
                            p.getCreatedBy(),p.getCourseId(),p.getClassId()))) throw ClassAccess.denied();
            items.findByPaperIdInOrderBySortOrderAsc(rules.excludedPaperIds()).forEach(i -> excluded.add(i.getQuestionId()));
        }
        Set<Long> scope = new HashSet<>(rules.catalogNodeIds());
        if (!scope.isEmpty()) {
            var catalog = chapters.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(cid);
            if (!catalog.stream().map(CourseChapter::getId).collect(Collectors.toSet()).containsAll(scope))
                throw invalid("选题范围包含已删除或其他课程的章节。");
            Map<Long,List<Long>> children = new HashMap<>();
            for (var chapter : catalog)
                children.computeIfAbsent(chapter.getParentId(),key -> new ArrayList<>()).add(chapter.getId());
            var queue = new ArrayDeque<>(scope);
            while (!queue.isEmpty()) {
                for (Long id : children.getOrDefault(queue.remove(),List.of()))
                    if (scope.add(id)) queue.add(id);
            }
        }
        var directory = bindings.directory();
        directory.validate(rules.knowledgeNodeIds(), List.of(), false);
        directory.validate(rules.requiredNodeIds(), List.of(), false);
        Map<Long,String> names = new HashMap<>();
        directory.byId().forEach((id,node) -> names.put(id,node.getNodeName()));
        List<Question> questions = new ArrayList<>();
        if (!"PRIVATE".equals(rules.source())) questions.addAll(bank.findByCourseIdAndBankCodeIsNotNullAndDeletedFalse(cid));
        if (!"PUBLIC".equals(rules.source())) bank.findByCreatedByAndDeletedFalse(teacher).stream()
                .filter(q -> q.getBankCode() == null).forEach(questions::add);
        questions.removeIf(q -> excluded.contains(q.getId()) ||
                !QuestionRules.readable(q,teacher,cid,classes) ||
                !scope.isEmpty() && !scope.contains(q.getCatalogNodeId()) || !QuestionRules.usable(q));
        var links = bindings.questionNodes(questions.stream().map(Question::getId).toList());
        Map<Long,Integer> usage = new HashMap<>();
        if (!Boolean.FALSE.equals(rules.preferLessUsed())) {
            for (Object[] row : items.usageByTeacher(teacher,cid)) usage.put((Long) row[0],((Number) row[1]).intValue());
        }
        List<Candidate> candidates = new ArrayList<>();
        for (Question q : questions) {
            List<Long> nodes = links.getOrDefault(q.getId(),List.of()).stream().filter(directory::valid).toList();
            if (!nodes.isEmpty()) candidates.add(new Candidate(q.getId(),q.getQuestionType(),q.getDifficulty(),
                    q.getCatalogNodeId(),nodes,usage.getOrDefault(q.getId(),0)));
        }
        return new PaperSelection(rules,candidates,names).solve();
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(400,message);
    }

    /** Old clients send type counts but no per-item points. Allocate the total uniformly. */
    public static ExamPaper legacy(GeneratePaperRequest input, List<Question> questions, Long teacher, Long courseId,
                                   ExamPaperRepository papers, ExamPaperQuestionRepository items) {
        if (questions.isEmpty()) throw invalid("当前范围没有可用题目。");
        var quotas = new LinkedHashMap<String,Integer>();
        quotas.put("SINGLE",input.singleCount());
        quotas.put("MULTIPLE",input.multipleCount());
        quotas.put("FILL",input.fillCount());
        quotas.put("SHORT",input.shortCount());
        quotas.put("CODING",input.codingCount());
        // Historical requests with no counts mean all in-scope items.
        if (quotas.values().stream().allMatch(Objects::isNull)) {
            quotas.clear();
            for (Question q : questions) quotas.merge(q.getQuestionType(),1,Integer::sum);
        }
        quotas.values().removeIf(Objects::isNull);
        if (quotas.values().stream().anyMatch(n -> n < 0 || n > 500)) throw invalid("题型数量无效。");
        int total = quotas.values().stream().mapToInt(Integer::intValue).sum();
        if (total < 1 || total > 500 || !PaperSelection.validPoints(input.totalScore())) throw invalid("题量或总分无效。");
        BigDecimal score;
        try { score = input.totalScore().divide(BigDecimal.valueOf(total),2,RoundingMode.UNNECESSARY); }
        catch (ArithmeticException e) { throw invalid("无法将总分均分至每题，请使用自动组卷按题型设分。"); }
        var types = new LinkedHashMap<String,Quota>();
        quotas.forEach((key,value) -> types.put(key,new Quota(value,score)));
        Map<String,BigDecimal> ratios = new LinkedHashMap<>();
        if (input.easyRatio() == null && input.mediumRatio() == null && input.hardRatio() == null) {
            // Without stated difficulty requirements derive a feasible histogram from the authorized pool.
            var counts = new HashMap<String,Integer>();
            for (var entry : quotas.entrySet()) {
                var available = questions.stream().filter(q -> q.getQuestionType().equals(entry.getKey()))
                        .sorted(Comparator.comparing(Question::getId)).limit(entry.getValue()).toList();
                if (available.size() != entry.getValue())
                    throw invalid(entry.getKey() + " 题量不足，还缺 " + (entry.getValue() - available.size()) + " 道。");
                available.forEach(q -> counts.merge(q.getDifficulty(),1,Integer::sum));
            }
            BigDecimal left = BigDecimal.valueOf(100);
            for (String level : List.of("EASY","MEDIUM")) {
                BigDecimal partial = BigDecimal.valueOf(100L * counts.getOrDefault(level,0))
                        .divide(BigDecimal.valueOf(total),8,RoundingMode.DOWN);
                ratios.put(level,partial);
                left = left.subtract(partial);
            }
            ratios.put("HARD",left);
        } else {
            ratios.put("EASY",Objects.requireNonNullElse(input.easyRatio(),BigDecimal.ZERO));
            ratios.put("MEDIUM",Objects.requireNonNullElse(input.mediumRatio(),BigDecimal.ZERO));
            ratios.put("HARD",Objects.requireNonNullElse(input.hardRatio(),BigDecimal.ZERO));
            if (ratios.values().stream().reduce(BigDecimal.ZERO,BigDecimal::add).compareTo(BigDecimal.ONE)==0)
                ratios.replaceAll((key,value) -> value.movePointRight(2));
        }
        var candidates = questions.stream().map(q -> new Candidate(q.getId(),q.getQuestionType(),q.getDifficulty(),
                q.getCatalogNodeId(),q.getValidKnowledgeNodeIds(),0)).toList();
        Rules rules = new Rules("GENERATE",input.totalScore(),types,ratios,null,input.knowledgeNodeIds(),
                null,null,null,null,null,true,true,null,null,null);
        Result result = new PaperSelection(rules,candidates,Map.of()).solve();
        if (!result.feasible()) throw invalid(String.join(" ",result.messages()));
        ExamPaper paper = new ExamPaper();
        if (courseId == null) paper.setClassId(input.classId());
        else paper.setCourseId(courseId);
        if (input.paperTitle() == null || input.paperTitle().isBlank() || input.paperTitle().length() > 160)
            throw invalid("试卷名称须为 1 到 160 个字符。");
        paper.setPaperTitle(input.paperTitle());
        paper.setGenerateType("AUTO");
        paper.setDurationMinutes(duration(input.durationMinutes()));
        paper.setCreatedBy(teacher);
        paper.setTotalScore(result.summary().totalScore());
        paper.setRuleJson(QuestionRules.json(Map.of("singleCount",quotas.getOrDefault("SINGLE",0),"rule",rules)));
        paper.setSummaryJson(QuestionRules.json(result.summary()));
        ExamPaper saved = papers.save(paper);
        Map<Long,Question> byId = questions.stream().collect(Collectors.toMap(Question::getId,q -> q));
        int order = 0;
        for (Row item : result.questions()) {
            Question q = byId.get(item.id());
            ExamPaperQuestion link = new ExamPaperQuestion();
            link.setPaperId(saved.getId());
            link.setQuestionId(q.getId());
            link.setSortOrder(++order);
            link.setQuestionScore(item.questionScore());
            link.setKnowledgeNodeIdsJson(QuestionRules.json(q.getValidKnowledgeNodeIds()));
            link.setQuestionSnapshotJson(PaperKnowledgeService.capture(q));
            items.save(link);
        }
        return saved;
    }

    static int duration(Integer value) {
        if (value == null) return 90;
        if (value < 1 || value > 1440) throw invalid("考试时长应为 1 至 1440 分钟。");
        return value;
    }
}
