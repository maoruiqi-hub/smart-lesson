package com.neu.CoursePlatform.student.guide.service;

import com.neu.CoursePlatform.student.guide.GuideModels;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 将候选知识点变成可执行步骤：
 * 视频片段+专项 -> 文档/练习 -> 资料/真实任务；过滤不可打开资源与不可提交任务。
 * 24 小时内无新证据跳过原候选，近 7 天同点专项达标停止重复推视频，刚完成专项优先回原关/错因复习。
 */
@Component
public class GuideActionResolver {

    public GuideModels.FocusRecommendation resolve(String recId, GuideModels.Candidate candidate,
                                                   GuideModels.StudySnapshot study, OffsetDateTime asOf,
                                                   String source, String modelStatus) {
        return resolve(recId, candidate, study, asOf, source, modelStatus, null);
    }

    public GuideModels.FocusRecommendation resolve(String recId, GuideModels.Candidate candidate,
                                                   GuideModels.StudySnapshot study, OffsetDateTime asOf,
                                                   String source, String modelStatus,
                                                   GuideModels.ActionStep secondCandidatePrimary) {
        GuideModels.KpEvidence ev = candidate.evidence();
        String kpId = ev.kpId();
        String kpName = ev.name();
        String category = candidate.category();

        List<GuideModels.StudyResource> resources = study == null ? List.of() : study.resources();
        GuideModels.StudyResource video = pickVideo(resources, ev);
        GuideModels.StudyResource doc = pickDoc(resources, kpId);
        List<GuideModels.StudyTask> backlog = backlogTasks(ev);
        GuideModels.StudyTask task = backlog.isEmpty() ? null : backlog.get(0);
        boolean drill = ev.canDrill();
        GuideModels.StudyDrill recentGood = recentGoodDrill(study, kpId, asOf);

        List<GuideModels.ActionStep> steps = new ArrayList<>();
        if ("task".equals(category)) {
            if (task != null) {
                steps.add(taskStep(kpId, task, "完成任务：" + taskName(task)));
            } else if (drill) {
                steps.add(drillStep(kpId, "start", "专项练习：练 3 题"));
            } else {
                steps.add(mapStep(kpId, "回到知识图谱"));
            }
        } else if ("cold_start".equals(category) || "new".equals(category)) {
            if (drill) {
                steps.add(drillStep(kpId, "s0", "试练三题"));
            } else if (task != null) {
                steps.add(taskStep(kpId, task, "先完成任务：" + taskName(task)));
            } else if (video != null) {
                steps.add(resourceStep(kpId, video, segmentFor(video, kpId)));
            } else if (doc != null) {
                steps.add(resourceStep(kpId, doc, null));
            } else {
                steps.add(mapStep(kpId, "先查看知识点"));
            }
        } else if ("behavior".equals(category) && recentGood == null) {
            if (video != null) {
                steps.add(resourceStep(kpId, video, segmentFor(video, kpId)));
            } else if (doc != null) {
                steps.add(resourceStep(kpId, doc, null));
            } else if (drill) {
                steps.add(drillStep(kpId, "s0", "专项练习：练 3 题"));
            } else {
                steps.add(mapStep(kpId, "回到知识图谱"));
            }
            if (drill && steps.stream().noneMatch(s -> "drill".equals(s.type()))) {
                steps.add(drillStep(kpId, "s1", "专项练习：练 3 题"));
            }
        } else {
            if (recentGood != null) {
                // 刚完成专项（>=2/3）：不再推同段视频，优先回原关/错因复习
                steps.add(mapStep(kpId, "查看知识图谱"));
                if (drill) {
                    steps.add(drillStep(kpId, "s1", "再练三题"));
                } else if (task != null) {
                    steps.add(taskStep(kpId, task, "完成任务：" + taskName(task)));
                }
            } else if (video != null) {
                steps.add(resourceStep(kpId, video, segmentFor(video, kpId)));
                if (drill) {
                    steps.add(drillStep(kpId, "s1", "专项练习：练 3 题"));
                }
                steps.add(mapStep(kpId, "查看知识图谱"));
            } else if (doc != null) {
                steps.add(resourceStep(kpId, doc, null));
                if (drill) {
                    steps.add(drillStep(kpId, "s1", "专项练习：练 3 题"));
                }
                steps.add(mapStep(kpId, "查看知识图谱"));
            } else if (drill) {
                steps.add(drillStep(kpId, "s0", "专项练习：练 3 题"));
                steps.add(mapStep(kpId, "查看知识图谱"));
            } else if (task != null) {
                steps.add(taskStep(kpId, task, "完成任务：" + taskName(task)));
                steps.add(mapStep(kpId, "查看知识图谱"));
            } else {
                steps.add(mapStep(kpId, "回到知识图谱"));
            }
            if (steps.isEmpty()) {
                steps.add(drill ? drillStep(kpId, "s0", "专项练习：练 3 题") : mapStep(kpId, "回到知识图谱"));
            }
        }
        // 统一重排 stepId，避免遗漏/重复
        List<GuideModels.ActionStep> normalizedSteps = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) {
            GuideModels.ActionStep s = steps.get(i);
            normalizedSteps.add(new GuideModels.ActionStep("s" + i, s.type(), s.kind(), s.id(), s.startSec(),
                    s.endSec(), s.kpId(), s.taskNo(), s.title()));
        }

        GuideModels.AlternativeAction alternative = buildAlternative(kpId, normalizedSteps, task, drill, doc,
                secondCandidatePrimary);
        String reason = buildReason(candidate, recentGood, video, normalizedSteps);
        String check = buildCheck(category, kpName);

        return new GuideModels.FocusRecommendation(recId, kpId, kpName, source, ev.priority(), reason,
                ev.evidenceIds(), normalizedSteps, alternative, check, modelStatus, null, null);
    }

    public GuideModels.AlternativeAction buildAlternative(String kpId, List<GuideModels.ActionStep> steps,
                                                          GuideModels.StudyTask task, boolean drill,
                                                          GuideModels.StudyResource doc) {
        return buildAlternative(kpId, steps, task, drill, doc, null);
    }

    public GuideModels.AlternativeAction buildAlternative(String kpId, List<GuideModels.ActionStep> steps,
                                                          GuideModels.StudyTask task, boolean drill,
                                                          GuideModels.StudyResource doc,
                                                          GuideModels.ActionStep secondCandidatePrimary) {
        boolean hasTask = steps.stream().anyMatch(s -> "task".equals(s.type()));
        if (task != null && !hasTask) {
            return new GuideModels.AlternativeAction("alt", "task", "task", task.taskNo(), null, null, kpId, task.taskNo());
        }
        if (secondCandidatePrimary != null) {
            String targetKpId = secondCandidatePrimary.kpId() == null || secondCandidatePrimary.kpId().isBlank()
                    ? kpId : secondCandidatePrimary.kpId();
            return new GuideModels.AlternativeAction("alt", secondCandidatePrimary.type(),
                    secondCandidatePrimary.kind(), secondCandidatePrimary.id(),
                    secondCandidatePrimary.startSec(), secondCandidatePrimary.endSec(),
                    targetKpId, secondCandidatePrimary.taskNo());
        }
        boolean hasDrill = steps.stream().anyMatch(s -> "drill".equals(s.type()));
        if (drill && !hasDrill) {
            return new GuideModels.AlternativeAction("alt", "drill", "knowledge", kpId, null, null, kpId, null);
        }
        if (doc != null && steps.stream().noneMatch(s -> "resource".equals(s.type()) && doc.id().equals(s.id()))) {
            return new GuideModels.AlternativeAction("alt", "resource", doc.kind(), doc.id(),
                    doc.startSec(), doc.endSec(), kpId, null);
        }
        boolean hasMap = steps.stream().anyMatch(s -> "map".equals(s.type()));
        if (!hasMap) {
            return new GuideModels.AlternativeAction("alt", "map", "node", kpId, null, null, kpId, null);
        }
        return new GuideModels.AlternativeAction("alt", "graph", "knowledge_graph", kpId, null, null, kpId, null);
    }

    // A retired video can remain part of a learner's history. Attribute a count only to its own clip.
    private int replayCountForStep(GuideModels.KpEvidence ev, GuideModels.StudyResource video,
                                   List<GuideModels.ActionStep> steps) {
        if (video == null || ev.kpBehaviors() == null) return 0;
        for (var step : steps) {
            if (!"resource".equals(step.type()) || !java.util.Objects.equals(video.id(), step.id())
                    || !validRange(step.startSec(), step.endSec())) continue;
            return ev.kpBehaviors().stream().filter(b -> b != null && b.replays() != null && b.replays() > 0
                    && java.util.Objects.equals(b.id(),step.id())
                    && (b.kind() == null || b.kind().equals("video") || b.kind().equals(step.kind()))
                    && validRange(b.startSec(),b.endSec()) && b.startSec() < step.endSec() && b.endSec() > step.startSec())
                    .mapToInt(GuideModels.StudyBehavior::replays).max().orElse(0);
        }
        return 0;
    }

    private String buildReason(GuideModels.Candidate candidate, GuideModels.StudyDrill recentGood,
                               GuideModels.StudyResource video, List<GuideModels.ActionStep> steps) {
        GuideModels.KpEvidence ev = candidate.evidence();
        var parts = new ArrayList<String>();
        if (candidate.relationTargetName()!=null)
            parts.add("学「"+candidate.relationTargetName()+"」前，先补一补「"+ev.name()+"」");
        if (ev.replayCount()!=null && ev.replayCount()>0) {
            int repeats = replayCountForStep(ev, video, steps);
            if (repeats > 0) parts.add("这段视频你已回看 " + repeats + " 次");
            else if (steps.stream().anyMatch(step -> "resource".equals(step.type()) && validRange(step.startSec(), step.endSec())))
                parts.add("你回看过这个知识点的其他片段");
            else parts.add("最近七天里，你回看过相关视频");
        }
        if (ev.scorePct()!=null) {
            String pct=trimNumber(ev.scorePct())+"%";
            boolean answers="answer_evidence".equals(ev.scoreBasis());
            if (answers && Integer.valueOf(1).equals(ev.sampleCount()))
                parts.add(ev.scorePct()==0 ? "上次练到这里时答错了" : "上次练到这里时答对了");
            else if (answers) parts.add("近期答题正确率为 "+pct);
            else if ("single_kp_task_approx".equals(ev.scoreBasis())) parts.add("相关作业平均得分率为 "+pct);
            else parts.add("最近得分率为 "+pct);
        } else if (ev.mastery()!=null) parts.add("目前掌握度为 "+ev.mastery()+"%");
        if (ev.backlogCount()!=null && ev.backlogCount()>0)
            parts.add("还有 "+ev.backlogCount()+" 项相关任务待完成");
        if (parts.isEmpty()) parts.add(switch(candidate.category()) {
            case "new" -> "前面的知识点都学过了";
            case "task" -> "相关任务快到期了";
            case "behavior" -> "你已经看过几次相关资料";
            default -> "这里还没有作答记录";
        });
        String fact=String.join("，",parts)+"。";
        String suffix;
        if (recentGood!=null && !steps.isEmpty() && "map".equals(steps.get(0).type())) {
            suffix="上次专项答对了 "+recentGood.correctCount()+" 道，去地图上选下一站吧。";
        } else if (!steps.isEmpty() && "resource".equals(steps.get(0).type())) {
            var first=steps.get(0);
            String where=first.startSec()!=null && first.endSec()!=null ?
                    "从 "+clock(first.startSec())+" 看到 "+clock(first.endSec()) : "先看课程资料";
            suffix=where+(steps.stream().anyMatch(s->"drill".equals(s.type())) ? "，再练三题。" : "。");
        } else if (!steps.isEmpty() && "drill".equals(steps.get(0).type())) {
            suffix="练三题，看看还有哪里不熟。";
        } else if (!steps.isEmpty() && "task".equals(steps.get(0).type())) {
            suffix="先完成这项任务。";
        } else suffix="先从知识点讲解看起吧。";
        String result = fact + suffix;
        return result.length() > 240 ? result.substring(0,240) : result;
    }

    private static String clock(int sec) {
        return String.format(java.util.Locale.ROOT,"%02d:%02d",sec/60,sec%60);
    }

    private String buildCheck(String category, String kpName) {
        return switch (category) {
            case "cold_start" -> "先做一次练习，看看自己会了多少。";
            case "new" -> "完成「" + kpName + "」的练习后，可以在成长档案查看掌握度。";
            case "task" -> "提交后，可在课程任务里查看批改进度。";
            case "behavior" -> "练完三题后，回营地查看下一步建议。";
            default -> "练完后，看看「" + kpName + "」的掌握度有何变化。";
        };
    }

    private GuideModels.StudyResource pickVideo(List<GuideModels.StudyResource> resources, GuideModels.KpEvidence evidence) {
        String kpId = evidence.kpId();
        // 同一知识点可能映射多个视频和片段。选回看最多的可播放片段，不能指向排在前面的其他视频。
        var watched = evidence.kpBehaviors() == null ? List.<GuideModels.StudyBehavior>of() : evidence.kpBehaviors();
        for (var window : watched.stream().filter(b -> b != null && b.replays() != null && b.replays() > 0
                && validRange(b.startSec(), b.endSec())).sorted(Comparator.comparingInt(
                (GuideModels.StudyBehavior b) -> b.replays()).reversed()).toList()) {
            for (var video : resources) {
                if (video == null || !Boolean.TRUE.equals(video.canOpen()) || !isVideo(video)
                        || !java.util.Objects.equals(video.id(), window.id()) || !resourceMatches(video, kpId)) continue;
                if (window.kind() != null && !"video".equals(window.kind()) && !window.kind().equals(video.kind())) continue;
                var linked = video.segments() == null ? List.<GuideModels.StudySegment>of() : video.segments();
                var match = linked.stream().filter(seg -> seg != null && kpId.equals(seg.kpId())
                        && validRange(seg.startSec(), seg.endSec()) && seg.startSec() < window.endSec()
                        && seg.endSec() > window.startSec()).findFirst();
                if (match.isEmpty() && !linked.isEmpty()) continue;
                var segment = match.orElseGet(() -> new GuideModels.StudySegment(kpId, window.startSec(), window.endSec(), video.title()));
                return new GuideModels.StudyResource(video.kind(), video.id(), video.title(), video.media(), video.kpIds(),
                        segment.startSec(), segment.endSec(), List.of(segment), true);
            }
        }
        return resources.stream()
                .filter(r -> r != null && Boolean.TRUE.equals(r.canOpen()) && resourceMatches(r, kpId))
                .filter(this::isVideo)
                .filter(r -> validSegment(r, kpId) != null)
                .sorted(Comparator.comparingInt((GuideModels.StudyResource r) -> {
                    GuideModels.StudySegment s = validSegment(r, kpId);
                    return s == null || s.startSec() == null ? Integer.MAX_VALUE : s.startSec();
                }).thenComparing(r -> r.id() == null ? "" : r.id()))
                .findFirst().orElse(null);
    }

    private GuideModels.StudyResource pickDoc(List<GuideModels.StudyResource> resources, String kpId) {
        return resources.stream()
                .filter(r -> r != null && Boolean.TRUE.equals(r.canOpen()) && resourceMatches(r, kpId))
                .filter(r -> !isVideo(r))
                .sorted(Comparator.comparing(r -> r.id() == null ? "" : r.id()))
                .findFirst().orElse(null);
    }

    private boolean isVideo(GuideModels.StudyResource r) {
        if (r.media() != null && r.media().toLowerCase(Locale.ROOT).contains("video")) {
            return true;
        }
        return r.segments() != null && !r.segments().isEmpty();
    }

    private GuideModels.StudySegment validSegment(GuideModels.StudyResource r, String kpId) {
        if (r.segments() != null) {
            for (GuideModels.StudySegment s : r.segments()) {
                if (s != null && kpId.equals(s.kpId()) && validRange(s.startSec(), s.endSec())) {
                    return s;
                }
            }
        }
        if (r.kpIds() != null && r.kpIds().contains(kpId) && validRange(r.startSec(), r.endSec())) {
            return new GuideModels.StudySegment(kpId, r.startSec(), r.endSec(), r.title());
        }
        if (r.kpIds() != null && r.kpIds().contains(kpId) && r.startSec() == null && r.endSec() == null) {
            return new GuideModels.StudySegment(kpId, null, null, r.title());
        }
        return null;
    }

    private GuideModels.StudySegment segmentFor(GuideModels.StudyResource r, String kpId) {
        return validSegment(r, kpId);
    }

    private boolean validRange(Integer start, Integer end) {
        if (start == null || end == null) {
            return false;
        }
        return start >= 0 && end > start;
    }

    private boolean resourceMatches(GuideModels.StudyResource r, String kpId) {
        return GuideCandidateRanker.resourceMatches(r, kpId);
    }

    private GuideModels.ActionStep resourceStep(String kpId, GuideModels.StudyResource r, GuideModels.StudySegment seg) {
        Integer start = seg == null ? null : seg.startSec();
        Integer end = seg == null ? null : seg.endSec();
        String title = seg != null && seg.title() != null && !seg.title().isBlank() ? seg.title()
                : (r.title() == null ? "学习资源" : r.title());
        return new GuideModels.ActionStep("s0", "resource", r.kind() == null ? "resource" : r.kind(), r.id(),
                start, end, kpId, null, title);
    }

    private GuideModels.ActionStep drillStep(String kpId, String stepId, String title) {
        return new GuideModels.ActionStep(stepId, "drill", "knowledge", kpId, null, null, kpId, null, title);
    }

    private GuideModels.ActionStep mapStep(String kpId, String title) {
        return new GuideModels.ActionStep("s0", "map", "node", kpId, null, null, kpId, null, title);
    }

    private GuideModels.ActionStep taskStep(String kpId, GuideModels.StudyTask task, String title) {
        return new GuideModels.ActionStep("s0", "task", "task", task.taskNo(), null, null, kpId, task.taskNo(), title);
    }

    private List<GuideModels.StudyTask> backlogTasks(GuideModels.KpEvidence ev) {
        if (ev.kpTasks() == null) {
            return List.of();
        }
        return ev.kpTasks().stream()
                .filter(GuideEvidenceAssembler::isBacklog)
                .sorted(Comparator.comparing((GuideModels.StudyTask t) -> {
                    OffsetDateTime d = GuideSupport.parseOffset(t.deadline());
                    return d == null ? OffsetDateTime.MAX : d;
                }).thenComparing(t -> t.taskNo() == null ? "" : t.taskNo()))
                .toList();
    }

    private String taskName(GuideModels.StudyTask task) {
        if (task.taskName() != null && !task.taskName().isBlank()) {
            return task.taskName();
        }
        return "任务 " + task.taskNo();
    }

    private GuideModels.StudyDrill recentGoodDrill(GuideModels.StudySnapshot study, String kpId, OffsetDateTime asOf) {
        if (study == null || study.recentDrills() == null) {
            return null;
        }
        List<GuideModels.StudyDrill> drills = study.recentDrills().stream()
                .filter(d -> d != null && kpId.equals(d.kpId()) && d.total() != null && d.total() > 0
                        && d.correctCount() != null)
                .filter(d -> {
                    OffsetDateTime t = GuideSupport.parseOffset(d.finishedAt());
                    return t == null || !t.isBefore(asOf.minusDays(7));
                })
                .sorted(Comparator.comparing((GuideModels.StudyDrill d) -> {
                    OffsetDateTime t = GuideSupport.parseOffset(d.finishedAt());
                    return t == null ? OffsetDateTime.MIN : t;
                }).reversed())
                .toList();
        if (drills.isEmpty()) {
            return null;
        }
        GuideModels.StudyDrill latest = drills.get(0);
        if (!isGoodDrill(latest)) {
            return null;
        }
        if (drills.size() >= 2 && !isGoodDrill(drills.get(1))) {
            return null;
        }
        return latest;
    }

    private boolean isGoodDrill(GuideModels.StudyDrill d) {
        return d.correctCount() * 3 >= d.total() * 2;
    }

    private String trimNumber(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.0001) {
            return String.valueOf((int) Math.rint(v));
        }
        return String.valueOf(GuideSupport.round1(v));
    }
}
