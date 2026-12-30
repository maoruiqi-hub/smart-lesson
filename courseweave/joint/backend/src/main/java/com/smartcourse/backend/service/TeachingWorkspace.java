package com.smartcourse.backend.service;

import com.fasterxml.jackson.databind.*;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import java.time.LocalDateTime;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.stereotype.Service;

@Service
class TeachingWorkspace {
    static final ObjectMapper JSON = new ObjectMapper();
    final TeachingRecordRepository records;
    final ClassAccess access;
    final PythonCourseService course;
    final KnowledgeBindingService binding;
    final KnowledgeEdgeRepository links;
    final TeachingClassRepository classes;

    TeachingWorkspace(TeachingRecordRepository records, ClassAccess access, PythonCourseService course,
                      KnowledgeBindingService binding, KnowledgeEdgeRepository links, TeachingClassRepository classes) {
        this.records=records; this.access=access; this.course=course;
        this.binding=binding; this.links=links; this.classes=classes;
    }
    static void check(boolean ok,String message) { if (!ok) throw new BusinessException(400,message); }
    static String digest(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    static String encode(Object value) {
        try { return JSON.writeValueAsString(value); }
        catch(Exception e) {throw new BusinessException(400,"请检查内容格式");}
    }
    static JsonNode data(TeachingRecord row) {
        try { return JSON.readTree(row.payload); }
        catch(Exception e) { throw new BusinessException(409,"无法读取已存记录"); }
    }
    // Spring MVC uses Jackson 3. Keep Jackson 2 tree types out of response bodies.
    static Object body(TeachingRecord row) {
        return JSON.convertValue(data(row), Object.class);
    }
    TeachingRecord save(Long teacher,String kind,String key,Object payload,LocalDateTime expires) {
        var row=new TeachingRecord();
        row.teacher=teacher; row.course=course.courseId(); row.kind=kind; row.recordKey=key;
        row.payload=encode(payload); row.expires=expires;
        return records.save(row);
    }
    List<TeachingRecord> mine(Long teacher,String kind) {
        return records.findByTeacherAndCourseAndKindAndDeletedFalseOrderByIdDesc(teacher,course.courseId(),kind);
    }
    TeachingRecord find(Long teacher,String kind,String key) {
        return records.findByTeacherAndCourseAndKindAndRecordKey(teacher,course.courseId(),kind,key)
            .filter(r->!r.getDeleted() && (r.expires==null||r.expires.isAfter(LocalDateTime.now())))
            .orElseThrow(()->new BusinessException(404,"记录不存在或已失效"));
    }
    List<TeachingClass> rooms(Long teacher) {
        return classes.findByTeacherIdAndDeletedFalse(teacher).stream().filter(course::active)
            .sorted(Comparator.comparing(TeachingClass::getId)).toList();
    }
    record Snapshot(long version,List<KnowledgeNode> nodes,List<KnowledgeEdge> edges) {}
    Snapshot snapshot() {
        var all=binding.directory().byId();
        var nodes=all.values().stream().filter(n->"CONFIRMED".equals(n.getStatus()))
            .sorted(Comparator.comparing(KnowledgeNode::getId)).toList();
        var ids=new HashSet<Long>();
        for(var n:nodes)ids.add(n.getId());
        var edges=links.findBySourceNodeIdInAndDeletedFalse(ids).stream().filter(e->ids.contains(e.getTargetNodeId()))
            .sorted(Comparator.comparing(KnowledgeEdge::getId)).toList();
        var values=new ArrayList<Object>();
        for(var n:all.values().stream().sorted(Comparator.comparing(KnowledgeNode::getId)).toList())
            values.add(Arrays.asList(n.getId(),n.getNodeCode(),n.getNodeName(),n.getStatus(),n.getCatalogNodeId(),n.getDescription(),n.getParentId(),n.getDifficulty()));
        for(var e:edges)values.add(Arrays.asList(e.getId(),e.getSourceNodeId(),e.getTargetNodeId(),e.getRelationType(),e.getWeight()==null?null:e.getWeight().stripTrailingZeros().toPlainString()));
        return new Snapshot(Long.parseLong(digest(encode(values)).substring(0,13),16),nodes,edges);
    }
}
