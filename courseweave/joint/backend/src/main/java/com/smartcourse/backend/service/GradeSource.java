package com.smartcourse.backend.service;

import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.LearningTask;
import java.util.*;
import java.util.stream.Collectors;

/** One authoritative row per student and task. Never infer publication from a marked attempt. */
public final class GradeSource {
    private GradeSource() {}
    public static boolean published(LearningTask t) {
        return t != null && !Boolean.TRUE.equals(t.getDeleted()) && "GRADED".equals(t.getStatus());
    }

    public record Key(Long taskId, Long studentId) {}

    public static List<GradeItem> official(List<GradeItem> items, List<LearningTask> tasks, Long classId) {
        Set<Long> released = tasks.stream().filter(GradeSource::published)
                .filter(t -> classId.equals(t.getClassId())).map(LearningTask::getId).collect(Collectors.toSet());
        Map<Key,GradeItem> rows = new LinkedHashMap<>();
        var order = Comparator.comparing(GradeItem::getGradedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(GradeItem::getId, Comparator.nullsFirst(Comparator.naturalOrder()));
        for (GradeItem g : items) {
            if (!classId.equals(g.getClassId()) || g.getStudentId()==null || !released.contains(g.getTaskId())) continue;
            rows.merge(new Key(g.getTaskId(),g.getStudentId()),g,(a,b)->order.compare(a,b)>=0 ? a:b);
        }
        return List.copyOf(rows.values());
    }

    public static boolean valid(GradeItem g) {
        return g != null && g.getTotalScore()!=null && g.getTotalScore().signum()>0 && g.getScore()!=null
                && g.getScore().signum()>=0 && g.getScore().compareTo(g.getTotalScore())<=0
                && !"EXEMPT".equals(g.getOutcome());
    }

    public static String component(LearningTask task) {
        if (task.getScoreComponent()!=null) return task.getScoreComponent().strip();
        return switch (Objects.toString(task.getTaskType(),"")) {
            case "EXAM" -> "考试";
            case "QUIZ" -> "测验";
            case "HOMEWORK" -> "作业";
            case "VIDEO" -> "视频学习";
            default -> "平时成绩";
        };
    }
}
