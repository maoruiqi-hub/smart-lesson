package com.neu.CoursePlatform.student.guide.service;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.student.guide.GuideModels;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.function.BiFunction;

/**
 * 读取 A 模块约定的 t62StudyV1 快照 Bean。Bean 缺失或结构异常时返回不可用状态，绝不伪造数据。
 */
@Component
public class GuideStudyReader {

    public record ReadResult(GuideModels.StudySnapshot snapshot, boolean available, String message) {
        public static ReadResult unavailable(String message) {
            return new ReadResult(null, false, message);
        }
    }

    private final ObjectProvider<BiFunction<String, String, JsonNode>> provider;
    private final ObjectMapper objectMapper;
    private final GuideStudySnapshotProvider fallbackProvider;

    public GuideStudyReader(@Qualifier("t62StudyV1") ObjectProvider<BiFunction<String, String, JsonNode>> provider,
                            ObjectMapper objectMapper,
                            GuideStudySnapshotProvider fallbackProvider) {
        this.provider = provider;
        this.objectMapper = objectMapper;
        this.fallbackProvider = fallbackProvider;
    }

    public ReadResult read(String studentNo, String courseCode) {
        BiFunction<String, String, JsonNode> fn = provider == null ? null : provider.getIfAvailable();
        if (fn == null && fallbackProvider == null) {
            return ReadResult.unavailable("暂未读到学习记录，请稍后重试。");
        }
        try {
            JsonNode node = fn != null ? fn.apply(studentNo, courseCode)
                    : fallbackProvider.snapshotJson(studentNo, courseCode);
            if (node == null || node.isNull() || node.isMissingNode()) {
                return ReadResult.unavailable("暂未读到学习记录，请稍后重试。");
            }
            if (!matchesCourse(node, courseCode) || node.has("code") && node.path("code").asInt() != 200) {
                return ReadResult.unavailable("暂未读到本课的学习记录，请稍后重试。");
            }
            if (node.has("data") && node.get("data").isObject() && !node.has("nodes")) {
                node = node.get("data");
            }
            if (!matchesCourse(node, courseCode) || !node.path("nodes").isArray()) {
                return ReadResult.unavailable("暂未读到本课的学习记录，请稍后重试。");
            }
            ObjectMapper mapper = objectMapper.copy()
                    .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
            GuideModels.StudySnapshot snapshot = mapper.treeToValue(node, GuideModels.StudySnapshot.class);
            if (snapshot == null) {
                return ReadResult.unavailable("暂未读到学习记录，请稍后重试。");
            }
            if (snapshot.courseCode() == null || snapshot.courseCode().isBlank()) {
                snapshot = new GuideModels.StudySnapshot(courseCode, snapshot.graphVersion(), snapshot.evidenceVersion(),
                        snapshot.nodes(), snapshot.edges(), snapshot.abilities(), snapshot.resources(),
                        snapshot.tasks(), snapshot.behavior(), snapshot.recentDrills());
            }
            // A missing graph is not an empty course. Keep the independently loaded task list.
            for (JsonNode failure : node.path("unavailable")) {
                if ("graph".equals(failure.asText())) {
                    return new ReadResult(node.path("tasks").isArray() ? snapshot : null, false,
                            "暂时无法加载知识图谱，请稍后重试。");
                }
            }
            return new ReadResult(snapshot, true, null);
        } catch (Exception e) {
            return ReadResult.unavailable("暂未读到学习记录，请稍后重试。");
        }
    }

    private boolean matchesCourse(JsonNode node, String courseCode) {
        String actual = node.path("courseCode").asText("");
        return actual.isBlank() || actual.equals(courseCode);
    }
}
