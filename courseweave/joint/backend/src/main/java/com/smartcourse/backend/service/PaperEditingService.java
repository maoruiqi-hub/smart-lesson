package com.smartcourse.backend.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.repository.ExamPaperQuestionRepository;
import com.smartcourse.backend.repository.ExamPaperRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PaperEditingService {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Entry(Long id, BigDecimal questionScore, BigDecimal score, String updatedAt) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Form(String paperTitle, Integer durationMinutes, String instructions, String generateType,
                       String status, Integer revision, BigDecimal totalScore, Long classId, List<Entry> questions,
                       PaperSelection.Rules rule) {}

    private final ExamPaperRepository papers;
    private final ExamPaperQuestionRepository items;
    private final LearningTaskRepository tasks;
    private final PaperKnowledgeService knowledge;
    private final KnowledgeBindingService bindings;
    private final PaperGenerationService generation;
    private final PythonCourseService course;
    private final ClassAccess access;
    private static final ObjectMapper JSON = new ObjectMapper()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);

    public PaperEditingService(ExamPaperRepository papers, ExamPaperQuestionRepository items,
                               LearningTaskRepository tasks, PaperKnowledgeService knowledge,
                               KnowledgeBindingService bindings, PaperGenerationService generation,
                               PythonCourseService course, ClassAccess access) {
        this.papers = papers;
        this.items = items;
        this.tasks = tasks;
        this.knowledge = knowledge;
        this.bindings = bindings;
        this.generation = generation;
        this.course = course;
        this.access = access;
    }

    private static BusinessException invalid(String message) { return new BusinessException(400,message); }

    public static Form parse(Map<String,Object> fields) {
        try { return JSON.convertValue(fields,Form.class); }
        catch (IllegalArgumentException error) { throw invalid("试卷参数格式错误，请核对题号、分值和规则。"); }
    }

    public static PaperSelection.Rules parseRules(Map<String,Object> fields) {
        try { return JSON.convertValue(fields,PaperSelection.Rules.class); }
        catch (IllegalArgumentException error) { throw invalid("规则格式错误，题号和题量必须为整数。"); }
    }

    private ExamPaper owned(Long id) {
        Long user = access.teacherId(), cid = course.courseId();
        var classes = access.classIds();
        return papers.findById(id).filter(p -> !Boolean.TRUE.equals(p.getDeleted()) &&
                TeachingScope.ownsCourseItem(user,cid,classes,p.getCreatedBy(),p.getCourseId(),p.getClassId()))
                .orElseThrow(() -> new BusinessException(404,"试卷不存在或无权编辑。"));
    }

    public ExamPaper copy(Long id) {
        bindings.lock();
        ExamPaper original = owned(id);
        List<Entry> rows = items.findByPaperIdOrderBySortOrderAsc(id).stream()
                .map(i -> new Entry(i.getQuestionId(),i.getQuestionScore(),null,null)).toList();
        String title = original.getPaperTitle();
        PaperSelection.Rules rule = null;
        if ("AUTO".equals(original.getGenerateType()) && original.getRuleJson() != null) {
            try {
                var stored = JSON.readTree(original.getRuleJson());
                if (stored.has("rule")) stored = stored.get("rule");
                if (stored.has("types")) rule = JSON.treeToValue(stored,PaperSelection.Rules.class);
            } catch (java.io.IOException e) {
                throw invalid("自动组卷规则损坏，请重新创建试卷。");
            }
        }
        return save(null,new Form(title.substring(0,Math.min(title.length(),152))+"（副本）",
                original.getDurationMinutes(),original.getInstructions(),rule == null ? "MANUAL" : "AUTO",
                "DRAFT",null,null,null,rows,rule));
    }

    public ExamPaper save(Long id, Form form) {
        Long teacher = access.teacherId();
        bindings.lock();
        if (form.classId()!=null) access.manage(form.classId());
        ExamPaper paper = id == null ? new ExamPaper() : owned(id);
        if (id != null) {
            if (!"DRAFT".equals(paper.getStatus()) || !tasks.findByPaperIdAndDeletedFalse(id).isEmpty())
                throw new BusinessException(409,"仅能编辑未使用的草稿，请复制试卷。");
            if (!paper.getRevision().equals(form.revision()))
                throw new BusinessException(409,"草稿已更新，请刷新后再保存。");
        }
        String mode = Objects.requireNonNullElse(form.generateType(),"MANUAL");
        String status = Objects.requireNonNullElse(form.status(),"DRAFT".equals(mode) ? "DRAFT" : "READY");
        if ("DRAFT".equals(mode)) mode = "MANUAL";
        if (!Set.of("MANUAL","AUTO").contains(mode) || !Set.of("DRAFT","READY").contains(status))
            throw invalid("组卷方式或试卷状态无效。");
        String title = Objects.requireNonNullElse(form.paperTitle(),"未命名试卷").strip();
        if (title.isBlank() || title.length() > 160) throw invalid("试卷名称须为 1 到 160 个字符。");
        if (form.instructions()!=null && form.instructions().length()>8000) throw invalid("试卷说明不能超过 8000 字。");
        int duration = PaperGenerationService.duration(form.durationMinutes());
        if (form.questions() == null || form.questions().isEmpty() || form.questions().size()>500)
            throw invalid("请为试卷选择 1 至 500 道题目。");
        Map<Long,BigDecimal> scores = new LinkedHashMap<>();
        for (Entry entry : form.questions()) {
            if (entry == null || entry.id()==null || entry.id()<1 || scores.containsKey(entry.id()))
                throw invalid("试卷题目编号无效或重复。");
            BigDecimal points = entry.questionScore()!=null ? entry.questionScore() : entry.score();
            if (points==null) points = BigDecimal.valueOf(5);
            if (!PaperSelection.validPoints(points)) throw invalid("题目 #" + entry.id() + " 需设置合法的正分值，最多两位小数。");
            scores.put(entry.id(),points);
        }
        BigDecimal total = scores.values().stream().reduce(BigDecimal.ZERO,BigDecimal::add);
        if (!PaperSelection.validPoints(total)) throw invalid("试卷总分不能大于 9999.99 分。");
        if (form.totalScore()!=null && form.totalScore().compareTo(total)!=0)
            throw invalid("各题分值合计 " + total + " 分，与提交的总分 " + form.totalScore() + " 分不一致。");
        String ruleJson = null, summaryJson = null;
        if ("AUTO".equals(mode)) {
            if (form.rule() == null) throw invalid("自动组卷缺少原始选题规则。");
            var rows = scores.entrySet().stream().map(e -> new PaperSelection.Row(e.getKey(),e.getValue())).toList();
            var rule = form.rule().validation(rows);
            var checked = generation.generate(rule);
            if (!checked.feasible() && "READY".equals(status))
                throw invalid(String.join(" ",checked.messages()));
            ruleJson = QuestionRules.json(rule);
            summaryJson = QuestionRules.json(checked.summary());
        }
        var versions = knowledge.prepare(scores.keySet());
        for (Entry e : form.questions()) {
            var version = versions.get(e.id());
            if (version == null || version.nodeIds().isEmpty() || version.content() == null)
                throw invalid("试卷快照不完整，未保存。");
            if (e.updatedAt() == null) continue;
            try {
                var expected = java.time.LocalDateTime.parse(e.updatedAt());
                if (!expected.equals(version.updatedAt()))
                    throw new BusinessException(409,"题目 #" + e.id() + " 有更新，请刷新题库并重新预览。");
            } catch (java.time.format.DateTimeParseException badTimestamp) {
                throw invalid("原题更新时间无效，请刷新题库。");
            }
        }
        // Keep the same paper and member row IDs across ordinary draft edits.
        Map<Long,ExamPaperQuestion> prior = new LinkedHashMap<>();
        if (id != null) {
            for (var item : items.findByPaperIdOrderBySortOrderAsc(id)) {
                if (prior.put(item.getQuestionId(),item) != null)
                    throw invalid("历史试卷含重复题目，请另行组卷。");
            }
        }
        paper.setCourseId(course.courseId());
        paper.setPaperTitle(title);
        paper.setGenerateType(mode);
        paper.setStatus(status);
        paper.setRevision(id == null ? 1 : paper.getRevision()+1);
        paper.setDurationMinutes(duration);
        paper.setInstructions(form.instructions());
        paper.setTotalScore(total);
        paper.setCreatedBy(teacher);
        paper.setRuleJson(ruleJson);
        paper.setSummaryJson(summaryJson);
        ExamPaper saved = papers.save(paper);
        int order = 0;
        for (var entry : scores.entrySet()) {
            Long key = entry.getKey();
            var item = prior.remove(key);
            if (item == null) item = new ExamPaperQuestion();
            item.setPaperId(saved.getId());
            item.setQuestionId(key);
            item.setQuestionScore(entry.getValue());
            item.setSortOrder(++order);
            item.setKnowledgeNodeIdsJson(QuestionRules.json(versions.get(key).nodeIds()));
            item.setQuestionSnapshotJson(versions.get(key).content());
            items.save(item);
        }
        if (!prior.isEmpty()) items.deleteAll(prior.values());
        return saved;
    }
}
