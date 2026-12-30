package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.Course;
import com.smartcourse.backend.entity.CourseChapter;
import com.smartcourse.backend.entity.KnowledgeNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PythonKnowledgeInitializer {
    private final KnowledgeGraphService service;
    private static final int VERSION = 1;
    public PythonKnowledgeInitializer(KnowledgeGraphService service) { this.service = service; }

    public record Summary(int addedNodes, int addedEdges, int version) {}

    // Explicit operation. Neither a GET nor a server restart can reset teacher changes.
    @Transactional
    public Summary initialize() {
        var g = service.editable();
        Course course = service.lockCourse();
        if (course.getKnowledgeVersion()!=null && course.getKnowledgeVersion() >= VERSION)
            return new Summary(0,0,course.getKnowledgeVersion());
        int startNodes=g.byId.size(), startEdges=g.links.size();
        List<String[]> rows;
        try {
            rows = new ClassPathResource("knowledge/python-course.tsv").getContentAsString(StandardCharsets.UTF_8)
                    .lines().skip(1).filter(s -> !s.isBlank()).map(s -> s.split("\t",-1)).toList();
        } catch (IOException error) {
            throw new BusinessException(500,"无法读取课程知识点清单");
        }
        Map<String,Long> chapterIds = new HashMap<>(), keys = new HashMap<>();
        for (CourseChapter ch : g.catalog.values()) {
            if (ch.getParentId()!=null) continue;
            String key = chapter(ch.getTitle());
            if (chapterIds.putIfAbsent(key,ch.getId()) != null) chapterIds.put(key,-1L);
        }
        Set<Long> added = new HashSet<>();
        for (String[] r : rows) {
            if (r.length != 8 || keys.containsKey(r[1])) throw new BusinessException(409,"清单格式或编码异常");
            Long ch = chapterIds.get(chapter(r[0]));
            if (ch==null || ch<0) throw new BusinessException(409, "请先核对缺失或重名的章节：" + r[0]);
            KnowledgeNode existing = g.byId.values().stream().filter(n -> r[1].equalsIgnoreCase(n.getNodeCode()))
                    .findFirst().orElse(null);
            if (existing != null) {
                if (!ch.equals(existing.getCatalogNodeId()) || !r[2].equals(existing.getNodeName())
                        || !"CONFIRMED".equals(existing.getStatus()))
                    throw new BusinessException(409,"已有编码与清单内容冲突，请人工核对 " + r[1]);
                keys.put(r[1],existing.getId());
                continue;
            }
            var form = new KnowledgeGraphService.Form();
            form.catalogNodeId=ch;
            form.nodeCode=r[1];
            form.nodeName=r[2];
            form.difficulty=r[3];
            form.description=r[4];
            KnowledgeNode n=g.save(null,form,"CURRICULUM");
            keys.put(r[1],n.getId());
            added.add(n.getId());
        }
        for (String[] r : rows) {
            Long target=keys.get(r[1]);
            for (int i=5;i<=7;i++) {
                String type = switch(i) { case 5 -> "CONTAINS"; case 6 -> "PREREQUISITE"; default -> "RELATED"; };
                if (r[i].isBlank()) continue;
                for (String code : r[i].split(",")) {
                    Long source = keys.get(code);
                    if (source==null) throw new BusinessException(409,"清单中的关联编码未找到 " + code);
                    if (!added.contains(source) && !added.contains(target)) continue;
                    if (i==5 && !added.contains(target)) continue;
                    g.add(source,target,type,null,"CURRICULUM");
                }
            }
        }
        course.setKnowledgeVersion(VERSION);
        return new Summary(g.byId.size()-startNodes,g.links.size()-startEdges,VERSION);
    }

    private String chapter(String value) {
        return KnowledgeGraphService.normalized(value).replaceFirst("^第[0-9一二三四五六七八九十]+章[、:：.]*","");
    }
}
