package com.neu.CoursePlatform.student.tower;

import java.util.*;
import org.junit.jupiter.api.Test;
import static com.neu.CoursePlatform.student.tower.TowerStudyReader.*;
import static org.assertj.core.api.Assertions.assertThat;

class TowerPlannerTest {
    @Test void cycleAndBranches() {
        var points = List.of(new Point("a","A",70,1),new Point("b","B",55,1),
                new Point("c","C",70,2),new Point("d","D",70,3));
        var links = List.of(new Link("a","b"),new Link("a","c"),new Link("b","d"),
                new Link("c","d"),new Link("b","d"),new Link("a","a"),new Link("x","b"));
        var counts = Map.of("a",5,"b",4,"c",5,"d",8);
        var plan = new TowerPlanner().build(new Study("g",points,links),counts,"d");
        var elite = plan.nodes().stream().filter(n->n.roomType().equals("elite")).findFirst().orElseThrow();
        var event = plan.nodes().stream().filter(n->n.roomType().equals("event")).findFirst().orElseThrow();
        assertThat(event.boundEliteId()).isEqualTo(elite.nodeId());
        assertThat(elite.enemyHp()).isEqualTo(30);
        var merge = plan.nodes().stream().filter(n->n.kpId().equals("d") && n.roomType().equals("battle")).findFirst().orElseThrow();
        assertThat(merge.requires()).hasSize(2).contains(elite.nodeId());
        assertThat(plan.nodes().stream().filter(n->n.optional())).allMatch(n->!merge.requires().contains(n.nodeId()));
        var cyclic = new TowerPlanner().build(new Study("g",points,List.of(new Link("b","c"),new Link("c","b"),new Link("c","d"))),counts,"d");
        assertThat(cyclic.warnings()).hasSize(1);
        assertThat(cyclic.nodes().stream().filter(n->n.kpId().equals("d") && n.roomType().equals("battle")).findFirst().orElseThrow().requires()).hasSize(2);
    }

    @Test void emptyShortAndLongCourses() {
        assertThat(new TowerPlanner().build(new Study("g",List.of(),List.of()),Map.of(),null).nodes()).isEmpty();
        List<Point> points = new ArrayList<>();
        List<Link> edges = new ArrayList<>();
        Map<String,Integer> counts = new HashMap<>();
        for (int i=0;i<10;i++) {
            points.add(new Point("k"+i,"p"+i,70,1));
            if(i>0) edges.add(new Link("k"+(i-1),"k"+i));
            if(i!=1) counts.put("k"+i,1);
        }
        var plan = new TowerPlanner().build(new Study("g",points,edges),counts,"k9");
        assertThat(plan.remaining()).containsExactly("p9");
        assertThat(plan.warnings()).hasSize(1);
        assertThat(plan.nodes().stream().filter(n->n.roomType().equals("battle"))).hasSize(8);
        assertThat(plan.nodes().get(1).requires()).containsExactly(plan.nodes().get(0).nodeId());
        assertThat(plan.nodes().get(1).enemyHp()).isEqualTo(10);
        assertThat(plan.nodes().get(plan.nodes().size()-1).roomType()).isEqualTo("boss");
    }

    @Test void shortChapterHasOptionalSuppliesAndAllMasteredCanSelectReview() {
        var course=new Study("v",List.of(new Point("k","知识点",92,3)),List.of());
        assertThat(new TowerPlanner().build(course,Map.of("k",5),null).nodes()).isEmpty();
        var plan=new TowerPlanner().build(course,Map.of("k",5),"k");
        assertThat(plan.nodes().stream().filter(TowerPlanner.Room::optional).map(TowerPlanner.Room::roomType))
                .containsExactlyInAnyOrder("shop","rest");
        assertThat(plan.nodes().get(plan.nodes().size()-1).requires()).containsExactly(plan.nodes().get(0).nodeId());
    }

}
