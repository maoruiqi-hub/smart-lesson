package com.smartcourse.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.AiCourseCatalogDraft;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.TeachingClassRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AiCourseCatalogService {
    @org.springframework.beans.factory.annotation.Autowired private PythonCourseService courses;
    @org.springframework.beans.factory.annotation.Autowired private ClassAccess access;

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String DEFAULT_ERROR_MESSAGE = "AI 大纲识别失败，请重试";

    private final AiChatService aiChatService;
    private final TeachingClassRepository teachingClassRepository;

    public AiCourseCatalogService(
            AiChatService aiChatService,
            TeachingClassRepository teachingClassRepository
    ) {
        this.aiChatService = aiChatService;
        this.teachingClassRepository = teachingClassRepository;
    }

    public AiCourseCatalogDraft generateDraft(Long courseId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "请先上传大纲文件");
        }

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

        String outlineText = extractOutlineText(file);
        if (outlineText.isBlank()) {
            throw new BusinessException(400, "未识别到可用的大纲内容，请更换文件后重试");
        }

        String context = buildContext(teachingClass, outlineText);
        String raw = aiChatService.generateCourseCatalogDraft(context);
        return parseDraft(raw);
    }

    private String buildContext(TeachingClass teachingClass, String outlineText) {
        StringBuilder builder = new StringBuilder();
        builder.append("课程名称: ").append(resolveCourseName(teachingClass)).append('\n');
        builder.append("班级名称: ").append(nullToEmpty(teachingClass.getClassName())).append('\n');
        builder.append("学期: ").append(nullToEmpty(teachingClass.getSemester())).append('\n');
        builder.append("\n以下是课程大纲文本，请按章节结构提取目录：\n");
        builder.append(outlineText);
        return builder.toString();
    }

    private String extractOutlineText(MultipartFile file) {
        return AiDocuments.outline(file);
    }

    private AiCourseCatalogDraft parseDraft(String raw) {
        try {
            JsonNode root = AiOutput.object(raw);
            AiOutput.draft(root,false);
            JsonNode nodesNode = root.path("nodes");
            if (!nodesNode.isArray() || nodesNode.isEmpty()) {
                throw new BusinessException(500, DEFAULT_ERROR_MESSAGE);
            }

            Map<String, AiCourseCatalogDraft.Node> nodesByCode = new LinkedHashMap<>();
            for (JsonNode node : nodesNode) {
                String code = node.path("code").asText("").trim();
                if (code.isBlank()) {
                    throw new BusinessException(500, DEFAULT_ERROR_MESSAGE);
                }

                List<String> knowledgePoints = new ArrayList<>();
                JsonNode pointsNode = node.path("knowledgePoints");
                if (pointsNode.isArray()) {
                    for (JsonNode point : pointsNode) {
                        String value = point.asText("").trim();
                        if (!value.isBlank() && !knowledgePoints.contains(value)) {
                            knowledgePoints.add(value);
                        }
                    }
                }

                nodesByCode.put(code, new AiCourseCatalogDraft.Node(
                        defaultIfBlank(node.path("title").asText(""), code),
                        normalizeNodeType(node.path("nodeType").asText("")),
                        code,
                        trimToNull(node.path("parentCode").asText("")),
                        knowledgePoints
                ));
            }

            return new AiCourseCatalogDraft(new ArrayList<>(nodesByCode.values()));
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
            JsonNode root = MAPPER.readTree(courseInfoJson);
            String courseName = root.path("courseName").asText("");
            if (courseName.isBlank()) {
                courseName = root.path("name").asText("");
            }
            return courseName.isBlank() ? nullToEmpty(teachingClass.getClassName()) : courseName;
        } catch (Exception ex) {
            return nullToEmpty(teachingClass.getClassName());
        }
    }

    private String normalizeNodeType(String nodeType) {
        return "节".equals(nodeType) ? "节" : "章";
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
