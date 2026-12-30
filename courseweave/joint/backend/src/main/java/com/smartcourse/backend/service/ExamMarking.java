package com.smartcourse.backend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.ExamAttempt;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/** Values from the client are answers only. All question and scoring data comes from the frozen exam. */
public final class ExamMarking {
    private ExamMarking() {}
    static final ObjectMapper JSON = new ObjectMapper();

    public record Item(Long id, String questionType, String stem, String optionsJson, String answerJson, String analysis,
                       String difficulty, BigDecimal questionScore, Integer sortOrder,
                       List<Long> knowledgeNodeIds, List<String> knowledgeNodeNames) {
        boolean objective() { return Set.of("SINGLE","MULTIPLE","JUDGE","FILL").contains(questionType); }
        public int blankCount() { return "FILL".equals(questionType) ? blanks(answerJson).size() : 0; }
    }

    public record Paper(Long id, String paperTitle, String instructions, int revision, int durationMinutes,
                        BigDecimal totalScore, List<Item> questions) {}

    public record Answer(Long questionId, String answer, boolean marked) {}
    public record Mark(Long questionId, BigDecimal score, String comment) {}
    public record Grade(List<Mark> answers, Boolean finish, Integer revision) {}
    public record Result(Long questionId, String questionType, String answer, BigDecimal maxScore, boolean objective,
                         Boolean correct, BigDecimal score, String comment, String gradingStatus,
                         int paperRevision, List<Long> knowledgeNodeIds, List<String> knowledgeNodeNames) {}

    static String encode(Object value) {
        try { return JSON.writeValueAsString(value); }
        catch (java.io.IOException e) { throw new BusinessException(500, "考试记录序列化失败"); }
    }

    static <T> T decode(String text, TypeReference<T> ref) {
        try {
            T data = JSON.readValue(text, ref);
            if (data != null) return data;
        } catch (java.io.IOException | IllegalArgumentException ignored) {}
        throw new BusinessException(409, "历史考试记录格式异常，请联系教师核对");
    }

    private static Object parse(String text) {
        if (text == null) return "";
        try { return JSON.readValue(text, Object.class); }
        catch (java.io.IOException ignored) { return text; }
    }

    private static Object key(String text) {
        Object raw = parse(text);
        if (raw instanceof Map<?,?> map && map.containsKey("answer")) raw = map.get("answer");
        return raw == null ? "" : raw;
    }

    private static String clean(String value) {
        return value == null ? "" : value.replace("\r\n","\n").replace('\r','\n').strip();
    }

    public static List<List<String>> blanks(String answerJson) {
        Object raw = key(answerJson);
        if (raw instanceof String text && text.stripLeading().startsWith("[[")) raw = parse(text);
        if (raw instanceof List<?> list) {
            if (list.stream().allMatch(List.class::isInstance)) return list.stream()
                    .map(row -> ((List<?>) row).stream().map(Object::toString).map(ExamMarking::clean).toList()).toList();
            // Existing array keys represented alternatives for a single blank.
            return List.of(list.stream().map(Object::toString).map(ExamMarking::clean).toList());
        }
        return Arrays.stream(raw.toString().split("(?:\\|\\||；|;)", -1))
                .map(row -> Arrays.stream(row.split("\\|", -1)).map(ExamMarking::clean).toList()).toList();
    }

    private static List<String> filled(String answer, int count) {
        if (answer.stripLeading().startsWith("[") && parse(answer) instanceof List<?> list &&
                list.stream().allMatch(String.class::isInstance))
            return list.stream().map(Object::toString).map(ExamMarking::clean).toList();
        if (count == 1) return List.of(clean(answer));
        return Arrays.stream(answer.split("(?:\\|\\||；|;)",-1)).map(ExamMarking::clean).toList();
    }

    private static Boolean bool(String text) {
        return switch (clean(text).toLowerCase(Locale.ROOT)) {
            case "true","正确","对","是","1","√","✓" -> true;
            case "false","错误","错","否","0","×","✗" -> false;
            default -> null;
        };
    }

    private static Set<Integer> choices(String text) {
        String letters = clean(text).toUpperCase(Locale.ROOT).replaceAll("[\\s,，、;；]+", "");
        if (!letters.matches("[A-Z]+")) return Set.of();
        Set<Integer> selected = new HashSet<>();
        letters.chars().forEach(selected::add);
        return selected;
    }

    public static boolean correct(String type, String answerJson, String answer) {
        if (answer == null || answer.isBlank()) return false;
        Object standard = key(answerJson);
        String expected = standard instanceof List<?> list
                ? String.join("", list.stream().map(Object::toString).toList()) : standard.toString();
        return switch (type) {
            case "SINGLE" -> clean(expected).equalsIgnoreCase(clean(answer));
            case "JUDGE" -> bool(expected) != null && bool(expected).equals(bool(answer));
            case "MULTIPLE" -> !choices(expected).isEmpty() && choices(expected).equals(choices(answer));
            case "FILL" -> {
                var pattern = blanks(answerJson);
                var values = filled(answer, pattern.size());
                if (values.isEmpty() || values.size() != pattern.size()) yield false;
                boolean ok = true;
                for (int i = 0; i < values.size(); i++)
                    if (values.get(i).isEmpty() || !pattern.get(i).contains(values.get(i))) ok = false;
                yield ok;
            }
            default -> false;
        };
    }

    static Map<Long,Answer> checked(Paper paper, List<Answer> answers) {
        if (answers == null) throw new BusinessException(400,"请提交答题内容");
        Set<Long> ids = new HashSet<>();
        paper.questions().forEach(item -> ids.add(item.id()));
        Map<Long,Answer> result = new LinkedHashMap<>();
        for (Answer entry : answers) {
            if (entry == null || !ids.contains(entry.questionId()) || result.put(entry.questionId(),entry) != null)
                throw new BusinessException(400,"答卷含重复题目或非本试卷题目");
            if (entry.answer() != null && entry.answer().length() > 30000)
                throw new BusinessException(400,"单题答案过长");
        }
        return result;
    }

    static void submit(ExamAttempt attempt, Paper paper, List<Answer> answers, LocalDateTime submittedAt) {
        var actual = checked(paper, answers);
        List<Result> rows = new ArrayList<>();
        for (Item question : paper.questions()) {
            Answer saved = actual.get(question.id());
            String answer = saved == null || saved.answer() == null ? "" : saved.answer();
            boolean auto = question.objective();
            Boolean correct = auto ? correct(question.questionType(), question.answerJson(), answer) : null;
            BigDecimal score = !auto ? null : correct ? question.questionScore() : BigDecimal.ZERO;
            rows.add(new Result(question.id(),question.questionType(),answer,question.questionScore(),auto,
                    correct,score,null,auto ? "GRADED" : "PENDING",paper.revision(),
                    question.knowledgeNodeIds(),question.knowledgeNodeNames()));
        }
        attempt.setSubmittedAt(submittedAt);
        record(attempt, paper, rows, rows.stream().allMatch(Result::objective));
    }

    static void grade(ExamAttempt attempt, Paper paper, Grade grade) {
        if (grade.answers() == null) throw new BusinessException(400, "请提交逐题评分");
        if (grade.revision() != null && grade.revision() != attempt.getSaveRevision())
            throw new BusinessException(409, "答卷已更新，请重新打开阅卷页");
        Map<Long,Mark> byId = new HashMap<>();
        for (Mark mark : grade.answers())
            if (mark == null || mark.questionId() == null || byId.put(mark.questionId(),mark) != null)
                throw new BusinessException(400,"评分包含无效或重复题目");
        List<Result> existing = decode(attempt.getAnswerJson(), new TypeReference<>() {});
        Map<Long,Result> previous = new HashMap<>();
        for (Result row : existing) previous.put(row.questionId(), row);
        List<Result> rows = new ArrayList<>();
        boolean complete = true;
        for (Item q : paper.questions()) {
            Result row = previous.get(q.id());
            if (row == null) throw new BusinessException(409, "答题明细不完整，请核对历史答卷");
            Mark mark = byId.remove(q.id());
            if (q.objective()) {
                if (mark != null && mark.score() != null && (row.score() == null || mark.score().compareTo(row.score()) != 0))
                    throw new BusinessException(400,"客观题得分由系统计算");
                rows.add(row);
            } else {
                BigDecimal score = mark == null ? row.score() : mark.score();
                String comment = mark == null ? row.comment() : mark.comment();
                if (score != null && (score.signum() < 0 || score.compareTo(q.questionScore()) > 0 || score.stripTrailingZeros().scale() > 2))
                    throw new BusinessException(400,"第 " + q.sortOrder() + " 题评分需在 0 至 " + q.questionScore() + " 之间，最多两位小数");
                if (score == null) complete = false;
                rows.add(new Result(q.id(),q.questionType(),row.answer(),q.questionScore(),false,null,
                        score,comment,score == null ? "PENDING" : "GRADED",paper.revision(),
                        q.knowledgeNodeIds(),q.knowledgeNodeNames()));
            }
        }
        if (!byId.isEmpty()) throw new BusinessException(400, "评分包含非本试卷题目");
        if (Boolean.TRUE.equals(grade.finish()) && !complete) throw new BusinessException(400, "仍有主观题未评分");
        record(attempt, paper, rows, complete && !Boolean.FALSE.equals(grade.finish()));
    }

    static void record(ExamAttempt attempt, Paper paper, List<Result> rows, boolean completed) {
        BigDecimal objective = BigDecimal.ZERO, subjective = BigDecimal.ZERO;
        for (Result row : rows) {
            if (row.score() == null) {
                if (row.objective() || completed) throw new BusinessException(409,"逐题得分不完整，请核对");
                continue;
            }
            if (row.score().signum() < 0 || row.score().compareTo(row.maxScore()) > 0)
                throw new BusinessException(400, "逐题评分超出允许范围");
            if (row.objective()) objective = objective.add(row.score());
            else subjective = subjective.add(row.score());
        }
        BigDecimal total = objective.add(subjective);
        if (total.compareTo(paper.totalScore()) > 0) throw new BusinessException(400,"总分超过满分");
        attempt.setAnswerJson(encode(rows));
        attempt.setObjectiveScore(objective);
        attempt.setSubjectiveScore(completed ? subjective : null);
        attempt.setTotalScore(completed ? total : null);
        attempt.setStatus(completed ? "GRADED" : "SUBMITTED");
        attempt.advanceRevision();
    }
}
