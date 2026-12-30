package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.Question;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class QuestionRulesTest {
    private static Question base(String type,String answer) {
        Question q=new Question();
        q.setStem("检查字段");
        q.setQuestionType(type);
        q.setDifficulty("MEDIUM");
        q.setAnswerJson(QuestionRules.json(answer));
        q.setOptionsJson("[\"A. 数据\",\"B. 结果\"]");
        q.setStatus("PUBLISHED");
        q.setScore(BigDecimal.ONE);
        return q;
    }

    @Test
    void invalidAnswersAndDuplicateChoicesRejected() {
        for (var q:new Question[]{base("SINGLE","AB"),base("MULTIPLE","AA"),base("MULTIPLE","A"),
                base("MULTIPLE","AC"),base("JUDGE","A"),base("FILL","[[\"a\"],[]]"),base("SHORT","参考")}) {
            assertThatThrownBy(()->QuestionRules.prepare(q)).isInstanceOf(BusinessException.class);
        }
        var q=base("SINGLE","A");
        q.setOptionsJson("[\"A. 重复\",\"B. 重复\"]");
        assertThatThrownBy(()->QuestionRules.prepare(q)).hasMessageContaining("重复");
    }

    @Test
    void preservesCaseAndCodeAndNormalizesJudge() {
        var q=base("JUDGE","False");
        QuestionRules.prepare(q);
        assertThat(QuestionRules.answer(q)).isEqualTo("错");
        var code=base("CODING","if x:\n    print('Ab  C')");
        code.setCodingLanguage("python");
        QuestionRules.prepare(code);
        assertThat(QuestionRules.answer(code)).isEqualTo("if x:\n    print('Ab  C')");
        code.setStatus("DISABLED");
        assertThat(QuestionRules.usable(code)).isFalse();
    }
}
