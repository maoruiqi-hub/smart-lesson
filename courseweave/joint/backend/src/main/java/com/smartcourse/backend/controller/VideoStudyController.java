package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.service.*;
import com.smartcourse.backend.service.VideoInsights.*;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/video-study")
public class VideoStudyController {
    private final VideoStudyService study;
    private final VideoCatalog catalog;
    private final VideoInsights insights;
    private final VideoCorrelation correlation;
    private final ClassAccess access;
    public VideoStudyController(VideoStudyService study,VideoCatalog catalog,VideoInsights insights,VideoCorrelation correlation,ClassAccess access){
        this.study=study;this.catalog=catalog;this.insights=insights;this.correlation=correlation;this.access=access;
    }
    @PostMapping("/sessions")
    public ApiResponse<VideoStudyService.Ticket> open(@RequestParam Long classId,@RequestBody VideoStudyService.Open body){
        return ApiResponse.success(study.open(classId,body));
    }
    @PostMapping("/events")
    public ApiResponse<VideoStudyService.Receipt> report(@RequestParam Long classId,@RequestBody VideoStudyService.Report body){
        return ApiResponse.success(study.report(classId,body));
    }
    @PutMapping("/markers")
    public ApiResponse<java.util.List<VideoCatalog.Marker>> mark(@RequestParam Long classId,@RequestBody VideoCatalog.MarkRequest body){
        return ApiResponse.success(catalog.mark(classId,body));
    }
    @GetMapping
    public ApiResponse<Overview> overview(@RequestParam Long classId,@ParameterObject @ModelAttribute Scope scope){
        return ApiResponse.success(insights.overview(scope));
    }
    @GetMapping("/detail")
    public ApiResponse<Detail> detail(@RequestParam Long classId,@ParameterObject @ModelAttribute Scope scope,@ParameterObject @ModelAttribute Filter filter){
        return ApiResponse.success(insights.detail(scope,filter,false));
    }
    @GetMapping("/analysis")
    public ApiResponse<VideoCorrelation.Result> analyze(@RequestParam Long classId,@ParameterObject @ModelAttribute Scope scope,
            @RequestParam Long examId,@RequestParam(defaultValue="coverage") String metric){
        return ApiResponse.success(correlation.analyze(scope,examId,metric));
    }
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam Long classId,@ParameterObject @ModelAttribute Scope scope,@ParameterObject @ModelAttribute Filter filter,
                @RequestParam String type,@RequestParam(required=false) Long examId,@RequestParam(defaultValue="coverage") String metric){
        access.manage(classId);
        return switch(type){
            case "videos","chapters"->VideoWorkbook.write(type,insights.overview(scope),null,null,filter.keyword());
            case "students","timeline"->VideoWorkbook.write(type,null,insights.detail(scope,filter,true),null,null);
            case "analysis"->{
                if(examId==null)throw new BusinessException(400,"请选择考试");
                yield VideoWorkbook.write(type,null,null,correlation.analyze(scope,examId,metric),null);
            }
            default->throw new BusinessException(400,"未知导出类型");
        };
    }
}
