package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.service.KnowledgeMasteryService;
import com.smartcourse.backend.service.KnowledgeMasteryService.*;
import com.smartcourse.backend.service.MasteryWorkbook;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/mastery")
public class MasteryController {
    private final KnowledgeMasteryService mastery;

    public MasteryController(KnowledgeMasteryService mastery) { this.mastery = mastery; }

    @GetMapping
    public ApiResponse<Dashboard> overview(@RequestParam Long classId, @RequestParam(required=false) Long studentId,
                                            @RequestParam(required=false) Long taskId) {
        return ApiResponse.success(mastery.dashboard(new Scope(classId,studentId,taskId)));
    }

    @GetMapping("/heatmap")
    public ApiResponse<Matrix> heatmap(@RequestParam Long classId, @RequestParam(required=false) Long taskId,
            @RequestParam(required=false) Long chapterId, @RequestParam(required=false) String keyword,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="15") int pageSize) {
        return ApiResponse.success(mastery.matrix(new Scope(classId,null,taskId),chapterId,keyword,page,pageSize));
    }

    @GetMapping("/nodes/{nodeId}")
    public ApiResponse<Detail> detail(@PathVariable Long nodeId, @RequestParam Long classId,
            @RequestParam(required=false) Long studentId, @RequestParam(required=false) Long taskId) {
        return ApiResponse.success(mastery.detail(new Scope(classId,studentId,taskId),nodeId));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam Long classId, @RequestParam(required=false) Long studentId,
            @RequestParam(required=false) Long taskId, @RequestParam(required=false) Long chapterId,
            @RequestParam(required=false) String keyword, @RequestParam(required=false) List<Long> nodeIds,
            @RequestParam(defaultValue="nodes") String type) {
        boolean chapters = switch (type) {
            case "nodes" -> false;
            case "chapters" -> true;
            default -> throw new BusinessException(400,"请选择知识点或章节导出");
        };
        var data = mastery.export(new Scope(classId,studentId,taskId),chapterId,keyword,chapters);
        if (nodeIds != null && !nodeIds.isEmpty()) {
            var allowed = data.metrics().stream().collect(java.util.stream.Collectors.toMap(Metric::id,m -> m));
            if (chapters || !allowed.keySet().containsAll(nodeIds))
                throw new BusinessException(400,"请选择当前范围的知识点");
            data = new Export(data.className(), nodeIds.stream().distinct().map(allowed::get).toList(), data.rows());
        }
        String file = (data.className()+"-"+classId).replaceAll("[^\\p{L}\\p{N} _-]","_")
                + (taskId == null ? "" : "-考试"+taskId) + (chapters ? "-章节掌握度" : "-知识点掌握度") + ".xlsx";
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment()
                        .filename(file,StandardCharsets.UTF_8).build().toString())
                .body(MasteryWorkbook.write(data,chapters));
    }
}
