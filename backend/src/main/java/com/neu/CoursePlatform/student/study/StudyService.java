package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.neu.CoursePlatform.service.CourseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.util.*;
import static com.neu.CoursePlatform.student.study.StudySupport.*;

@Service
@RequiredArgsConstructor
@Slf4j
class StudyService {
    private final StudySupport s;
    private final GoalStore goals;
    private final StudyTasks tasks;
    private final StudyEvents events;
    private final CurriculumGateway curriculum;
    private final DrillService drills;
    private final CourseService courses;

    // Server calendar days, like the local timestamps stored by the study and tower services.
    // Replaying a question adds practice, but cannot improve the first-attempt score.
    ObjectNode growth(String student, String course) {
        require(courses.getById(course) != null, 404, "课程不存在");
        LocalDate today = LocalDate.now();
        var start = today.minusDays(6).atStartOfDay();
        var end = today.plusDays(1).atStartOfDay();
        var active = new HashSet<LocalDate>();
        var result = s.obj().put("courseCode", course).put("answers",0).put("firstAttempts",0).put("firstCorrect",0);
        s.db.query("""
                select cast(answered_at as date) as activity_day, count(*),
                    sum(case when first_attempt and question_order=1 then 1 else 0 end),
                    sum(case when first_attempt and question_order=1 and correct then 1 else 0 end)
                from (
                    select answered_at, first_attempt, correct,
                        row_number() over (partition by question_id order by answered_at, evidence_id) as question_order
                    from learning_answer_evidence
                    where student_no=? and course_code=? and answered_at<?
                ) ranked
                where answered_at>=?
                group by cast(answered_at as date)
                """, rs -> {
            active.add(rs.getDate(1).toLocalDate());
            result.put("answers",result.path("answers").asInt()+rs.getInt(2));
            result.put("firstAttempts",result.path("firstAttempts").asInt()+rs.getInt(3));
            result.put("firstCorrect",result.path("firstCorrect").asInt()+rs.getInt(4));
        },student,course,end,start);
        s.db.query("""
                select cast(s.submit_time as date) from task_submission s
                join learning_task t on t.task_no=s.task_no
                where s.student_no=? and t.course_code=? and s.submit_time>=? and s.submit_time<?
                    and s.status in ('submitted','graded','returned','superseded')
                union
                select cast(finished_at as date) from t62_study_completion
                where student_no=? and course_code=? and finished_at>=? and finished_at<?
                """, rs -> { active.add(rs.getDate(1).toLocalDate()); },student,course,start,end,student,course,start,end);
        var days = result.putArray("days");
        for (var day=start.toLocalDate(); !day.isAfter(today); day=day.plusDays(1)) {
            days.addObject().put("date",day.toString()).put("active",active.contains(day));
        }
        return result;
    }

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
        result.set("goal",s.json.valueToTree(goals.read(student,course,result)));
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
