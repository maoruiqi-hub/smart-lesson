package com.neu.CoursePlatform.student.tower;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TrialDiagnosisTest {
    private final Battle.Card card = new Battle.Card("1","single","哪个表达式可以反转序列？",
            Map.of("A","a[1:]","B","a[::-1]"),List.of("B"),"102");
    private Battle.Feedback turn(int i, boolean right) {
        return new Battle.Feedback(i,card.stem(),List.of(right?"B":"A"),card.key(),right,0,0,0,0);
    }
    private TrialDiagnosis.Request play(boolean firstHit) {
        return new TrialDiagnosis.Request("test","1","102","normal",true,
                List.of(turn(1,firstHit),turn(2,true)),List.of(card,card));
    }
    @Test void rejectsInventedSolutionAndNeverChoosesCorrectTurnOverAMiss() {
        var result=TrialDiagnosis.review(play(false),Map.of("summary","2","recommendedAction","reverse(sequence)"));
        assertTrue(result.get("summary").contains("第 1 题"));
        assertTrue(result.get("summary").contains("a[::-1]"));
        assertFalse(result.toString().contains("reverse("));
    }
    @Test void allCorrectUsesTheSelectedQuestionAndApprovedMethod() {
        var result=TrialDiagnosis.review(play(true),Map.of("summary","2","recommendedAction","vary"));
        assertTrue(result.get("summary").contains("第 2 题答对了"));
        assertTrue(result.get("action").contains("换一个条件"));
    }
}
