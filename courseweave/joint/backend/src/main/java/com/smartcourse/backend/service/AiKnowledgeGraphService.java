package com.smartcourse.backend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.CourseVideo;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.CourseVideoRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class AiKnowledgeGraphService {
    @org.springframework.beans.factory.annotation.Autowired private PythonCourseService courses;
    @org.springframework.beans.factory.annotation.Autowired private ClassAccess access;

    @org.springframework.beans.factory.annotation.Autowired
    private com.smartcourse.backend.repository.KnowledgeNodeRepository topics;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String DEFAULT_ERROR_MESSAGE = "AI 生成结果解析失败，请重试";
    private static final int MAX_CONTEXT_ITEMS = 20;

    private final AiChatService aiChatService;
    private final TeachingClassRepository teachingClassRepository;
    private final CourseVideoRepository courseVideoRepository;
    private final CourseResourceRepository courseResourceRepository;
    private final LearningTaskRepository learningTaskRepository;

    public AiKnowledgeGraphService(
            AiChatService aiChatService,
            TeachingClassRepository teachingClassRepository,
            CourseVideoRepository courseVideoRepository,
            CourseResourceRepository courseResourceRepository,
            LearningTaskRepository learningTaskRepository
    ) {
        this.aiChatService = aiChatService;
        this.teachingClassRepository = teachingClassRepository;
        this.courseVideoRepository = courseVideoRepository;
        this.courseResourceRepository = courseResourceRepository;
        this.learningTaskRepository = learningTaskRepository;
    }

    public AiKnowledgeGraphDraft generateDraft(Long courseId) {
        TeachingClass teachingClass;
        if (courses != null) {
            courses.requireEditor(access.teacherId());
            if (!courses.courseId().equals(courseId)) throw new BusinessException(404, "课程不存在");
            teachingClass = new TeachingClass();
            teachingClass.setCourseInfoJson(courses.courseInfoJson(null));
        } else {
            teachingClass = teachingClassRepository.findById(courseId)
                    .orElseThrow(() -> new BusinessException(404, "课程不存在"));
        }

        String context = buildContext(teachingClass);
        String raw = aiChatService.generateKnowledgeGraphDraft(context);
        return parseDraft(raw);
    }

    private String buildContext(TeachingClass teachingClass) {
        String courseName = resolveCourseName(teachingClass);
        String className = nullToEmpty(teachingClass.getClassName());
        String semester = nullToEmpty(teachingClass.getSemester());
        java.util.Set<Long> classIds = access == null ? java.util.Set.of(teachingClass.getId()) : access.classIds();
        List<CourseVideo> videos = classIds.stream().flatMap(id -> courseVideoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(id).stream()).toList();
        List<CourseResource> resources = classIds.stream().flatMap(id -> courseResourceRepository.findByClassIdAndDeletedFalse(id).stream()).toList().stream()
                .sorted(Comparator.comparing((CourseResource item) -> item.getSortOrder() == null ? Integer.MAX_VALUE : item.getSortOrder()))
                .toList();
        List<LearningTask> tasks = classIds.stream().flatMap(id -> learningTaskRepository.findByClassIdAndDeletedFalse(id).stream()).toList();

        StringBuilder builder = new StringBuilder();
        builder.append("课程主题：").append(courseName).append('\n');
        if (!className.isEmpty()) {
            builder.append("班级：").append(className).append('\n');
        }
        if (!semester.isEmpty()) {
            builder.append("学期：").append(semester).append('\n');
        }
        builder.append("\n请基于以下真实课程材料生成知识图谱，优先提取课程核心概念、章节结构、前置关系和关联关系。");

        if(courses!=null){
            try{
                var chapters=MAPPER.readTree(teachingClass.getCourseInfoJson()).path("catalogNodes");
                builder.append("\n【课程目录】\n");
                int count=0;
                for(var chapter:chapters){
                    if(++count>40)break;
                    builder.append(limitText(chapter.path("title").asText())).append('\n');
                }
                builder.append("\n【已确认的概念】\n");
                topics.findByCourseIdAndDeletedFalse(courses.courseId()).stream()
                    .filter(t->"CONFIRMED".equals(t.getStatus())).limit(30)
                    .forEach(t->builder.append(limitText(t.getNodeName())).append('\n'));
            }catch(java.io.IOException ex){throw new BusinessException(400,"请先检查课程目录。");}
        }
        appendVideos(builder, videos);
        appendResources(builder, resources);
        appendTasks(builder, tasks);
        return builder.toString();
    }

    private void appendVideos(StringBuilder builder, List<CourseVideo> videos) {
        builder.append("\n\n【课程视频】\n");
        if (videos.isEmpty()) {
            builder.append("暂无视频材料。\n");
            return;
        }
        videos.stream().limit(MAX_CONTEXT_ITEMS).forEach(video -> {
            builder.append("- 标题：").append(nullToEmpty(video.getTitle()));
            appendField(builder, "章节", video.getChapterTitle());
            appendField(builder, "简介", limitText(video.getDescription()));
            builder.append('\n');
        });
    }

    private void appendResources(StringBuilder builder, List<CourseResource> resources) {
        builder.append("\n【课程资源】\n");
        if (resources.isEmpty()) {
            builder.append("暂无资源材料。\n");
            return;
        }
        resources.stream().limit(MAX_CONTEXT_ITEMS).forEach(resource -> {
            builder.append("- 标题：").append(nullToEmpty(resource.getResourceTitle()));
            appendField(builder, "类型", resource.getResourceType());

            builder.append('\n');
        });
    }

    private void appendTasks(StringBuilder builder, List<LearningTask> tasks) {
        builder.append("\n【学习任务】\n");
        if (tasks.isEmpty()) {
            builder.append("暂无学习任务。\n");
            return;
        }
        tasks.stream().limit(MAX_CONTEXT_ITEMS).forEach(task -> {
            builder.append("- 标题：").append(nullToEmpty(task.getTaskTitle()));
            appendField(builder, "类型", task.getTaskType());

            builder.append('\n');
        });
    }

    private void appendField(StringBuilder builder, String label, String value) {
        String text = trimToEmpty(value);
        if (!text.isEmpty()) {
            builder.append("；").append(label).append("：").append(text);
        }
    }

    private String limitText(String value) {
        String text = trimToEmpty(value).replaceAll("\\s+", " ");
        return text.length() > 160 ? text.substring(0, 160) : text;
    }

    AiKnowledgeGraphDraft parseDraft(String raw) {
        try {
            JsonNode root = AiOutput.object(raw);
            AiOutput.draft(root,true);
            JsonNode nodesNode = root.path("nodes");
            JsonNode edgesNode = root.path("edges");
            if (!nodesNode.isArray() || nodesNode.isEmpty() || !edgesNode.isArray()) {
                throw new BusinessException(500, DEFAULT_ERROR_MESSAGE);
            }

            Map<String, AiKnowledgeGraphDraft.Node> nodesByCode = new LinkedHashMap<>();
            for (JsonNode node : nodesNode) {
                String code = node.path("code").asText("").trim();
                if (code.isBlank()) {
                    throw new BusinessException(500, DEFAULT_ERROR_MESSAGE);
                }

                String parentCode = trimToNull(node.path("parentCode").asText(""));
                nodesByCode.put(code, new AiKnowledgeGraphDraft.Node(
                        defaultIfBlank(node.path("name").asText(""), "未命名知识点"),
                        code,
                        trimToEmpty(node.path("description").asText("")),
                        normalizeDifficulty(node.path("difficulty").asText("基础")),
                        Math.max(0, node.path("level").asInt(0)),
                        parentCode
                ));
            }

            List<AiKnowledgeGraphDraft.Edge> edges = new ArrayList<>();
            for (JsonNode edge : edgesNode) {
                String sourceCode = edge.path("sourceCode").asText("").trim();
                String targetCode = edge.path("targetCode").asText("").trim();
                if (!nodesByCode.containsKey(sourceCode) || !nodesByCode.containsKey(targetCode)) {
                    continue;
                }

                edges.add(new AiKnowledgeGraphDraft.Edge(
                        sourceCode,
                        targetCode,
                        normalizeRelation(edge.path("relationType").asText("RELATED")),
                        Math.max(1, edge.path("weight").asInt(1))
                ));
            }

            return new AiKnowledgeGraphDraft(new ArrayList<>(nodesByCode.values()), edges);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(500, DEFAULT_ERROR_MESSAGE);
        }
    }

    private String resolveCourseName(TeachingClass teachingClass) {
        String courseInfoJson = teachingClass.getCourseInfoJson();
        if (courseInfoJson == null || courseInfoJson.isBlank()) {
            return nullToEmpty(teachingClass.getClassName());
        }

        try {
            Map<String, Object> courseInfo = MAPPER.readValue(courseInfoJson, new TypeReference<>() {
            });
            Object courseName = courseInfo.get("courseName");
            return courseName == null ? nullToEmpty(teachingClass.getClassName()) : String.valueOf(courseName);
        } catch (Exception ex) {
            return nullToEmpty(teachingClass.getClassName());
        }
    }

    private String normalizeDifficulty(String difficulty) {
        return switch (difficulty) {
            case "入门", "基础", "进阶", "综合" -> difficulty;
            default -> "基础";
        };
    }

    private String normalizeRelation(String relationType) {
        return switch (relationType) {
            case "CONTAINS", "PREREQUISITE", "RELATED" -> relationType;
            default -> "RELATED";
        };
    }

    private String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private String trimToNull(String value) {
        String trimmed = trimToEmpty(value);
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String defaultIfBlank(String value, String fallback) {
        String trimmed = trimToEmpty(value);
        return trimmed.isEmpty() ? fallback : trimmed;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
