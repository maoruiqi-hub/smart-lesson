package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.entity.KnowledgeNode;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.repository.ExamPaperQuestionRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Frozen content is for the authorized teacher and grading services only. */
@Service
public class PaperKnowledgeService {
    private final KnowledgeBindingService bindings;
    private final QuestionRepository bank;
    private final ExamPaperQuestionRepository items;
    private final ClassAccess access;
    private final PythonCourseService course;

    public PaperKnowledgeService(KnowledgeBindingService bindings, QuestionRepository bank,
                                 ExamPaperQuestionRepository items, ClassAccess access, PythonCourseService course) {
        this.bindings = bindings;
        this.bank = bank;
        this.items = items;
        this.access = access;
        this.course = course;
    }

    public Map<Long, Question> authorizedQuestions(Collection<Long> questionIds) {
        if (questionIds.isEmpty()) return Map.of();
        Long teacher = access.teacherId();
        Long courseId = course.courseId();
        Set<Long> classes = access.classIds();
        return bank.findAllById(questionIds).stream()
                .filter(q -> QuestionRules.readable(q,teacher,courseId,classes))
                .collect(Collectors.toMap(Question::getId, q -> q));
    }

    public Map<Long, List<Long>> snapshots(Collection<Long> questionIds) {
        var questions = authorizedQuestions(questionIds);
        var current = bindings.questionNodes(questionIds);
        var directory = bindings.directory();
        Map<Long, List<Long>> result = new LinkedHashMap<>();
        for (Long id : questionIds) {
            Question question = questions.get(id);
            if (!QuestionRules.usable(question)) {
                throw new BusinessException(400, "题目不存在或尚未正式入库。");
            }
            List<Long> valid = current.getOrDefault(id, List.of()).stream().filter(directory::valid).toList();
            if (valid.isEmpty()) throw new BusinessException(400, "题目 " + id + " 未关联有效知识点，不能组卷。");
            result.put(id, valid);
        }
        return result;
    }

    private record Content(Long id, Long catalogNodeId, String questionType, String stem, String optionsJson,
                           String answerJson, String analysis, String difficulty, BigDecimal score, String codingLanguage,
                           String judgeConfigJson, List<Long> knowledgeNodeIds, List<String> knowledgeNodeNames) {}

    public static String capture(Question q) {
        List<Long> ids = q.getValidKnowledgeNodeIds();
        var names = ids.stream().map(id -> q.getKnowledgeNodeNames().get(q.getKnowledgeNodeIds().indexOf(id))).toList();
        // Match the database scale even when the question was created in this persistence context.
        return QuestionRules.json(new Content(q.getId(),q.getCatalogNodeId(),q.getQuestionType(),q.getStem(),
                q.getOptionsJson(),q.getAnswerJson(),q.getAnalysis(),q.getDifficulty(),q.getScore().setScale(2),
                q.getCodingLanguage(),q.getJudgeConfigJson(),ids,names));
    }

    public record Prepared(List<Long> nodeIds, String content, java.time.LocalDateTime updatedAt) {}

    /** Load one authorized version for timestamp validation and both snapshots. */
    public Map<Long,Prepared> prepare(Collection<Long> ids) {
        var questions = authorizedQuestions(ids);
        bindings.displayQuestions(new ArrayList<>(questions.values()));
        Map<Long,Prepared> frozen = new LinkedHashMap<>();
        for (var id : ids) {
            var question = questions.get(id);
            if (!QuestionRules.usable(question))
                throw new BusinessException(400,"题目不存在或尚未正式入库。");
            var nodes = question.getValidKnowledgeNodeIds();
            if (nodes.isEmpty()) throw new BusinessException(400,"题目 " + id + " 未关联有效知识点，不能组卷。");
            frozen.put(id,new Prepared(nodes,capture(question),question.getUpdatedAt()));
        }
        return frozen;
    }

    public Map<Long,String> contentSnapshots(Collection<Long> ids) {
        Map<Long,String> frozen = new LinkedHashMap<>();
        prepare(ids).forEach((id,version) -> frozen.put(id,version.content()));
        return frozen;
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    /** Never replace an existing but unreadable snapshot with the current question. */
    public Question freeze(ExamPaperQuestion item, Question current) {
        if (item.getQuestionSnapshotJson() == null) return current;
        try {
            Content c = JSON.readValue(item.getQuestionSnapshotJson(),Content.class);
            if (c == null || !item.getQuestionId().equals(c.id()) || c.knowledgeNodeIds() == null ||
                    c.knowledgeNodeNames() == null || c.knowledgeNodeNames().size() != c.knowledgeNodeIds().size() ||
                    !c.knowledgeNodeIds().equals(KnowledgeBindingService.parse(item.getKnowledgeNodeIdsJson())))
                throw new BusinessException(409,"试题与知识点版本不一致，请联系维护教师。");
            Question q = new Question();
            q.setId(c.id());
            q.setCatalogNodeId(c.catalogNodeId());
            q.setQuestionType(c.questionType());
            q.setStem(c.stem());
            q.setOptionsJson(c.optionsJson());
            q.setAnswerJson(c.answerJson());
            q.setAnalysis(c.analysis());
            q.setDifficulty(c.difficulty());
            q.setScore(c.score());
            q.setCodingLanguage(c.codingLanguage());
            q.setJudgeConfigJson(c.judgeConfigJson());
            q.setStatus("PUBLISHED");
            q.displayKnowledge(c.knowledgeNodeIds(),c.knowledgeNodeNames(),c.knowledgeNodeIds(),List.of());
            return q;
        } catch (java.io.IOException error) {
            throw new BusinessException(409,"无法读取试题版本，请联系维护教师。");
        }
    }

    public Map<Long, List<Long>> nodeIds(List<ExamPaperQuestion> relations) {
        var legacyIds = relations.stream().filter(item -> item.getKnowledgeNodeIdsJson() == null)
                .map(ExamPaperQuestion::getQuestionId).distinct().toList();
        var current = bindings.questionNodes(legacyIds);
        Map<Long, List<Long>> result = new LinkedHashMap<>();
        for (ExamPaperQuestion item : relations) {
            result.put(item.getId(), item.getKnowledgeNodeIdsJson() == null
                    ? current.getOrDefault(item.getQuestionId(), List.of())
                    : KnowledgeBindingService.parse(item.getKnowledgeNodeIdsJson()));
        }
        return result;
    }

    public Set<Long> matchingPapers(List<Long> paperIds, List<Long> filter) {
        if (paperIds.isEmpty()) return Set.of();
        var relations = items.findByPaperIdInOrderBySortOrderAsc(paperIds);
        var linked = nodeIds(relations);
        return relations.stream().filter(r -> KnowledgeBindingService.matches(linked.get(r.getId()), filter))
                .map(ExamPaperQuestion::getPaperId).collect(Collectors.toSet());
    }

    public record NodeCoverage(Long id, String nodeName, Long catalogNodeId, int questionCount, String status) {}
    public record QuestionCoverage(Long questionId, BigDecimal questionScore, Integer sortOrder,
                                   List<Long> knowledgeNodeIds, List<Long> validKnowledgeNodeIds, boolean hasSnapshot) {}
    public record Coverage(Long paperId, int questionCount, BigDecimal totalScore, int knowledgeCount,
                           List<Long> chapterIds, int unlinkedQuestionCount, boolean hasSnapshot,
                           List<NodeCoverage> nodes, List<QuestionCoverage> questions) {}

    public Coverage coverage(ExamPaper paper) {
        var relations = items.findByPaperIdOrderBySortOrderAsc(paper.getId());
        var ids = nodeIds(relations);
        var authorized = authorizedQuestions(relations.stream().map(ExamPaperQuestion::getQuestionId).distinct().toList());
        var directory = bindings.directory();
        List<QuestionCoverage> rows = new ArrayList<>();
        Map<Long, Integer> counts = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        int unlinked = 0;
        for (var relation : relations) {
            if (!authorized.containsKey(relation.getQuestionId())) throw ClassAccess.denied();
            List<Long> linked = ids.get(relation.getId());
            List<Long> valid = linked.stream().filter(directory::valid).toList();
            if (valid.isEmpty()) unlinked++;
            for (Long id : linked) {
                KnowledgeNode node = directory.byId().get(id);
                if (node != null && (directory.valid(id) || "DISABLED".equals(node.getStatus()))) {
                    counts.merge(id, 1, Integer::sum);
                }
            }
            BigDecimal score = relation.getQuestionScore() == null ? BigDecimal.ZERO : relation.getQuestionScore();
            total = total.add(score);
            rows.add(new QuestionCoverage(relation.getQuestionId(), score, relation.getSortOrder(), linked, valid,
                    relation.getKnowledgeNodeIdsJson() != null));
        }
        List<NodeCoverage> nodes = new ArrayList<>();
        counts.forEach((id, count) -> {
            KnowledgeNode node = directory.byId().get(id);
            nodes.add(new NodeCoverage(id, node.getNodeName(), node.getCatalogNodeId(), count, node.getStatus()));
        });
        List<Long> chapters = nodes.stream().map(NodeCoverage::catalogNodeId).filter(Objects::nonNull).distinct().toList();
        return new Coverage(paper.getId(), rows.size(), total, counts.size(), chapters, unlinked,
                !rows.isEmpty() && rows.stream().allMatch(QuestionCoverage::hasSnapshot), nodes, rows);
    }

    /** Only called for new exam assignments, paper replacements and draft publication. */
    public List<Long> publishing(Long paperId) {
        var relations = items.findByPaperIdOrderBySortOrderAsc(paperId);
        if (relations.isEmpty()) throw new BusinessException(400, "试卷未包含题目。");
        var questions = authorizedQuestions(relations.stream().map(ExamPaperQuestion::getQuestionId).distinct().toList());
        var directory = bindings.directory();
        Set<Long> result = new LinkedHashSet<>();
        for (var item : relations) {
            Question question = questions.get(item.getQuestionId());
            if (!QuestionRules.usable(question)) {
                throw new BusinessException(400, "试卷包含不可用题目，请重新组卷。");
            }
            if (item.getKnowledgeNodeIdsJson() == null || item.getQuestionSnapshotJson() == null) {
                throw new BusinessException(400, "历史试卷缺少知识点快照，请重新组卷后发布。");
            }
            List<Long> ids = KnowledgeBindingService.parse(item.getKnowledgeNodeIdsJson());
            if (!QuestionRules.usable(freeze(item,question)))
                throw new BusinessException(400, "试题快照不完整，请重新组卷。");
            if (ids.isEmpty() || !ids.stream().allMatch(directory::valid)) {
                throw new BusinessException(400, "试卷第 " + item.getSortOrder() + " 题缺少有效知识点或含停用知识点，请重新组卷。");
            }
            result.addAll(ids);
        }
        return List.copyOf(result);
    }
}
