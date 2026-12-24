package com.neu.CoursePlatform.student.study;

import com.neu.CoursePlatform.common.Auth;
import com.neu.CoursePlatform.common.Result;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static com.neu.CoursePlatform.student.study.StudySupport.*;

@RestController
@RequestMapping("/api/student")
@RequiredArgsConstructor
public class StudyController {
    private final Auth auth;
    private final StudyService service;
    private final StudyTasks tasks;
    private final StudyEvents events;
    private final DrillService drills;
    private final SubmissionKeys keys;

    private String student(HttpSession session) {
        var user=auth.getStudent(session);
        require(user!=null,401,"请先登录学生账号");
        return user.getStudentNo();
    }

    @ExceptionHandler(Problem.class)
    ResponseEntity<Result<?>> problem(Problem ex) {
        Result<?> body=Result.fail(ex.getMessage());
        body.setCode(ex.code);
        return ResponseEntity.status(ex.code).body(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Result<?>> invalid(IllegalArgumentException ex) {
        return problem(new Problem(400,ex.getMessage()));
    }

    @ExceptionHandler(BadSqlGrammarException.class)
    ResponseEntity<Result<?>> missingSchema(BadSqlGrammarException ex) {
        String state = ex.getSQLException().getSQLState();
        if (("42P01".equals(state) || "42S02".equals(state)) &&
                ex.getSql() != null && ex.getSql().contains("t62_")) {
            return problem(new Problem(503, "学习中心数据表未初始化，请联系管理员执行 migration-t62-b.sql 后重试。"));
        }
        throw ex;
    }

    // A owns this read-only endpoint. Never use the older get-or-create route to probe for a run.
    private volatile boolean towerLookupAvailable;

    @EventListener
    void detectTowerRoutes(ContextRefreshedEvent event) {
        var context = event.getApplicationContext();
        if (!context.containsBean("requestMappingHandlerMapping")) return;
        var routes = context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class);
        towerLookupAvailable = routes.getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getPatternValues().stream())
                .anyMatch(path -> path.endsWith("/tower-run/latest"));
    }

    @GetMapping("/study")
    public Result<?> study(HttpSession session,@RequestParam String courseCode) {
        var snapshot = service.snapshot(student(session),courseCode);
        return Result.ok(snapshot.put("towerLookupAvailable", towerLookupAvailable));
    }
    @GetMapping("/study/tasks")
    public Result<?> list(HttpSession session,@RequestParam String courseCode) {
        return Result.ok(tasks.list(student(session),id(courseCode),Set.of()));
    }
    @GetMapping("/study/tasks/{taskNo}")
    public Result<?> detail(HttpSession session,@PathVariable String taskNo) {
        return Result.ok(tasks.detail(student(session),taskNo));
    }
    @GetMapping("/study/tasks/{taskNo}/questions")
    public Result<?> quiz(HttpSession session,@PathVariable String taskNo) {
        return Result.ok(tasks.quiz(student(session),taskNo));
    }
    @GetMapping("/study/tasks/{taskNo}/receipt")
    public Result<?> receipt(HttpSession session,@PathVariable String taskNo,@RequestParam String submissionKey) {
        return Result.ok(keys.receipt(student(session),taskNo,id(submissionKey)));
    }
    @GetMapping("/study/mistakes")
    public Result<?> mistakes(HttpSession session,@RequestParam String courseCode) {
        return Result.ok(service.mistakes(student(session),courseCode));
    }
    @PostMapping("/study/events/batch")
    public Result<?> record(HttpSession session,@RequestBody StudyEvents.Batch batch) {
        return Result.ok(events.record(student(session),batch));
    }
    @PostMapping("/drills")
    public Result<?> start(HttpSession session,@RequestBody DrillService.Start start) {
        return Result.ok(drills.start(student(session),start));
    }
    @PostMapping("/drills/{drillId}/submit")
    public Result<?> finish(HttpSession session,@PathVariable String drillId,@RequestBody DrillService.Submit input) {
        return Result.ok(drills.submit(student(session),drillId,input));
    }
    @GetMapping("/drills/receipts/{attemptId}")
    public Result<?> lookup(HttpSession session,@PathVariable String attemptId) {
        var data=drills.receipt(student(session),id(attemptId));
        require(data!=null,404,"无此专项记录");
        return Result.ok(data);
    }
    @GetMapping("/drills/recent")
    public Result<?> recent(HttpSession session,@RequestParam String courseCode,@RequestParam(required=false) String runId,
                            @RequestParam(required=false) String nodeId) {
        return Result.ok(drills.recent(student(session),id(courseCode),runId,nodeId));
    }
}
