package com.neu.CoursePlatform.student.guide.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.agentic.AgenticClient;
import com.neu.CoursePlatform.agentic.AgenticRequest;
import com.neu.CoursePlatform.agentic.AgenticResponse;
import com.neu.CoursePlatform.student.guide.GuideModels;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 学生向导模型调用：只发匿名结构化输入，响应必须通过结构/长度/ID 白名单/先验校验；
 * 任何非法输出或 mock 返回都归为失败，由上层保留规则结果。
 */
@Component
public class GuideModelClient {

    public static final String CAPABILITY = "student-guide";

    private final AgenticClient agenticClient;
    private final ObjectMapper objectMapper;

    public GuideModelClient(AgenticClient agenticClient, ObjectMapper objectMapper) {
        this.agenticClient = agenticClient;
        this.objectMapper = objectMapper;
    }

    public GuideModels.ModelOutcome analyze(List<GuideModels.FocusRecommendation> candidateFocuses,
                                            Map<String, Object> sanitizedInput) {
        if (candidateFocuses == null || candidateFocuses.isEmpty()) {
            return GuideModels.ModelOutcome.failure("no_candidate");
        }
        if (agenticClient == null || agenticClient.isMockMode() || !agenticClient.isConfiguredForRealAi()) {
            return GuideModels.ModelOutcome.failure("unavailable");
        }
        Map<String, GuideModels.FocusRecommendation> byKp = new LinkedHashMap<>();
        for (GuideModels.FocusRecommendation f : candidateFocuses) {
            if (f != null && f.kpId() != null) {
                byKp.putIfAbsent(f.kpId(), f);
            }
        }
        try {
            AgenticRequest req = new AgenticRequest();
            Object courseCode = sanitizedInput.get("courseCode");
            if (courseCode != null) {
                req.setCourseCode(String.valueOf(courseCode));
            }
            req.setContent("请根据 input 输出严格 JSON：{\"kpId\":\"...\",\"hypothesis\":\"...\",\"evidenceIds\":[\"...\"],\"actionIds\":[\"...\"],\"reason\":\"...\",\"check\":\"...\"}");
            Map<String, Object> context = new LinkedHashMap<>();
            context.put("input", sanitizedInput);
            // 本机离线助教可读教材标题以编写自测题。远端请求仍只含匿名 ID 和统计量。
            if (agenticClient.isLocalStudentMode()) {
                var topic = byKp.get(String.valueOf(sanitizedInput.get("targetKpId")));
                if (topic != null) context.put("localTopic", topic.kpName());
            }
            req.setContext(context);
            AgenticResponse resp = agenticClient.invoke(CAPABILITY, req);
            if (resp == null || !resp.isSuccess() || resp.getData() == null || resp.getData().isEmpty()) {
                return GuideModels.ModelOutcome.failure("unavailable");
            }
            Map<String, Object> data = resp.getData();
            if (Boolean.TRUE.equals(data.get("mock"))) {
                return GuideModels.ModelOutcome.failure("mock");
            }
            JsonNode node = toJsonNode(data);
            if (node == null || !node.isObject()) {
                return GuideModels.ModelOutcome.failure("invalid_json");
            }
            return validate(node, byKp);
        } catch (IllegalArgumentException e) {
            return GuideModels.ModelOutcome.failure("invalid_json");
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return GuideModels.ModelOutcome.failure("invalid_json");
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
            if (msg.contains("timeout") || msg.contains("timed out")) {
                return GuideModels.ModelOutcome.failure("timeout");
            }
            return GuideModels.ModelOutcome.failure("other");
        }
    }

    private JsonNode toJsonNode(Map<String, Object> data) throws Exception {
        Object result = data.get("result");
        if (result instanceof String text) {
            String cleaned = text.trim();
            if (cleaned.startsWith("```")) {
                cleaned = cleaned.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "").trim();
            }
            JsonNode parsed = objectMapper.readTree(cleaned);
            if (parsed == null || !parsed.isObject()) {
                throw new IllegalArgumentException("response is not JSON object");
            }
            return parsed;
        }
        return objectMapper.valueToTree(data);
    }

    private GuideModels.ModelOutcome validate(JsonNode node,
                                              Map<String, GuideModels.FocusRecommendation> byKp) {
        if (!node.hasNonNull("kpId") || !node.get("kpId").isTextual()) {
            return GuideModels.ModelOutcome.failure("invalid_structure");
        }
        String kpId = node.get("kpId").asText();
        GuideModels.FocusRecommendation base = byKp.get(kpId);
        if (base == null) {
            return GuideModels.ModelOutcome.failure("hallucinated_id");
        }
        String hypothesis = text(node, "hypothesis", 200);
        String reason = text(node, "reason", 240);
        String check = text(node, "check", 200);
        if (hypothesis == null || reason == null || check == null) {
            return GuideModels.ModelOutcome.failure("invalid_structure");
        }
        if (containsFactualClaim(reason)) {
            // 模型补充理由不得包含分数、百分比或视频时长等客观声明，否则“已校验”文案不成立
            return GuideModels.ModelOutcome.failure("invalid_reason");
        }
        List<String> evidenceIds = stringList(node.get("evidenceIds"), 3);
        Set<String> allowedEvidence = new HashSet<>();
        if (base.evidenceIds() != null) {
            allowedEvidence.addAll(base.evidenceIds());
        }
        if (evidenceIds == null || evidenceIds.isEmpty() || !allowedEvidence.containsAll(evidenceIds)) {
            return GuideModels.ModelOutcome.failure("hallucinated_id");
        }
        List<String> finalEvidence = List.copyOf(new LinkedHashSet<>(evidenceIds));
        List<String> actionIds = stringList(node.get("actionIds"), 3);
        if (actionIds == null || actionIds.isEmpty()) {
            return GuideModels.ModelOutcome.failure("invalid_structure");
        }
        Map<String, GuideModels.ActionStep> stepById = new LinkedHashMap<>();
        if (base.steps() != null) {
            for (GuideModels.ActionStep s : base.steps()) {
                if (s != null && s.stepId() != null) {
                    stepById.put(s.stepId(), s);
                }
            }
        }
        boolean hasAlt = base.alternative() != null;
        boolean altSelected = false;
        List<GuideModels.ActionStep> ordered = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String aid : actionIds) {
            if ("alt".equals(aid)) {
                if (!hasAlt) {
                    return GuideModels.ModelOutcome.failure("invalid_action");
                }
                altSelected = true;
                continue;
            }
            GuideModels.ActionStep step = stepById.get(aid);
            if (step == null || !kpId.equals(step.kpId())) {
                return GuideModels.ModelOutcome.failure("invalid_action");
            }
            if (seen.add(aid)) {
                ordered.add(step);
            }
        }
        if (ordered.isEmpty()) {
            if (altSelected && base.steps() != null && !base.steps().isEmpty()) {
                ordered.addAll(base.steps());
            } else {
                return GuideModels.ModelOutcome.failure("invalid_action");
            }
        }
        // 服务器回填名称/分数/时间等事实字段；模型只决定候选、行动顺序与假设/检查文案。
        GuideModels.FocusRecommendation finalFocus = new GuideModels.FocusRecommendation(
                base.recId(), base.kpId(), base.kpName(), "llm", base.priority(),
                mergeReason(base.reason(), reason), finalEvidence, List.copyOf(ordered), base.alternative(),
                check == null || check.isBlank() ? base.check() : check,
                "succeeded", hypothesis, null);
        return new GuideModels.ModelOutcome(true, finalFocus, hypothesis, null);
    }

    private static final java.util.regex.Pattern FACTUAL_CLAIM = java.util.regex.Pattern.compile(
            "[0-9０-９%％]|[零一二两三四五六七八九十百千]+\\s*(?:分钟|秒钟|秒)");

    static boolean containsFactualClaim(String text) {
        return text != null && FACTUAL_CLAIM.matcher(text).find();
    }

    static String mergeReason(String baseReason, String modelReason) {
        String base = baseReason == null ? "" : baseReason.trim();
        String extra = modelReason == null ? "" : modelReason.trim();
        if (base.isEmpty()) return trimTo(extra, 240);
        if (extra.isEmpty() || base.contains(extra)) return trimTo(base, 240);
        String sep = endsWithSentencePunctuation(base) ? "" : "。";
        return trimTo(base + sep + extra, 240);
    }

    private static boolean endsWithSentencePunctuation(String text) {
        if (text.isEmpty()) return false;
        char last = text.charAt(text.length() - 1);
        return last == '。' || last == '！' || last == '？'
                || last == '.' || last == '!' || last == '?';
    }

    private static String trimTo(String text, int maxLen) {
        return text.length() > maxLen ? text.substring(0, maxLen) : text;
    }

    private String text(JsonNode node, String field, int maxLen) {
        if (!node.hasNonNull(field) || !node.get(field).isTextual()) {
            return null;
        }
        String value = node.get(field).asText().trim();
        if (value.isEmpty() || value.length() > maxLen) {
            return null;
        }
        return value;
    }

    private List<String> stringList(JsonNode node, int maxSize) {
        if (node == null || !node.isArray() || node.size() > maxSize || node.isEmpty()) {
            return null;
        }
        List<String> out = new ArrayList<>();
        for (JsonNode item : node) {
            if (item == null || !item.isTextual() || item.asText().isBlank()) {
                return null;
            }
            out.add(item.asText());
        }
        return out;
    }
}
