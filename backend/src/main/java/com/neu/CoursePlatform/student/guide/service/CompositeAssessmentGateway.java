package com.neu.CoursePlatform.student.guide.service;

import com.neu.CoursePlatform.student.guide.GuideModels;
import com.neu.CoursePlatform.student.guide.config.GuideProperties;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * auto：外组优先 -> 最后成功缓存（标明 stale）-> 本仓兼容适配。
 * local 强制本仓；remote 只读外组，失败显示不可用而不伪造数据。
 */
@Service
public class CompositeAssessmentGateway implements AssessmentGateway {

    private final LocalAssessmentGateway localGateway;
    private final HttpAssessmentGateway httpGateway;
    private final GuideProperties properties;
    private final Map<String, GuideModels.AssessmentSnapshot> cache = new ConcurrentHashMap<>();

    public CompositeAssessmentGateway(LocalAssessmentGateway localGateway,
                                      HttpAssessmentGateway httpGateway,
                                      GuideProperties properties) {
        this.localGateway = localGateway;
        this.httpGateway = httpGateway;
        this.properties = properties;
    }

    @Override
    public GuideModels.AssessmentSnapshot fetch(String studentNo, String courseCode, OffsetDateTime asOf) {
        String mode = properties.getAssessmentMode() == null ? "auto" : properties.getAssessmentMode().trim().toLowerCase(Locale.ROOT);
        if ("local".equals(mode)) {
            return localGateway.fetch(studentNo, courseCode, asOf);
        }
        String baseUrl = properties.getAssessmentBaseUrl();
        if ("remote".equals(mode) && (baseUrl == null || baseUrl.isBlank())) {
            return unavailable(courseCode, asOf, "未配置子项目三成绩服务地址");
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            // auto 且未配置外组：直接本仓兜底并标明来源
            if ("auto".equals(mode)) {
                return localGateway.fetch(studentNo, courseCode, asOf);
            }
            return unavailable(courseCode, asOf, "未配置子项目三成绩服务地址");
        }
        String key = studentNo + "|" + courseCode;
        try {
            GuideModels.AssessmentSnapshot fresh = httpGateway.fetch(studentNo, courseCode, asOf);
            cache.put(key, fresh);
            return fresh;
        } catch (Exception e) {
            String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            GuideModels.AssessmentSnapshot cached = cache.get(key);
            if (cached != null) {
                return new GuideModels.AssessmentSnapshot(cached.courseCode(), cached.gradeVersion(),
                        cached.results(), cached.pending(), cached.kpScores(), "cache", "stale",
                        cached.updatedAt(), "外组成绩暂不可用，显示最后成功数据（" + cached.updatedAt() + "）：" + reason);
            }
            if ("remote".equals(mode)) {
                return unavailable(courseCode, asOf, "外组成绩暂不可用：" + reason);
            }
            GuideModels.AssessmentSnapshot local = localGateway.fetch(studentNo, courseCode, asOf);
            return new GuideModels.AssessmentSnapshot(local.courseCode(), local.gradeVersion(), local.results(),
                    local.pending(), local.kpScores(), "legacy_fallback", "fallback", local.updatedAt(),
                    "外组成绩暂不可用，已回退本仓兼容数据（非正式成绩）：" + reason);
        }
    }

    private GuideModels.AssessmentSnapshot unavailable(String courseCode, OffsetDateTime asOf, String message) {
        return new GuideModels.AssessmentSnapshot(courseCode, "unavailable", List.of(), List.of(), List.of(),
                "unavailable", "unavailable", GuideSupport.formatTime(asOf), message);
    }
}
