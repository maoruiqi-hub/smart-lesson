package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.*;

@Component
@RequiredArgsConstructor
class GoalStore {
    private final StudySupport s;
    record Goal(String preset,String text,List<String> recommended,String source,String graphVersion,long version) {}

    Goal read(String student,String course,JsonNode graph) {
        String version=graph.path("graphVersion").asText("");
        var rows=s.db.query("""
                select preset,goal_text,recommended_json,source,graph_version,goal_version
                from t62_student_goal where student_no=? and course_code=?
                """,(r,i)->{
            String preset=r.getString(1),text=r.getString(2);
            if (!preset.isEmpty() && !version.equals(r.getString(5)))
                return new Goal(preset,text,rules(graph,preset,text),"rule",version,r.getLong(6));
            return new Goal(preset,text,valid(graph,s.parse(r.getString(3))),r.getString(4),version,r.getLong(6));
        },student,course);
        return rows.isEmpty()?new Goal("","",List.of(),"none",version,0):rows.get(0);
    }

    void write(String student,String course,Goal goal) {
        String ids=s.json.valueToTree(goal.recommended()).toString();
        if (goal.version()==1) {
            s.db.update("""
                insert into t62_student_goal(student_no,course_code,preset,goal_text,recommended_json,source,graph_version,goal_version)
                values (?,?,?,?,?,?,?,?)
                """,student,course,goal.preset(),goal.text(),ids,goal.source(),goal.graphVersion(),goal.version());
        } else {
            s.db.update("""
                update t62_student_goal set preset=?,goal_text=?,recommended_json=?,source=?,graph_version=?,
                goal_version=?,updated_at=current_timestamp where student_no=? and course_code=?
                """,goal.preset(),goal.text(),ids,goal.source(),goal.graphVersion(),goal.version(),student,course);
        }
    }

    static List<String> valid(JsonNode graph,JsonNode input) {
        if (input==null || !input.isArray()) return List.of();
        Set<String> known=new HashSet<>(),result=new LinkedHashSet<>();
        graph.path("nodes").forEach(n->known.add(n.path("kpId").asText()));
        for (var id:input) if ((id.isTextual() || id.isIntegralNumber()) && known.contains(id.asText())) result.add(id.asText());
        return List.copyOf(result);
    }

    // Named topics come first. Keep model suggestions from the same module or one edge away.
    static List<String> focused(JsonNode graph, String text, List<String> suggestions) {
        String query = text.toLowerCase(Locale.ROOT);
        var named = new TreeMap<Integer, List<String>>();
        Set<String> candidates = new HashSet<>();
        for (var node : graph.path("nodes")) {
            String id = node.path("kpId").asText();
            String name = node.path("name").asText().strip().toLowerCase(Locale.ROOT);
            String chapter = node.path("chapter").asText().strip().toLowerCase(Locale.ROOT);
            if (!chapter.isEmpty() && query.contains(chapter)) candidates.add(id);
            int pos = name.isEmpty() ? -1 : query.indexOf(name);
            if (pos < 0) {
                for (String part : name.split("[与和、]")) {
                    if (part.length() >= 2 && query.contains(part)) { pos = query.indexOf(part); break; }
                }
            }
            if (pos >= 0) named.computeIfAbsent(pos, key -> new ArrayList<>()).add(id);
        }
        var ordered = new LinkedHashSet<String>();
        named.values().forEach(ordered::addAll);
        candidates.addAll(ordered);
        if (candidates.isEmpty()) return suggestions.stream().limit(5).toList();
        var allowed = new HashSet<>(candidates);
        for (var edge : graph.path("edges")) {
            String from = edge.path("from").asText(), to = edge.path("to").asText();
            if (candidates.contains(from)) allowed.add(to);
            if (candidates.contains(to)) allowed.add(from);
        }
        if (suggestions.stream().noneMatch(allowed::contains)) return List.of();
        suggestions.stream().filter(candidates::contains).forEach(ordered::add);
        if (ordered.isEmpty()) return List.of();
        suggestions.stream().filter(allowed::contains).forEach(ordered::add);
        return ordered.stream().limit(5).toList();
    }

    static List<String> rules(JsonNode graph,String preset,String text) {
        String query=text.toLowerCase(Locale.ROOT);
        var ranked=new TreeMap<Integer,List<String>>(Comparator.reverseOrder());
        var prior=new HashMap<String,List<String>>();
        for (var e:graph.path("edges")) if ("prerequisite".equals(e.path("type").asText()))
            prior.computeIfAbsent(e.path("to").asText(),k->new ArrayList<>()).add(e.path("from").asText());
        for (var n:graph.path("nodes")) {
            String name=n.path("name").asText().toLowerCase(Locale.ROOT);
            String chapter=n.path("chapter").asText().toLowerCase(Locale.ROOT);
            String detail=n.path("description").asText().toLowerCase(Locale.ROOT);
            int score=!name.isBlank() && query.contains(name)?100:0;
            if (!chapter.isBlank() && query.contains(chapter)) score+=60;
            for (var word:query.split("[ ,，、。；;]+")) {
                if (word.isBlank()) continue;
                if (name.contains(word)) score+=40;
                else if (chapter.contains(word)) score+=25;
                else if (detail.contains(word)) score+=10;
            }
            // Free-form Chinese often has no word boundaries (e.g. “我想强化切片”).
            for (int i=0;i+2<=name.length();i++) {
                if (query.contains(name.substring(i,i+2))) { score+=20; break; }
            }
            int priority=Math.min(5,Math.max(0,n.path("importance").asInt(1)));
            if (!"mastered".equals(n.path("state").asText())) score+=6;
            score+="interview".equals(preset)?(prior.containsKey(n.path("kpId").asText())?5:0)+priority:priority*2;
            ranked.computeIfAbsent(score,k->new ArrayList<>()).add(n.path("kpId").asText());
        }
        Set<String> ids=new LinkedHashSet<>();
        for (var group:ranked.entrySet()) {
            if (group.getKey()<20 && !ids.isEmpty()) break;
            ids.addAll(group.getValue());
            if (ids.size()>=5 || group.getKey()<20) break;
        }
        var queue=new ArrayDeque<>(ids.stream().limit(5).toList());
        ids.clear();
        while (!queue.isEmpty() && ids.size()<5) {
            String id=queue.remove();
            if (ids.add(id)) queue.addAll(prior.getOrDefault(id,List.of()));
        }
        return List.copyOf(ids);
    }
}
