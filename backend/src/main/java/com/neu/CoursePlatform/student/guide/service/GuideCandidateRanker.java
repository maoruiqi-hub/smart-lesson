package com.neu.CoursePlatform.student.guide.service;

import com.neu.CoursePlatform.student.guide.GuideModels;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * 候选排序与分支分流：补弱 > 可学新点 > 仅任务 > 仅行为 > 巩固 > 挑战 -> 冷启动兜底。
 * 先修遍历带 visited 防环，直接/最近薄弱先修优先。
 */
@Component
public class GuideCandidateRanker {

    public GuideModels.RankingResult rank(List<GuideModels.KpEvidence> evidences,
                                          GuideModels.StudySnapshot study,
                                          OffsetDateTime asOf) {
        List<GuideModels.KpEvidence> safeEvidences = evidences == null ? List.of() : evidences;
        Map<String, GuideModels.KpEvidence> byId = new LinkedHashMap<>();
        for (GuideModels.KpEvidence ev : safeEvidences) {
            if (ev != null && ev.kpId() != null) {
                byId.putIfAbsent(ev.kpId(), ev);
            }
        }
        Map<String, List<String>> prereqs = prereqsByTarget(study == null ? List.of() : study.edges());

        // 1. 薄弱知识点
        List<GuideModels.KpEvidence> weak = new ArrayList<>();
        for (GuideModels.KpEvidence ev : byId.values()) {
            if (isWeak(ev)) {
                weak.add(ev);
            }
        }
        weak.sort(weakComparator(study, asOf));

        if (!weak.isEmpty()) {
            // 对每个薄弱候选递归补齐其薄弱先修链，先修总排在被依赖者之前；遇环用 visiting 集合回退
            Map<String, GuideModels.Candidate> ordered = new LinkedHashMap<>();
            for (GuideModels.KpEvidence ev : weak) {
                addWeakWithPrereqChain(ev, byId, prereqs, ordered, new LinkedHashSet<>(), null);
            }
            List<GuideModels.Candidate> candidates = new ArrayList<>(ordered.values());
            GuideModels.Candidate focus = candidates.get(0);
            return new GuideModels.RankingResult(limit3(candidates), focus, "weak");
        }

        boolean hasAnyEvidence = byId.values().stream().anyMatch(ev -> ev.g() != null || ev.m() != null);
        if (!hasAnyEvidence) {
            List<GuideModels.Candidate> cold = coldStartCandidates(byId, prereqs, "cold_start");
            if (!cold.isEmpty()) {
                return new GuideModels.RankingResult(limit3(cold), cold.get(0), "cold_start");
            }
        }

        // 2. 已具备先修条件的可学新点
        List<GuideModels.Candidate> learnable = new ArrayList<>();
        for (GuideModels.KpEvidence ev : byId.values()) {
            if (ev.g() != null || ev.m() != null) {
                continue;
            }
            List<String> ps = prereqs.getOrDefault(ev.kpId(), List.of());
            boolean ready = ps.stream().allMatch(p -> {
                GuideModels.KpEvidence pe = byId.get(p);
                return pe != null && !isWeak(pe);
            });
            if (ready) {
                learnable.add(new GuideModels.Candidate(ev, "new", null));
            }
        }
        learnable.sort(Comparator
                .comparingInt((GuideModels.Candidate c) -> c.evidence().importance() == null ? Integer.MIN_VALUE : c.evidence().importance()).reversed()
                .thenComparing(c -> c.evidence().kpId()));
        if (!learnable.isEmpty()) {
            return new GuideModels.RankingResult(limit3(learnable), learnable.get(0), "new");
        }

        // 3. 仅任务（有未交任务但尚无 G/M 证据）
        List<GuideModels.Candidate> taskOnly = new ArrayList<>();
        for (GuideModels.KpEvidence ev : byId.values()) {
            if (ev.g() == null && ev.m() == null && ev.backlogCount() != null && ev.backlogCount() > 0) {
                taskOnly.add(new GuideModels.Candidate(ev, "task", null));
            }
        }
        taskOnly.sort(Comparator
                .comparing((GuideModels.Candidate c) -> earliestDeadline(c.evidence(), study), Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(c -> c.evidence().kpId()));
        if (!taskOnly.isEmpty()) {
            return new GuideModels.RankingResult(limit3(taskOnly), taskOnly.get(0), "task");
        }

        // 4. 仅行为（已采集到重看/访问但还没有成绩或掌握度）
        List<GuideModels.Candidate> behaviorOnly = new ArrayList<>();
        for (GuideModels.KpEvidence ev : byId.values()) {
            if (ev.g() == null && ev.m() == null && ev.r() != null && ev.r() > 0) {
                behaviorOnly.add(new GuideModels.Candidate(ev, "behavior", null));
            }
        }
        behaviorOnly.sort(Comparator
                .comparingDouble((GuideModels.Candidate c) -> c.evidence().r() == null ? 0 : c.evidence().r()).reversed()
                .thenComparing(c -> c.evidence().kpId()));
        if (!behaviorOnly.isEmpty()) {
            return new GuideModels.RankingResult(limit3(behaviorOnly), behaviorOnly.get(0), "behavior");
        }

        // 5. 巩固（有证据但不薄弱也未掌握）
        List<GuideModels.Candidate> consolidate = new ArrayList<>();
        for (GuideModels.KpEvidence ev : byId.values()) {
            if ((ev.g() != null || ev.m() != null) && !isWeak(ev) && !isMastered(ev)) {
                consolidate.add(new GuideModels.Candidate(ev, "consolidate", null));
            }
        }
        consolidate.sort(Comparator
                .comparing((GuideModels.Candidate c) -> c.evidence().priority(), Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(c -> c.evidence().kpId()));
        if (!consolidate.isEmpty()) {
            return new GuideModels.RankingResult(limit3(consolidate), consolidate.get(0), "consolidate");
        }

        // 6. 挑战（已掌握）
        List<GuideModels.Candidate> mastered = new ArrayList<>();
        for (GuideModels.KpEvidence ev : byId.values()) {
            if (isMastered(ev)) {
                mastered.add(new GuideModels.Candidate(ev, "challenge", null));
            }
        }
        mastered.sort(Comparator
                .comparingInt((GuideModels.Candidate c) -> c.evidence().importance() == null ? Integer.MIN_VALUE : c.evidence().importance()).reversed()
                .thenComparing(c -> c.evidence().kpId()));
        if (!mastered.isEmpty()) {
            return new GuideModels.RankingResult(limit3(mastered), mastered.get(0), "challenge");
        }

        // 7. 兜底冷启动
        List<GuideModels.Candidate> fallback = coldStartCandidates(byId, prereqs, "cold_start");
        return new GuideModels.RankingResult(limit3(fallback), fallback.isEmpty() ? null : fallback.get(0), "cold_start");
    }

    public boolean isWeak(GuideModels.KpEvidence ev) {
        if (ev == null) {
            return false;
        }
        boolean has = ev.g() != null || ev.m() != null;
        if (!has) {
            return false;
        }
        if (ev.g() != null) {
            double pct = 100 - ev.g();
            if (pct < 60) {
                return true;
            }
        }
        if (ev.mastery() != null && ev.mastery() < 60) {
            return true;
        }
        return false;
    }

    public boolean isMastered(GuideModels.KpEvidence ev) {
        if (ev == null || ev.mastery() == null || ev.mastery() < 85) {
            return false;
        }
        if (ev.g() != null && (100 - ev.g()) < 85) {
            return false;
        }
        return ev.g() != null || ev.m() != null;
    }

    private void addWeakWithPrereqChain(GuideModels.KpEvidence ev,
                                        Map<String, GuideModels.KpEvidence> byId,
                                        Map<String, List<String>> prereqs,
                                        Map<String, GuideModels.Candidate> ordered,
                                        Set<String> visiting,
                                        String relationTargetName) {
        if (ev == null || ev.kpId() == null || ordered.containsKey(ev.kpId())) {
            return;
        }
        if (!visiting.add(ev.kpId())) {
            // 环：不再深入；当前点由外层调用在其余分支遍历完后加入，避免被排到正常先修之前
            return;
        }
        // 遍历所有分支上的薄弱先修（BFS 最近优先），全部先修都排在当前点之前，而不是只挑一条边
        for (GuideModels.KpEvidence pre : findWeakPrereqs(ev, byId, prereqs)) {
            addWeakWithPrereqChain(pre, byId, prereqs, ordered, visiting, ev.name());
        }
        visiting.remove(ev.kpId());
        if (!ordered.containsKey(ev.kpId())) {
            ordered.put(ev.kpId(), new GuideModels.Candidate(ev, "weak", relationTargetName));
        }
    }

    private List<GuideModels.KpEvidence> findWeakPrereqs(GuideModels.KpEvidence focus,
                                                         Map<String, GuideModels.KpEvidence> byId,
                                                         Map<String, List<String>> prereqs) {
        List<GuideModels.KpEvidence> out = new ArrayList<>();
        Queue<String> queue = new ArrayDeque<>();
        Set<String> visited = new LinkedHashSet<>();
        for (String p : prereqs.getOrDefault(focus.kpId(), List.of())) {
            if (visited.add(p)) queue.add(p);
        }
        while (!queue.isEmpty()) {
            String id = queue.poll();
            GuideModels.KpEvidence ev = byId.get(id);
            if (ev != null && isWeak(ev) && !ev.kpId().equals(focus.kpId())) {
                out.add(ev);
            }
            for (String p : prereqs.getOrDefault(id, List.of())) {
                if (visited.add(p)) queue.add(p);
            }
        }
        return out;
    }

    private List<GuideModels.Candidate> coldStartCandidates(Map<String, GuideModels.KpEvidence> byId,
                                                            Map<String, List<String>> prereqs,
                                                            String category) {
        List<GuideModels.Candidate> out = new ArrayList<>();
        for (GuideModels.KpEvidence ev : byId.values()) {
            List<String> ps = prereqs.getOrDefault(ev.kpId(), List.of());
            boolean entry = ps.isEmpty();
            if (!entry) {
                boolean prereqMastered = ps.stream().allMatch(p -> {
                    GuideModels.KpEvidence pe = byId.get(p);
                    return pe != null && !isWeak(pe);
                });
                entry = prereqMastered;
            }
            if (entry) {
                out.add(new GuideModels.Candidate(ev, category, null));
            }
        }
        if (out.isEmpty()) {
            for (GuideModels.KpEvidence ev : byId.values()) {
                out.add(new GuideModels.Candidate(ev, category, null));
            }
        }
        out.sort(Comparator
                .comparingInt((GuideModels.Candidate c) -> c.evidence().importance() == null ? Integer.MIN_VALUE : c.evidence().importance()).reversed()
                .thenComparing(c -> c.evidence().kpId()));
        return out;
    }

    private Comparator<GuideModels.KpEvidence> weakComparator(GuideModels.StudySnapshot study, OffsetDateTime asOf) {
        return (a, b) -> {
            int c = Double.compare(b.priority() == null ? -1 : b.priority(), a.priority() == null ? -1 : a.priority());
            if (c != 0) {
                return c;
            }
            boolean aa = isActionable(a, study);
            boolean ba = isActionable(b, study);
            if (aa != ba) {
                return aa ? -1 : 1;
            }
            OffsetDateTime da = earliestDeadline(a, study);
            OffsetDateTime db = earliestDeadline(b, study);
            if (da != null && db != null) {
                c = da.compareTo(db);
                if (c != 0) {
                    return c;
                }
            } else if (da != null || db != null) {
                return da != null ? -1 : 1;
            }
            return a.kpId().compareTo(b.kpId());
        };
    }

    private boolean isActionable(GuideModels.KpEvidence ev, GuideModels.StudySnapshot study) {
        if (ev.canDrill() || (ev.backlogCount() != null && ev.backlogCount() > 0)) {
            return true;
        }
        return study != null && study.resources().stream().anyMatch(r -> r != null
                && Boolean.TRUE.equals(r.canOpen())
                && resourceMatches(r, ev.kpId()));
    }

    public static boolean resourceMatches(GuideModels.StudyResource r, String kpId) {
        if (r == null || kpId == null) {
            return false;
        }
        if (r.kpIds() != null && r.kpIds().contains(kpId)) {
            return true;
        }
        if (r.segments() != null) {
            for (GuideModels.StudySegment s : r.segments()) {
                if (s != null && kpId.equals(s.kpId())) {
                    return true;
                }
            }
        }
        return false;
    }

    private OffsetDateTime earliestDeadline(GuideModels.KpEvidence ev, GuideModels.StudySnapshot study) {
        if (ev.kpTasks() == null) {
            return null;
        }
        OffsetDateTime best = null;
        for (GuideModels.StudyTask t : ev.kpTasks()) {
            if (t == null || !Boolean.TRUE.equals(t.canSubmit()) || t.deadline() == null) {
                continue;
            }
            OffsetDateTime parsed = GuideSupport.parseOffset(t.deadline());
            if (parsed != null && (best == null || parsed.isBefore(best))) {
                best = parsed;
            }
        }
        return best;
    }

    private Map<String, List<String>> prereqsByTarget(List<GuideModels.StudyEdge> edges) {
        Map<String, Set<String>> tmp = new LinkedHashMap<>();
        if (edges != null) {
            for (GuideModels.StudyEdge e : edges) {
                if (e == null || e.from() == null || e.to() == null) {
                    continue;
                }
                String type = e.type() == null ? "prerequisite" : e.type().toLowerCase(Locale.ROOT);
                if (!"prerequisite".equals(type) && !"prereq".equals(type)) {
                    continue;
                }
                tmp.computeIfAbsent(e.to(), k -> new LinkedHashSet<>()).add(e.from());
            }
        }
        Map<String, List<String>> out = new HashMap<>();
        tmp.forEach((k, v) -> out.put(k, new ArrayList<>(v)));
        return out;
    }

    private Map<String, List<String>> nextsBySource(List<GuideModels.StudyEdge> edges) {
        Map<String, List<String>> out = new HashMap<>();
        if (edges != null) {
            for (GuideModels.StudyEdge e : edges) {
                if (e != null && e.from() != null && e.to() != null) {
                    out.computeIfAbsent(e.from(), k -> new ArrayList<>()).add(e.to());
                }
            }
        }
        return out;
    }

    private List<GuideModels.Candidate> limit3(List<GuideModels.Candidate> candidates) {
        List<GuideModels.Candidate> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (GuideModels.Candidate c : candidates) {
            if (c == null || c.evidence() == null || !seen.add(c.evidence().kpId())) {
                continue;
            }
            out.add(c);
            if (out.size() >= 3) {
                break;
            }
        }
        return List.copyOf(out);
    }
}
