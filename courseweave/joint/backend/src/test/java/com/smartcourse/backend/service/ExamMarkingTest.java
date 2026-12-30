package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.ExamAttempt;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.service.ExamMarking.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static com.smartcourse.backend.service.ExamMarking.*;

class ExamMarkingTest {
    @Test
    void chooseAllAndOnlyTheRightOptions() {
        assertThat(correct("SINGLE", "\"A\"", "a")).isTrue();
        assertThat(correct("SINGLE", "\"A\"", "AA")).isFalse();
        assertThat(correct("MULTIPLE", "\"ACB\"", "b，A;cA")).isTrue();
        assertThat(correct("MULTIPLE", "[\"A\",\"C\"]", "C")).isFalse();
        assertThat(correct("MULTIPLE", "\"AB\"", "ABC")).isFalse();
        assertThat(correct("JUDGE", "false", "错")).isTrue();
        assertThat(correct("JUDGE", "\"对\"", "True")).isTrue();
        assertThat(correct("JUDGE", "\"是\"", "错")).isFalse();
        assertThat(correct("JUDGE", "\"未知\"", "未知")).isFalse();
    }

    @Test
    void pythonBlanksHaveExplicitAlternativesCaseAndOrder() {
        String key = encode(encode(List.of(List.of("a + b","a+b"),List.of("None"))));
        assertThat(correct("FILL", key, encode(List.of("\r\na+b "," None")))).isTrue();
        assertThat(correct("FILL", key, encode(List.of("a + b","none")))).isFalse();
        assertThat(correct("FILL", key, encode(List.of("a  + b","None")))).isFalse();
        assertThat(correct("FILL", key, encode(List.of("None","a+b")))).isFalse();
        assertThat(correct("FILL", key, encode(List.of("None")))).isFalse();
        assertThat(correct("FILL", "\"x|X；y\"", "X;y")).isTrue();
        assertThat(correct("FILL", "\"False\"", " False ")).isTrue();
    }

    private static Item item(long id,String type) {
        return new Item(id,type,"题干","[]","\"A\"","要点","EASY",BigDecimal.TEN,(int)id,List.of(12L),List.of("流程控制"));
    }

    @Test
    void subjectiveMarksStayPendingUntilExplicitCompletion() {
        var paper = new Paper(1L,"阶段练习","",2,20,new BigDecimal("30"),
                List.of(item(1,"SINGLE"),item(2,"SHORT"),item(3,"CODING")));
        ExamAttempt a = new ExamAttempt();
        Answer first = new Answer(1L,"A",false);
        assertThatThrownBy(() -> checked(paper,List.of(first,first))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> checked(paper,List.of(new Answer(4L,"A",false)))).isInstanceOf(BusinessException.class);
        submit(a,paper,List.of(first,new Answer(3L,"if a:\n    print(a)",false)),LocalDateTime.now());
        assertThat(a.getObjectiveScore()).isEqualByComparingTo("10");
        assertThat(a.getSubjectiveScore()).isNull();
        assertThat(a.getTotalScore()).isNull();
        assertThat(a.getAnswerJson()).contains("knowledgeNodeIds","流程控制","\"paperRevision\":2","PENDING");
        assertThatThrownBy(() -> grade(a,paper,new Grade(List.of(new Mark(1L,BigDecimal.ZERO,null)),false,null)))
                .isInstanceOf(BusinessException.class);
        for (String wrong : List.of("-0.1","10.01","3.333"))
            assertThatThrownBy(() -> grade(a,paper,new Grade(List.of(new Mark(2L,new BigDecimal(wrong),null)),false,null)))
                    .isInstanceOf(BusinessException.class);
        grade(a,paper,new Grade(List.of(new Mark(2L,BigDecimal.ONE,"待优化")),false,a.getSaveRevision()));
        assertThat(a.getTotalScore()).isNull();
        assertThatThrownBy(() -> grade(a,paper,new Grade(List.of(),true,null))).isInstanceOf(BusinessException.class);
        grade(a,paper,new Grade(List.of(new Mark(3L,new BigDecimal("8.5"),"正确")),true,a.getSaveRevision()));
        assertThat(a.getTotalScore()).isEqualByComparingTo("19.50");
        assertThat(a.getSubjectiveScore()).isEqualByComparingTo("9.50");
        assertThat(a.getStatus()).isEqualTo("GRADED");
        assertThat(a.getAnswerJson()).contains("待优化","正确");
    }

    @Test
    void effectiveDeadlineIsTheEarlierOfTheTwoClocks() {
        var t = new LearningTask();
        var start = LocalDateTime.of(2026,1,1,9,0);
        t.setDeadlineAt(start.plusHours(1));
        assertThat(ExamSessionService.expiresAt(t,start,120)).isEqualTo(t.getDeadlineAt());
        assertThat(ExamSessionService.expiresAt(t,start,15)).isEqualTo(start.plusMinutes(15));
    }
}
