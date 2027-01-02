package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static com.smartcourse.backend.service.GradingRules.*;
import static com.smartcourse.backend.service.GradingRulesTest.*;
import static com.smartcourse.backend.service.ReviewLedger.JSON;
import static org.junit.jupiter.api.Assertions.*;

class GradingEvidenceTest {
    @ParameterizedTest
    @ValueSource(strings={"if x < limit and y > 0:", "if m < len(data) or n > 1:", "a < b\nc > d"})
    void literalComparisonsAreAcceptedInBothGradingModes(String code) {
        var response = exam(answers(item(7, 4, code)), List.of(question(7, code)));
        assertEquals(code, JSON.valueToTree(response).at("/questions/0/gradingPoints/0/evidence").asText());
        var raw = reportJson().replace("清洗数据", code.replace("\n", "\\n"));
        var report = report(raw, defaults(), BigDecimal.TEN,
                List.of(new AiDocuments.Block("p1", code)), Map.of(), "正文");
        assertEquals(code, JSON.valueToTree(report).at("/dimensions/0/evidence").asText());
        assertEquals("p1", JSON.valueToTree(report).at("/dimensions/0/location").asText());
    }

    @ParameterizedTest
    @ValueSource(strings={"<script>bad()</script>", "<ScRiPt\nsrc='x'>", "<img src=x onerror=bad()>",
            "< custom-tag data-a=1>", "< script >", "< / svg >", "</b>", "<br/>", "<a disabled>",
            "https://example.invalid", "WWW.example.invalid", "JavaScript:bad()", "data:text/html,abc"})
    void markupAndLinksRemainInvalidEvenWhenQuotedExactly(String unsafe) {
        var text = "x < limit and y > 0\n" + unsafe;
        var error = assertThrows(BusinessException.class,
                () -> exam(answers(item(1, 5, text)), List.of(question(1, text))));
        assertEquals(502, error.getCode());
    }

    @Test void evidenceMustBelongToTheSpecificQuestionAndCurrentReport() {
        String code = "x < limit and y > 0";
        var questions = List.of(question(1, code), question(2, "return x"));
        assertThrows(BusinessException.class,
                () -> exam(answers(item(1, 4, code), item(2, 4, code)), questions));
        var raw = reportJson().replace("清洗数据", code);
        assertThrows(BusinessException.class, () -> report(raw, defaults(), BigDecimal.TEN,
                List.of(new AiDocuments.Block("p1", "x < limit and y > 1")), Map.of(), "正文"));
    }
}
