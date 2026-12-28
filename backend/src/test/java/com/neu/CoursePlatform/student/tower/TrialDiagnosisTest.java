package com.neu.CoursePlatform.student.tower;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TrialDiagnosisTest {
    private final Battle.Card card = new Battle.Card("1","single","哪个表达式可以反转序列？",
            Map.of("A","a[1:]","B","a[::-1]"),List.of("B"),"102");
    private Battle.Feedback turn(int i, boolean right) {
        return new Battle.Feedback(i,card.stem(),List.of(right?"B":"A"),card.key(),right,0,0,0,0,0);
    }
    private TrialDiagnosis.Request play(boolean firstHit) {
        return new TrialDiagnosis.Request("test","1","102","normal",true,
                List.of(turn(1,firstHit),turn(2,true)),List.of(card,card));
    }
    @Test void preservesFreeFormDiagnosisWhenModelProvidesTargetedAdvice() {
        var result=TrialDiagnosis.review(play(false),Map.of(
                "summary","列表切片负步长方向容易混淆，重点区分起止边界。",
                "recommendedAction","用手写索引表对照 a[::-1] 与 a[1:] 的输出结果。"));
        assertEquals("success",result.get("status"));
        assertTrue(result.get("summary").contains("负步长"));
        assertTrue(result.get("action").contains("手写索引表"));
    }
    @Test void fallsBackToSafeTemplateWhenProviderReturnsBareTurnIndex() {
        var result=TrialDiagnosis.review(play(false),Map.of("summary","2","recommendedAction","compare"));
        assertTrue(result.get("summary").contains("第 1 题"));
        assertTrue(result.get("summary").contains("a[::-1]"));
        assertTrue(result.get("action").contains("对照你的选择"));
    }
    @Test void allCorrectUsesTheSelectedQuestionAndApprovedMethod() {
        var result=TrialDiagnosis.review(play(true),Map.of("summary","2","recommendedAction","vary"));
        assertTrue(result.get("summary").contains("第 2 题答对了"));
        assertTrue(result.get("action").contains("换一个条件"));
    }
}
