package com.smartcourse.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.Question;
import java.math.BigDecimal;
import java.util.*;

/** Field checks used for manual input, copies, spreadsheets, seeding and paper selection. */
public final class QuestionRules {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> TYPES = Set.of("SINGLE","MULTIPLE","JUDGE","FILL","SHORT","CODING");
    private QuestionRules() {}

    public static boolean usable(Question q) {
        if (q == null || Boolean.TRUE.equals(q.getDeleted()) || !"PUBLISHED".equals(q.getStatus())) return false;
        try {
            validate(q);
            return true;
        } catch (BusinessException invalid) {
            return false;
        }
    }

    public static boolean readable(Question q, Long teacher, Long course, Set<Long> classes) {
        if (q.getBankCode() != null) return course.equals(q.getCourseId()) && q.getClassId() == null;
        return TeachingScope.ownsCourseItem(teacher,course,classes,q.getCreatedBy(),q.getCourseId(),q.getClassId());
    }

    public static String json(Object value) {
        try { return JSON.writeValueAsString(value); }
        catch (java.io.IOException e) { throw error("题目字段无法序列化"); }
    }

    public static String answer(Question q) {
        var value = parse(q.getAnswerJson(), "答案");
        if (value.isArray() && "FILL".equals(q.getQuestionType())) return value.toString();
        if (value.isArray() && "MULTIPLE".equals(q.getQuestionType())) {
            var letters = new StringBuilder();
            value.forEach(v -> letters.append(v.asText()));
            return letters.toString();
        }
        if (!value.isValueNode() || value.isNull()) throw error("答案格式无效");
        return value.asText();
    }

    private static JsonNode parse(String raw, String field) {
        if (raw == null || raw.isBlank()) throw error(field + "不能为空");
        try { return JSON.readTree(raw); }
        catch (java.io.IOException e) { throw error(field + "格式不正确"); }
    }

    static List<String> options(Question q) {
        if (q.getOptionsJson() == null) return List.of();
        JsonNode arr = parse(q.getOptionsJson(),"选项");
        if (arr.isNull()) return List.of();
        if (!arr.isArray()) throw error("选项应为数组");
        List<String> result = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (JsonNode v : arr) {
            if (!v.isTextual()) throw error("选项必须是文字");
            String raw = v.asText();
            char label = (char)('A'+result.size());
            String text = raw.strip().replaceFirst("^"+label+"[.．、]\\s*","").strip();
            if (text.isEmpty()) throw error("选项"+label+"不能为空");
            if (!unique.add(text)) throw error("选项内容不能重复");
            result.add(raw);
        }
        return result;
    }

    public static String judge(String value) {
        return switch (value.strip().toLowerCase(Locale.ROOT)) {
            case "true","对","正确","是","1" -> "对";
            case "false","错","错误","否","0" -> "错";
            default -> throw error("判断题答案应为对或错");
        };
    }

    public static void prepare(Question q) {
        if ("JUDGE".equals(q.getQuestionType())) q.setAnswerJson(json(judge(answer(q))));
        if ("SINGLE".equals(q.getQuestionType()) || "MULTIPLE".equals(q.getQuestionType())) {
            q.setAnswerJson(json(answer(q).replaceAll("[,，\\s]+","").toUpperCase(Locale.ROOT)));
        }
        validate(q);
    }

    public static void validate(Question q) {
        String type = q.getQuestionType();
        if (type == null || !TYPES.contains(type)) throw error("题型无效");
        String stem = q.getStem();
        if (stem == null || stem.replaceAll("(?i)</?(?:p|div|br|span|pre|code)\\b[^>]*>|&nbsp;","").isBlank())
            throw error("题干不能为空");
        checkSize(stem, "题干");
        checkSize(q.getAnalysis(),"解析");
        if (q.getDifficulty() == null || !Set.of("EASY","MEDIUM","HARD").contains(q.getDifficulty()))
            throw error("难度应为 EASY、MEDIUM 或 HARD");
        BigDecimal score = q.getScore();
        if (score == null || score.signum() <= 0 || score.compareTo(new BigDecimal("9999.99")) > 0
                || score.stripTrailingZeros().scale()>2) throw error("建议分值须为正数，最多两位小数且不超过 9999.99");
        String answer = answer(q);
        if (answer.isBlank()) throw error("答案不能为空");
        checkSize(answer, "答案");
        switch (type) {
            case "SINGLE","MULTIPLE" -> {
                var choices = options(q);
                if (choices.size()<2 || choices.size()>6) throw error("选择题须有 2 至 6 个有效选项");
                if (type.equals("SINGLE") && answer.length()!=1) throw error("单选题必须只有一个正确答案");
                if (type.equals("MULTIPLE") && answer.length()<2) throw error("多选题至少有两个正确答案");
                if (answer.chars().distinct().count()!=answer.length()) throw error("正确答案不能重复");
                if (answer.chars().anyMatch(v -> v<'A' || v>='A'+choices.size())) throw error("正确答案没有对应的选项");
            }
            case "JUDGE" -> judge(answer);
            case "FILL" -> {
                if (answer.stripLeading().startsWith("[[")) {
                    JsonNode blanks = parse(answer,"填空答案");
                    for (var blank : blanks) {
                        if (!blank.isArray() || blank.isEmpty()) throw error("每个空须指定至少一个答案");
                        for (var v : blank) if (!v.isTextual() || v.asText().isBlank())
                            throw error("填空题等价答案不能留空");
                    }
                }
            }
            case "SHORT" -> {
                if (q.getAnalysis()==null || q.getAnalysis().isBlank()) throw error("简答题须提供解析或评分要点");
            }
            case "CODING" -> {
                if (q.getCodingLanguage()!=null && q.getCodingLanguage().length()>32) throw error("编程语言字段过长");
                if (q.getJudgeConfigJson()!=null && !q.getJudgeConfigJson().isBlank())
                    parse(q.getJudgeConfigJson(),"测试用例");
            }
        }
    }

    private static void checkSize(String value,String field) {
        if (value!=null && (value.length()>32767 || value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>65535))
            throw error(field+"内容过长");
    }

    private static BusinessException error(String message) { return new BusinessException(400, message); }
}
