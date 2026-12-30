package com.neu.CoursePlatform.student.guide;

import java.util.List;
import java.util.Map;

/**
 * 成长档案（角色资料）接口模型。
 * 约定：score 为 0-100 或 null；null 表示数据不足，绝不伪造 0 分；时间为带 +08:00 偏移的 ISO 8601。
 */
public final class GuideArchiveModels {

    private GuideArchiveModels() {
    }

    public record ArchiveResponse(String courseCode, String asOf, int windowDays, String formulaVersion,
                                  RoleView role, ArchiveSummary summary, List<DimensionView> dimensions,
                                  List<AchievementView> achievements, List<TimelineEvent> timeline,
                                  List<GrowthRecordView> growthHistory,
                                  List<CompetencyChangeView> competencyHistory,
                                  List<GuideModels.SourceStatus> sourceStatus) {
        public ArchiveResponse {
            dimensions = dimensions == null ? List.of() : dimensions;
            achievements = achievements == null ? List.of() : achievements;
            timeline = timeline == null ? List.of() : timeline;
            growthHistory = growthHistory == null ? List.of() : growthHistory;
            competencyHistory = competencyHistory == null ? List.of() : competencyHistory;
            sourceStatus = sourceStatus == null ? List.of() : sourceStatus;
        }
    }

    public record RoleView(Integer level, String levelName, String title, Integer exp, Integer nextLevelExp,
                           Integer coins, Integer hp, Integer atk, Integer def, Integer energy, String status) {}

    public record ArchiveSummary(Double overallScore, Double coverage, Double processWeight, String status,
                                 String summaryText, String reason, Map<String, Double> effectiveWeights) {}

    public record DimensionView(String key, String label, String kind, Double score, String status, double weight,
                                Double effectiveWeight, Integer sampleCount, String summary, String reason,
                                List<SubMetricView> subMetrics) {
        public DimensionView {
            subMetrics = subMetrics == null ? List.of() : subMetrics;
        }
    }

    public record SubMetricView(String key, String label, Double score, String display, Map<String, Object> raw,
                                String status, String explain, String reason) {}

    public record AchievementView(String id, String name, String description, String achievementType,
                                  String badgeCode, String earnedAt) {}

    public record TimelineEvent(String type, String title, String detail, String occurredAt, String kpId,
                                String dedupeKey) {}

    public record GrowthRecordView(String type, Integer amount, String source, String sourceId, String createdAt) {}

    public record CompetencyChangeView(String abilityPointId, Integer oldScore, Integer newScore,
                                       String changeReason, String changedAt) {}
}
