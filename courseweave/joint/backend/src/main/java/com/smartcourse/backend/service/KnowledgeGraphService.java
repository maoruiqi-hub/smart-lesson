package com.smartcourse.backend.service;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.dto.ApiRequests.CreateKnowledgeEdgeRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateKnowledgeEdgeRequest;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every graph writer locks the same course row before checking identity, edges or usage. */
@Service
@Transactional
public class KnowledgeGraphService {
    private final CourseRepository courses;
    private final CourseChapterRepository chapters;
    private final KnowledgeNodeRepository nodes;
    private final KnowledgeEdgeRepository edges;
    private final KnowledgeUsageService usage;
    private final PythonCourseService course;
    private final ClassAccess access;

    public KnowledgeGraphService(CourseRepository courses, CourseChapterRepository chapters,
            KnowledgeNodeRepository nodes, KnowledgeEdgeRepository edges, KnowledgeUsageService usage,
            PythonCourseService course, ClassAccess access) {
        this.courses = courses;
        this.chapters = chapters;
        this.nodes = nodes;
        this.edges = edges;
        this.usage = usage;
        this.course = course;
        this.access = access;
    }

    public static final class Form {
        public Long courseId, catalogNodeId, parentId;
        public String nodeName, nodeCode, description, difficulty, status;
        public List<Long> prerequisiteIds, relatedIds;
        private boolean parentSupplied;
        @JsonSetter("parentId")
        public void setParentId(Long id) { parentSupplied = true; parentId = id; }
    }

    static String normalized(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFKC).replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    static String difficulty(String value) {
        return switch (value == null ? "" : value.trim()) {
            case "入门", "EASY" -> "入门";
            case "基础", "MEDIUM", "" -> "基础";
            case "进阶", "HARD" -> "进阶";
            case "综合" -> "综合";
            default -> throw new BusinessException(400, "请选择入门、基础、进阶或综合");
        };
    }

    Course lockCourse() {
        return courses.lockByCode(PythonCourseService.CODE).filter(c -> "ACTIVE".equals(c.getStatus()))
                .orElseThrow(() -> new BusinessException(409, "正式课程尚未启用"));
    }

    Graph editable() {
        course.requireEditor(access.teacherId());
        return new Graph(lockCourse().getId());
    }

    public KnowledgeNode save(Long id, Form form) {
        return editable().save(id,form,"MANUAL");
    }

    public record DraftInput(Long courseId, Long catalogNodeId, AiKnowledgeGraphDraft draft) {}

    // Persist a user-reviewed draft in one transaction. This path never calls an AI service.
    public Map<String,Long> saveDraft(DraftInput input) {
        Graph g = editable();
        if (!g.byId.isEmpty()) throw new BusinessException(409,"课程已有知识点，请刷新图谱");
        var draft = input.draft();
        if (!g.cid.equals(input.courseId()) || !g.catalog.containsKey(input.catalogNodeId()))
            throw new BusinessException(400,"请选择当前课程的有效章节");
        if (draft == null || draft.nodes() == null || draft.nodes().isEmpty() || draft.edges() == null)
            throw new BusinessException(400,"请核对草稿中的知识点和关系");
        Map<String,Long> ids = new LinkedHashMap<>();
        for (var item : draft.nodes()) {
            if (item == null || item.code() == null || item.code().isBlank() || ids.containsKey(item.code()))
                throw new BusinessException(400,"草稿中的编码为空或重复");
            Form f = new Form();
            f.catalogNodeId = input.catalogNodeId();
            f.nodeName = item.name();
            f.nodeCode = item.code();
            f.description = item.description();
            f.difficulty = item.difficulty();
            f.status = "DRAFT";
            ids.put(item.code(), g.save(null,f,"AI").getId());
        }
        for (var edge : draft.edges()) {
            if (edge == null || !ids.containsKey(edge.sourceCode()) || !ids.containsKey(edge.targetCode()))
                throw new BusinessException(400,"草稿引用了不存在的知识点");
            g.add(ids.get(edge.sourceCode()),ids.get(edge.targetCode()),edge.relationType(),
                    edge.weight() == null ? null : BigDecimal.valueOf(edge.weight()),"AI");
        }
        for (var item : draft.nodes()) {
            if (item.parentCode() == null || item.parentCode().isBlank()) continue;
            Long parent = ids.get(item.parentCode()), child = ids.get(item.code());
            if (parent == null) throw new BusinessException(400,"草稿的父知识点不存在");
            if (!parent.equals(g.node(child).getParentId())) g.add(parent,child,"CONTAINS",null,"AI");
        }
        return ids;
    }

    public KnowledgeNode changeChapter(Long id, Long previous, Long chapter) {
        Graph graph = editable();
        KnowledgeNode n = graph.node(id);
        if (!Objects.equals(previous, n.getCatalogNodeId()))
            throw new BusinessException(409,"知识点已更换章节，请刷新后重试");
        if (chapter == null) {
            if ("CONFIRMED".equals(n.getStatus()))
                throw new BusinessException(409,"已确认知识点需要所属章节，请改用移动到其他章节");
            n.setCatalogNodeId(null);
            return n;
        }
        Form f = new Form();
        f.catalogNodeId = chapter;
        return graph.save(id, f, "MANUAL");
    }

    public KnowledgeEdge createEdge(CreateKnowledgeEdgeRequest request) {
        Graph g = editable();
        return g.add(request.sourceNodeId(), request.targetNodeId(), request.relationType(), request.weight(), "MANUAL");
    }

    public KnowledgeEdge updateEdge(Long id, UpdateKnowledgeEdgeRequest request) {
        Graph g = editable();
        KnowledgeEdge edge = g.edge(id);
        if (request.relationType() != null && !edge.getRelationType().equals(request.relationType())) {
            g.detach(edge);
            g.connect(edge, edge.getSourceNodeId(), edge.getTargetNodeId(), request.relationType());
        }
        if (request.weight() != null) edge.setWeight(weight(request.weight()));
        return edge;
    }

    public void deleteEdge(Long id) {
        Graph g = editable();
        g.detach(g.edge(id));
    }

    public void deleteNode(Long id) {
        Graph graph = editable();
        KnowledgeNode n = graph.node(id);
        if (usage.referenced(id))
            throw new BusinessException(409,"已有题目、资源、任务或试卷引用该知识点，请改用停用以保留历史记录");
        for (var e : new ArrayList<>(graph.links)) {
            if (id.equals(e.getSourceNodeId()) || id.equals(e.getTargetNodeId())) graph.detach(e);
        }
        n.setDeleted(true);
        n.setParentId(null);
        for (var child : graph.byId.values()) {
            if (id.equals(child.getParentId())) child.setParentId(null);
        }
        graph.levels();
    }

    private static BigDecimal weight(BigDecimal w) {
        if (w == null) return BigDecimal.ONE;
        if (w.signum() < 0 || w.compareTo(new BigDecimal("999.99")) > 0)
            throw new BusinessException(400, "关系权重超出范围");
        return w;
    }

    /** One mutable graph per transaction. A batch of seed entries reuses the same in-memory indexes. */
    final class Graph {
        final Long cid;
        final Map<Long, KnowledgeNode> byId = new LinkedHashMap<>();
        final List<KnowledgeEdge> links = new ArrayList<>();
        final Map<Long, CourseChapter> catalog = new LinkedHashMap<>();

        Graph(Long courseId) {
            cid = courseId;
            nodes.findByCourseIdAndDeletedFalse(cid).forEach(n -> byId.put(n.getId(), n));
            if (!byId.isEmpty()) edges.findBySourceNodeIdInAndDeletedFalse(byId.keySet()).stream()
                    .filter(e -> byId.containsKey(e.getTargetNodeId())).forEach(links::add);
            chapters.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(cid).forEach(c -> catalog.put(c.getId(),c));
        }

        KnowledgeNode node(Long id) {
            KnowledgeNode n = byId.get(id);
            if (n == null || Boolean.TRUE.equals(n.getDeleted())) throw new BusinessException(404,"当前课程中未找到该知识点");
            return n;
        }

        KnowledgeEdge edge(Long id) {
            return links.stream().filter(e -> e.getId().equals(id)).findFirst()
                    .orElseThrow(() -> new BusinessException(404,"当前课程中未找到该关系"));
        }

        KnowledgeNode save(Long id, Form f, String source) {
            if (f.courseId != null && !cid.equals(f.courseId)) throw new BusinessException(400,"知识点不属于当前课程");
            KnowledgeNode n = id == null ? new KnowledgeNode() : node(id);
            if (id == null) {
                n.setCourseId(cid);
                n.setSourceType(source);
                n.setLevel(1);
                n.setStatus("CONFIRMED");
            }
            if (f.status != null) {
                if (!Set.of("DRAFT","CONFIRMED","DISABLED").contains(f.status))
                    throw new BusinessException(400,"知识点状态无效");
                if (id != null && "DRAFT".equals(f.status) && !"DRAFT".equals(n.getStatus()) && usage.referenced(id))
                    throw new BusinessException(409,"已有引用的知识点只能停用，不能退回草稿");
                n.setStatus(f.status);
            }
            if (f.nodeName != null) n.setNodeName(f.nodeName.strip());
            String name = n.getNodeName();
            if (name == null || normalized(name).isBlank() || name.length() > 128)
                throw new BusinessException(400,"知识点名称不能为空且不能超过 128 个字符");
            if (f.catalogNodeId != null) n.setCatalogNodeId(f.catalogNodeId);
            Long chapter = n.getCatalogNodeId();
            if (chapter == null && "CONFIRMED".equals(n.getStatus()) || chapter != null && !catalog.containsKey(chapter))
                throw new BusinessException(400,"请选择当前课程的有效章节");
            String code = f.nodeCode == null || f.nodeCode.isBlank() ? n.getNodeCode() : f.nodeCode.strip().toUpperCase(Locale.ROOT);
            if (code == null || code.isBlank()) code = nextCode();
            if (code.matches("PY-CATALOG-[0-9]+") && !code.equalsIgnoreCase(n.getNodeCode()))
                throw new BusinessException(400,"该编码段由章节导入功能使用，请更换知识点编码");
            if (!code.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")) throw new BusinessException(400,"知识点编码可使用字母、数字、点、连字符和下划线");
            for (KnowledgeNode existing : byId.values()) {
                if (existing == n) continue;
                if (code.equalsIgnoreCase(existing.getNodeCode())) throw new BusinessException(409,"该知识点编码已存在");
                if (Objects.equals(chapter,existing.getCatalogNodeId()) && normalized(name).equals(normalized(existing.getNodeName())))
                    throw new BusinessException(409,"该章节已有同名知识点");
            }
            n.setNodeCode(code);
            n.setDifficulty(difficulty(f.difficulty == null ? n.getDifficulty() : f.difficulty));
            if (f.description != null) {
                if (f.description.length()>4000) throw new BusinessException(400,"知识点说明过长");
                n.setDescription(f.description.strip());
            }
            if (id == null) {
                n = nodes.save(n);
                byId.put(n.getId(), n);
            }
            if ((f.parentSupplied || f.parentId != null) && !Objects.equals(n.getParentId(), f.parentId)) {
                Long child = n.getId();
                links.stream().filter(e -> "CONTAINS".equals(e.getRelationType()) && child.equals(e.getTargetNodeId()))
                        .toList().forEach(this::detach);
                n.setParentId(null);
                if (f.parentId != null) add(f.parentId,child,"CONTAINS",null,source);
                else levels();
            }
            sync(n.getId(), f.prerequisiteIds, "PREREQUISITE");
            sync(n.getId(), f.relatedIds, "RELATED");
            return n;
        }

        private String nextCode() {
            Set<String> used = byId.values().stream().map(KnowledgeNode::getNodeCode).filter(Objects::nonNull)
                    .map(s -> s.toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
            int i = 1;
            while (used.contains("PY-M-" + i)) i++;
            return "PY-M-" + i;
        }

        private void sync(Long id, List<Long> requested, String type) {
            if (requested == null) return;
            Set<Long> remaining = new LinkedHashSet<>(requested);
            if (remaining.size() != requested.size()) throw new BusinessException(400,"知识点关系重复");
            for (var e : new ArrayList<>(links)) {
                if (!type.equals(e.getRelationType())) continue;
                Long other = id.equals(e.getTargetNodeId()) ? e.getSourceNodeId()
                        : "RELATED".equals(type) && id.equals(e.getSourceNodeId()) ? e.getTargetNodeId() : null;
                if (other != null && !remaining.remove(other)) detach(e);
            }
            for (Long from : remaining) add(from,id,type,null,"MANUAL");
        }

        KnowledgeEdge add(Long from, Long to, String type, BigDecimal w, String source) {
            KnowledgeEdge e = new KnowledgeEdge();
            e.setSourceType(source);
            e.setWeight(weight(w));
            connect(e,from,to,type);
            return edges.save(e);
        }

        void connect(KnowledgeEdge edge, Long from, Long to, String type) {
            if (type == null || !Set.of("RELATED","PREREQUISITE","CONTAINS").contains(type))
                throw new BusinessException(400,"关系类型无效");
            KnowledgeNode a = node(from), b = node(to);
            if (from.equals(to)) throw new BusinessException(400,"不能将知识点与自身关联");
            if ("DISABLED".equals(a.getStatus()) || "DISABLED".equals(b.getStatus()))
                throw new BusinessException(409,"已停用的知识点不能新增关系");
            boolean related = "RELATED".equals(type);
            for (var e : links) {
                if (!type.equals(e.getRelationType())) continue;
                if (from.equals(e.getSourceNodeId()) && to.equals(e.getTargetNodeId())
                        || related && from.equals(e.getTargetNodeId()) && to.equals(e.getSourceNodeId()))
                    throw new BusinessException(409,"该知识点关系已存在");
            }
            if (!related && reachable(to,from,type)) throw new BusinessException(409,"添加后将形成循环依赖，请重新选择知识点");
            if ("CONTAINS".equals(type)) {
                if (b.getParentId() != null && !from.equals(b.getParentId())) throw new BusinessException(409,"已有父知识点，请先调整父节点");
                b.setParentId(from);
                levels();
            }
            edge.setSourceNodeId(related ? Math.min(from,to) : from);
            edge.setTargetNodeId(related ? Math.max(from,to) : to);
            edge.setRelationType(type);
            edge.setDeleted(false);
            links.add(edge);
        }

        void detach(KnowledgeEdge e) {
            links.remove(e);
            e.setDeleted(true);
            if ("CONTAINS".equals(e.getRelationType())) {
                node(e.getTargetNodeId()).setParentId(null);
                levels();
            }
        }

        boolean reachable(Long start, Long target, String type) {
            Map<Long, List<Long>> outgoing = new HashMap<>();
            for (var e : links) if (type.equals(e.getRelationType()))
                outgoing.computeIfAbsent(e.getSourceNodeId(), k -> new ArrayList<>()).add(e.getTargetNodeId());
            Deque<Long> queue = new ArrayDeque<>();
            queue.add(start);
            Set<Long> seen = new HashSet<>();
            while (!queue.isEmpty()) {
                Long current = queue.removeFirst();
                if (current.equals(target)) return true;
                if (seen.add(current)) queue.addAll(outgoing.getOrDefault(current,List.of()));
            }
            return false;
        }

        void levels() {
            for (var n : byId.values()) {
                int depth = 1;
                for (Long p=n.getParentId(); p!=null; p=node(p).getParentId()) {
                    if (++depth > byId.size()) throw new BusinessException(409,"父子关系不能形成循环");
                }
                n.setLevel(depth);
            }
        }
    }
}
