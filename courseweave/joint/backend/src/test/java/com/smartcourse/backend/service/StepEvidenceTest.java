package com.smartcourse.backend.service;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static com.smartcourse.backend.service.ClassroomChecks.*;

class StepEvidenceTest {
    Mark evaluateSteps(String type,List<Integer> input,List<Integer> steps){
        var d=new Draft(1L,"lesson",1,null,type,input,input);
        var q=exercise(type,input);
        var p=new Preview("",d,"",1L,"","",q,q,true);
        return evaluate(new Answer(1L,"FIRST",steps.get(steps.size()-1),"SURE",false,null,steps),p);
    }

    @Test void luckyFinalAnswerDoesNotEraseEarlierMismatch(){
        var values=List.of(3,2,1);
        var mark=evaluateSteps("SUM",values,List.of(3,2,6));
        assertThat(mark.correct()).isFalse();
        assertThat(mark.evidence()).contains("第 2 步","待追问");
        assertThat(evaluateSteps("SUM",values,values).evidence()).contains("覆盖");
        assertThat(evaluateSteps("SUM",List.of(-99,-99),List.of(-99,-198)).correct()).isTrue();
        assertThatThrownBy(()->evaluateSteps("SUM",values,List.of(6))).hasMessageContaining("每一步");
    }

    @Test void duplicatesAreDetectedEvenWhenNotAdjacent(){
        var values=List.of(1,2,1,4);
        assertThat(evaluateSteps("UNIQUE",values,List.of(1,2,3,4)).evidence()).contains("第 3 步","重复值");
        assertThat(evaluateSteps("UNIQUE",values,List.of(1,2,2,3)).correct()).isTrue();
    }

    @Test void sameWrongCountCanMeanIncludingZeroOrNegatives(){
        var input=List.of(2,0,-1,3);
        assertThat(evaluateSteps("POSITIVE",input,List.of(1,2,2,3)).evidence()).contains("零也计");
        assertThat(evaluateSteps("POSITIVE",input,List.of(1,1,2,3)).evidence()).contains("非零");
        assertThat(evaluateSteps("POSITIVE",input,List.of(1,1,1,2)).correct()).isTrue();
    }
    @Test void distinguishCrossShopRefundsMutableListsAndPerKeyCounts(){
        var orders=List.of(1111,-2111,-1111,-1111);
        assertThat(states("PAIR",orders)).containsExactly(0,0,1,2);
        assertThat(evaluateSteps("PAIR",orders,List.of(0,1,2,3)).evidence()).contains("忽略门店");
        assertThat(evaluateSteps("PAIR",orders,List.of(0,0,1,1)).evidence()).contains("只记一次");
        assertThat(states("LIST",List.of(4,7,0))).containsExactly(4,7,4);
        assertThatThrownBy(()->exercise("LIST",List.of(0,4))).hasMessageContaining("空列表");
        assertThat(states("DICT",List.of(4,7,4,4))).containsExactly(1,1,2,3);
        assertThat(sameData(List.of(1,0,2),List.of(2,1,0))).isTrue();
        assertThat(TraceExercises.run("DICT",List.of(4,7,4)).distinct()).isFalse();
        assertThat(new Attempt(new Mark(1,true,"UNSURE","",false,null,null,null),null,null).stage()).isEqualTo("SUPPORT");
    }

    @Test void traceDistinctChecksPairwiseErrorsAndBoundaryTriggers(){
        // Error models colliding on final value must be rejected even if neither equals the correct answer.
        assertThat(TraceExercises.run("LIST",List.of(3,1,0)).distinct()).isFalse();
        assertThat(TraceExercises.run("LIST",List.of(4,7,0)).distinct()).isTrue();
        assertThat(TraceExercises.run("DICT",List.of(4,7,4,4)).distinct()).isFalse();
        assertThat(TraceExercises.run("DICT",List.of(4,7,4,4,4)).distinct()).isTrue();
        assertThat(TraceExercises.run("DICT",List.of(3,2,5,3)).distinct()).isTrue();
        // PAIR must trigger both cross-shop conflict and multi-refund on the same order.
        assertThat(TraceExercises.run("PAIR",List.of(1111,-2111,-1111)).distinct()).isFalse();
        assertThat(TraceExercises.run("PAIR",List.of(1111,-1111,-1111)).distinct()).isFalse();
        assertThat(TraceExercises.run("PAIR",List.of(1111,-2111,-1111,-1111)).distinct()).isTrue();
    }

    @Test void traceExplainPinpointsFirstDivergenceAndStepMisconception(){
        var orders=List.of(1111,-2111,-1111,-1111);
        // Partial mismatch: ignored shop at step 2, then deviated again at step 4.
        var partial=evaluateSteps("PAIR",orders,List.of(0,1,2,2));
        assertThat(partial.correct()).isFalse();
        assertThat(partial.evidence()).contains("第 2 步填了 1，预期 0","只按订单号匹配，忽略门店");
        // Unmatched arithmetic slip at step 4.
        var slip=evaluateSteps("PAIR",orders,List.of(0,0,1,5));
        assertThat(slip.correct()).isFalse();
        assertThat(slip.evidence()).contains("第 4 步填了 5，预期 2","未命中预设误解");
        // LIST step-level match even when full trajectory does not equal preset error.
        var listPartial=evaluateSteps("LIST",List.of(4,7,0),List.of(4,7,1));
        assertThat(listPartial.evidence()).contains("第 3 步填了 1，预期 4","记录列表长度");
    }
}
