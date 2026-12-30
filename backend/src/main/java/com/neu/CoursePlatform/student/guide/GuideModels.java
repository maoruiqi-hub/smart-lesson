package com.neu.CoursePlatform.student.guide;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Map;

/**
 * C 模块内部与前后端交互的数据模型。全部 ID 使用字符串，0-100 数值与 null 语义见落实计划。
 */
public final class GuideModels {

    private GuideModels() {
    }

    // ---------- study snapshot (t62StudyV1) ----------

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StudyNode(String kpId, String name, Integer mastery, Integer importance, Boolean canDrill,
                            String description) {
        public StudyNode(String kpId, String name, Integer mastery, Integer importance, Boolean canDrill) {
            this(kpId, name, mastery, importance, canDrill, null);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StudyEdge(String from, String to, String type) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StudyAbility(String abilityId, String name, List<String> kpIds) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StudySegment(String kpId, Integer startSec, Integer endSec, String title) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StudyResource(String kind, String id, String title, String media, List<String> kpIds,
                                Integer startSec, Integer endSec, List<StudySegment> segments, Boolean canOpen) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StudyTask(String taskNo, List<String> kpIds, String state, Boolean canSubmit, String deadline,
                            String taskType, String taskName, String status) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StudyBehavior(String kpId, String kind, String id, Integer startSec, Integer endSec,
                                Integer passes, Integer replays, Integer visits, Integer uniqueSec, String updatedAt) {
        public StudyBehavior(String kpId, String kind, String id, Integer startSec, Integer endSec,
                             Integer passes, Integer replays, Integer visits, Integer uniqueSec) {
            this(kpId, kind, id, startSec, endSec, passes, replays, visits, uniqueSec, null);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StudyDrill(String attemptId, String kpId, String runId, String nodeId, Integer correctCount,
                             Integer total, String finishedAt, Integer masteryBefore, Integer masteryAfter) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StudySnapshot(String courseCode, String graphVersion, String evidenceVersion,
                                List<StudyNode> nodes, List<StudyEdge> edges, List<StudyAbility> abilities,
                                List<StudyResource> resources, List<StudyTask> tasks,
                                List<StudyBehavior> behavior, List<StudyDrill> recentDrills) {
        public StudySnapshot {
            nodes = nodes == null ? List.of() : nodes;
            edges = edges == null ? List.of() : edges;
            abilities = abilities == null ? List.of() : abilities;
            resources = resources == null ? List.of() : resources;
            tasks = tasks == null ? List.of() : tasks;
            recentDrills = recentDrills == null ? List.of() : recentDrills;
            // behavior 故意保留 null 与空数组的区别：null = 采集服务缺失，[] = 已采集无重看
        }
    }

    // ---------- assessment ----------

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GradeRecord(String submissionId, String taskNo, String taskName, Integer attemptNo, Integer revision,
                              String status, boolean published, Integer score, Integer maxScore, Double scorePct,
                              String gradedAt, String feedback, List<String> kpIds, String timeBasis) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PendingRecord(String submissionId, String taskNo, String status, String submittedAt, String taskName) {
        public PendingRecord(String submissionId, String taskNo, String status, String submittedAt) {
            this(submissionId, taskNo, status, submittedAt, null);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record KpScoreRecord(String kpId, String name, Double scorePct, Integer sampleCount, Integer wrongCount,
                                String updatedAt, String basis) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AssessmentSnapshot(String courseCode, String gradeVersion, List<GradeRecord> results,
                                     List<PendingRecord> pending, List<KpScoreRecord> kpScores,
                                     String source, String sourceStatus, String updatedAt, String message) {
        public AssessmentSnapshot {
            results = results == null ? List.of() : results;
            pending = pending == null ? List.of() : pending;
            kpScores = kpScores == null ? List.of() : kpScores;
        }
    }

    // ---------- frontend API ----------

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SourceStatus(String source, String status, String updatedAt, String message) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ProgressSummary(Integer mastered, Integer total, Integer evidenced, Boolean courseConfigured,
                                  Integer mainlineCleared, Integer mainlineTotal, Map<String, Integer> statusCounts) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TrendPoint(String taskNo, String taskName, String submissionId, Integer attemptNo, Integer revision,
                             Integer score, Integer maxScore, Double scorePct, String gradedAt,
                             List<String> kpIds, String feedback) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TaskCounts(Integer total, Integer done, Integer pending, Integer awaitingReview,
                             Integer returned, Integer overdue) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record UrgentTask(String taskNo, String taskName, String state, Boolean canSubmit, String deadline,
                             List<String> kpIds) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ActionStep(String stepId, String type, String kind, String id, Integer startSec, Integer endSec,
                             String kpId, String taskNo, String title) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AlternativeAction(String actionId, String type, String kind, String id, Integer startSec,
                                    Integer endSec, String kpId, String taskNo) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FocusRecommendation(String recId, String kpId, String kpName, String source, Double priority,
                                      String reason, List<String> evidenceIds, List<ActionStep> steps,
                                      AlternativeAction alternative, String check, String modelStatus,
                                      String hypothesis, String failureCategory) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RecentChange(String attemptId, String kpId, String kpName, Integer correctCount, Integer total,
                               Integer masteryBefore, Integer masteryAfter, String finishedAt, String source) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record VersionInfo(String evidenceVersion, String gradeVersion, String ruleVersion,
                              String feedbackVersion, String key) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record HomeResponse(ProgressSummary progress, List<TrendPoint> trend, TaskCounts taskCounts,
                               List<UrgentTask> urgentTasks, FocusRecommendation focus, RecentChange recentChange,
                               List<SourceStatus> sourceStatus, String asOf, VersionInfo version) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record GradeResponse(String courseCode, String gradeVersion, String asOf, List<SourceStatus> sourceStatus,
                                List<GradeRecord> results, List<PendingRecord> pending,
                                List<KpScoreRecord> kpScores) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RefreshResponse(String status, String recId, VersionInfo version, FocusRecommendation focus) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RecommendationView(String recId, String status, FocusRecommendation rec, VersionInfo version,
                                     String source, String modelStatus, String failureCategory, String updatedAt,
                                     String courseCode) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FeedbackResponse(String recId, String actionId, String event, String updatedAt, String version) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RefreshRequest(String courseCode, String version, String actionId) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FeedbackRequest(String actionId, String event, String stepId) {}

    // ---------- internal rule engine ----------

    public record KpEvidence(String kpId, String name, Integer mastery, Integer importance, boolean canDrill,
                             Double g, Double m, Double t, Double r, Double scorePct, Integer sampleCount,
                             Double priority, List<String> evidenceIds, String state, boolean behaviorCaptured,
                             List<StudyTask> kpTasks, List<StudyBehavior> kpBehaviors,
                             Integer backlogCount, Integer taskDenominator, Integer replayCount, String scoreBasis) {}

    public record Candidate(KpEvidence evidence, String category, String relationTargetName) {}

    public record RankingResult(List<Candidate> candidates, Candidate focus, String branch) {}

    public record ModelOutcome(boolean success, FocusRecommendation focus, String hypothesis,
                               String failureCategory) {
        public static ModelOutcome failure(String category) {
            return new ModelOutcome(false, null, null, category);
        }
    }
}
