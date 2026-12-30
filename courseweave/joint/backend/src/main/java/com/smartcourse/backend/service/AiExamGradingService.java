package com.smartcourse.backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.ExamAttempt;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.ExamPaperQuestionRepository;
import com.smartcourse.backend.repository.ExamPaperRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class AiExamGradingService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String SYSTEM_PROMPT = """
            你是文枢智慧课程平台的主观题批改助手。
            请严格依据题目、参考答案、答案解析、学生答案和满分，给出每道主观题的建议分与批改依据。
            不要超过题目满分，不要给负分；如果学生答案为空，建议分应为 0。
            只输出 JSON，不要 Markdown，不要解释，不要代码块。
            JSON 格式：
            {"questions":[{"questionId":1,"score":4,"comment":"扣分原因与建议","analysis":"评分依据"}],
             "overallComment":"整体批改说明"}
            """;

    private final AiRouter router;
    private final AiSuggestions history;
    private final ExamAttemptRepository examAttemptRepository;
    private final ExamPaperRepository examPaperRepository;
    private final ExamPaperQuestionRepository examPaperQuestionRepository;
    private final QuestionRepository questionRepository;

    public AiExamGradingService(
            AiRouter router, AiSuggestions history,
            ExamAttemptRepository examAttemptRepository,
            ExamPaperRepository examPaperRepository,
            ExamPaperQuestionRepository examPaperQuestionRepository,
            QuestionRepository questionRepository
    ) {
        this.router = router;
        this.history=history;
        this.examAttemptRepository = examAttemptRepository;
        this.examPaperRepository = examPaperRepository;
        this.examPaperQuestionRepository = examPaperQuestionRepository;
        this.questionRepository = questionRepository;
    }

    @org.springframework.beans.factory.annotation.Autowired private TeachingScope scope;
    @org.springframework.beans.factory.annotation.Autowired private ExamPublicationService publications;

    public Map<String, Object> generateSuggestions(Long attemptId) {
        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new BusinessException(404, "提交记录不存在"));

        var task=scope.manage(attempt.getTaskId());
        var paper=publications.frozen(task);
        List<SubjectiveQuestionContext> subjectiveQuestions = loadSubjectiveQuestions(attempt,paper);
        if (subjectiveQuestions.isEmpty()) {
            throw new BusinessException(400, "当前试卷没有需要 AI 批改的主观题");
        }

        String context=buildGradingContext(attempt,subjectiveQuestions,paper);
        String version=AiSuggestions.digest("exam-v1"+SYSTEM_PROMPT+paper.map(ExamMarking.Paper::revision).orElse(0),context,null);
        return history.resolve(AiScene.EXAM,task.getClassId(),attempt.getStudentId(),attemptId,version,()->
            parseSuggestions(router.generate(AiScene.EXAM,SYSTEM_PROMPT,context),subjectiveQuestions));
    }

    private List<SubjectiveQuestionContext> loadSubjectiveQuestions(ExamAttempt attempt,java.util.Optional<ExamMarking.Paper> frozen) {
        Map<Long, String> answerByQuestionId = parseAnswerMap(attempt.getAnswerJson());
        List<SubjectiveQuestionContext> questions = new ArrayList<>();
        if(frozen.isPresent()){
            for(var q:frozen.get().questions()){
                if(!q.objective())questions.add(new SubjectiveQuestionContext(q.id(),q.questionType(),stripHtml(q.stem()),
                    textFromJson(q.answerJson()),stripHtml(q.analysis()),answerByQuestionId.getOrDefault(q.id(),""),q.questionScore(),q.knowledgeNodeNames()));
            }
            return questions;
        }
        for (ExamPaperQuestion relation : examPaperQuestionRepository.findByPaperIdOrderBySortOrderAsc(attempt.getPaperId())) {
            Question question = questionRepository.findById(relation.getQuestionId()).orElse(null);
            if (question == null || isObjectiveQuestion(question.getQuestionType())) {
                continue;
            }
            BigDecimal maxScore = relation.getQuestionScore() == null ? BigDecimal.ZERO : relation.getQuestionScore();
            questions.add(new SubjectiveQuestionContext(
                    question.getId(),
                    question.getQuestionType(),
                    stripHtml(question.getStem()),
                    textFromJson(question.getAnswerJson()),
                    stripHtml(question.getAnalysis()),
                    answerByQuestionId.getOrDefault(question.getId(), ""),
                    maxScore,List.of()
            ));
        }
        return questions;
    }

    private String buildGradingContext(ExamAttempt attempt, List<SubjectiveQuestionContext> questions,java.util.Optional<ExamMarking.Paper> frozen) {
        ExamPaper paper = frozen.isPresent()?null:examPaperRepository.findById(attempt.getPaperId()).orElse(null);
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("paperTitle", frozen.map(ExamMarking.Paper::paperTitle).orElse(paper == null ? "" : paper.getPaperTitle()));
        context.put("instructions",frozen.map(ExamMarking.Paper::instructions).orElse(""));
        context.put("questions", questions.stream().map(question -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("questionId", question.questionId());
            item.put("questionType", question.questionType());
            item.put("stem", question.stem());
            item.put("referenceAnswer", question.referenceAnswer());
            item.put("analysis", question.analysis());
            item.put("studentAnswer", question.studentAnswer());
            item.put("knowledgePoints",question.knowledge());
            item.put("maxScore", question.maxScore());
            return item;
        }).toList());
        return toJson(context);
    }

    private Map<String, Object> parseSuggestions(String raw, List<SubjectiveQuestionContext> contextQuestions) {
        JsonNode root = AiOutput.object(raw);
        java.util.Set<Long> unanswered=new java.util.HashSet<>();
        Map<Long, BigDecimal> maxScoreByQuestionId = new LinkedHashMap<>();
        for (SubjectiveQuestionContext question : contextQuestions) {
            if(question.studentAnswer().isBlank())unanswered.add(question.questionId());
            maxScoreByQuestionId.put(question.questionId(), question.maxScore());
        }

        List<Map<String, Object>> questionResults = new ArrayList<>();
        JsonNode questions = root.path("questions");
        if (questions.isArray()) {
            for (JsonNode item : questions) {
                long questionId = AiOutput.id(item,"questionId");
                BigDecimal maxScore=maxScoreByQuestionId.remove(questionId);
                BigDecimal score=AiOutput.score(item,"score",maxScore);
                Map<String, Object> result = new LinkedHashMap<>();
                if(unanswered.contains(questionId)&&score.signum()!=0)throw AiErrors.invalid();
                result.put("questionId", questionId);
                result.put("score", score);
                result.put("maxScore", maxScore);
                result.put("comment", AiOutput.text(item,"comment",1800));
                result.put("analysis", AiOutput.text(item,"analysis",2000));
                questionResults.add(result);
            }
        }
        if (questionResults.isEmpty()||!maxScoreByQuestionId.isEmpty()) {
            throw AiErrors.invalid();
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("questions", questionResults);
        result.put("overallComment", AiOutput.text(root,"overallComment",2400));
        return result;
    }

    private static boolean isObjectiveQuestion(String type) {
        return "JUDGE".equalsIgnoreCase(type)||"SINGLE".equalsIgnoreCase(type) || "MULTIPLE".equalsIgnoreCase(type) || "FILL".equalsIgnoreCase(type);
    }

    @SuppressWarnings("unchecked")
    private static Map<Long, String> parseAnswerMap(String answerJson) {
        if (answerJson == null || answerJson.isBlank()) {
            return Map.of();
        }
        try {
            List<Map<String, Object>> answers = MAPPER.readValue(answerJson, new TypeReference<>() {
            });
            Map<Long, String> result = new LinkedHashMap<>();
            for (Map<String, Object> answer : answers) {
                Object questionId = answer.get("questionId");
                if (questionId == null) {
                    continue;
                }
                Long id = questionId instanceof Number number ? number.longValue() : Long.valueOf(String.valueOf(questionId));
                if(result.put(id, java.util.Objects.toString(answer.get("answer"),""))!=null)throw AiErrors.invalid();
            }
            return result;
        } catch (Exception exception) {
            throw AiErrors.invalid();
        }
    }

    private static String textFromJson(String json) {
        if (json == null || json.isBlank()) {
            return "";
        }
        try {
            JsonNode node = MAPPER.readTree(json);
            if (node.isTextual()) {
                return node.asText();
            }
            if (node.isArray()) {
                List<String> values = new ArrayList<>();
                node.forEach(item -> values.add(item.isTextual() ? item.asText() : item.toString()));
                return String.join("；", values);
            }
            return node.toString();
        } catch (JsonProcessingException exception) {
            return json;
        }
    }

    private static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new BusinessException(500, "AI 主观题批改上下文序列化失败");
        }
    }

    private static String stripHtml(String value) {
        return value == null ? "" : value.replaceAll("<[^>]*>", "").replace("&nbsp;", " ").trim();
    }

    private static String trim(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String normalized = value.replaceAll("\\s+", " ").trim();
        return normalized.length() <= maxLength ? normalized : normalized.substring(0, maxLength) + "...";
    }

    private static String text(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private record SubjectiveQuestionContext(
            Long questionId,
            String questionType,
            String stem,
            String referenceAnswer,
            String analysis,
            String studentAnswer,
            BigDecimal maxScore,List<String> knowledge
    ) {
    }
}
