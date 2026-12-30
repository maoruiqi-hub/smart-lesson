package com.smartcourse.backend.controller;
import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.dto.ApiRequests.GradeSubmissionRequest;
import com.smartcourse.backend.service.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import java.util.*;

@RestController
@RequestMapping("/api/grading")
public class GradingController {
    private final GradingDesk desk;
    private final GradingBatch batch;
    private final GradingResults results;
    private final ReviewLedger ledger;
    private final TaskController tasks;
    private final ExamSessionService exams;
    private final ClassAccess access;
    public GradingController(GradingDesk desk,GradingBatch batch,GradingResults results,ReviewLedger ledger,
                             TaskController tasks,ExamSessionService exams,ClassAccess access){
        this.desk=desk;this.batch=batch;this.results=results;this.ledger=ledger;
        this.tasks=tasks;this.exams=exams;this.access=access;
    }
    @GetMapping("/templates")
    public ApiResponse<?> templates(){
        access.teacherId();return ApiResponse.success(GradingRules.templates());
    }
    @GetMapping("/tasks/{tid}/rubric")
    public ApiResponse<?> rubric(@PathVariable long tid){return ApiResponse.success(ledger.get(tid));}
    @PutMapping("/tasks/{tid}/rubric")
    public ApiResponse<?> save(@PathVariable long tid,@RequestBody Map<String,Object> input){
        return ApiResponse.success(ledger.save(tid,ledger.decode(input)));
    }
    @GetMapping("/tasks/{tid}/items/{id}")
    public ApiResponse<?> item(@PathVariable long tid,@PathVariable long id){return ApiResponse.success(desk.details(tid,id));}
    @GetMapping("/tasks/{tid}/items/{id}/history/{event}")
    public ApiResponse<?> history(@PathVariable long tid,@PathVariable long id,@PathVariable long event){
        return ApiResponse.success(desk.history(tid,id,event));
    }
    @PostMapping("/tasks/{tid}/items/{id}/generate")
    public ApiResponse<?> generate(@PathVariable long tid,@PathVariable long id,@RequestParam(defaultValue="false") boolean force,
                                   @RequestBody(required=false) GradingDesk.Generation request){
        return ApiResponse.success(desk.generateForTeacher(tid,id,force,request));
    }
    @PostMapping("/tasks/{tid}/items/{id}/{action:draft|confirmed|rejected}")
    public ApiResponse<?> review(@PathVariable long tid,@PathVariable long id,@PathVariable String action,@RequestBody GradingDesk.Review r){
        desk.review(tid,id,action.toUpperCase(Locale.ROOT),r,isExam->{
            if(isExam)exams.grade(id,new ExamMarking.Grade(r.answers(),true,r.examRevision()));
            else tasks.gradeSubmission(id,new GradeSubmissionRequest(r.score(),r.comment(),access.teacherId()));
        });
        return ApiResponse.success();
    }
    @GetMapping("/tasks/{tid}/stats")
    public ApiResponse<?> stats(@PathVariable long tid){return ApiResponse.success(results.stats(tid));}
    @GetMapping("/tasks/{tid}/export")
    public ResponseEntity<byte[]> export(@PathVariable long tid) throws java.io.IOException {
        return ResponseEntity.ok().header("Content-Disposition","attachment; filename=grading-"+tid+".xlsx")
            .header("Content-Type","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet").body(results.export(tid));
    }
    @GetMapping("/tasks/{tid}/feedback")
    public ApiResponse<?> feedback(@PathVariable long tid){return ApiResponse.success(results.feedback(tid));}
    @PostMapping("/tasks/{tid}/batch/preview")
    public ApiResponse<?> preview(@PathVariable long tid,@RequestBody GradingBatch.Selection r){
        return ApiResponse.success(batch.preview(tid,r));
    }
    @PostMapping("/tasks/{tid}/batch/start")
    public ApiResponse<?> start(@PathVariable long tid,@RequestBody GradingBatch.Selection r){
        return ApiResponse.success(batch.start(tid,r));
    }
    @GetMapping("/tasks/{tid}/batch")
    public ApiResponse<?> latest(@PathVariable long tid){return ApiResponse.success(batch.latest(tid));}
    @PostMapping("/tasks/{tid}/batch/cancel")
    public ApiResponse<?> cancel(@PathVariable long tid){batch.cancel(tid);return ApiResponse.success();}
}
