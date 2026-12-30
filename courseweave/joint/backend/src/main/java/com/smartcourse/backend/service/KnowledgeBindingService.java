package com.smartcourse.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.KnowledgeNode;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.entity.QuestionKnowledge;
import com.smartcourse.backend.repository.CourseRepository;
import com.smartcourse.backend.repository.KnowledgeNodeRepository;
import com.smartcourse.backend.repository.QuestionKnowledgeRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Validation shared by the question join table and the three JSON-backed business objects. */
@Service
public class KnowledgeBindingService {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final CourseRepository courses;
    private final PythonCourseService course;
    private final KnowledgeNodeRepository nodes;
    private final QuestionKnowledgeRepository links;

    public KnowledgeBindingService(CourseRepository courses, PythonCourseService course,
                                   KnowledgeNodeRepository nodes, QuestionKnowledgeRepository links) {
        this.courses = courses;
        this.course = course;
        this.nodes = nodes;
        this.links = links;
    }

    /** Acquire the same lock used by graph edits before the transaction's first business read. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lock() {
        courses.lockByCode(PythonCourseService.CODE).filter(c -> "ACTIVE".equals(c.getStatus()))
                .orElseThrow(() -> new BusinessException(409, "课程尚未初始化"));
    }

    public Directory directory() {
        Long courseId = course.courseId();
        Map<Long, KnowledgeNode> byId = nodes.findWithValidChapter(courseId).stream()
                .filter(n -> courseId.equals(n.getCourseId()) && Boolean.FALSE.equals(n.getDeleted()))
                .collect(Collectors.toMap(KnowledgeNode::getId, n -> n));
        return new Directory(byId);
    }

    public record Directory(Map<Long, KnowledgeNode> byId) {
        public boolean valid(Long id) {
            KnowledgeNode node = byId.get(id);
            return node != null && "CONFIRMED".equals(node.getStatus());
        }

        public List<Long> validate(List<Long> submitted, Collection<Long> existing, boolean required) {
            List<Long> ids = submitted == null ? List.of() : submitted.stream().distinct().toList();
            for (Long id : ids) {
                KnowledgeNode node = id == null ? null : byId.get(id);
                if (node == null || !(valid(id) || ("DISABLED".equals(node.getStatus()) && existing.contains(id)))) {
                    throw new BusinessException(400, "知识点不存在、已停用、未确认或不属于当前课程，请重新选择。");
                }
            }
            if (required && ids.stream().noneMatch(this::valid)) {
                throw new BusinessException(400, "请至少关联一个知识点。");
            }
            return ids;
        }

        public void display(Question question, List<Long> ids) {
            List<String> names = ids.stream().map(id -> byId.containsKey(id) ? byId.get(id).getNodeName() : "待核对").toList();
            question.displayKnowledge(ids, names, ids.stream().filter(this::valid).toList(),
                    ids.stream().filter(id -> !valid(id)).toList());
        }
    }

    public Map<Long, List<Long>> questionNodes(Collection<Long> questionIds) {
        if (questionIds.isEmpty()) return Map.of();
        Map<Long, Set<Long>> seen = new LinkedHashMap<>();
        links.findByQuestionIdIn(questionIds).stream()
                .sorted(Comparator.comparing(QuestionKnowledge::getId, Comparator.nullsLast(Long::compareTo)))
                .forEach(link -> seen.computeIfAbsent(link.getQuestionId(), key -> new LinkedHashSet<>()).add(link.getNodeId()));
        Map<Long, List<Long>> result = new HashMap<>();
        seen.forEach((id, set) -> result.put(id, List.copyOf(set)));
        return result;
    }

    public void displayQuestions(List<Question> questions) {
        if (questions.isEmpty()) return;
        var ids = questionNodes(questions.stream().map(Question::getId).toList());
        var directory = directory();
        questions.forEach(q -> directory.display(q, ids.getOrDefault(q.getId(), List.of())));
    }

    public void restrictCandidates(List<Question> candidates, List<Long> requested) {
        var filter = optional(requested, null);
        displayQuestions(candidates);
        candidates.removeIf(q -> !QuestionRules.usable(q)
                || q.getValidKnowledgeNodeIds().isEmpty() || !matches(q.getValidKnowledgeNodeIds(), filter));
    }

    public void saveQuestion(Question question, List<Long> submitted, boolean created) {
        var directory = directory();
        var original = created ? List.<Long>of() : questionNodes(List.of(question.getId()))
                .getOrDefault(question.getId(), List.of());
        if (!created && submitted == null) {
            directory.display(question, original);
            return;
        }
        var selected = directory.validate(submitted, original, !"DRAFT".equals(question.getStatus()));
        if (!selected.equals(original)) {
            if (!created) links.deleteByQuestionId(question.getId());
            append(question.getId(), selected);
        }
        directory.display(question, selected);
    }

    public int supplement(List<Long> questionIds, List<Long> submitted) {
        var selected = directory().validate(submitted, List.of(), true);
        var original = questionNodes(questionIds);
        int changed = 0;
        for (Long questionId : questionIds) {
            var existing = original.getOrDefault(questionId, List.of());
            var extra = selected.stream().filter(id -> !existing.contains(id)).toList();
            if (!extra.isEmpty()) {
                append(questionId, extra);
                changed++;
            }
        }
        return changed;
    }

    void append(Long questionId, List<Long> nodeIds) {
        for (Long id : nodeIds) {
            QuestionKnowledge link = new QuestionKnowledge();
            link.setQuestionId(questionId);
            link.setNodeId(id);
            link.setRelevance(BigDecimal.ONE);
            link.setCreatedAt(LocalDateTime.now());
            links.save(link);
        }
    }

    // Resolve omitted updates against the persisted binding. Only drafts may have no current point.
    public List<Long> forTask(List<Long> submitted, String previous, String status) {
        List<Long> old = parse(previous);
        List<Long> chosen = submitted == null ? old : submitted;
        if ("DRAFT".equals(status) && chosen.isEmpty()) return submitted;
        var valid = directory().validate(chosen, old, !"DRAFT".equals(status));
        return submitted == null ? null : valid;
    }

    public List<Long> optional(List<Long> submitted, String originalJson) {
        if (submitted == null || submitted.isEmpty()) return submitted;
        return directory().validate(submitted, parse(originalJson), false);
    }

    public static boolean matches(List<Long> ids, List<Long> filter) {
        return filter == null || filter.isEmpty() || !Collections.disjoint(ids, filter);
    }

    public static boolean matches(String json, List<Long> filter) {
        return filter == null || filter.isEmpty() || matches(parse(json), filter);
    }

    public static List<Long> parse(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            JsonNode value = JSON.readTree(json);
            if (value.isTextual()) value = JSON.readTree(value.asText());
            if (!value.isArray()) return List.of();
            Set<Long> ids = new LinkedHashSet<>();
            for (JsonNode item : value) {
                if (!item.isIntegralNumber() || !item.canConvertToLong() || item.longValue() < 1) return List.of();
                ids.add(item.longValue());
            }
            return List.copyOf(ids);
        } catch (java.io.IOException malformed) {
            // Unknown historical data must never be interpreted as a valid association.
            return List.of();
        }
    }
}
