package com.neu.CoursePlatform.student.guide.service;

import com.neu.CoursePlatform.student.guide.GuideArchiveModels;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 成长档案指标纯函数（不查库、不依赖模型）。
 *
 * 口径（formulaVersion = archive-v1）：
 * - 窗口 [asOf-30d, asOf]，按 Asia/Shanghai 自然日归属；子指标 score ∈ [0,100] 或 null。
 * - 维度 = round1(Σ(w_i × score_i) / Σ可用 w_i)（子分已是 0-100，不再乘 100）。
 * - 维度 kind：process（自律/投入，行为过程）、change（势头，水平变化）、result（实际水平）。
 * - 总览声明权重：自律 0.30 / 学习投入 0.25 / 成长势头 0.25 / 实际水平 0.20。
 *   仅在可用权重覆盖率 >= 0.5 且至少有一个过程维度可用时给总览分；effectiveWeights 返回实际归一权重。
 * - 不读取 LearningBehaviorLog（无课程字段、身份与时长由前端上报，无法作为可信证据）。
 */
public final class GuideArchiveMetrics {

    public static final String FORMULA_VERSION = "archive-v1";
    public static final int WINDOW_DAYS = 30;
    public static final int CONSISTENCY_DAYS = 14;
    public static final int MIN_HISTORY_DAYS = 7;
    public static final int ACTIVE_DAYS_TARGET = 10;
    public static final int PRACTICE_QUESTIONS_TARGET = 30;

    public static final double W_SELF_DISCIPLINE = 0.30;
    public static final double W_ENGAGEMENT = 0.25;
    public static final double W_GROWTH_MOMENTUM = 0.25;
    public static final double W_ACTUAL_PROFICIENCY = 0.20;

    private static final ZoneId CN_ZONE = ZoneId.of("Asia/Shanghai");

    private GuideArchiveMetrics() {
    }

    public record TaskOpportunity(String taskNo, OffsetDateTime deadline, boolean closed) {}

    public record SubmissionFact(String taskNo, OffsetDateTime submitTime, Integer attemptNumber, String status) {}

    public record AnswerFact(String questionId, String kpId, OffsetDateTime answeredAt, Boolean correct,
                             Boolean firstAttempt) {}

    public record MasteryFact(String kpId, Integer mastery) {}

    public record MasteryHistoryFact(String kpId, Integer beforeScore, Integer afterScore, OffsetDateTime createdAt) {}

    public record GradeFact(String taskNo, Double scorePct, OffsetDateTime gradedAt, boolean published) {}

    public record Facts(List<TaskOpportunity> tasks, List<SubmissionFact> submissions, List<AnswerFact> answers,
                        List<MasteryFact> masteries, List<MasteryHistoryFact> masteryHistory,
                        List<GradeFact> grades, List<OffsetDateTime> towerFinishes, int totalKnowledgePoints,
                        boolean submissionsAvailable, OffsetDateTime earliestActivity) {
        public Facts {
            tasks = tasks == null ? List.of() : tasks;
            submissions = submissions == null ? List.of() : submissions;
            answers = answers == null ? List.of() : answers;
            masteries = masteries == null ? List.of() : masteries;
            masteryHistory = masteryHistory == null ? List.of() : masteryHistory;
            grades = grades == null ? List.of() : grades;
            towerFinishes = towerFinishes == null ? List.of() : towerFinishes;
        }

        /** 测试/旧调用便捷构造：提交数据视为可用，最早活动由 facts 内部推导。 */
        public Facts(List<TaskOpportunity> tasks, List<SubmissionFact> submissions, List<AnswerFact> answers,
                     List<MasteryFact> masteries, List<MasteryHistoryFact> masteryHistory,
                     List<GradeFact> grades, List<OffsetDateTime> towerFinishes, int totalKnowledgePoints) {
            this(tasks, submissions, answers, masteries, masteryHistory, grades, towerFinishes,
                    totalKnowledgePoints, true, null);
        }
    }

    private record SubResult(String key, String label, Double score, String display, Map<String, Object> raw,
                             String explain, String reason, double weight, int sample) {
        GuideArchiveModels.SubMetricView view() {
            String status = score == null ? "unavailable" : "available";
            return new GuideArchiveModels.SubMetricView(key, label, score, display, raw, status, explain, reason);
        }
    }

    private record DimResult(String key, String label, String kind, double weight, Double score, int sample,
                             String summary, String reason, List<GuideArchiveModels.SubMetricView> subMetrics) {
        boolean available() {
            return score != null;
        }

        String status() {
            if (score == null) return "unavailable";
            long availableSubs = subMetrics.stream().filter(s -> "available".equals(s.status())).count();
            return availableSubs == subMetrics.size() ? "available" : "partial";
        }
    }

    public static GuideArchiveModels.ArchiveSummary summarize(Facts facts, OffsetDateTime asOf) {
        Facts f = facts == null ? new Facts(null, null, null, null, null, null, null, 0) : facts;
        OffsetDateTime at = asOf == null ? OffsetDateTime.now(CN_ZONE) : asOf;
        DimResult sd = selfDiscipline(f, at);
        DimResult en = engagement(f, at);
        DimResult gm = growthMomentum(f, at);
        DimResult ap = actualProficiency(f, at);
        List<DimResult> dims = List.of(sd, en, gm, ap);

        double availableWeight = 0;
        double processWeightSum = 0;
        Map<String, Double> effective = new LinkedHashMap<>();
        for (DimResult d : dims) {
            if (d.available()) {
                availableWeight += d.weight;
                if ("process".equals(d.kind)) {
                    processWeightSum += d.weight;
                }
            }
        }
        double coverage = GuideSupport.round1(availableWeight * 1000.0) / 1000.0;
        Double processWeight = availableWeight <= 0 ? null
                : Math.round(processWeightSum / availableWeight * 1000.0) / 1000.0;
        if (availableWeight > 0) {
            for (DimResult d : dims) {
                if (d.available()) {
                    effective.put(d.key(), Math.round(d.weight / availableWeight * 1000.0) / 1000.0);
                }
            }
        }
        boolean enoughCoverage = availableWeight >= 0.5 - 1e-9;
        boolean hasProcess = processWeightSum > 0;
        if (!enoughCoverage || !hasProcess) {
            String reason;
            if (!hasProcess) {
                reason = "过程证据不足，暂不生成总览分";
            } else {
                reason = "可用维度覆盖不足，暂不生成总览分";
            }
            return new GuideArchiveModels.ArchiveSummary(null, coverage, processWeight, "insufficient",
                    "待补充更多学习证据后生成成长总览", reason, effective);
        }
        double weighted = 0;
        List<String> parts = new ArrayList<>();
        for (DimResult d : dims) {
            if (d.available()) {
                weighted += d.weight * d.score();
                parts.add(d.label() + " " + trim(d.score()));
            }
        }
        double overall = GuideSupport.round1(weighted / availableWeight);
        return new GuideArchiveModels.ArchiveSummary(overall, coverage, processWeight, "available",
                String.join(" · ", parts), null, effective);
    }

    public static List<GuideArchiveModels.DimensionView> dimensions(Facts facts, OffsetDateTime asOf) {
        Facts f = facts == null ? new Facts(null, null, null, null, null, null, null, 0) : facts;
        OffsetDateTime at = asOf == null ? OffsetDateTime.now(CN_ZONE) : asOf;
        DimResult sd = selfDiscipline(f, at);
        DimResult en = engagement(f, at);
        DimResult gm = growthMomentum(f, at);
        DimResult ap = actualProficiency(f, at);
        double availableWeight = 0;
        for (DimResult d : List.of(sd, en, gm, ap)) {
            if (d.available()) availableWeight += d.weight;
        }
        List<GuideArchiveModels.DimensionView> out = new ArrayList<>();
        for (DimResult d : List.of(sd, en, gm, ap)) {
            Double eff = d.available() && availableWeight > 0
                    ? Math.round(d.weight / availableWeight * 1000.0) / 1000.0 : null;
            out.add(new GuideArchiveModels.DimensionView(d.key(), d.label(), d.kind(), d.score(), d.status(), d.weight,
                    eff, d.sample(), d.summary(), d.reason(),
                    d.subMetrics().stream().map(GuideArchiveModels.SubMetricView.class::cast).toList()));
        }
        return out;
    }

    // ---------- 自律程度（过程） ----------

    static DimResult selfDiscipline(Facts f, OffsetDateTime asOf) {
        SubResult onTime = onTimeRate(f, asOf);
        SubResult consistency = consistency(f, asOf);
        return buildDimension("selfDiscipline", "自律程度", "process", W_SELF_DISCIPLINE,
                List.of(onTime, consistency));
    }

    private static SubResult onTimeRate(Facts f, OffsetDateTime asOf) {
        OffsetDateTime start = asOf.minusDays(WINDOW_DAYS);
        Map<String, OffsetDateTime> earliestSubmit = new HashMap<>();
        for (SubmissionFact s : f.submissions()) {
            if (s == null || s.taskNo() == null || s.submitTime() == null) continue;
            // 历史首交时间保留：后续补交/重批把旧记录标为 superseded 也不能抹掉首次按时交付
            OffsetDateTime old = earliestSubmit.get(s.taskNo());
            if (old == null || s.submitTime().isBefore(old)) earliestSubmit.put(s.taskNo(), s.submitTime());
        }
        int total = 0;
        int onTime = 0;
        for (TaskOpportunity t : f.tasks()) {
            if (t == null || t.deadline() == null) continue;
            if (t.deadline().isAfter(asOf) || t.deadline().isBefore(start)) continue;
            total++;
            OffsetDateTime submit = earliestSubmit.get(t.taskNo());
            if (submit != null && !submit.isAfter(t.deadline())) onTime++;
        }
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("onTime", onTime);
        raw.put("total", total);
        if (!f.submissionsAvailable()) {
            return new SubResult("onTimeSubmitRate", "按时提交率", null, "—", raw,
                    "近 30 天已到期任务提交情况", "提交记录暂不可用", 0.55, 0);
        }
        if (total == 0) {
            return new SubResult("onTimeSubmitRate", "按时提交率", null, "—", raw,
                    "近 30 天无已到期需提交任务", "暂无已到期任务", 0.55, 0);
        }
        double score = GuideSupport.round1(100.0 * onTime / total);
        return new SubResult("onTimeSubmitRate", "按时提交率", score, trim(score) + "%", raw,
                "按期首次交付 " + onTime + " / 已到期任务 " + total, null, 0.55, total);
    }

    private static SubResult consistency(Facts f, OffsetDateTime asOf) {
        List<OffsetDateTime> activity = allActivityTimestamps(f);
        List<OffsetDateTime> historyPool = new ArrayList<>(activity);
        if (f.earliestActivity() != null) historyPool.add(f.earliestActivity());
        if (historyPool.isEmpty()) {
            return new SubResult("consistency", "学习规律性", null, "—", Map.of("activeDays", 0, "windowDays", CONSISTENCY_DAYS),
                    "近 " + CONSISTENCY_DAYS + " 天学习天数", "暂无学习记录", 0.45, 0);
        }
        OffsetDateTime first = historyPool.stream().min(Comparator.naturalOrder()).orElse(asOf);
        long historyDays = daysBetween(first, asOf);
        Map<String, Object> raw = new LinkedHashMap<>();
        Set<LocalDate> active14 = activeDays(activity, asOf, CONSISTENCY_DAYS);
        raw.put("activeDays", active14.size());
        raw.put("windowDays", CONSISTENCY_DAYS);
        if (historyDays < MIN_HISTORY_DAYS) {
            raw.put("historyDays", historyDays);
            return new SubResult("consistency", "学习规律性", null, "—", raw,
                    "近 " + CONSISTENCY_DAYS + " 天学习天数", "学习记录不足 " + MIN_HISTORY_DAYS + " 天", 0.45,
                    active14.size());
        }
        long denom = Math.min(CONSISTENCY_DAYS, historyDays + 1);
        double score = GuideSupport.round1(Math.min(100.0, 100.0 * active14.size() / denom));
        raw.put("denominatorDays", denom);
        return new SubResult("consistency", "学习规律性", score, trim(score) + "%", raw,
                "近 " + CONSISTENCY_DAYS + " 天活跃 " + active14.size() + " 天 / 应计 " + denom + " 天", null, 0.45,
                active14.size());
    }

    // ---------- 学习投入（过程） ----------

    static DimResult engagement(Facts f, OffsetDateTime asOf) {
        SubResult active = activeDaysScore(f, asOf);
        SubResult volume = practiceVolumeScore(f, asOf);
        SubResult coverage = practiceCoverageScore(f, asOf);
        return buildDimension("engagement", "学习投入", "process", W_ENGAGEMENT,
                List.of(active, volume, coverage));
    }

    private static SubResult activeDaysScore(Facts f, OffsetDateTime asOf) {
        List<OffsetDateTime> activity = allActivityTimestamps(f);
        if (activity.isEmpty() && f.earliestActivity() == null) {
            return new SubResult("activeDaysScore", "近 30 天活跃天数", null, "—",
                    Map.of("activeDays", 0, "targetDays", ACTIVE_DAYS_TARGET), "近 30 天有效学习天数",
                    "暂无学习记录", 0.35, 0);
        }
        Set<LocalDate> days = activeDays(activity, asOf, WINDOW_DAYS);
        double score = GuideSupport.round1(Math.min(100.0, 100.0 * days.size() / ACTIVE_DAYS_TARGET));
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("activeDays", days.size());
        raw.put("targetDays", ACTIVE_DAYS_TARGET);
        return new SubResult("activeDaysScore", "近 30 天活跃天数", score, days.size() + " 天", raw,
                "有答题/提交/闯关记录的活跃天数 " + days.size() + " / 目标 " + ACTIVE_DAYS_TARGET + " 天", null, 0.35,
                days.size());
    }

    private static SubResult practiceVolumeScore(Facts f, OffsetDateTime asOf) {
        OffsetDateTime start = asOf.minusDays(WINDOW_DAYS);
        Set<String> questions = new LinkedHashSet<>();
        boolean anyAnswer = false;
        for (AnswerFact a : f.answers()) {
            if (a == null) continue;
            anyAnswer = true;
            if (a.questionId() == null || a.answeredAt() == null) continue;
            if (a.answeredAt().isBefore(start) || a.answeredAt().isAfter(asOf)) continue;
            questions.add(a.questionId());
        }
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("distinctQuestions", questions.size());
        raw.put("targetQuestions", PRACTICE_QUESTIONS_TARGET);
        if (!anyAnswer) {
            return new SubResult("practiceVolumeScore", "独立练习量", null, "—", raw,
                    "近 30 天去重题目数", "暂无答题记录", 0.35, 0);
        }
        double score = GuideSupport.round1(Math.min(100.0, 100.0 * questions.size() / PRACTICE_QUESTIONS_TARGET));
        return new SubResult("practiceVolumeScore", "独立练习量", score, questions.size() + " 题", raw,
                "近 30 天去重作答题 " + questions.size() + " / 目标 " + PRACTICE_QUESTIONS_TARGET + " 题", null, 0.35,
                questions.size());
    }

    private static SubResult practiceCoverageScore(Facts f, OffsetDateTime asOf) {
        if (f.totalKnowledgePoints() <= 0) {
            return new SubResult("practiceCoverageScore", "练习知识点覆盖", null, "—", Map.of(),
                    "近 30 天练习覆盖知识点", "课程暂无知识点", 0.30, 0);
        }
        OffsetDateTime start = asOf.minusDays(WINDOW_DAYS);
        Set<String> kps = new HashSet<>();
        boolean hasAnswerInWindow = false;
        for (AnswerFact a : f.answers()) {
            if (a == null || a.answeredAt() == null) continue;
            if (a.answeredAt().isBefore(start) || a.answeredAt().isAfter(asOf)) continue;
            hasAnswerInWindow = true;
            if (a.kpId() != null && !a.kpId().isBlank()) kps.add(a.kpId());
        }
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("coveredKps", kps.size());
        raw.put("totalKps", f.totalKnowledgePoints());
        if (!hasAnswerInWindow) {
            return new SubResult("practiceCoverageScore", "练习知识点覆盖", null, "—", raw,
                    "近 30 天练习覆盖知识点", "近 30 天暂无答题记录", 0.30, 0);
        }
        double score = GuideSupport.round1(Math.min(100.0, 100.0 * kps.size() / f.totalKnowledgePoints()));
        return new SubResult("practiceCoverageScore", "练习知识点覆盖", score, trim(score) + "%", raw,
                "近 30 天练习覆盖 " + kps.size() + " / " + f.totalKnowledgePoints() + " 个知识点", null, 0.30,
                kps.size());
    }

    // ---------- 成长势头（变化） ----------

    static DimResult growthMomentum(Facts f, OffsetDateTime asOf) {
        SubResult masteryGain = masteryGainScore(f, asOf);
        SubResult gradeTrend = gradeTrendScore(f, asOf);
        SubResult correction = correctionRate(f, asOf);
        return buildDimension("growthMomentum", "成长势头", "change", W_GROWTH_MOMENTUM,
                List.of(masteryGain, gradeTrend, correction));
    }

    private static SubResult masteryGainScore(Facts f, OffsetDateTime asOf) {
        OffsetDateTime start = asOf.minusDays(WINDOW_DAYS);
        Map<String, List<MasteryHistoryFact>> byKp = new LinkedHashMap<>();
        for (MasteryHistoryFact h : f.masteryHistory()) {
            if (h == null || h.kpId() == null || h.createdAt() == null) continue;
            if (h.createdAt().isBefore(start) || h.createdAt().isAfter(asOf)) continue;
            byKp.computeIfAbsent(h.kpId(), k -> new ArrayList<>()).add(h);
        }
        if (byKp.isEmpty()) {
            return new SubResult("masteryGainScore", "掌握度提升", null, "—", Map.of("kps", 0),
                    "近 30 天首末掌握度差（按知识点取首条 before 与末条 after）", "暂无掌握度变化记录", 0.50, 0);
        }
        double sumDelta = 0;
        int count = 0;
        for (List<MasteryHistoryFact> rows : byKp.values()) {
            rows.sort(Comparator.comparing(MasteryHistoryFact::createdAt));
            MasteryHistoryFact first = rows.get(0);
            MasteryHistoryFact last = rows.get(rows.size() - 1);
            if (first.beforeScore() == null || last.afterScore() == null) continue;
            sumDelta += last.afterScore() - first.beforeScore();
            count++;
        }
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("kps", count);
        if (count == 0) {
            return new SubResult("masteryGainScore", "掌握度提升", null, "—", raw,
                    "近 30 天掌握度净变化", "掌握度记录缺少分数", 0.50, 0);
        }
        double avgDelta = sumDelta / count;
        raw.put("avgDelta", GuideSupport.round1(avgDelta));
        double score = clamp(50.0 + avgDelta * 2.5);
        return new SubResult("masteryGainScore", "掌握度提升", score, signed(avgDelta), raw,
                "近 30 天 " + count + " 个知识点平均净变化 " + signed(avgDelta) + " 分", null, 0.50, count);
    }

    private static SubResult gradeTrendScore(Facts f, OffsetDateTime asOf) {
        List<GradeFact> valid = validGrades(f, asOf);
        if (valid.size() < 2) {
            return new SubResult("gradeTrendScore", "成绩进步", null, "—", Map.of("grades", valid.size()),
                    "最近 ≤3 条与之前 ≤3 条已发布有效成绩均值差", "已发布有效成绩不足 2 条", 0.30, valid.size());
        }
        valid.sort(Comparator.comparing(GradeFact::gradedAt));
        int n = valid.size();
        int recentCount = Math.min(3, (n + 1) / 2);
        int prevCount = Math.min(3, n - recentCount);
        double recentAvg = avg(valid.subList(n - recentCount, n).stream().map(GradeFact::scorePct).toList());
        double prevAvg = avg(valid.subList(n - recentCount - prevCount, n - recentCount).stream()
                .map(GradeFact::scorePct).toList());
        double delta = recentAvg - prevAvg;
        double score = clamp(50.0 + delta * 2);
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("recentCount", recentCount);
        raw.put("previousCount", prevCount);
        raw.put("delta", GuideSupport.round1(delta));
        return new SubResult("gradeTrendScore", "成绩进步", score, signed(delta), raw,
                "近 " + recentCount + " 次与之前 " + prevCount + " 次成绩均值差 " + signed(delta) + " 分", null, 0.30,
                valid.size());
    }

    private static SubResult correctionRate(Facts f, OffsetDateTime asOf) {
        OffsetDateTime start = asOf.minusDays(WINDOW_DAYS);
        Map<String, List<AnswerFact>> byQuestion = new LinkedHashMap<>();
        for (AnswerFact a : f.answers()) {
            if (a == null || a.questionId() == null || a.answeredAt() == null || a.correct() == null) continue;
            if (a.answeredAt().isBefore(start) || a.answeredAt().isAfter(asOf)) continue;
            byQuestion.computeIfAbsent(a.questionId(), k -> new ArrayList<>()).add(a);
        }
        int wrongQuestions = 0;
        int corrected = 0;
        for (List<AnswerFact> rows : byQuestion.values()) {
            rows.sort(Comparator.comparing(AnswerFact::answeredAt));
            OffsetDateTime firstWrong = null;
            boolean laterCorrect = false;
            for (AnswerFact a : rows) {
                if (Boolean.FALSE.equals(a.correct()) && firstWrong == null) {
                    firstWrong = a.answeredAt();
                } else if (firstWrong != null && Boolean.TRUE.equals(a.correct())
                        && !a.answeredAt().isBefore(firstWrong)) {
                    laterCorrect = true;
                }
            }
            if (firstWrong != null) {
                wrongQuestions++;
                if (laterCorrect) corrected++;
            }
        }
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("corrected", corrected);
        raw.put("wrongQuestions", wrongQuestions);
        if (wrongQuestions == 0) {
            return new SubResult("selfCorrectionRate", "错题订正率", null, "—", raw,
                    "近 30 天曾答错且之后答对的题目占比", "近 30 天暂无错题", 0.20, 0);
        }
        double score = GuideSupport.round1(100.0 * corrected / wrongQuestions);
        return new SubResult("selfCorrectionRate", "错题订正率", score, trim(score) + "%", raw,
                "近 30 天订正 " + corrected + " / 曾答错 " + wrongQuestions + " 题", null, 0.20, wrongQuestions);
    }

    // ---------- 实际水平（结果） ----------

    static DimResult actualProficiency(Facts f, OffsetDateTime asOf) {
        SubResult masteryAvg = masteryAverage(f);
        SubResult recentGrade = recentGradeAvg(f, asOf);
        SubResult firstAttempt = firstAttemptAccuracy(f, asOf);
        SubResult coverage = masteryCoverage(f);
        return buildDimension("actualProficiency", "实际水平", "result", W_ACTUAL_PROFICIENCY,
                List.of(masteryAvg, recentGrade, firstAttempt, coverage));
    }

    private static SubResult masteryAverage(Facts f) {
        int sum = 0;
        int count = 0;
        for (MasteryFact m : f.masteries()) {
            if (m == null || m.mastery() == null) continue;
            sum += Math.max(0, Math.min(100, m.mastery()));
            count++;
        }
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("kps", count);
        if (count == 0) {
            return new SubResult("masteryAvg", "知识点平均掌握度", null, "—", raw,
                    "已评估知识点掌握度均值", "暂无掌握度记录", 0.35, 0);
        }
        double score = GuideSupport.round1((double) sum / count);
        return new SubResult("masteryAvg", "知识点平均掌握度", score, trim(score) + "%", raw,
                "已评估 " + count + " 个知识点平均掌握度 " + trim(score) + "%", null, 0.35, count);
    }

    private static SubResult recentGradeAvg(Facts f, OffsetDateTime asOf) {
        List<GradeFact> valid = validGrades(f, asOf);
        if (valid.isEmpty()) {
            return new SubResult("recentGradeAvg", "近期正式成绩", null, "—", Map.of("grades", 0),
                    "近 30 天最近 7 条已发布有效成绩平均得分率", "近 30 天暂无已发布有效成绩", 0.30, 0);
        }
        valid.sort(Comparator.comparing(GradeFact::gradedAt));
        List<GradeFact> recent = valid.size() > 7 ? valid.subList(valid.size() - 7, valid.size()) : valid;
        double score = GuideSupport.round1(avg(recent.stream().map(GradeFact::scorePct).toList()));
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("grades", recent.size());
        return new SubResult("recentGradeAvg", "近期正式成绩", score, trim(score) + "%", raw,
                "近 30 天最近 " + recent.size() + " 条有效成绩平均 " + trim(score) + "%", null, 0.30,
                recent.size());
    }

    private static SubResult firstAttemptAccuracy(Facts f, OffsetDateTime asOf) {
        OffsetDateTime start = asOf.minusDays(WINDOW_DAYS);
        int total = 0;
        int correct = 0;
        for (AnswerFact a : f.answers()) {
            if (a == null || a.answeredAt() == null || a.correct() == null || !Boolean.TRUE.equals(a.firstAttempt())) {
                continue;
            }
            if (a.answeredAt().isBefore(start) || a.answeredAt().isAfter(asOf)) continue;
            total++;
            if (Boolean.TRUE.equals(a.correct())) correct++;
        }
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("correct", correct);
        raw.put("total", total);
        if (total == 0) {
            return new SubResult("firstAttemptAccuracy", "首答正确率", null, "—", raw,
                    "近 30 天首次作答正确率（仅采用 firstAttempt 标记）", "近 30 天暂无首答样本", 0.20, 0);
        }
        double score = GuideSupport.round1(100.0 * correct / total);
        return new SubResult("firstAttemptAccuracy", "首答正确率", score, trim(score) + "%", raw,
                "近 30 天首答正确 " + correct + " / " + total + " 题", null, 0.20, total);
    }

    private static SubResult masteryCoverage(Facts f) {
        if (f.totalKnowledgePoints() <= 0) {
            return new SubResult("masteryCoverage", "掌握覆盖", null, "—", Map.of(),
                    "掌握度 ≥85 的知识点占比", "课程暂无知识点", 0.15, 0);
        }
        int mastered = 0;
        int measured = 0;
        for (MasteryFact m : f.masteries()) {
            if (m == null || m.mastery() == null) continue;
            measured++;
            if (m.mastery() >= 85) mastered++;
        }
        if (measured == 0) {
            return new SubResult("masteryCoverage", "掌握覆盖", null, "—", Map.of("mastered", 0),
                    "掌握度 ≥85 的知识点占比", "暂无掌握度记录", 0.15, 0);
        }
        double score = GuideSupport.round1(Math.min(100.0, 100.0 * mastered / f.totalKnowledgePoints()));
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("mastered", mastered);
        raw.put("total", f.totalKnowledgePoints());
        return new SubResult("masteryCoverage", "掌握覆盖", score, trim(score) + "%", raw,
                "已掌握 " + mastered + " / 课程 " + f.totalKnowledgePoints() + " 个知识点", null, 0.15, mastered);
    }

    // ---------- 公共 ----------

    private static DimResult buildDimension(String key, String label, String kind, double weight,
                                            List<SubResult> subs) {
        double weighted = 0;
        double weightSum = 0;
        int sample = 0;
        List<String> availableExplain = new ArrayList<>();
        for (SubResult s : subs) {
            sample += s.sample();
            if (s.score() != null) {
                weighted += s.weight() * s.score();
                weightSum += s.weight();
                availableExplain.add(s.explain());
            }
        }
        List<GuideArchiveModels.SubMetricView> views = subs.stream().map(SubResult::view).toList();
        if (weightSum <= 0) {
            String reason = subs.stream().map(SubResult::reason).filter(Objects::nonNull).findFirst()
                    .orElse("暂无可用证据");
            return new DimResult(key, label, kind, weight, null, sample, "数据不足：" + reason, reason, views);
        }
        double score = GuideSupport.round1(weighted / weightSum);
        return new DimResult(key, label, kind, weight, score, sample, String.join("；", availableExplain), null, views);
    }

    private static List<GradeFact> validGrades(Facts f, OffsetDateTime asOf) {
        OffsetDateTime start = asOf.minusDays(WINDOW_DAYS);
        List<GradeFact> out = new ArrayList<>();
        for (GradeFact g : f.grades()) {
            if (g == null || !g.published() || g.scorePct() == null || g.gradedAt() == null) continue;
            if (g.gradedAt().isBefore(start) || g.gradedAt().isAfter(asOf)) continue;
            double pct = g.scorePct();
            if (pct < 0 || pct > 100) continue;
            out.add(g);
        }
        return out;
    }

    private static List<OffsetDateTime> allActivityTimestamps(Facts f) {
        List<OffsetDateTime> out = new ArrayList<>();
        for (AnswerFact a : f.answers()) {
            if (a != null && a.answeredAt() != null) out.add(a.answeredAt());
        }
        for (SubmissionFact s : f.submissions()) {
            if (s != null && s.submitTime() != null) out.add(s.submitTime());
        }
        for (OffsetDateTime t : f.towerFinishes()) {
            if (t != null) out.add(t);
        }
        return out;
    }

    private static Set<LocalDate> activeDays(List<OffsetDateTime> timestamps, OffsetDateTime asOf, int days) {
        LocalDate endDate = asOf.atZoneSameInstant(CN_ZONE).toLocalDate();
        LocalDate startDate = endDate.minusDays(days - 1);
        Set<LocalDate> out = new HashSet<>();
        for (OffsetDateTime t : timestamps) {
            if (t.isAfter(asOf)) continue;
            LocalDate d = t.atZoneSameInstant(CN_ZONE).toLocalDate();
            if (!d.isBefore(startDate) && !d.isAfter(endDate)) out.add(d);
        }
        return out;
    }

    private static long daysBetween(OffsetDateTime first, OffsetDateTime asOf) {
        LocalDate a = first.atZoneSameInstant(CN_ZONE).toLocalDate();
        LocalDate b = asOf.atZoneSameInstant(CN_ZONE).toLocalDate();
        return Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(a, b));
    }

    private static double clamp(double value) {
        return GuideSupport.round1(Math.max(0.0, Math.min(100.0, value)));
    }

    private static double avg(List<Double> values) {
        double sum = 0;
        for (Double v : values) {
            if (v != null) sum += v;
        }
        return values.isEmpty() ? 0 : sum / values.size();
    }

    private static String trim(double value) {
        double r = GuideSupport.round1(value);
        if (Math.abs(r - Math.rint(r)) < 0.0001) return String.valueOf((int) Math.rint(r));
        return String.valueOf(r);
    }

    private static String signed(double value) {
        double r = GuideSupport.round1(value);
        String t = trim(r);
        return r > 0 ? "+" + t : t;
    }
}
