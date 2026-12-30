package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.service.*;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Read-only projections for authorized course integrations, excluding names, answers and file URLs. */
@RestController
@RequestMapping("/api/teacher/insights/classes/{classId}")
@Transactional(readOnly = true)
public class InsightsController {
    private final ClassAccess access;
    private final GradebookService books;
    private final KnowledgeMasteryService mastery;
    private final VideoInsights videos;
    private final VideoCorrelation correlations;

    public InsightsController(ClassAccess access, GradebookService books, KnowledgeMasteryService mastery,
                              VideoInsights videos, VideoCorrelation correlations) {
        this.access = access;
        this.books = books;
        this.mastery = mastery;
        this.videos = videos;
        this.correlations = correlations;
    }

    public record Knowledge(long knowledgeNodeId, String name, long chapterId, String chapter,
                            MasteryMath.Statistics stats) {}
    public record Overview(long classId, String className, long courseId, String semester,
                           GradeMath.Stats grades, List<GradebookService.Trend> trend,
                           List<Knowledge> knowledge, List<KnowledgeMasteryService.Metric> chapters,
                           int omitted, int unlinked) {}
    public record Mark(long taskId, String taskType, BigDecimal score, BigDecimal totalScore, BigDecimal percent,
                       String status, LocalDateTime publishedAt, LocalDateTime correctedAt) {}
    public record Individual(long classId, long studentId, BigDecimal stageScore, BigDecimal finalScore,
                             List<Mark> published, Map<Long,MasteryMath.Cell> knowledge) {}
    public record Video(String asset, String title, int threshold, VideoMath.Summary stats) {}
    public record Association(long examId, String metric, int total, int valid, Map<String,Integer> excluded,
                              VideoCorrelation.Stats stats, List<VideoCorrelation.Group> groups) {}

    @Operation(summary = "子项目二 · 教学班成绩概览、章节与知识点表现")
    @GetMapping
    public ApiResponse<Overview> overview(@PathVariable Long classId) {
        access.manage(classId);
        var book = books.read(classId, GradebookService.Filter.all());
        var graph = mastery.dashboard(new KnowledgeMasteryService.Scope(classId, null, null));
        var nodes = graph.nodes().stream().map(n ->
                new Knowledge(n.id(), n.name(), n.chapterId(), n.chapter(), n.stats())).toList();
        return ApiResponse.success(new Overview(classId, book.className(), graph.courseId(), book.semester(),
                book.stats(), book.trend().stream().filter(t -> book.tasks().stream()
                    .anyMatch(a -> a.published() && a.taskId().equals(t.taskId()))).toList(),
                nodes, graph.chapters(), graph.omitted(), graph.unlinked()));
    }

    @Operation(summary = "子项目二 · 在班学生已发布成绩和知识点证据汇总")
    @GetMapping("/students/{studentId}")
    public ApiResponse<Individual> student(@PathVariable Long classId, @PathVariable Long studentId) {
        access.manage(classId);
        access.studentIn(classId, studentId);
        var filter = new GradebookService.Filter(null,null,null,null,null,null,studentId,1,1,null);
        var student = books.read(classId, filter).students().stream()
                .filter(r -> studentId.equals(r.studentId())).findFirst().orElseThrow(ClassAccess::denied);
        var marks = student.records().stream().filter(GradebookService.Entry::published)
                .map(e -> new Mark(e.taskId(), e.taskType(), e.score(), e.totalScore(), e.percent(),
                        e.status(), e.publishedAt(), e.correctedAt())).toList();
        var matrix = mastery.matrix(new KnowledgeMasteryService.Scope(classId, studentId, null), null, null, 1, 1);
        var cells = matrix.rows().stream().filter(r -> studentId.equals(r.student().id()))
                .map(KnowledgeMasteryService.Row::cells).findFirst().orElse(Map.of());
        return ApiResponse.success(new Individual(classId, studentId, student.stageScore(),
                student.finalScore(), marks, cells));
    }

    @Operation(summary = "子项目二 · 视频覆盖与完成人数")
    @GetMapping("/videos")
    public ApiResponse<List<Video>> videos(@PathVariable Long classId) {
        access.manage(classId);
        var overview = videos.overview(new VideoInsights.Scope(classId,null,null,null,null,null,null,null));
        return ApiResponse.success(overview.videos().stream()
                .map(v -> new Video(v.asset().key(), v.asset().title(), v.threshold(), v.stats())).toList());
    }

    @Operation(summary = "子项目二 · 考前学习行为与考试成绩的统计关联")
    @GetMapping("/association")
    public ApiResponse<Association> association(@PathVariable Long classId, @RequestParam Long examId,
                                                @RequestParam(defaultValue="coverage") String metric) {
        access.manage(classId);
        var result = correlations.analyze(new VideoInsights.Scope(classId,null,null,null,null,null,null,null),
                examId, metric);
        return ApiResponse.success(new Association(examId, result.metric(), result.total(), result.points().size(),
                result.excluded(), result.stats(), result.groups()));
    }
}
