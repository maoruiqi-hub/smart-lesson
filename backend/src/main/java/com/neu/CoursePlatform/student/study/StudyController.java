package com.neu.CoursePlatform.student.study;

import com.neu.CoursePlatform.common.Auth;
import com.neu.CoursePlatform.common.Result;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static com.neu.CoursePlatform.student.study.StudySupport.*;

@RestController
@RequestMapping("/api/student")
@RequiredArgsConstructor
public class StudyController {
    private final Auth auth;
    private final StudyService service;
    private final StudyGoalService goals;
    private final AbilityCoach coach;

    @GetMapping("/study/ability-advice")
    public Result<?> advice(HttpSession session,@RequestParam String courseCode,@RequestParam String abilityId) {
        require(session.getAttribute("teacher")==null,403,"请使用学生账号");
        return Result.ok(coach.analyse(student(session),id(courseCode),id(abilityId)));
    }

    @PutMapping("/study/goal")
    public Result<?> goal(HttpSession session,@RequestBody StudyGoalService.Change change) {
        require(session.getAttribute("teacher")==null,403,"请使用学生账号");
        return Result.ok(goals.save(student(session),change));
    }
    private final StudyTasks tasks;
    private final StudyEvents events;
    private final DrillService drills;
    private final BountyService bounties;
    private final SubmissionKeys keys;

    private String student(HttpSession session) {
        // 与塔图/学习驾驶舱一致：旧会话若同时带教师与学生身份，拒绝访问学生数据
        require(session.getAttribute("teacher")==null,403,"请使用学生账号");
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
        String state = ex.getSQLException() == null ? null : ex.getSQLException().getSQLState();
        if (("42P01".equals(state) || "42S02".equals(state)) &&
                ex.getSql() != null && ex.getSql().contains("t62_")) {
            return problem(new Problem(503, "学习中心数据表未初始化，请联系管理员执行 migration-t62-b.sql 后重试。"));
        }
        throw ex;
    }

    @GetMapping("/study")
    public Result<?> study(HttpSession session,@RequestParam String courseCode) {
        return Result.ok(service.snapshot(student(session),courseCode));
    }
    @GetMapping("/study/growth")
    public Result<?> growth(HttpSession session,@RequestParam String courseCode) {
        return Result.ok(service.growth(student(session),id(courseCode)));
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
    @GetMapping("/bounties")
    public Result<?> bounties(HttpSession session,@RequestParam String courseCode) {
        return Result.ok(bounties.board(student(session),courseCode));
    }
    @PostMapping("/bounties")
    public Result<?> claim(HttpSession session,@RequestBody BountyService.Claim input) {
        return Result.ok(bounties.claim(student(session),input));
    }
    @PostMapping("/bounties/contests/{contestId}/register")
    public Result<?> register(HttpSession session,@PathVariable String contestId,@RequestParam String courseCode) {
        return Result.ok(bounties.register(student(session),courseCode,contestId));
    }
    @GetMapping("/bounties/{drillId}")
    public Result<?> resume(HttpSession session,@PathVariable String drillId,@RequestParam String courseCode) {
        return Result.ok(drills.resumeBounty(student(session),id(courseCode),id(drillId)));
    }
    @PostMapping("/drills")
    public Result<?> start(HttpSession session,@RequestBody DrillService.Start start) {
        require(!id(start.actionId()).startsWith(BountyService.PREFIX),400,"请从悬赏板接取");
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
