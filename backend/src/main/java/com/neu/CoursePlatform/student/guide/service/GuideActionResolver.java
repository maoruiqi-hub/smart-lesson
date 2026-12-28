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
 * 22 小时内无新证据跳过原候选，近 7 天同点专项达标停止重复推视频，刚完成专项优先回原关/错因复习。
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
        GuideModels.StudyResource video = pickVideo(resources, kpId);
        GuideModels.StudyResource doc = pickDoc(resources, kpId);
        List<GuideModels.StudyTask> backlog = backlogTasks(ev);
        GuideModels.StudyTask task = backlog.isEmpty() ? null : backlog.get(0);
        boolean drill = ev.canDrill();
        GuideModels.StudyDrill recentGood = recentGoodDrill(study, kpId, asOf);

        List<GuideModels.ActionStep> steps = new ArrayList<>();
        String prefix = "weak".equals(category) || "consolidate".equals(category) || "challenge".equals(category)
                ? "s-" : "s-";
        if ("task".equals(category)) {
            if (task != null) {
                steps.add(taskStep(kpId, task, "完成任务：" + taskName(task)));
            } else if (drill) {
                steps.add(drillStep(kpId, "start", "专项练习：练 3 题"));
            } else {
                steps.add(mapStep(kpId, "回到知识地图"));
            }
        } else if ("cold_start".equals(category) || "new".equals(category)) {
            if (drill) {
                steps.add(drillStep(kpId, "s0", "首次诊断：练 3 题"));
            } else if (task != null) {
                steps.add(taskStep(kpId, task, "先完成任务：" + taskName(task)));
            } else if (video != null) {
                steps.add(resourceStep(kpId, video, segmentFor(video, kpId)));
            } else if (doc != null) {
                steps.add(resourceStep(kpId, doc, null));
            } else {
                steps.add(mapStep(kpId, "先查看知识点"));
            }
        } else if ("behavior".equals(category)) {
            if (video != null) {
                steps.add(resourceStep(kpId, video, segmentFor(video, kpId)));
            } else if (doc != null) {
                steps.add(resourceStep(kpId, doc, null));
            } else if (drill) {
                steps.add(drillStep(kpId, "s0", "专项练习：练 3 题"));
            } else {
                steps.add(mapStep(kpId, "回到知识地图"));
            }
            if (drill && steps.stream().noneMatch(s -> "drill".equals(s.type()))) {
                steps.add(drillStep(kpId, "s1", "专项练习：练 3 题"));
            }
        } else {
            if (recentGood != null) {
                // 刚完成专项（>=2/3）：不再推同段视频，优先回原关/错因复习
                steps.add(mapStep(kpId, "回到原关，核对错因"));
                if (drill) {
                    steps.add(drillStep(kpId, "s1", "错因复习：重做薄弱题"));
                } else if (task != null) {
                    steps.add(taskStep(kpId, task, "完成任务：" + taskName(task)));
                }
            } else if (video != null) {
                steps.add(resourceStep(kpId, video, segmentFor(video, kpId)));
                if (drill) {
                    steps.add(drillStep(kpId, "s1", "专项练习：练 3 题"));
                }
                steps.add(mapStep(kpId, "回到知识地图继续闯关"));
            } else if (doc != null) {
                steps.add(resourceStep(kpId, doc, null));
                if (drill) {
                    steps.add(drillStep(kpId, "s1", "专项练习：练 3 题"));
                }
                steps.add(mapStep(kpId, "回到知识地图继续闯关"));
            } else if (drill) {
                steps.add(drillStep(kpId, "s0", "专项练习：练 3 题"));
                steps.add(mapStep(kpId, "回到知识地图继续闯关"));
            } else if (task != null) {
                steps.add(taskStep(kpId, task, "完成任务：" + taskName(task)));
                steps.add(mapStep(kpId, "回到知识地图继续闯关"));
            } else {
                steps.add(mapStep(kpId, "回到知识地图"));
            }
            if (steps.isEmpty()) {
                steps.add(drill ? drillStep(kpId, "s0", "专项练习：练 3 题") : mapStep(kpId, "回到知识地图"));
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

    private String buildReason(GuideModels.Candidate candidate, GuideModels.StudyDrill recentGood,
                               GuideModels.StudyResource video, List<GuideModels.ActionStep> steps) {
        GuideModels.KpEvidence ev = candidate.evidence();
        List<String> parts = new ArrayList<>();
        String relation = null;
        if (candidate.relationTargetName() != null) {
            relation = "先补《" + ev.name() + "》，它是《" + candidate.relationTargetName() + "》的先修。";
        }
        if (ev.scorePct() != null) {
            parts.add("最近得分率为 " + trimNumber(ev.scorePct()) + "%");
        }
        if (ev.mastery() != null) {
            parts.add("掌握度为 " + ev.mastery());
        }
        if (ev.backlogCount() != null && ev.backlogCount() > 0) {
            parts.add("关联任务还有 " + ev.backlogCount() + " 项待提交");
        }
        if (ev.replayCount() != null && ev.replayCount() > 0) {
            parts.add("同段视频已回看 " + ev.replayCount() + " 次");
        }
        String fact;
        if (relation != null) {
            fact = parts.isEmpty() ? relation : relation + joinFactTail(parts) + "。";
        } else if (parts.isEmpty()) {
            if ("cold_start".equals(candidate.category())) {
                fact = "《" + ev.name() + "》尚无作答证据，先从首次诊断开始。";
            } else if ("new".equals(candidate.category())) {
                fact = "先修条件已满足，开始《" + ev.name() + "》的首次学习。";
            } else if ("task".equals(candidate.category())) {
                fact = "《" + ev.name() + "》有临近截止的任务待完成。";
            } else if ("behavior".equals(candidate.category())) {
                fact = "《" + ev.name() + "》的关联资料已多次查看，建议换一种练习方式。";
            } else {
                fact = "《" + ev.name() + "》建议继续巩固。";
            }
        } else {
            fact = "《" + ev.name() + "》" + joinFactTail(parts) + "。";
        }
        String suffix;
        if (recentGood != null) {
            suffix = "近 7 天已练达标（" + recentGood.correctCount() + "/" + recentGood.total()
                    + "），优先回原关核对错因，不再重复推视频。";
        } else if (!steps.isEmpty() && "resource".equals(steps.get(0).type()) && video != null) {
            suffix = "先看对应片段，再练 3 题。";
        } else if (!steps.isEmpty() && "drill".equals(steps.get(0).type())) {
            suffix = "先做专项练习，完成后系统会按新证据更新建议。";
        } else if (!steps.isEmpty() && "task".equals(steps.get(0).type())) {
            suffix = "先完成临近截止的任务。";
        } else {
            suffix = "打开推荐行动继续学习。";
        }
        String result = fact + suffix;
        return result.length() > 240 ? result.substring(0, 240) : result;
    }

    private String joinFactTail(List<String> parts) {
        List<String> list = new ArrayList<>(parts);
        String joined = String.join("，", list);
        return joined.endsWith("。") ? joined.substring(0, joined.length() - 1) : joined;
    }

    private String buildCheck(String category, String kpName) {
        return "换一组“" + kpName + "”题目，不看提示独立完成并说明理由。";
    }

    private GuideModels.StudyResource pickVideo(List<GuideModels.StudyResource> resources, String kpId) {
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
