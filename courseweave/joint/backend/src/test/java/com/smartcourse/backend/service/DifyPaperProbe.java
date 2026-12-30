package com.smartcourse.backend.service;

import com.smartcourse.backend.entity.Question;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.test.util.ReflectionTestUtils;

final class DifyPaperProbe {
    private DifyPaperProbe() {}

    static String run(AiRouter router) throws Exception {
        if (router.provider(AiScene.PAPER) != AiRouter.Provider.DIFY) {
            throw new IllegalStateException("PAPER_DIFY_REQUIRED");
        }
        List<Question> candidates = List.of(
                question(101, "single", "easy", "Python 中哪个关键字用于定义函数？", 11),
                question(102, "single", "easy", "Python 函数中哪个关键字用于返回结果？", 11),
                question(103, "fill", "medium", "Python 表达式 [2, 4, 6, 8][1::2] 的结果是____。", 12),
                question(104, "fill", "medium", "Python 表达式 [1, 3, 5, 7][-3:-1] 的结果是____。", 12));
        Map<String, Object> rules = Map.of(
                "paperTitle", "Python 函数与列表切片练习",
                "durationMinutes", 10,
                "totalScore", 20,
                "questionTypeCounts", Map.of("single", 1, "fill", 1),
                "difficultyRatios", Map.of("easy", 0.5, "medium", 0.5, "hard", 0),
                "knowledgeNodeIds", List.of(11L, 12L));

        // Reuse the production prompt, context and validators without entering the save transaction.
        var service = new AiPaperGenerateService(router, null, null, null, null);
        String prompt = (String) ReflectionTestUtils.getField(AiPaperGenerateService.class, "SYSTEM_PROMPT");
        String context = ReflectionTestUtils.invokeMethod(service, "buildPaperContext", rules, candidates);
        var result = AiOutput.object(router.generate(AiScene.PAPER, prompt, context));
        AiOutput.text(result, "paperTitle", 120);
        if (AiOutput.id(result, "durationMinutes") != 10) {
            throw new IllegalStateException("PAPER_DURATION_MISMATCH");
        }
        var selected = AiPaperGenerateService.parseSelectedQuestions(result, candidates);
        AiPaperGenerateService.validate(rules, selected, candidates);
        var total = selected.stream().map(AiPaperGenerateService.SelectedQuestion::questionScore)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return "questions=" + selected.size() + " total=" + total.toPlainString();
    }

    private static Question question(long id, String type, String difficulty, String stem, long nodeId) {
        var question = new Question();
        question.setId(id);
        question.setQuestionType(type);
        question.setDifficulty(difficulty);
        question.setStem(stem);
        question.setScore(BigDecimal.TEN);
        question.displayKnowledge(List.of(nodeId), List.of(), List.of(nodeId), List.of());
        return question;
    }
}
