package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.service.KnowledgeMasteryService.WeakPoint;
import java.util.*;
import java.util.regex.Pattern;

/** Only the server can supply evidence for a class. Teacher text is a selection preference. */
record AiPaperFocus(Mode mode, String text, List<WeakPoint> weakPoints) {
    enum Mode { BALANCED, CLASS_WEAKNESS, TEACHER_FOCUS }

    static AiPaperFocus resolve(Map<String,Object> request, Long classId, List<Long> scope,
                                KnowledgeMasteryService mastery) {
        Object rawText = request.get("focusText");
        if (rawText != null && !(rawText instanceof String)) throw invalid("请用文字描述组卷重点。");
        String text = rawText == null ? "" : ((String) rawText).strip();
        if (text.length() > 300) throw invalid("组卷重点不能超过 300 个字符。");
        Mode mode;
        try {
            mode = Mode.valueOf(String.valueOf(request.getOrDefault("focusMode",
                    text.isEmpty() ? "BALANCED" : "TEACHER_FOCUS")));
        } catch (IllegalArgumentException ex) {
            throw invalid("组卷方向无效。");
        }
        if (mode == Mode.BALANCED) return new AiPaperFocus(mode,"",List.of());
        if (mode == Mode.TEACHER_FOCUS) {
            if (text.isEmpty()) throw invalid("请输入希望重点考查的知识点或内容。");
            return new AiPaperFocus(mode,text,List.of());
        }
        if (classId == null) throw invalid("请选择要分析的教学班。");
        var analysis = mastery.paperWeaknesses(classId);
        if (analysis.assessedCount() == 0) throw invalid("该班暂无有效的已发布考试成绩，请改用教师定向或均衡组卷。");
        if (analysis.weakPoints().isEmpty()) throw invalid("该班暂无明显薄弱点，请改用教师定向或均衡组卷。");
        var points = analysis.weakPoints().stream()
                .filter(p -> scope.isEmpty() || scope.contains(p.nodeId())).toList();
        if (points.isEmpty()) throw invalid("所选知识点范围未包含班级薄弱点，请调整范围。");
        return new AiPaperFocus(mode,text,points);
    }

    static List<String> names(Question q) {
        List<String> names = new ArrayList<>();
        for (Long id : q.getValidKnowledgeNodeIds()) {
            int index = q.getKnowledgeNodeIds().indexOf(id);
            if (index >= 0 && index < q.getKnowledgeNodeNames().size()) names.add(q.getKnowledgeNodeNames().get(index));
        }
        return names;
    }

    // Retrieve explicit concepts before the model's candidate limit. Keep the original
    // text for semantic selection, especially when a teacher uses a paraphrase.
    private static final Pattern WORD = Pattern.compile("[a-z_][a-z_0-9]*|[\\p{IsHan}]{2,}");
    private static final Set<String> GENERIC = Set.of("python","基础","基本","类型","结构","操作","应用","知识","使用","练习","问题",
            "判断","代码","输出","结果","分析","阅读","题目","以下","下列","重点","考查","考察","侧重","选择","正确","错误");

    private Set<String> terms() {
        Set<String> result = new LinkedHashSet<>();
        for (String phrase : text.toLowerCase(Locale.ROOT).split("[，,。；;、\\n]")) {
            if (phrase.matches(".*(不要|不考|排除|避免|减少|少考|不涉及).*")) continue;
            var matcher = WORD.matcher(phrase);
            while (matcher.find()) {
                String word = matcher.group();
                if (word.charAt(0) <= 'z') {
                    if (word.length() >= 2) result.add(word);
                }
                else for (int size = 2; size <= Math.min(6, word.length()); size++)
                    for (int i = 0; i <= word.length() - size; i++) result.add(word.substring(i,i + size));
            }
        }
        result.removeAll(GENERIC);
        return result;
    }

    List<Long> priorities(List<Question> pool) {
        if (mode == Mode.BALANCED) return List.of();
        Map<Long,Integer> rank = new HashMap<>();
        for (int i = 0; i < weakPoints.size(); i++) rank.put(weakPoints.get(i).nodeId(),i);
        var terms = terms();
        Map<Long,Integer> scores = new HashMap<>();
        Map<Long,Integer> stemMatches = new HashMap<>();
        for (Question q : pool) {
            int order = q.getValidKnowledgeNodeIds().stream().mapToInt(id -> rank.getOrDefault(id, Integer.MAX_VALUE))
                    .min().orElse(Integer.MAX_VALUE);
            if (mode == Mode.CLASS_WEAKNESS && order == Integer.MAX_VALUE) continue;
            int labelMatch = 0, stemMatch = 0;
            if (!terms.isEmpty()) {
                String labels = String.join(" ",names(q)).toLowerCase(Locale.ROOT);
                String stem = q.getStem().toLowerCase(Locale.ROOT);
                for (String term : terms) {
                    if (labels.contains(term)) labelMatch = Math.max(labelMatch,term.length());
                    if (stem.contains(term)) stemMatch = Math.max(stemMatch,term.length());
                }
            }
            if (mode == Mode.CLASS_WEAKNESS) scores.put(q.getId(),order * 1000 - labelMatch - stemMatch);
            else if (labelMatch > 0) scores.put(q.getId(),-labelMatch);
            else if (stemMatch > 0) stemMatches.put(q.getId(),-stemMatch);
        }
        // A passing mention in a stem must not dilute a match on a confirmed knowledge tag.
        if (scores.isEmpty()) scores.putAll(stemMatches);
        return scores.keySet().stream().sorted(Comparator.comparingInt((Long id) -> scores.get(id))
                .thenComparingLong(Long::longValue)).toList();
    }

    private static BusinessException invalid(String message) { return new BusinessException(400,message); }
}
