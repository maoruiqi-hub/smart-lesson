package com.smartcourse.backend.service;

import com.smartcourse.backend.service.PaperSelection.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static com.smartcourse.backend.service.PaperSelectionBenchmark.*;

class PaperSelectionTest {
    private Result solve(Rules rules, List<Candidate> data) {
        return new PaperSelection(rules,data,Map.of()).solve();
    }

    private static final Map<String,BigDecimal> HALF = Map.of("EASY",BigDecimal.valueOf(50),
            "HARD",BigDecimal.valueOf(50));
    private static final Map<String,Quota> TWO = Map.of("SINGLE",new Quota(1,BigDecimal.ONE),
            "JUDGE",new Quota(1,BigDecimal.ONE));
    private Rules pair(String action, List<Long> required, List<Long> locked, List<Row> rows, Long replaceId) {
        return new Rules(action,BigDecimal.valueOf(2),TWO,HALF,null,null,required,null,null,
                List.of(901L),locked,true,true,19L,rows,replaceId);
    }

    private static Candidate q(long id,String type,String difficulty, Long... nodes) {
        return new Candidate(id,type,difficulty,1L,List.of(nodes),0);
    }

    @Test
    void repeatableStandardTemplateWithMandatoryCoverage() {
        List<Candidate> data = synthetic(300);
        Result first = solve(standard(31),data);
        assertThat(first.feasible()).isTrue();
        assertThat(first.questions()).hasSize(20).extracting(Row::id).doesNotHaveDuplicates();
        assertThat(first.summary().difficultyCounts()).containsExactlyInAnyOrderEntriesOf(Map.of("EASY",6,"MEDIUM",10,"HARD",4));
        assertThat(first.summary().coveredNodeIds()).contains(2L,11L,70L);
        assertThat(first.summary().totalScore()).isEqualByComparingTo("100");
        var reverseOrder = new java.util.ArrayList<>(data);
        java.util.Collections.reverse(reverseOrder);
        assertThat(first.questions()).isEqualTo(solve(standard(31),reverseOrder).questions());
        assertThat(first.questions()).isNotEqualTo(solve(standard(32),data).questions());
    }

    @Test
    void largestRemainderUsesStableTieBreakAndNoLostQuestions() {
        assertThat(PaperSelection.allocate(7,RATIOS)).isEqualTo(Map.of("EASY",2,"MEDIUM",4,"HARD",1));
        assertThat(PaperSelection.allocate(3,HALF)).isEqualTo(Map.of("EASY",2,"MEDIUM",0,"HARD",1));
        for (int n=1; n<=500; n++)
            assertThat(PaperSelection.allocate(n,RATIOS).values().stream().mapToInt(i->i).sum()).isEqualTo(n);
    }

    @Test
    void residualFlowReassignsTheEasyBucketAndChecksTargetDeduplication() {
        var data = List.of(q(17,"SINGLE","EASY",1L),q(42,"SINGLE","HARD",1L,2L),
                q(103,"JUDGE","EASY",2L),q(901,"JUDGE","HARD",3L));
        var result = solve(pair("GENERATE",List.of(),null,null,null),data);
        assertThat(result.questions()).extracting(Row::id).containsExactly(42L,103L);
        assertThat(result.summary().targetNodeIds()).containsExactly(1L,2L);
        assertThat(result.summary().coverageRate()).isEqualByComparingTo("100");
    }

    @Test
    void focusMayNeedToRevisitWhichQuestionCoversARequiredPoint() {
        var data = List.of(q(1,"SINGLE","EASY",1L), q(2,"SINGLE","HARD",1L),
                q(3,"JUDGE","EASY",2L), q(4,"JUDGE","HARD",2L));
        var priority = List.of(1L,2L,3L);
        var rules = pair("GENERATE",List.of(1L,2L),null,null,null);
        var focused = new PaperSelection(rules,data,Map.of(),priority).solve();
        assertThat(focused.questions()).extracting(Row::id).containsExactly(2L,3L);
        var locked = pair("GENERATE",List.of(1L,2L),List.of(1L),null,null);
        assertThat(new PaperSelection(locked,data,Map.of(),priority).solve().questions())
                .extracting(Row::id).containsExactly(1L,4L);
    }

    @Test
    void focusedPaperReservesOnlyTheSlotsNeededForOtherRequiredPoints() {
        var pool = new ArrayList<Candidate>();
        var priority = new ArrayList<Long>();
        var required = new ArrayList<Long>();
        for (long node=1; node<=10; node++) {
            required.add(node);
            for (String type : List.of("SINGLE","FILL","MULTIPLE")) {
                for (int i=0; i<10; i++) {
                    long id = pool.size()+1L;
                    pool.add(q(id,type,PaperSelection.LEVELS.get(i%3),node));
                    if (node == 1) priority.add(id);
                }
            }
        }
        var quota = new Quota(5,BigDecimal.ONE);
        var rule = new Rules("GENERATE",BigDecimal.valueOf(15),
                Map.of("SINGLE",quota,"FILL",quota,"MULTIPLE",quota),RATIOS,null,required,required,
                null,null,null,null,true,false,0L,null,null);
        var result = new PaperSelection(rule,pool,Map.of(),priority).solve();
        assertThat(result.feasible()).isTrue();
        assertThat(result.summary().coveredNodeIds()).containsExactlyInAnyOrderElementsOf(required);
        assertThat(result.questions().stream().filter(r -> priority.contains(r.id())).count()).isEqualTo(6);
    }

    @Test
    void rejectsExclusionsAndJointlyImpossibleKnowledgeEvenWithEnoughInventory() {
        var data = List.of(q(17,"SINGLE","EASY",1L),q(42,"SINGLE","HARD",2L),
                q(103,"JUDGE","EASY",3L),q(206,"JUDGE","HARD",3L));
        assertThat(solve(pair("GENERATE",List.of(1L,2L),null,null,null),data).reason()).isEqualTo("CONFLICT");
        assertThat(solve(pair("GENERATE",List.of(),List.of(901L),null,null),data).reason()).isEqualTo("CONFLICT");
        assertThat(solve(pair("GENERATE",List.of(),List.of(17L,103L),null,null),data).reason()).isEqualTo("CONFLICT");
        var insufficient = solve(pair("CHECK",List.of(4L),null,null,null),data);
        assertThat(insufficient.reason()).isEqualTo("INSUFFICIENT");
        assertThat(insufficient.messages().get(0)).contains("缺 1");
        assertThat(insufficient.questions()).isEmpty();
    }

    @Test
    void swapAndRegenerateKeepLockedPositionsAndScores() {
        var data = List.of(q(17,"SINGLE","EASY",1L),q(42,"SINGLE","EASY",2L),
                q(103,"JUDGE","HARD",3L),q(206,"JUDGE","HARD",3L));
        var rows = List.of(new Row(103L,BigDecimal.ONE),new Row(17L,BigDecimal.ONE));
        var swap = solve(pair("REPLACE",List.of(),List.of(103L),rows,17L),data);
        assertThat(swap.questions()).extracting(Row::id).containsExactly(103L,42L);
        assertThat(swap.summary().missingNodeIds()).containsExactly(1L);
        assertThat(solve(pair("GENERATE",List.of(),List.of(103L),rows,null),data).questions().get(0))
                .isEqualTo(rows.get(0));
        assertThat(solve(pair("REPLACE",List.of(1L),List.of(),rows,17L),data).feasible()).isFalse();
        assertThat(solve(pair("REPLACE",List.of(),List.of(103L),rows,103L),data).feasible()).isFalse();
    }

    @Test
    void validationDoesNotSilentlyRepairChangedOrDuplicatedRows() {
        var data = List.of(q(17,"SINGLE","EASY",1L),q(42,"JUDGE","HARD",1L));
        var rows = List.of(new Row(17L,BigDecimal.TEN),new Row(42L,BigDecimal.ONE));
        var result = solve(pair("VALIDATE",null,null,rows,null),data);
        assertThat(result.feasible()).isFalse();
        assertThat(result.summary().totalScore()).isEqualByComparingTo("11");
        assertThat(result.questions()).isEqualTo(rows);
        var duplicate = List.of(rows.get(rows.size()-1),rows.get(rows.size()-1));
        assertThat(solve(pair("VALIDATE",null,null,duplicate,null),data).reason()).isEqualTo("INVALID");
    }

    @Test
    void rejectsIncorrectPercentagesAndTotalBeforeGenerating() {
        var data = synthetic(300);
        var invalidTotal = new Rules("GENERATE",BigDecimal.ONE,STRUCTURE,RATIOS,null,null,null,null,null,null,
                null,null,null,null,null,null);
        var invalidRatio = new Rules("GENERATE",BigDecimal.valueOf(100),STRUCTURE,Map.of("HARD",BigDecimal.TEN),
                null,null,null,null,null,null,null,null,null,null,null,null);
        assertThat(solve(invalidTotal,data).messages().get(0)).contains("目标总分");
        assertThat(solve(invalidRatio,data).messages().get(0)).contains("100%");
    }

    @Test
    void solverAgreesWithEnumerationOnSmallCrossConstrainedPools() {
        Random random = new Random(31415);
        var types = Map.of("SINGLE",new Quota(1,BigDecimal.ONE),"JUDGE",new Quota(1,BigDecimal.ONE),
                "FILL",new Quota(1,BigDecimal.ONE));
        List<String> order = List.of("SINGLE","JUDGE","FILL");
        int feasible = 0;
        for (int trial=0; trial<250; trial++) {
            List<Candidate> pool = new ArrayList<>();
            for (int i=0; i<9; i++) {
                long first = 1 + random.nextInt(4);
                pool.add(q(31+7L*i,order.get(i%3),PaperSelection.LEVELS.get(random.nextInt(3)),
                        first,1L+(first%4)));
            }
            var locked = trial%2 == 0 ? List.of(pool.get(0).id()) : List.<Long>of();
            var excluded = List.of(pool.get(8).id());
            var required = List.of(1L,2L,3L,4L);
            var rule = new Rules("GENERATE",BigDecimal.valueOf(3),types,RATIOS,null,null,required,null,
                    null,excluded,locked,true,true,(long)trial,null,null);
            var priority = pool.stream().map(Candidate::id).filter(id -> id % 5 < 3).toList();
            int best = -1;
            // Three questions at 30/50/20 require exactly one of each difficulty.
            for (int i=0; i<9; i+=3) for (int j=1; j<9; j+=3) for (int k=2; k<9; k+=3) {
                var candidates = List.of(pool.get(i),pool.get(j),pool.get(k));
                if (!locked.isEmpty() && i != 0 || k == 8) continue;
                if (candidates.stream().map(Candidate::difficulty).distinct().count() == 3 &&
                        candidates.stream().flatMap(c -> c.nodes().stream()).distinct().count() == 4)
                    best = Math.max(best,(int)candidates.stream().filter(c -> priority.contains(c.id())).count());
            }
            boolean found = best >= 0;
            if (found) feasible++;
            assertThat(solve(rule,pool).feasible()).as("candidate set %s",trial).isEqualTo(found);
            var focused = new PaperSelection(rule,pool,Map.of(),priority).solve();
            assertThat(focused.feasible()).as("focused set %s",trial).isEqualTo(found);
            if (found) assertThat(focused.questions().stream().filter(r -> priority.contains(r.id())).count())
                    .as("best feasible priority hits, set %s",trial).isEqualTo(best);
        }
        assertThat(feasible).isBetween(1,249);
    }

    @Test
    void rejectsFractionalIdsAndCountsAtTheRequestBoundary() {
        assertThatThrownBy(() -> PaperEditingService.parse(Map.of("questions",List.of(Map.of("id",17.5)))))
                .isInstanceOf(com.smartcourse.backend.common.BusinessException.class);
        assertThatThrownBy(() -> PaperEditingService.parseRules(Map.of("types",Map.of("FILL",Map.of("count",1.5)))))
                .isInstanceOf(com.smartcourse.backend.common.BusinessException.class);
    }

    @Test
    void preflightWarnsAboutOptionalPointsWithNoMatchingQuestions() {
        var data = List.of(q(17,"SINGLE","EASY",1L),q(42,"JUDGE","HARD",1L),q(56,"FILL","HARD",2L));
        var request = new Rules("CHECK",BigDecimal.valueOf(2),TWO,HALF,null,List.of(1L,2L),null,null,
                null,null,null,true,true,7L,null,null);
        var result = new PaperSelection(request,data,Map.of(2L,"函数递归")).solve();
        assertThat(result.feasible()).isTrue();
        assertThat(result.questions()).isEmpty();
        assertThat(result.messages().get(0)).contains("函数递归");
    }
}
