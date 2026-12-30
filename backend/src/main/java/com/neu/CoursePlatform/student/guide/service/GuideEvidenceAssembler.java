package com.neu.CoursePlatform.student.guide.service;

import com.neu.CoursePlatform.student.guide.GuideModels;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 证据特征计算：G=0.40 最近 30 天得分缺口，M=0.30 掌握缺口，T=0.20 可提交任务积压，R=0.10 近 7 天同段视频重看。
 * priority = round1(100 × Σ(w×f) / Σwa)，缺失特征不进入分母；null 永不当作 0。
 */
@Component
public class GuideEvidenceAssembler {

    public static final double W_G = 0.40;
    public static final double W_M = 0.30;
    public static final double W_T = 0.20;
    public static final double W_R = 0.10;
    public static final String RULE_VERSION = "g2";
    private static final Set<String> COMPLETED_STATES =
            Set.of("completed", "done", "graded", "passed", "submitted");

    public List<GuideModels.KpEvidence> assemble(GuideModels.StudySnapshot study,
                                                 GuideModels.AssessmentSnapshot assessment,
                                                 OffsetDateTime asOf) {
        Map<String, GuideModels.KpScoreRecord> latestScores = new HashMap<>();
        if (assessment != null && assessment.kpScores() != null) {
            for (GuideModels.KpScoreRecord k : assessment.kpScores()) {
                if (k == null || k.kpId() == null || k.scorePct() == null) {
                    continue;
                }
                if (!GuideSupport.withinDays(k.updatedAt(), asOf, 30)) {
                    continue;
                }
                GuideModels.KpScoreRecord old = latestScores.get(k.kpId());
                if (old == null || newer(k.updatedAt(), old.updatedAt())) {
                    latestScores.put(k.kpId(), k);
                }
            }
        }
        Map<String, List<String>> taskKpIds = new HashMap<>();
        if (study != null && study.tasks() != null) {
            for (GuideModels.StudyTask task : study.tasks()) {
                if (task != null && task.taskNo() != null && task.kpIds() != null) {
                    taskKpIds.putIfAbsent(task.taskNo(), task.kpIds());
                }
            }
        }
        Map<String, GuideModels.GradeRecord> latestGradeEv = new LinkedHashMap<>();
        if (assessment != null && assessment.results() != null) {
            for (GuideModels.GradeRecord r : assessment.results()) {
                if (r == null) {
                    continue;
                }
                List<String> kps = r.kpIds();
                if ((kps == null || kps.isEmpty()) && r.taskNo() != null) {
                    kps = taskKpIds.get(r.taskNo());
                }
                if (kps == null || kps.isEmpty()) {
                    continue;
                }
                for (String kpId : kps) {
                    if (kpId == null) {
                        continue;
                    }
                    GuideModels.GradeRecord old = latestGradeEv.get(kpId);
                    if (old == null || compareTime(r.gradedAt(), old.gradedAt()) >= 0) {
                        latestGradeEv.put(kpId, r);
                    }
                }
            }
        }

        boolean behaviorCaptured = study != null && study.behavior() != null;
        List<GuideModels.StudyBehavior> behaviors = behaviorCaptured ? study.behavior() : List.of();
        List<GuideModels.StudyTask> tasks = study == null ? List.of() : study.tasks();
        List<GuideModels.StudyNode> nodes = study == null ? List.of() : study.nodes();

        List<GuideModels.KpEvidence> out = new ArrayList<>();
        for (GuideModels.StudyNode node : nodes) {
            if (node == null || node.kpId() == null) {
                continue;
            }
            String kpId = node.kpId();
            String name = node.name() == null || node.name().isBlank() ? ("知识点 " + kpId) : node.name();

            GuideModels.KpScoreRecord scoreRec = latestScores.get(kpId);
            Double g = scoreRec == null ? null : Math.max(0.0, Math.min(100.0, 100.0 - scoreRec.scorePct()));
            Double scorePct = scoreRec == null ? null : scoreRec.scorePct();
            Integer sampleCount = scoreRec == null ? null : scoreRec.sampleCount();

            Double mastery = node.mastery() == null ? null : (double) node.mastery();
            Double m = mastery == null ? null : 1.0 - mastery / 100.0;

            List<GuideModels.StudyTask> kpTasks = validTasksForKp(tasks, kpId);
            int denominator = kpTasks.size();
            List<GuideModels.StudyTask> backlogTasks = new ArrayList<>();
            for (GuideModels.StudyTask task : kpTasks) {
                if (isBacklog(task)) {
                    backlogTasks.add(task);
                }
            }
            Double t = denominator == 0 ? null : (double) backlogTasks.size() / denominator;

            Double r;
            List<GuideModels.StudyBehavior> kpBehaviors = new ArrayList<>();
            if (!behaviorCaptured) {
                r = null;
            } else {
                for (GuideModels.StudyBehavior b : behaviors) {
                    if (b != null && kpId.equals(b.kpId()) && GuideSupport.withinDays(b.updatedAt(), asOf, 7)) {
                        kpBehaviors.add(b);
                    }
                }
                r = 0.0;
                // StudyEvents already aggregates these records over the last seven days.
                for (GuideModels.StudyBehavior b : kpBehaviors) {
                    double val = replayFactor(b);
                    if (val > r) {
                        r = val;
                    }
                }
            }

            double weighted = 0.0;
            double weightSum = 0.0;
            if (g != null) {
                double f = Math.min(1.0, Math.max(0.0, g / 100.0));
                weighted += W_G * f;
                weightSum += W_G;
            }
            if (m != null) {
                double f = Math.min(1.0, Math.max(0.0, m));
                weighted += W_M * f;
                weightSum += W_M;
            }
            if (t != null) {
                weighted += W_T * t;
                weightSum += W_T;
            }
            if (r != null) {
                weighted += W_R * r;
                weightSum += W_R;
            }
            Double priority = weightSum <= 0 ? null : GuideSupport.round1(100.0 * weighted / weightSum);

            List<String> evidenceIds = new ArrayList<>();
            GuideModels.GradeRecord gradeEv = latestGradeEv.get(kpId);
            if (g != null) {
                if ("answer_evidence".equals(scoreRec.basis())) evidenceIds.add("practice:" + kpId);
                else evidenceIds.add(gradeEv != null && gradeEv.submissionId() != null
                        ? "grade:" + gradeEv.submissionId() : "grade:kp:" + kpId);
            }
            for (GuideModels.StudyTask task : backlogTasks) {
                evidenceIds.add("task:" + task.taskNo());
            }
            if (r != null && r > 0) {
                GuideModels.StudyBehavior chosen = pickBehavior(kpBehaviors);
                if (chosen != null) {
                    evidenceIds.add(behaviorEvidenceId(chosen));
                }
            }
            // 一项全空时不制造虚假证据
            if (evidenceIds.isEmpty() && mastery != null) {
                evidenceIds.add("mastery:" + kpId);
            }

            int backlogCount = backlogTasks.size();
            String state = stateFromEvidence(node.mastery(), scorePct, g, m);
            out.add(new GuideModels.KpEvidence(kpId, name, node.mastery(), node.importance(),
                    Boolean.TRUE.equals(node.canDrill()), g, m, t, r, scorePct, sampleCount, priority,
                    List.copyOf(evidenceIds), state, behaviorCaptured, List.copyOf(kpTasks),
                    List.copyOf(kpBehaviors), backlogCount, denominator, countReplays(kpBehaviors),
                    scoreRec == null ? null : scoreRec.basis()));
        }
        return out;
    }

    /** 单条行为因子：非文档类优先 replays（/2），缺失时回退 passes-1（/2）；文档类回退 visits/3 或 replays/3。 */
    public double replayFactor(GuideModels.StudyBehavior b) {
        if (b == null) {
            return 0.0;
        }
        String kind = b.kind() == null ? "" : b.kind().toLowerCase(Locale.ROOT);
        boolean docKind = "doc".equals(kind) || "document".equals(kind) || "pdf".equals(kind)
                || "text".equals(kind) || "note".equals(kind);
        if (!docKind && (b.replays() != null || "video".equals(kind) || b.passes() != null)) {
            if (b.replays() != null) {
                return Math.min(Math.max(0, b.replays()) / 2.0, 1.0);
            }
            if (b.passes() != null) {
                return Math.min(Math.max(0, b.passes() - 1) / 2.0, 1.0);
            }
            return 0.0;
        }
        if (b.visits() != null) {
            return Math.min(Math.max(0, b.visits()) / 3.0, 1.0);
        }
        if (b.replays() != null) {
            return Math.min(Math.max(0, b.replays()) / 3.0, 1.0);
        }
        return 0.0;
    }

    private GuideModels.StudyBehavior pickBehavior(List<GuideModels.StudyBehavior> list) {
        return list.stream()
                .filter(b -> replayFactor(b) > 0)
                .max(Comparator.comparingDouble(this::replayFactor)
                        .thenComparing(b -> b.id() == null ? "" : b.id()))
                .orElse(null);
    }

    private int countReplays(List<GuideModels.StudyBehavior> list) {
        int max = 0;
        for (GuideModels.StudyBehavior b : list) {
            if (b != null && b.replays() != null) {
                max = Math.max(max, b.replays());
            }
        }
        return max;
    }

    public static String behaviorEvidenceId(GuideModels.StudyBehavior b) {
        String kind = b.kind() == null ? "video" : b.kind().toLowerCase(Locale.ROOT);
        String id = b.id() == null ? "unknown" : b.id();
        if ("video".equals(kind) || b.replays() != null || b.startSec() != null) {
            return "video:" + id + ":" + (b.startSec() == null ? "" : b.startSec());
        }
        return kind + ":" + id;
    }

    private List<GuideModels.StudyTask> validTasksForKp(List<GuideModels.StudyTask> tasks, String kpId) {
        Map<String, GuideModels.StudyTask> unique = new LinkedHashMap<>();
        for (GuideModels.StudyTask task : tasks) {
            if (task == null || task.taskNo() == null || task.kpIds() == null || !task.kpIds().contains(kpId)) {
                continue;
            }
            String status = task.status() == null ? "" : task.status().toLowerCase(Locale.ROOT);
            if ("draft".equals(status) || "cancelled".equals(status)) {
                continue;
            }
            if (!isCompleted(task) && !Boolean.TRUE.equals(task.canSubmit())) {
                // 已完成或可提交的任务才进入分母；已关闭/不可提交且未完成的任务不进入
                continue;
            }
            unique.putIfAbsent(task.taskNo(), task);
        }
        return new ArrayList<>(unique.values());
    }

    private static boolean isCompleted(GuideModels.StudyTask task) {
        String state = task.state() == null ? "" : task.state().toLowerCase(Locale.ROOT);
        return COMPLETED_STATES.contains(state);
    }

    public static boolean isBacklog(GuideModels.StudyTask task) {
        if (task == null || !Boolean.TRUE.equals(task.canSubmit())) {
            return false;
        }
        String state = task.state() == null ? "" : task.state().toLowerCase(Locale.ROOT);
        return "pending".equals(state) || "returned".equals(state) || "overdue".equals(state);
    }

    public static String stateFromEvidence(Integer mastery, Double scorePct, Double g, Double m) {
        boolean has = g != null || m != null;
        if (!has) {
            return "unknown";
        }
        if ((scorePct != null && scorePct < 60) || (mastery != null && mastery < 60)) {
            return "weak";
        }
        if (mastery != null && mastery >= 85) {
            return "mastered";
        }
        return "learning";
    }

    /** 保留旧签名供 service 过渡使用；新逻辑请调用 {@link #stateFromEvidence}。 */
    public static String stateFromMastery(Integer mastery) {
        Double m = mastery == null ? null : 1.0 - mastery / 100.0;
        return stateFromEvidence(mastery, null, m, m);
    }

    private static boolean newer(String a, String b) {
        return compareTime(a, b) > 0;
    }

    private static int compareTime(String a, String b) {
        OffsetDateTime ta = GuideSupport.parseOffset(a);
        OffsetDateTime tb = GuideSupport.parseOffset(b);
        if (ta == null && tb == null) {
            return String.valueOf(a).compareTo(String.valueOf(b));
        }
        if (ta == null) {
            return -1;
        }
        if (tb == null) {
            return 1;
        }
        return ta.compareTo(tb);
    }
}
