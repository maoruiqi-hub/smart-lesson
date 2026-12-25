package com.neu.CoursePlatform.student.guide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.neu.CoursePlatform.entity.KnowledgePoint;
import com.neu.CoursePlatform.entity.LearningAnswerEvidence;
import com.neu.CoursePlatform.entity.LearningTask;
import com.neu.CoursePlatform.entity.TaskSubmission;
import com.neu.CoursePlatform.mapper.LearningAnswerEvidenceMapper;
import com.neu.CoursePlatform.service.KnowledgePointService;
import com.neu.CoursePlatform.service.LearningTaskService;
import com.neu.CoursePlatform.service.TaskSubmissionService;
import com.neu.CoursePlatform.student.guide.GuideModels;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 本仓兼容适配：用 task_submission 与 learning_answer_evidence 构造规范化成绩/知识点分数。
 * 该来源不是正式成绩，gradedAt 以提交或教师干预时间近似，单知识点任务给出有限近似分。
 */
@Component
public class LocalAssessmentGateway {

    private final TaskSubmissionService submissionService;
    private final LearningTaskService taskService;
    private final KnowledgePointService knowledgePointService;
    private final LearningAnswerEvidenceMapper evidenceMapper;

    public LocalAssessmentGateway(TaskSubmissionService submissionService,
                                  LearningTaskService taskService,
                                  KnowledgePointService knowledgePointService,
                                  LearningAnswerEvidenceMapper evidenceMapper) {
        this.submissionService = submissionService;
        this.taskService = taskService;
        this.knowledgePointService = knowledgePointService;
        this.evidenceMapper = evidenceMapper;
    }

    public GuideModels.AssessmentSnapshot fetch(String studentNo, String courseCode, OffsetDateTime asOf) {
        List<TaskSubmission> submissions = safe(submissionService.listByStudentNoAndCourse(studentNo, courseCode));
        Map<String, LearningTask> taskByNo = new HashMap<>();
        List<LearningTask> tasks = safe(taskService.listByCourseCode(courseCode));
        for (LearningTask t : tasks) {
            if (t != null && t.getTaskNo() != null) {
                taskByNo.put(t.getTaskNo(), t);
            }
        }

        Map<String, List<TaskSubmission>> byTask = new LinkedHashMap<>();
        for (TaskSubmission sub : submissions) {
            if (sub == null || sub.getTaskNo() == null) {
                continue;
            }
            if ("superseded".equalsIgnoreCase(sub.getStatus())) {
                continue;
            }
            byTask.computeIfAbsent(sub.getTaskNo(), k -> new ArrayList<>()).add(sub);
        }

        List<GuideModels.GradeRecord> results = new ArrayList<>();
        List<GuideModels.PendingRecord> pending = new ArrayList<>();
        Map<String, String> kpNames = new HashMap<>();
        for (KnowledgePoint kp : safe(knowledgePointService.listByCourseCode(courseCode, null))) {
            if (kp != null && kp.getKnowledgePointId() != null) {
                kpNames.put(String.valueOf(kp.getKnowledgePointId()), kp.getName());
            }
        }

        for (Map.Entry<String, List<TaskSubmission>> entry : byTask.entrySet()) {
            String taskNo = entry.getKey();
            TaskSubmission sub = chooseLatest(entry.getValue());
            if (sub == null) {
                continue;
            }
            LearningTask task = taskByNo.get(taskNo);
            if (task == null) {
                task = taskService.getById(taskNo);
            }
            if (task != null && ("draft".equalsIgnoreCase(task.getStatus()) || "cancelled".equalsIgnoreCase(task.getStatus()))) {
                continue;
            }
            String taskName = task != null && task.getTaskName() != null && !task.getTaskName().isBlank()
                    ? task.getTaskName() : ("任务 " + taskNo);
            List<String> kpIds = task == null ? List.of() : GuideSupport.parseKpIds(task.getKnowledgePoints());
            String status = sub.getStatus() == null ? "submitted" : sub.getStatus().toLowerCase();
            String time = GuideSupport.formatTime(sub.getInterventionAt() != null ? sub.getInterventionAt() : sub.getSubmitTime());
            if ("graded".equals(status)) {
                Integer maxScore = task != null && task.getScore() != null ? task.getScore() : null;
                Double pct = null;
                if (sub.getScore() != null && maxScore != null && maxScore > 0) {
                    pct = GuideSupport.round1(sub.getScore() * 100.0 / maxScore);
                }
                results.add(new GuideModels.GradeRecord(
                        sub.getSubmissionId(), taskNo, taskName, sub.getAttemptNumber(), sub.getAttemptNumber(),
                        "graded", true, sub.getScore(), maxScore, pct, time, sub.getFeedback(), kpIds,
                        "legacy_time_approximation"));
            } else if ("submitted".equals(status) || "returned".equals(status)) {
                pending.add(new GuideModels.PendingRecord(sub.getSubmissionId(), taskNo, status,
                        GuideSupport.formatTime(sub.getSubmitTime()), taskName));
            }
        }
        results.sort(Comparator.comparing((GuideModels.GradeRecord r) -> r.gradedAt() == null ? "" : r.gradedAt()).reversed()
                .thenComparing(GuideModels.GradeRecord::taskNo, Comparator.nullsLast(String::compareTo)));

        List<GuideModels.KpScoreRecord> kpScores = buildKpScores(studentNo, courseCode, asOf, results, kpNames);

        StringBuilder digest = new StringBuilder();
        results.forEach(r -> digest.append(r.taskNo()).append('|').append(r.submissionId()).append('|')
                .append(r.revision()).append('|').append(r.score()).append('|').append(r.maxScore()).append('|')
                .append(r.gradedAt()).append(';'));
        pending.forEach(p -> digest.append('p').append(p.taskNo()).append('|').append(p.submissionId()).append('|')
                .append(p.status()).append(';'));
        kpScores.forEach(k -> digest.append('k').append(k.kpId()).append('|').append(k.scorePct()).append('|')
                .append(k.sampleCount()).append(';'));
        String gradeVersion = "legacy-" + GuideSupport.shortHash(digest.toString(), 12);

        return new GuideModels.AssessmentSnapshot(courseCode, gradeVersion, results, pending, kpScores,
                "legacy", "ok", GuideSupport.formatTime(asOf),
                "本仓兼容接口（gradedAt 以提交/干预时间近似，仅单知识点正式任务提供近似知识点分数）");
    }

    private TaskSubmission chooseLatest(List<TaskSubmission> subs) {
        return subs.stream()
                .filter(Objects::nonNull)
                .max(Comparator
                        .comparing((TaskSubmission s) -> s.getAttemptNumber() == null ? 0 : s.getAttemptNumber())
                        .thenComparing(s -> s.getSubmitTime() == null ? LocalDateTime.MIN : s.getSubmitTime())
                        .thenComparing(s -> s.getSubmissionId() == null ? "" : s.getSubmissionId()))
                .orElse(null);
    }

    private List<GuideModels.KpScoreRecord> buildKpScores(String studentNo, String courseCode, OffsetDateTime asOf,
                                                         List<GuideModels.GradeRecord> results,
                                                         Map<String, String> kpNames) {
        LocalDateTime since = asOf.minusDays(30).toLocalDateTime();
        List<LearningAnswerEvidence> evidenceList = new ArrayList<>();
        try {
            evidenceList = safe(evidenceMapper.selectList(new LambdaQueryWrapper<LearningAnswerEvidence>()
                    .eq(LearningAnswerEvidence::getStudentNo, studentNo)
                    .eq(LearningAnswerEvidence::getCourseCode, courseCode)
                    .ge(LearningAnswerEvidence::getAnsweredAt, since)));
        } catch (Exception ignored) {
            // 兼容无表/无数据环境：退化为仅正式成绩
        }
        Map<String, List<LearningAnswerEvidence>> byKp = new LinkedHashMap<>();
        for (LearningAnswerEvidence ev : evidenceList) {
            if (ev == null || ev.getKnowledgePointId() == null) {
                continue;
            }
            if (ev.getAnsweredAt() != null && ev.getAnsweredAt().isBefore(since)) {
                continue;
            }
            byKp.computeIfAbsent(String.valueOf(ev.getKnowledgePointId()), k -> new ArrayList<>()).add(ev);
        }
        List<GuideModels.KpScoreRecord> out = new ArrayList<>();
        for (Map.Entry<String, List<LearningAnswerEvidence>> e : byKp.entrySet()) {
            List<LearningAnswerEvidence> rows = e.getValue();
            long correct = rows.stream().filter(r -> Boolean.TRUE.equals(r.getCorrect())).count();
            double pct = GuideSupport.round1(correct * 100.0 / rows.size());
            LocalDateTime latest = rows.stream().map(LearningAnswerEvidence::getAnsweredAt)
                    .filter(Objects::nonNull).max(LocalDateTime::compareTo).orElse(null);
            out.add(new GuideModels.KpScoreRecord(e.getKey(), kpNames.get(e.getKey()), pct, rows.size(),
                    rows.size() - (int) correct, GuideSupport.formatTime(latest), "answer_evidence"));
        }
        // Fall back per point. One point with drills must not hide grades for all other points.
        // 仅当本仓正式任务只绑定一个知识点时，才用任务得分率近似知识点分数，并标注 basis。
        Map<String, List<GuideModels.GradeRecord>> singleKp = new LinkedHashMap<>();
        for (GuideModels.GradeRecord r : results) {
            if (r.scorePct() != null && r.kpIds() != null && r.kpIds().size() == 1 && !byKp.containsKey(r.kpIds().get(0))) {
                singleKp.computeIfAbsent(r.kpIds().get(0), k -> new ArrayList<>()).add(r);
            }
        }
        for (Map.Entry<String, List<GuideModels.GradeRecord>> e : singleKp.entrySet()) {
            List<GuideModels.GradeRecord> rows = e.getValue();
            double avg = GuideSupport.round1(rows.stream().mapToDouble(GuideModels.GradeRecord::scorePct).average().orElse(0));
            String latest = rows.stream().map(GuideModels.GradeRecord::gradedAt).filter(Objects::nonNull)
                    .max(String::compareTo).orElse(null);
            out.add(new GuideModels.KpScoreRecord(e.getKey(), kpNames.get(e.getKey()), avg, rows.size(), null,
                    latest, "single_kp_task_approx"));
        }
        return out;
    }

    private static <T> List<T> safe(List<T> list) {
        return list == null ? List.of() : list;
    }
}
