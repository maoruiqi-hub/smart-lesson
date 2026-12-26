package com.neu.CoursePlatform.student.tower;

import java.util.*;
import static com.neu.CoursePlatform.student.tower.TowerStudyReader.*;

final class TowerPlanner {
    record Room(String nodeId, String kpId, String kpName, String roomType, int row, int col,
                List<String> requires, boolean optional, String boundEliteId, String reason,
                Integer mastery, int total, int enemyHp) {}
    record Plan(String graphVersion, String rulesVersion, String focusKpId, List<Room> nodes,
                List<String> remaining, List<String> warnings, int section, List<String> remainingIds,
                TowerJourney.State journey) {
        Plan(String version,String rules,String focus,List<Room> nodes,List<String> remaining,
             List<String> warnings,int section,List<String> remainingIds) {
            this(version,rules,focus,nodes,remaining,warnings,section,remainingIds,null);
        }
        Plan {
            section=Math.max(1,section);
            if (focusKpId==null) focusKpId=nodes==null || nodes.isEmpty()?"":nodes.get(0).kpId();
            if (graphVersion==null) graphVersion="legacy";
            if (rulesVersion==null) rulesVersion="0.2";
            if (remainingIds==null) remainingIds=List.of();
            if (remaining==null) remaining=List.of();
            if (warnings==null) warnings=List.of();
        }
    }

    private final List<Room> rooms = new ArrayList<>();
    private final Map<String,Integer> level = new HashMap<>();
    private final Map<Integer,Integer> columns = new HashMap<>();
    private final List<String> warnings = new ArrayList<>();

    private static String id() { return UUID.randomUUID().toString(); }

    private void add(String id, Point p, String type, List<String> parents, String bound,
                     String reason, int count, int standard, int hp) {
        int row = 1 + parents.stream().mapToInt(level::get).max().orElse(0);
        level.put(id,row);
        int actual = Math.min(count,standard);
        rooms.add(new Room(id,p.id(),p.name(),type,row,columns.merge(row,1,Integer::sum),
                parents, type.equals("shop") || type.equals("rest"), bound, reason, p.mastery(),
                actual, standard == 0 ? 0 : (actual*hp + standard-1)/standard));
    }

    private static Set<String> ancestors(String id, Map<String,Set<String>> parents) {
        Set<String> seen = new LinkedHashSet<>();
        var queue = new ArrayDeque<>(parents.get(id));
        while (!queue.isEmpty()) {
            String current = queue.remove();
            if (seen.add(current)) queue.addAll(parents.get(current));
        }
        return seen;
    }

    Plan build(Study study, Map<String,Integer> counts, String focus) {
        Map<String,Point> points = new HashMap<>();
        Map<String,Set<String>> parents = new TreeMap<>();
        for (Point p : study.points()) {
            if (p.id().isBlank()) continue;
            points.put(p.id(),p);
            if (p.mastery() == null || p.mastery() < 85 || p.id().equals(focus))
                parents.put(p.id(),new TreeSet<>());
        }
        for (Link edge : study.links()) {
            if (!edge.from().equals(edge.to()) && parents.containsKey(edge.from()) && parents.containsKey(edge.to()))
                parents.get(edge.to()).add(edge.from());
        }
        // Collapse dependency cycles into parallel review groups. Downstream rooms require every member.
        var reach = new HashMap<String,Set<String>>();
        for (String k : parents.keySet()) reach.put(k,ancestors(k,parents));
        Set<String> grouped = new HashSet<>();
        for (String k : parents.keySet()) {
            if (grouped.contains(k) || !reach.get(k).contains(k)) continue;
            Set<String> group = new TreeSet<>();
            for (String x : reach.get(k)) if (reach.get(x).contains(k)) group.add(x);
            grouped.addAll(group);
            var external = new TreeSet<String>();
            group.forEach(x -> external.addAll(parents.get(x)));
            external.removeAll(group);
            group.forEach(x -> parents.put(x,new TreeSet<>(external)));
            for (var deps : parents.values()) if (!Collections.disjoint(deps,group)) deps.addAll(group);
            warnings.add("先修关系成环，组内可任选顺序：" + String.join("、",group));
        }

        Comparator<String> priority = Comparator.<String>comparingInt(k -> {
            var m = points.get(k).mastery();
            return m == null ? (parents.get(k).isEmpty() ? 1 : 3) : m < 60 ? 0 : 2;
        }).thenComparingInt(k -> -points.get(k).importance()).thenComparing(Comparator.naturalOrder());
        String target = focus != null && parents.containsKey(focus) ? focus :
                parents.keySet().stream().min(priority).orElse("");
        if (focus != null && !focus.equals(target)) warnings.add("指定目标不在当前课程，已按学习进度推荐");
        var preferred = target.isEmpty() ? new HashSet<String>() : ancestors(target,parents);
        preferred.add(target);
        var order = Comparator.<String>comparingInt(k -> k.equals(target) ? 0 : preferred.contains(k) ? 1 : 2)
                .thenComparing(priority);
        var pending = new TreeSet<>(order);
        pending.addAll(parents.keySet());
        Map<String,List<String>> ends = new LinkedHashMap<>();
        var terminals = new LinkedHashSet<String>();
        Point last = null;
        int battles = 0;
        while (!pending.isEmpty() && battles < 8) {
            String k = pending.stream().filter(x -> ends.keySet().containsAll(parents.get(x))).findFirst().orElseThrow();
            pending.remove(k);
            Point point = points.get(k);
            var deps = parents.get(k).stream().flatMap(x -> ends.get(x).stream()).distinct().toList();
            int count = counts.getOrDefault(k,0);
            if (count == 0) {
                warnings.add(point.name() + " · 暂缺练习，未测");
                ends.put(k,deps);
                continue;
            }
            last = point;
            String battle = id();
            boolean elite = point.mastery() == null || point.mastery() < 60;
            if (elite) {
                String event = id();
                add(event,point,"event",deps,battle,"专项练习或直攻",count,3,0);
                add(battle,point,"elite",List.of(event),null,"先选择备战方式",count,6,42);
            } else {
                add(battle,point,"battle",deps,null,"完成前置后开放",count,5,30);
            }
            ends.put(k,List.of(battle));
            terminals.removeAll(deps);
            terminals.add(battle);
            if (++battles % 2 == 0)
                add(id(),point,battles % 4 == 0 ? "shop" : "rest",List.of(battle),null,"可选支路",0,0,0);
        }
        if (last != null) {
            // Even a one-point course should offer a place to spend gold before the guardian.
            if (battles < 4) {
                String first=rooms.stream().filter(r->r.enemyHp()>0).findFirst().orElseThrow().nodeId();
                add(id(),points.get(rooms.get(0).kpId()),"shop",List.of(first),null,"可选补给",0,0,0);
            }
            if (battles==1) add(id(),last,"rest",List.copyOf(terminals),null,"可选休息",0,0,0);
            int total = ends.keySet().stream().mapToInt(k -> counts.getOrDefault(k,0)).sum();
            add(id(),last,"boss",List.copyOf(terminals),null,"通过本章所有关卡",total,8,54);
        }
        return new Plan(study.version(),"0.2",target,List.copyOf(rooms),
                pending.stream().map(k -> points.get(k).name()).toList(),warnings,1,List.copyOf(pending));
    }
}
