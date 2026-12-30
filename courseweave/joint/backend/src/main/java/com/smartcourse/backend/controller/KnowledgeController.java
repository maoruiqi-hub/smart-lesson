package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.CreateKnowledgeEdgeRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateKnowledgeEdgeRequest;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.*;
import com.smartcourse.backend.service.KnowledgeUsageService.Links;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {
    private final PythonCourseService course;
    private final ClassAccess access;
    private final KnowledgeGraphService graph;
    private final KnowledgeUsageService usage;
    private final PythonKnowledgeInitializer initializer;
    private final KnowledgeNodeRepository nodes;
    private final KnowledgeEdgeRepository edges;

    public KnowledgeController(PythonCourseService course, ClassAccess access, KnowledgeGraphService graph,
            KnowledgeUsageService usage, PythonKnowledgeInitializer initializer,
            KnowledgeNodeRepository nodes, KnowledgeEdgeRepository edges) {
        this.course=course;
        this.access=access;
        this.graph=graph;
        this.usage=usage;
        this.initializer=initializer;
        this.nodes=nodes;
        this.edges=edges;
    }

    @PostMapping("/initialize")
    public ApiResponse<PythonKnowledgeInitializer.Summary> initialize() {
        return ApiResponse.success(initializer.initialize());
    }

    @PostMapping("/drafts")
    public ApiResponse<Map<String,Long>> saveDraft(@RequestBody KnowledgeGraphService.DraftInput input) {
        return ApiResponse.success(graph.saveDraft(input));
    }

    @PostMapping("/nodes")
    public ApiResponse<KnowledgeNode> createNode(@RequestBody KnowledgeGraphService.Form form) {
        return ApiResponse.success(graph.save(null,form));
    }

    @PutMapping("/nodes/{nodeId}")
    public ApiResponse<KnowledgeNode> updateNode(@PathVariable Long nodeId, @RequestBody KnowledgeGraphService.Form form) {
        return ApiResponse.success(graph.save(nodeId,form));
    }

    public record ChapterLink(Long catalogNodeId, Long previousId) {}

    @PutMapping("/nodes/{nodeId}/chapter")
    public ApiResponse<KnowledgeNode> linkChapter(@PathVariable Long nodeId, @RequestBody ChapterLink link) {
        return ApiResponse.success(graph.changeChapter(nodeId, link.previousId(),link.catalogNodeId()));
    }

    @DeleteMapping("/nodes/{nodeId}")
    public ApiResponse<Void> deleteNode(@PathVariable Long nodeId) {
        graph.deleteNode(nodeId);
        return ApiResponse.success();
    }

    @PostMapping("/edges")
    public ApiResponse<KnowledgeEdge> createEdge(@RequestBody CreateKnowledgeEdgeRequest form) {
        return ApiResponse.success(graph.createEdge(form));
    }

    @PutMapping("/edges/{edgeId}")
    public ApiResponse<KnowledgeEdge> updateEdge(@PathVariable Long edgeId, @RequestBody UpdateKnowledgeEdgeRequest form) {
        return ApiResponse.success(graph.updateEdge(edgeId,form));
    }

    @DeleteMapping("/edges/{edgeId}")
    public ApiResponse<Void> deleteEdge(@PathVariable Long edgeId) {
        graph.deleteEdge(edgeId);
        return ApiResponse.success();
    }

    private List<KnowledgeNode> visible(Long cid) {
        boolean teacher = access.isTeacher();
        boolean editor = teacher && course.canEdit(access.teacherId());
        Set<Long> published = new HashSet<>();
        if (!teacher) {
            access.studentId();
            if (access.classIds().isEmpty()) throw ClassAccess.denied();
            Object chapters = course.describe(null).get("catalogNodes");
            if (chapters instanceof List<?> items) for (var row : items) {
                if (row instanceof Map<?,?> m && m.get("id") instanceof Number n) published.add(n.longValue());
            }
        }
        return nodes.findByCourseIdAndDeletedFalse(cid).stream()
                .filter(n -> editor || teacher && !"DRAFT".equals(n.getStatus()) ||
                        "CONFIRMED".equals(n.getStatus()) && published.contains(n.getCatalogNodeId()))
                .sorted(Comparator.comparing(KnowledgeNode::getNodeCode,Comparator.nullsLast(String::compareTo)))
                .toList();
    }

    @GetMapping("/nodes")
    public ApiResponse<List<KnowledgeNode>> list(@RequestParam(required=false) Long catalogNodeId,
            @RequestParam(defaultValue="") String keyword, @RequestParam(defaultValue="") String status,
            @RequestParam(defaultValue="") String difficulty) {
        String key=keyword.strip().toLowerCase(Locale.ROOT);
        return ApiResponse.success(visible(course.courseId()).stream()
                .filter(n -> catalogNodeId == null || catalogNodeId.equals(n.getCatalogNodeId()))
                .filter(n -> status.isBlank() || status.equals(n.getStatus()))
                .filter(n -> difficulty.isBlank() || difficulty.equals(n.getDifficulty()))
                .filter(n -> (n.getNodeName()+" "+Objects.toString(n.getNodeCode(),"")).toLowerCase(Locale.ROOT).contains(key))
                .toList());
    }

    @GetMapping("/nodes/{nodeId}")
    public ApiResponse<KnowledgeNode> detail(@PathVariable Long nodeId) {
        return ApiResponse.success(visible(course.courseId()).stream().filter(n -> n.getId().equals(nodeId))
                .findFirst().orElseThrow(() -> new BusinessException(404,"知识点不存在或不可见")));
    }

    @GetMapping("/graph")
    @Transactional(readOnly=true)
    public ApiResponse<Map<String, Object>> graph(@RequestParam(required=false) Long courseId) {
        Long cid=course.courseId();
        if (courseId != null && !cid.equals(courseId)) throw new BusinessException(400,"课程标识无效");
        List<KnowledgeNode> visible=visible(cid);
        Set<Long> ids=visible.stream().map(KnowledgeNode::getId).collect(Collectors.toSet());
        List<KnowledgeEdge> links=ids.isEmpty() ? List.of() : edges.findBySourceNodeIdInAndDeletedFalse(ids)
                .stream().filter(e -> ids.contains(e.getTargetNodeId())).toList();
        Map<Long,KnowledgeUsageService.Counts> counts=new HashMap<>();
        if (access.isTeacher()) {
            var eligible = visible.stream().filter(n -> !"DRAFT".equals(n.getStatus())).map(KnowledgeNode::getId).toList();
            usage.lookup(cid,eligible).forEach((id,refs) -> counts.put(id,refs.counts()));
        }
        return ApiResponse.success(Map.of("nodes",visible,"edges",links,"counts",counts));
    }

    @GetMapping("/nodes/{nodeId}/associations")
    @Transactional(readOnly=true)
    public ApiResponse<Links> associations(@PathVariable Long nodeId) {
        access.teacherId();
        KnowledgeNode n=detail(nodeId).getData();
        if ("DRAFT".equals(n.getStatus())) return ApiResponse.success(new Links());
        return ApiResponse.success(usage.lookup(n.getCourseId(),List.of(nodeId)).get(nodeId));
    }

    @GetMapping("/courses")
    public ApiResponse<List<Map<String, Object>>> getTeacherCourses(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        return ApiResponse.success(List.of(course.describe(access.teacherId())));
    }
}
