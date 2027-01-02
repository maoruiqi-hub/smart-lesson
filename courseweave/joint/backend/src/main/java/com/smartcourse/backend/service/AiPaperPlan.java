package com.smartcourse.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.service.PaperSelection.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

/** Find a feasible focused set in the full bank before limiting the AI context. */
record AiPaperPlan(AiPaperFocus focus, List<Question> candidates, List<Long> priorityQuestionIds,
                   int minPriorityCount, List<Long> suggestedQuestionIds) {
    static final int LIMIT = 100;

    static AiPaperPlan prepare(AiPaperFocus focus, List<Question> pool, JsonNode rules, List<Long> scope) {
        var counts = rules.path("questionTypeCounts");
        var ratios = rules.path("difficultyRatios");
        var priority = focus.priorities(pool);
        if (focus.mode() == AiPaperFocus.Mode.CLASS_WEAKNESS && priority.isEmpty())
            throw new BusinessException(400,"当前题型、难度与范围内没有对应班级薄弱点的可用题目，请调整条件。");

        var quotas = new LinkedHashMap<String,Quota>();
        counts.fields().forEachRemaining(e -> quotas.put(e.getKey().toUpperCase(Locale.ROOT),
                new Quota(e.getValue().asInt(),BigDecimal.ONE)));
        int total = quotas.values().stream().mapToInt(Quota::count).sum();
        var byId = pool.stream().collect(Collectors.toMap(Question::getId,q -> q));
        var ordered = new LinkedHashSet<Long>();
        List<Long> suggested = List.of();
        if (!quotas.isEmpty() && ratios.isObject()) {
            var percentages = new LinkedHashMap<String,BigDecimal>();
            ratios.fields().forEachRemaining(e -> percentages.put(e.getKey().toUpperCase(Locale.ROOT),
                    e.getValue().decimalValue().movePointRight(2)));
            suggested = suggest(pool,scope,quotas,total,percentages,priority);
            ordered.addAll(suggested);
        }
        ordered.addAll(priority);
        var seen = new HashSet<Long>();
        for (Question q : pool) if (seen.addAll(q.getValidKnowledgeNodeIds())) ordered.add(q.getId());
        for (Question q : pool) ordered.add(q.getId());

        // Older API clients can omit the ratios. Still reserve room for every requested type.
        var selected = new LinkedHashSet<Long>(suggested);
        if (suggested.isEmpty()) {
            for (var entry : quotas.entrySet()) ordered.stream()
                    .filter(id -> entry.getKey().equalsIgnoreCase(byId.get(id).getQuestionType()))
                    .limit(entry.getValue().count()).forEach(selected::add);
        }
        int cap = total == 0 ? LIMIT : Math.min(LIMIT, Math.max(total * 3, 12));
        for (Long id : ordered) {
            if (selected.size() >= cap) break;
            selected.add(id);
        }
        var available = priority.stream().filter(selected::contains).toList();
        int feasible = suggested.isEmpty() ? Math.min(1,available.size())
                : (int) suggested.stream().filter(available::contains).count();
        int minimum = Math.min(total / 2 + 1,feasible);
        if (!priority.isEmpty() && minimum == 0)
            throw new BusinessException(400,"重点题与题型、难度或知识点范围冲突，请调整组卷条件。");
        return new AiPaperPlan(focus, selected.stream().map(byId::get).toList(), available, minimum, suggested);
    }

    // Keep every row of the preview in order. Search the full authorized pool for the new
    // preference before limiting the context, without changing the original focus quota.
    AiPaperPlan forRevision(List<Question> pool, List<AiPaperGenerateService.SelectedQuestion> rows,
                            String prompt, List<String> previousPrompts) {
        var current = rows.stream().map(AiPaperGenerateService.SelectedQuestion::questionId).toList();
        var byId = pool.stream().collect(Collectors.toMap(Question::getId, q -> q));
        var preferred = new AiPaperFocus(AiPaperFocus.Mode.TEACHER_FOCUS, prompt, List.of()).priorities(pool);
        var ids = new LinkedHashSet<>(preferred);
        if (!previousPrompts.isEmpty()) {
            var prior = new AiPaperFocus(AiPaperFocus.Mode.TEACHER_FOCUS, String.join("，", previousPrompts), List.of());
            ids.addAll(prior.priorities(pool));
        }
        candidates.forEach(q -> ids.add(q.getId()));
        pool.forEach(q -> ids.add(q.getId()));
        // Reserve a compatible alternative for each type and difficulty when available.
        // The workflow accepts at most LIMIT candidates (including the current questions).
        record Slot(String type, String difficulty) {}
        var slots = current.stream().map(byId::get).map(q -> new Slot(q.getQuestionType(), q.getDifficulty()))
                .collect(Collectors.toSet());
        var selected = new LinkedHashSet<>(current);
        ids.removeAll(selected);
        for (Long id : ids) {
            Question q = byId.get(id);
            if (slots.remove(new Slot(q.getQuestionType(), q.getDifficulty()))) selected.add(id);
            if (slots.isEmpty()) break;
        }
        selected.addAll(ids);
        int cap = Math.min(LIMIT, Math.max(candidates.size(), current.size() + 12));
        var choices = selected.stream().limit(cap).map(byId::get).toList();
        var priorities = focus.priorities(choices);
        if (current.stream().filter(priorities::contains).count() < minPriorityCount)
            throw new BusinessException(409,"组卷重点或可用题目已变化，请返回设置重新生成。");
        return new AiPaperPlan(focus, choices, priorities, minPriorityCount, current);
    }

    // Bank scores are relative weights. Give the model a complete, balanced example
    // instead of asking it to add the original scores up to an unrelated target.
    List<AiPaperGenerateService.SelectedQuestion> scoredTemplate(JsonNode target) {
        if (suggestedQuestionIds.isEmpty() || !target.isNumber()) return List.of();
        int count = suggestedQuestionIds.size();
        BigDecimal total = target.decimalValue();
        if (total.compareTo(BigDecimal.valueOf(count,2)) < 0 || total.compareTo(BigDecimal.valueOf(count * 1000L)) > 0)
            throw new BusinessException(400,"每题分值须在 0.01 到 1000 分之间，请调整总分或题数。");
        int scale = total.stripTrailingZeros().scale() <= 0 && total.intValue() >= count ? 0 : 2;
        int remaining = total.movePointRight(scale).intValueExact();
        int cap = scale == 0 ? 1000 : 100000;
        Map<Long,BigDecimal> weights = new HashMap<>();
        for (Question q : candidates)
            weights.put(q.getId(), PaperSelection.validPoints(q.getScore()) ? q.getScore() : BigDecimal.ONE);
        BigDecimal weightLeft = suggestedQuestionIds.stream().map(weights::get).reduce(BigDecimal.ZERO, BigDecimal::add);
        var rows = new ArrayList<AiPaperGenerateService.SelectedQuestion>();
        for (Long id : suggestedQuestionIds) {
            var weight = weights.get(id);
            int share = weight.multiply(BigDecimal.valueOf(remaining)).divide(weightLeft,0,RoundingMode.HALF_UP).intValueExact();
            // Keep enough units for every later slot, including the per-question cap.
            int later = count - rows.size() - 1;
            int units = Math.max(Math.max(1, remaining - later * cap), Math.min(share, Math.min(cap, remaining - later)));
            rows.add(new AiPaperGenerateService.SelectedQuestion(id,BigDecimal.valueOf(units,scale)));
            remaining -= units;
            weightLeft = weightLeft.subtract(weight);
        }
        return rows;
    }

    private static List<Long> suggest(List<Question> pool, List<Long> scope, Map<String,Quota> quotas, int total,
                                      Map<String,BigDecimal> percentages, List<Long> priority) {
        var candidates = pool.stream().map(q -> new Candidate(q.getId(),q.getQuestionType(),q.getDifficulty(),
                q.getCatalogNodeId(),q.getValidKnowledgeNodeIds(),0)).toList();
        var names = new HashMap<Long,String>();
        for (Question q : pool) {
            var labels = AiPaperFocus.names(q);
            for (int i = 0; i < labels.size(); i++) names.put(q.getValidKnowledgeNodeIds().get(i), labels.get(i));
        }
        // The AI contract allows either floor or ceiling for fractional counts. Try the
        // largest remainders first, then the other legal margins if they improve coverage.
        List<Long> best = List.of();
        Set<Long> preferred = new HashSet<>(priority);
        int hits = -1;
        String error = "";
        for (var ratios : distributions(total,percentages)) {
            // Unit scores let the solver handle counts before the template is scored.
            var rules = new Rules("GENERATE",BigDecimal.valueOf(total),quotas,ratios,null,scope,scope,
                    null,null,null,null,true,false,0L,null,null);
            Result result = new PaperSelection(rules,candidates,names,priority).solve();
            if (!result.feasible()) {
                error = String.join(" ",result.messages());
                continue;
            }
            var ids = result.questions().stream().map(Row::id).toList();
            int count = (int) ids.stream().filter(preferred::contains).count();
            if (count > hits) {
                best = ids;
                hits = count;
            }
            if (hits >= Math.min(priority.size(),total / 2 + 1)) break;
        }
        if (best.isEmpty()) throw new BusinessException(400,error);
        return best;
    }

    private static List<Map<String,BigDecimal>> distributions(int total, Map<String,BigDecimal> ratios) {
        var original = PaperSelection.allocate(total,ratios);
        List<Map<String,BigDecimal>> result = new ArrayList<>();
        result.add(ratios);
        // With three levels any other admissible rounding moves exactly one question.
        for (String from : PaperSelection.LEVELS) for (String to : PaperSelection.LEVELS) {
            if (from.equals(to)) continue;
            double source = ratios.getOrDefault(from,BigDecimal.ZERO).doubleValue() * total / 100;
            double target = ratios.getOrDefault(to,BigDecimal.ZERO).doubleValue() * total / 100;
            if (original.get(from) - source <= 1e-8 || target - original.get(to) <= 1e-8) continue;
            var rounded = new LinkedHashMap<>(original);
            rounded.merge(from,-1,Integer::sum);
            rounded.merge(to,1,Integer::sum);
            var adjusted = new LinkedHashMap<String,BigDecimal>();
            BigDecimal left = BigDecimal.valueOf(100);
            for (String level : List.of("EASY","MEDIUM")) {
                var percentage = BigDecimal.valueOf(rounded.get(level) * 100L)
                        .divide(BigDecimal.valueOf(total),8,java.math.RoundingMode.DOWN);
                adjusted.put(level,percentage);
                left = left.subtract(percentage);
            }
            adjusted.put("HARD",left);
            result.add(adjusted);
        }
        return result;
    }

    void check(List<AiPaperGenerateService.SelectedQuestion> selected) {
        if (selected.stream().filter(s -> priorityQuestionIds.contains(s.questionId())).count() < minPriorityCount)
            throw new BusinessException(502,"生成的试卷未达到重点题量要求，未保存，请重新生成。");
    }
}
