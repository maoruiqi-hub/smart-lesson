package com.neu.CoursePlatform.student.tower;

import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.stream.IntStream;
import static org.assertj.core.api.Assertions.*;
import static com.neu.CoursePlatform.student.tower.TowerJourney.*;
import static com.neu.CoursePlatform.student.tower.TowerPlanner.*;
import static com.neu.CoursePlatform.student.tower.TowerStudyReader.*;

class TowerJourneyTest {
    private TowerJourney planner() { return planner(List.of()); }
    private TowerJourney planner(List<String> goals) {
        var points=new ArrayList<Point>();
        var bank=new HashMap<String,List<QuestionRef>>();
        for (String kp:List.of("D","B","A","C")) {
            points.add(new Point(kp,kp,93,3));
            bank.put(kp,IntStream.range(0,18).mapToObj(i->new QuestionRef(kp+i,i/6*2+1)).toList());
        }
        return new TowerJourney(new Study("test",points,List.of(),goals),bank);
    }
    private Plan play(Mode mode,boolean perfect,long seed) {
        var first=planner().first("test",seed);
        return planner().extend(first,Set.of(first.nodes().get(0).nodeId()),mode,perfect);
    }
    private List<Room> fights(Plan plan) {
        return plan.nodes().stream().filter(n->n.enemyHp()>0).toList();
    }
    private List<List<String>> questions(Plan plan) {
        return fights(plan).stream().map(n->plan.journey().packs().get(n.nodeId())).toList();
    }
    @Test void goalsOverrideOnlyUnstartedFixedRoomsAndSkipMissingBanks() {
        var goals=List.of("missing","D","C");
        var initial=planner(goals).first("test",100);
        var first=initial.nodes().get(0);
        assertThat(first.kpId()).isEqualTo("A");
        for (Mode mode:Mode.values()) {
            var plan=planner(goals).extend(initial,Set.of(first.nodeId()),mode,true);
            assertThat(fights(plan)).hasSize(mode.preset);
            assertThat(fights(plan).subList(0,3)).extracting(Room::kpId).containsExactly("A","D","C");
            var second=fights(plan).get(1);
            var next=planner(List.of("B")).extend(plan,Set.of(first.nodeId(),second.nodeId()),mode,true);
            assertThat(fights(next).get(1)).isEqualTo(second);
            assertThat(questions(next).get(1)).isEqualTo(questions(plan).get(1));
            assertThat(fights(next).get(2).kpId()).isEqualTo("B");
            assertThat(questions(planner().extend(plan,Set.of(first.nodeId()),mode,true)).subList(0,3))
                    .isEqualTo(questions(play(mode,true,100)).subList(0,3));
        }
    }
    @Test void perfectRunsHaveAFixedStartAndModeSpecificPacks() {
        for (Mode mode:Mode.values()) {
            var plan=play(mode,true,100);
            var another=play(mode,true,241);
            assertThat(fights(plan)).hasSize(mode.preset);
            assertThat(questions(plan).subList(0,3)).isEqualTo(questions(another).subList(0,3));
            assertThat(questions(plan).get(0)).containsExactly("A0","A1","A2","A3","A4");
            assertThat(questions(plan).get(1)).hasSize(mode.size).allMatch(id->Integer.parseInt(id.substring(1))/6==mode.ordinal());
            assertThat(fights(plan).get(2).roomType()).isEqualTo(mode==Mode.EASY?"battle":"elite");
            assertThat(plan.nodes().get(plan.nodes().size()-1).roomType()).isEqualTo("boss");
        }
    }
    @Test void randomRoutesRespectAllBoundariesAndHaveOneChain() {
        var random=new Random(11);
        for (Mode mode:Mode.values()) {
            Set<Integer> sizes=new HashSet<>();
            for (int i=0;i<70;i++) {
                var seed=random.nextLong();
                var plan=play(mode,false,seed);
                var fights=fights(plan);
                sizes.add(fights.size());
                assertThat(fights.size()).isBetween(mode.min,mode.max);
                assertThat(questions(plan)).isEqualTo(questions(play(mode,false,seed)));
                assertThat(questions(plan).get(0)).containsExactly("A0","A1","A2","A3","A4");
                String prev=null;
                for (var room:plan.nodes()) {
                    if (prev==null) assertThat(room.requires()).isEmpty();
                    else assertThat(room.requires()).containsExactly(prev);
                    if (!room.optional()) prev=room.nodeId();
                    if (room.enemyHp()>0) assertThat(plan.journey().packs().get(room.nodeId())).hasSize(room.total()).doesNotHaveDuplicates();
                }
            }
            assertThat(sizes).hasSize(mode.max-mode.min+1);
        }
    }
    @Test void switchingPreservesHistoryAndCannotSkipTheBoss() {
        var hard=play(Mode.HARD,true,1);
        var cleared=new HashSet<String>();
        for (Room n:hard.nodes()) {
            if (!n.optional()) cleared.add(n.nodeId());
            if (n==fights(hard).get(4)) break;
        }
        assertThatThrownBy(()->planner().extend(hard,cleared,Mode.EASY,true)).isInstanceOf(IllegalArgumentException.class);
        var medium=planner().extend(hard,cleared,Mode.MEDIUM,true);
        assertThat(fights(medium)).hasSize(8).startsWith(fights(hard).subList(0,5).toArray(Room[]::new));
        assertThat(medium.nodes().stream().filter(Room::optional).toList()).isEqualTo(hard.nodes().stream().filter(Room::optional).toList());
        assertThat(questions(medium).subList(0,5)).isEqualTo(questions(hard).subList(0,5));
    }
}
