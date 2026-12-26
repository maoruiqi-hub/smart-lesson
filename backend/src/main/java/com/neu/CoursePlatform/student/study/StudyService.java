package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.neu.CoursePlatform.service.CourseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.util.*;
import static com.neu.CoursePlatform.student.study.StudySupport.*;

@Service
@RequiredArgsConstructor
@Slf4j
class StudyService {
    private final StudySupport s;
    private final StudyTasks tasks;
    private final StudyEvents events;
    private final CurriculumGateway curriculum;
    private final DrillService drills;
    private final CourseService courses;

    ObjectNode graphSnapshot(String student,String course) {
        require(courses.getById(id(course))!=null,404,"课程不存在");
        var result=s.obj().put("courseCode",course);
        var unavailable=result.putArray("unavailable");
        Set<String> trainable=Set.of();
        try { trainable=drills.trainable(student,course); }
        catch (RuntimeException ex) { unavailable.add("drills"); log.warn("Practice pool unavailable",ex); }
        try {
            result.setAll(curriculum.graph(student,course,trainable));
        } catch (RuntimeException ex) {
            unavailable.add("graph");
            result.putArray("nodes");
            result.putArray("edges");
            result.putNull("graphVersion");
            log.warn("Course graph unavailable",ex);
        }
        return result;
    }

    ObjectNode snapshot(String student,String course) {
        var result=graphSnapshot(student,course);
        var unavailable=result.withArray("unavailable");
        var known=new HashSet<String>();
        for (var item:result.path("nodes")) known.add(item.path("kpId").asText());
        // Assignment visibility is always calculated locally, independent of the graph or model.
        result.set("tasks",tasks.list(student,course,known));
        try { result.set("abilities",curriculum.abilityMap(course,known)); }
        catch (RuntimeException ex) { unavailable.add("abilities"); result.putArray("abilities"); log.warn("Abilities unavailable",ex); }
        try { result.set("resources",curriculum.resources(course,result.path("nodes"))); }
        catch (RuntimeException ex) { unavailable.add("resources"); result.putArray("resources"); log.warn("Resources unavailable",ex); }
        result.set("behavior",events.enrich(student,course,result.withArray("resources")));
        result.set("recentDrills",s.json.valueToTree(drills.recent(student,course,null,null)));
        return result.put("evidenceVersion",s.hash(result));
    }

    ArrayNode mistakes(String student,String course) {
        var rows=s.array();
        s.db.query("""
                select e.source_type,e.source_id,e.knowledge_point_id,e.question_id,q.stem,e.answered_at,e.answer_content
                from learning_answer_evidence e left join question q on q.question_id=e.question_id and q.course_code=e.course_code
                where e.student_no=? and e.course_code=? and e.correct=false
                and e.source_type in ('study_drill','tower','tower_drill','tower_review','diagnosis_room','battle_room','elite_room','boss_room')
                order by e.answered_at desc
                """,rs->{
            rows.addObject().put("sourceType",rs.getString(1)).put("eventId",rs.getString(2))
                    .put("knowledgePointId",rs.getString(3)).put("questionId",rs.getString(4))
                    .put("stem",rs.getString(5)).put("createTime",rs.getTimestamp(6).toLocalDateTime().toString())
                    .put("studentAnswer",rs.getString(7));
        },student,id(course));
        return rows;
    }
}
