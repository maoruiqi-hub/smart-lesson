package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.BiFunction;

@Component
public class TowerStudyReader {
    record Point(String id, String name, Integer mastery, int importance) {}
    record Link(String from, String to) {}
    record Study(String version,List<Point> points,List<Link> links,List<String> recommended) {
        Study(String version,List<Point> points,List<Link> links) { this(version,points,links,List.of()); }
    }

    private final JdbcTemplate db;
    private final ObjectProvider<BiFunction<String,String,JsonNode>> provider;

    public TowerStudyReader(JdbcTemplate db,
            @Qualifier("t62StudyV1") ObjectProvider<BiFunction<String,String,JsonNode>> provider) {
        this.db = db;
        this.provider = provider;
    }

    Study read(String student, String course) {
        var reader = provider.getIfAvailable();
        if (reader != null) {
            JsonNode source = reader.apply(student, course);
            if (source != null && course.equals(source.path("courseCode").asText()) && source.path("nodes").isArray()) {
                var points = new ArrayList<Point>();
                var links = new ArrayList<Link>();
                for (var n : source.path("nodes")) {
                    var score = n.path("mastery");
                    points.add(new Point(n.path("kpId").asText(""), n.path("name").asText(),
                            score.isNumber() ? score.asInt() : null, n.path("importance").asInt()));
                }
                for (var e : source.path("edges")) {
                    if ("prerequisite".equals(e.path("type").asText()))
                        links.add(new Link(e.path("from").asText(), e.path("to").asText()));
                }
                var recommended=new ArrayList<String>();
                source.path("goal").path("recommended").forEach(id->recommended.add(id.asText()));
                return new Study(source.path("graphVersion").asText("unknown"),points,links,recommended);
            }
        }
        var points = db.query("""
            select k.knowledge_point_id,k.name,m.mastery_score,k.importance
            from knowledge_point k left join knowledge_mastery m
            on m.knowledge_point_id=k.knowledge_point_id and m.course_code=k.course_code and m.student_no=?
            where k.course_code=?
            """, (r,i) -> new Point(r.getString(1),r.getString(2),r.getObject(3,Integer.class),r.getInt(4)),student,course);
        var links = db.query("""
            select from_knowledge_point_id,to_knowledge_point_id from knowledge_relation
            where course_code=? and relation_type='prerequisite'
            """, (r,i) -> new Link(r.getString(1),r.getString(2)),course);
        return new Study("course-v1",points,links);
    }

    // Keep IDs server-side. The battle service freezes the selected subset at entry.
    Map<String,List<String>> candidates(String student, String course) {
        return ranked(student,course).byPoint();
    }

    record Candidates(Map<String,List<String>> byPoint, Map<String,Integer> priority) {}

    Candidates ranked(String student, String course) {
        var priority = new HashMap<String,Integer>();
        Map<String,List<String>> result = new LinkedHashMap<>();
        db.query("""
            select q.knowledge_point_id,q.question_id,coalesce(e.seen,0) from question q
            left join (
                select question_id, max(case when correct=false then 2 else 1 end) as seen
                from learning_answer_evidence where student_no=? and course_code=? group by question_id
            ) e on e.question_id=q.question_id
            where q.course_code=? and q.type in ('single','multi') and q.knowledge_point_id is not null
            and not exists(select 1 from task_question t where t.question_id=q.question_id)
            and not exists(select 1 from exam_question x where x.question_id=q.question_id)
            and trim(q.stem)<>'' and trim(q.answer)<>'' and trim(q.options)<>'' and trim(q.options)<>'[]'
            order by q.knowledge_point_id,coalesce(e.seen,0),q.question_id
            """, (org.springframework.jdbc.core.RowCallbackHandler) r -> {
                result.computeIfAbsent(r.getString(1), key -> new ArrayList<>()).add(r.getString(2));
                priority.put(r.getString(2),r.getInt(3));
            }, student,course,course);
        return new Candidates(result,priority);
    }

    Map<String,Integer> counts(String student, String course) {
        Map<String,Integer> counts = new HashMap<>();
        candidates(student,course).forEach((kp,ids) -> counts.put(kp,ids.size()));
        return counts;
    }
}
