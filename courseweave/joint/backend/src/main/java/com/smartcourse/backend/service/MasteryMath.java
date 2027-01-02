package com.smartcourse.backend.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

/** One bucket represents exactly one chapter, one knowledge node, or one exam question. */
public final class MasteryMath {
    private MasteryMath() {}

    private static final MathContext MC = MathContext.DECIMAL128;
    static BigDecimal percent(BigDecimal score, BigDecimal possible) {
        return possible.signum() <= 0 ? null : score.movePointRight(2).divide(possible, MC);
    }

    static BigDecimal output(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
    }

    static String level(BigDecimal value) {
        if (value == null) return "NONE";
        if (value.compareTo(BigDecimal.valueOf(90)) >= 0) return "FLUENT";
        if (value.compareTo(BigDecimal.valueOf(80)) >= 0) return "GOOD";
        if (value.compareTo(BigDecimal.valueOf(60)) >= 0) return "BASIC";
        return "WEAK";
    }

    static boolean meetsWeakThreshold(String level, int weakCount, int valid) {
        return valid > 0 && ("WEAK".equals(level) || weakCount * 2 >= valid);
    }

    record Key(long taskId, long questionId) {}
    // Both administrations contribute points. A repeated item is still one question for inference.
    private static boolean singleItem(Set<Key> keys){
        return keys.stream().map(Key::questionId).distinct().limit(2).count()<2;
    }
    record Observation(long studentId, Key key, BigDecimal score, BigDecimal full, LocalDateTime assessedAt) {}
    public record Cell(BigDecimal score, BigDecimal full, BigDecimal mastery, String level, int questionCount,
                int taskCount, LocalDateTime latest, boolean small) {}

    static final class Person {
        private final Set<Key> keys = new HashSet<>();
        private final Set<Long> tasks = new HashSet<>();
        private BigDecimal score = BigDecimal.ZERO;
        private BigDecimal full = BigDecimal.ZERO;
        private LocalDateTime latest;

        void add(Observation v) {
            if (!keys.add(v.key())) return;
            tasks.add(v.key().taskId());
            score = score.add(v.score());
            full = full.add(v.full());
            if (v.assessedAt() != null && (latest == null || latest.isBefore(v.assessedAt()))) latest = v.assessedAt();
        }

        BigDecimal value() { return percent(score, full); }
        Cell cell() {
            BigDecimal value = value();
            return new Cell(score, full, output(value), level(value), keys.size(), tasks.size(), latest,
                    singleItem(keys) || tasks.size() < 2);
        }
    }

    public record Statistics(int valid, int total, int noData, int questionCount, int taskCount,
                      BigDecimal coverage, BigDecimal average, BigDecimal rate,
                      BigDecimal score, BigDecimal full, int fluent, int good, int basic, int weakCount,
                      boolean small, boolean weak, String level) {}

    static final class Bucket {
        private final Map<Long, Person> people = new HashMap<>();
        private final Set<Key> keys = new HashSet<>();
        private final Set<Long> tasks = new HashSet<>();

        void add(Observation v) {
            if (v.score() == null || v.full() == null || v.full().signum() <= 0 || v.score().signum() < 0
                    || v.score().compareTo(v.full()) > 0) return;
            keys.add(v.key());
            tasks.add(v.key().taskId());
            people.computeIfAbsent(v.studentId(), ignored -> new Person()).add(v);
        }

        Cell cell(long studentId) {
            Person p = people.get(studentId);
            return p == null ? null : p.cell();
        }

        Statistics summary(int total, boolean individual) {
            int valid = people.size();
            int fluent = 0, good = 0, basic = 0, weakCount = 0;
            BigDecimal sum = BigDecimal.ZERO, score = BigDecimal.ZERO, full = BigDecimal.ZERO;
            for (Person p : people.values()) {
                BigDecimal value = p.value();
                sum = sum.add(value);
                score = score.add(p.score);
                full = full.add(p.full);
                switch (level(value)) {
                    case "FLUENT" -> fluent++;
                    case "GOOD" -> good++;
                    case "BASIC" -> basic++;
                    case "WEAK" -> weakCount++;
                }
            }
            BigDecimal average = valid == 0 ? null : sum.divide(BigDecimal.valueOf(valid), MC);
            boolean small = valid > 0 && (singleItem(keys) || tasks.size() < 2 || (!individual && (valid < 3 || valid * 2 < total)));
            String level = level(average);
            boolean weak = !small && meetsWeakThreshold(level, weakCount, valid);
            return new Statistics(valid, total, total - valid, keys.size(), tasks.size(),
                    output(percent(BigDecimal.valueOf(valid),BigDecimal.valueOf(total))),
                    output(average), output(percent(score, full)), score, full, fluent, good, basic, weakCount,
                    small, weak, level);
        }
    }
}
