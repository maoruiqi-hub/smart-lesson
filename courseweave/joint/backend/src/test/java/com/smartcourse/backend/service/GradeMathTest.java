package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import static com.smartcourse.backend.service.GradeMath.*;
import static org.assertj.core.api.Assertions.*;

class GradeMathTest {
    private static BigDecimal dec(String s) { return new BigDecimal(s); }
    private static Weight w(String label,String weight) {return new Weight(label,dec(weight),1);}
    private static Mark m(String label,String score) {return new Mark(label,dec(score),dec("100"),false);}
    private final List<Weight> weights=List.of(w("作业","20"),w("测验","10"),w("实验","20"),w("期中","20"),w("期末","30"));
    private final List<Mark> all=List.of(m("作业","80"),m("测验","90"),m("实验","85"),m("期中","75"),m("期末","88"));

    @Test void finalAndNormalizedStageAreDifferent() {
        var full=calculate(weights,all);
        assertThat(full.finalScore()).isEqualByComparingTo("83.4");
        var part=calculate(weights,all.subList(0,2));
        assertThat(part.contribution()).isEqualByComparingTo("25");
        assertThat(part.completedWeight()).isEqualByComparingTo("30");
        assertThat(part.stageScore()).isEqualByComparingTo("83.33");
        assertThat(part.finalScore()).isNull();
    }

    @Test void usesRawPointsAndHandlesMissingExemptAndZero() {
        var w=List.of(new Weight("作业",dec("20"),2),w("考试","80"));
        var marks=List.of(m("作业","80"),new Mark("作业",dec("45"),dec("50"),false));
        var stage=calculate(w,marks);
        assertThat(stage.stageScore()).isEqualByComparingTo("83.33");
        assertThat(stage.contribution()).isEqualByComparingTo("16.67");
        assertThat(stage.finalScore()).isNull();
        assertThat(calculate(w,List.of()).stageScore()).isNull();
        assertThat(calculate(w,List.of(m("作业","0"))).stageScore()).isEqualByComparingTo("0");
        assertThat(calculate(w,List.of(m("作业","0"),m("考试","70"))).finalScore()).isNull();
        var exc=new ArrayList<>(marks);
        exc.add(new Mark("考试",BigDecimal.ZERO,dec("100"),true));
        assertThat(calculate(w,exc).finalScore()).isEqualByComparingTo("83.33");
    }

    @Test void validatesDecimalAndZeroWeightsBeforeRounding() {
        validate(List.of(w("a","33.33"),w("b","66.67"),w("c","0")));
        for(var bad:List.of(List.of(w("a","99.99")),List.of(w("a","101"),w("b","-1")),
                List.of(w("a","50"),w("a","50")),List.of(w("a","0.001"),w("b","99.999")))) {
            assertThatThrownBy(()->validate(bad)).isInstanceOf(BusinessException.class);
        }
        var values=GradeWeights.defaults(Map.of("a",1,"b",1,"c",1));
        validate(values);
    }

    @Test void everyBoundaryHasOneBin() {
        var scores=Arrays.asList(dec("0"),dec("59.99"),dec("60"),dec("79.99"),dec("80"),dec("89.99"),dec("90"),dec("100"),null);
        var stat=stats(scores,9,0,0);
        assertThat(stat.distribution()).extracting(Bin::count).containsExactly(2,1,1,2,2);
        assertThat(stat.passRate()).isEqualByComparingTo("75");
        assertThat(stat.excellentRate()).isEqualByComparingTo("25");
        assertThat(stat.median()).isEqualByComparingTo("80");
        assertThat(stats(List.of(),0,0,0).average()).isNull();
    }

    @Test void formalRowsChooseOneSourceAndRequireRelease() {
        LearningTask task=new LearningTask();
        task.setId(9L);task.setClassId(1L);task.setStatus("PUBLISHED");
        var r1=new GradeItem();var r2=new GradeItem();
        for(var g:List.of(r1,r2)) {g.setClassId(1L);g.setStudentId(15L);g.setTaskId(9L);}
        r1.setId(21L);r2.setId(22L);
        assertThat(GradeSource.official(List.of(r1,r2),List.of(task),1L)).isEmpty();
        task.setStatus("GRADED");
        assertThat(GradeSource.official(List.of(r2,r1),List.of(task),1L)).containsExactly(r2);
        assertThat(GradeSource.official(List.of(r1),List.of(task),2L)).isEmpty();
    }
}
