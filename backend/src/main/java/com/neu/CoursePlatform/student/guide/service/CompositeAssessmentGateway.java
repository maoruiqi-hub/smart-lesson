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

    private static final int CACHE_MAX_ENTRIES = 256;
    private static final long CACHE_TTL_MS = 10 * 60 * 1000L;

    private record CachedSnapshot(GuideModels.AssessmentSnapshot snapshot, long expiresAt) {}

    private final LocalAssessmentGateway localGateway;
    private final HttpAssessmentGateway httpGateway;
    private final GuideProperties properties;
    private final Map<String, CachedSnapshot> cache = new ConcurrentHashMap<>();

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
            return unavailable(courseCode, asOf, "暂时无法同步课程成绩，请稍后再试。");
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            // auto 且未配置外组：直接本仓兜底并标明来源
            if ("auto".equals(mode)) {
                return localGateway.fetch(studentNo, courseCode, asOf);
            }
            return unavailable(courseCode, asOf, "暂时无法同步课程成绩，请稍后再试。");
        }
        String key = studentNo + "|" + courseCode;
        try {
            GuideModels.AssessmentSnapshot fresh = httpGateway.fetch(studentNo, courseCode, asOf);
            if (fresh == null) {
                throw new HttpAssessmentGateway.AssessmentFetchException("外组成绩返回空快照");
            }
            long nowMs = System.currentTimeMillis();
            // 只缓存完整快照：知识点分数软降级得到的部分结果不覆盖上次完整缓存
            if (fresh.message() == null) {
                synchronized (cache) {
                    cache.entrySet().removeIf(entry -> entry.getValue() == null || entry.getValue().expiresAt() <= nowMs);
                    if (!cache.containsKey(key) && cache.size() >= CACHE_MAX_ENTRIES) {
                        // 容量满时逐条淘汰最旧条目，避免刷新任意键清空其他未过期课程缓存
                        String oldestKey = null;
                        long oldestExpiry = Long.MAX_VALUE;
                        for (Map.Entry<String, CachedSnapshot> entry : cache.entrySet()) {
                            if (entry.getValue() != null && entry.getValue().expiresAt() < oldestExpiry) {
                                oldestExpiry = entry.getValue().expiresAt();
                                oldestKey = entry.getKey();
                            }
                        }
                        if (oldestKey != null) {
                            cache.remove(oldestKey);
                        }
                    }
                    cache.put(key, new CachedSnapshot(fresh, nowMs + CACHE_TTL_MS));
                }
            }
            return fresh;
        } catch (Exception e) {
            // 客户端只接收固定的业务提示，底层异常可能含学号/URL，不直接透传
            CachedSnapshot cached = cache.get(key);
            if (cached != null && cached.expiresAt() > System.currentTimeMillis()) {
                GuideModels.AssessmentSnapshot snap = cached.snapshot();
                return new GuideModels.AssessmentSnapshot(snap.courseCode(), snap.gradeVersion(),
                        snap.results(), snap.pending(), snap.kpScores(), "cache", "stale",
                        snap.updatedAt(), "外组成绩暂不可用，显示最后成功数据（" + snap.updatedAt() + "）");
            }
            if ("remote".equals(mode)) {
                return unavailable(courseCode, asOf, "外组成绩暂不可用");
            }
            try {
                GuideModels.AssessmentSnapshot local = localGateway.fetch(studentNo, courseCode, asOf);
                if (local == null) {
                    return unavailable(courseCode, asOf, "成绩服务暂不可用");
                }
                return new GuideModels.AssessmentSnapshot(local.courseCode(), local.gradeVersion(), local.results(),
                        local.pending(), local.kpScores(), "legacy_fallback", "fallback", local.updatedAt(),
                        "外组成绩暂不可用，已回退本仓兼容数据（非正式成绩）");
            } catch (Exception localError) {
                return unavailable(courseCode, asOf, "成绩服务暂不可用");
            }
        }
    }

    private GuideModels.AssessmentSnapshot unavailable(String courseCode, OffsetDateTime asOf, String message) {
        return new GuideModels.AssessmentSnapshot(courseCode, "unavailable", List.of(), List.of(), List.of(),
                "unavailable", "unavailable", GuideSupport.formatTime(asOf), message);
    }
}
