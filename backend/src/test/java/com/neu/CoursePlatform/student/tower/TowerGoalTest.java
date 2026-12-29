package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.student.StudentStudySchema;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:tower_goals;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.sql.init.mode=always",
    "spring.sql.init.data-locations=classpath:study-demo.sql,classpath:tower-demo.sql",
    "app.performance-indexes.enabled=false","T62_CURRICULUM_URL="})
@Transactional
class TowerGoalTest {
    @DynamicPropertySource static void schema(DynamicPropertyRegistry props) throws Exception {
        StudentStudySchema.register(props);
    }
    @Autowired JdbcTemplate db;
    @Autowired TowerRoutes routes;
    @Autowired ObjectMapper json;
    private TowerPlanner.Plan plan(String run) {
        return routes.plan(db.queryForObject("select ai_snapshot_json from student_tower_run where run_id=?",String.class,run));
    }
    private void clear(String node) {
        db.update("update student_tower_node set status='cleared' where node_id=?",node);
    }

    @Test @Sql("/atlas-demo.sql")
    void expandedCourseUsesSavedGoalsAndRealQuestionsAfterPlacement(@Autowired TowerStudyReader studies) {
        var course = studies.read("7701", "1");
        assertThat(course.points()).hasSize(18);
        assertThat(course.links()).hasSize(24);
        db.update("""
                insert into t62_student_goal(student_no,course_code,preset,goal_text,recommended_json,source,graph_version,goal_version)
                values('7701','1','interview','二分查找和排序','["115","114"]','ai',?,1)
                """,course.version());
        assertThat(studies.read("7701", "1").recommended()).containsExactly("115", "114");
        routes.start("7701", "1", null);
        var run = db.queryForObject("select run_id from student_tower_run where student_no='7701' and status='active'", String.class);
        var trial = plan(run);
        assertThat(trial.nodes()).hasSize(1);
        clear(trial.nodes().get(0).nodeId());
        routes.choose("7701", "1", run, trial, "medium", true);
        var next = plan(run);
        var fights = next.nodes().stream().filter(n -> n.enemyHp() > 0).toList();
        assertThat(fights.subList(1, 3)).extracting(TowerPlanner.Room::kpId).containsExactly("115", "114");
        for (var room : fights.subList(1, 3)) {
            var pool = db.queryForList("select question_id from question where knowledge_point_id=?",String.class,room.kpId());
            assertThat(pool).hasSize(6);
            assertThat(next.journey().packs().get(room.nodeId())).isNotEmpty().isSubsetOf(pool);
        }
    }

    @Test void keepLiveElitePairAndItsPackWhileChangingLaterPoints() throws Exception {
        routes.start("7701","1",null);
        String run=db.queryForObject("select run_id from student_tower_run where student_no='7701' and status='active'",String.class);
        var trial=plan(run);
        routes.reorder("7701","1",List.of("104"));
        assertThat(plan(run)).isEqualTo(trial);
        clear(trial.nodes().get(0).nodeId());
        routes.choose("7701","1",run,trial,"medium",true);
        routes.reorder("7701","1",List.of("104","103"));
        var before=plan(run);
        var fights=before.nodes().stream().filter(n->n.enemyHp()>0).toList();
        assertThat(fights.get(1).kpId()).isEqualTo("104");
        clear(fights.get(1).nodeId());
        var elite=fights.get(2);
        var event=before.nodes().stream().filter(n->elite.nodeId().equals(n.boundEliteId())).findFirst().orElseThrow();
        var shop=before.nodes().stream().filter(n->n.roomType().equals("shop")).findFirst().orElseThrow();
        var battle=new Battle();
        battle.begin(elite,List.of(new Battle.Card("q","single","?",Map.of("A","x"),List.of("A"),"103")),false);
        battle.eventId=event.nodeId();
        battle.revision=7;
        battle.life=71;
        battle.coins=38;
        battle.tutorRewardedNodes.add(elite.nodeId());
        battle.strategies.put(event.nodeId(),"rush");
        var snapshot=json.writeValueAsString(battle);
        db.update("update student_tower_run set current_node_id=? where run_id=?",elite.nodeId(),run);
        db.update("insert into tower_v2_action(run_id,revision,action_id,request_json,snapshot_json) values (?,7,'saved','{}',?)",run,snapshot);
        routes.reorder("7701","1",List.of("101"));
        var after=plan(run);
        assertThat(after.nodes()).contains(event,elite,shop,fights.get(0),fights.get(1));
        assertThat(after.journey().packs().get(elite.nodeId())).isEqualTo(before.journey().packs().get(elite.nodeId()));
        assertThat(after.nodes().stream().filter(n->n.enemyHp()>0).toList().get(3).kpId()).isEqualTo("101");
        assertThat(db.queryForObject("select current_node_id from student_tower_run where run_id=?",String.class,run)).isEqualTo(elite.nodeId());
        assertThat(db.queryForObject("select snapshot_json from tower_v2_action where run_id=?",String.class,run)).isEqualTo(snapshot);
        assertThat(db.queryForList("select node_id from student_tower_node where run_id=? order by node_order",String.class,run))
                .containsExactlyElementsOf(after.nodes().stream().map(TowerPlanner.Room::nodeId).toList());
    }
}
