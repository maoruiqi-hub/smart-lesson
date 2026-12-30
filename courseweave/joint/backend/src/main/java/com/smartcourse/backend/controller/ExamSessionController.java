package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.service.ExamPublicationService;
import com.smartcourse.backend.service.ExamSessionService;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ExamSessionController {
    private final ExamPublicationService publish;
    private final ExamSessionService session;

    public ExamSessionController(ExamPublicationService publish, ExamSessionService session) {
        this.publish = publish;
        this.session = session;
    }

    @PostMapping("/papers/{paperId}/publish")
    public ApiResponse<List<Long>> publish(@PathVariable Long paperId,@RequestBody ExamPublicationService.Publish data) {
        return ApiResponse.success(publish.publish(paperId,data));
    }

    @GetMapping("/papers/{paperId}/publications")
    public ApiResponse<List<ExamPublicationService.History>> history(@PathVariable Long paperId) {
        return ApiResponse.success(publish.history(paperId));
    }

    @PostMapping("/student/exams/{taskId}/start")
    public ApiResponse<ExamSessionService.Session> start(@PathVariable Long taskId) {
        return ApiResponse.success(session.start(taskId));
    }

    @PutMapping("/student/exams/{taskId}/answers")
    public ApiResponse<ExamSessionService.Session> save(@PathVariable Long taskId, @RequestBody ExamSessionService.Save input) {
        return ApiResponse.success(session.save(taskId,input,false));
    }

    @PostMapping("/student/exams/{taskId}/submit")
    public ApiResponse<ExamSessionService.Session> submit(@PathVariable Long taskId, @RequestBody ExamSessionService.Save input) {
        return ApiResponse.success(session.save(taskId,input,true));
    }
}
