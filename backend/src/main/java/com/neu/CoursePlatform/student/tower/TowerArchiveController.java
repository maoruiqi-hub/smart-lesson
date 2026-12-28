package com.neu.CoursePlatform.student.tower;

import com.neu.CoursePlatform.common.Auth;
import com.neu.CoursePlatform.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
public class TowerArchiveController {
    private final JdbcTemplate db;
    private final Auth auth;
    private final TowerRoutes routes;
    private final BattleService battles;
    private final TutorService tutor;

    private final JourneyAchievements achievements;

    public TowerArchiveController(JdbcTemplate db, Auth auth, TowerRoutes routes, BattleService battles, JourneyAchievements achievements, TutorService tutor) {
        this.tutor=tutor;
        this.achievements=achievements;
        this.db = db;
        this.auth = auth;
        this.routes = routes;
        this.battles = battles;
    }

    @PostMapping("/session/logout")
    public Result<Void> logout(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) session.invalidate();
        return Result.ok();
    }

    // Never call getOrCreateActiveRun or getNodeOptions here: both write on a cache miss.
    @GetMapping("/students/{studentNo}/tower-run/latest")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Result<Map<String,Object>> latest(@PathVariable String studentNo,
            @RequestParam("course_id") String course, HttpServletRequest request) {
        check(studentNo, course, request);
        return Result.ok(read(studentNo,course));
    }

    @GetMapping("/students/{studentNo}/tower-run/v2/history")
    @Transactional(readOnly = true)
    public Result<Map<String,Object>> history(@PathVariable String studentNo,
            @RequestParam("course_id") String course, @RequestParam(defaultValue="1") int page,
            HttpServletRequest request) {
        check(studentNo,course,request);
        return Result.ok(battles.history(studentNo,course,page));
    }

    @GetMapping("/students/{studentNo}/tower-run/v2/{runId}/attempts/{evaluationId}/report")
    @Transactional(readOnly = true)
    public Result<Map<String,Object>> report(@PathVariable String studentNo, @PathVariable String runId,
            @PathVariable String evaluationId, @RequestParam("course_id") String course, HttpServletRequest request) {
        check(studentNo,course,request);
        return Result.ok(battles.report(studentNo,course,runId,evaluationId));
    }

    @GetMapping("/students/{studentNo}/tower-run/v2/achievements")
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Result<List<JourneyAchievements.Badge>> achievements(@PathVariable String studentNo,
            @RequestParam("course_id") String course,HttpServletRequest request) {
        check(studentNo,course,request);
        return Result.ok(achievements.read(studentNo,course));
    }

    @GetMapping("/students/{studentNo}/tower-run/v2/preview")
    @Transactional(readOnly = true)
    public Result<Map<String,Object>> preview(@PathVariable String studentNo, @RequestParam("course_id") String course,
            @RequestParam(value = "kpId", required = false) String focus, HttpServletRequest request) {
        check(studentNo, course, request);
        var plan = routes.preview(studentNo, course, focus);
        long battlesCount = plan.nodes().stream().filter(n -> n.enemyHp() > 0 && !n.optional()).count();
        return Result.ok(Map.of("adaptive",true,"battles", battlesCount, "remaining", plan.remaining(), "warnings", plan.warnings(),
                "first",plan.nodes().isEmpty()?"":plan.nodes().get(0).kpName()));
    }

    public record Start(String courseCode, String focusKpId) {}

    @PostMapping("/students/{studentNo}/tower-run/v2/runs")
    @Transactional
    public Result<Map<String,Object>> start(@PathVariable String studentNo, @RequestBody Start body,
            HttpServletRequest request) {
        check(studentNo,body.courseCode(),request);
        try {
            routes.start(studentNo,body.courseCode(),body.focusKpId());
        } catch (ResponseStatusException e) {
            if (e.getStatusCode().value() == 409) return Result.conflict(e.getReason());
            throw e;
        }
        return Result.ok(read(studentNo,body.courseCode()));
    }

    @PostMapping("/students/{studentNo}/tower-run/v2/{runId}/archive")
    @Transactional
    public Result<Map<String,Object>> archive(@PathVariable String studentNo,@PathVariable String runId,
            @RequestParam("course_id") String course,HttpServletRequest request) {
        check(studentNo,course,request);
        db.queryForList("select student_no from student where student_no=? for update",studentNo);
        var rows=db.queryForList("""
            select run_id from student_tower_run where run_id=? and student_no=? and course_code=?
            and status='active' and (route_source is null or route_source<>'t62') for update
            """,runId,studentNo,course);
        if (rows.isEmpty()) throw new ResponseStatusException(CONFLICT,"旧局状态已变化");
        var saved=read(studentNo,course);
        if (!runId.equals(saved.get("runId")) || !((List<?>)saved.get("pendingRewards")).isEmpty())
            throw new ResponseStatusException(CONFLICT,"请先领取旧局奖励");
        db.update("update student_tower_run set status='archived' where run_id=?",runId);
        // A missing question bank rolls back the archive as well as the attempted start.
        routes.start(studentNo,course,null);
        return Result.ok(read(studentNo,course));
    }

    @PostMapping("/students/{studentNo}/tower-run/v2/{runId}/nodes/{nodeId}/visit")
    @Transactional
    public Result<Map<String,Object>> visit(@PathVariable String studentNo, @PathVariable String runId,
            @PathVariable String nodeId, @RequestParam("course_id") String course, HttpServletRequest request) {
        check(studentNo,course,request);
        // Serialize visiting a room with starting a battle before checking its phase.
        if (db.queryForList("""
            select run_id from student_tower_run where run_id=? and student_no=? and course_code=?
              and route_source='t62' and status='active' for update
            """,runId,studentNo,course).isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        if (!"map".equals(battles.view(runId).get("phase"))) return Result.conflict("请先恢复当前挑战");
        routes.enter(studentNo,course,runId,nodeId);
        return Result.ok(read(studentNo,course));
    }

    @PostMapping("/students/{studentNo}/tower-run/v2/{runId}/nodes/{nodeId}/{op:enter|event|turns|repair|abandon|dismiss|actions|review|difficulty}")
    public Result<Map<String,Object>> battle(@PathVariable String studentNo, @PathVariable String runId,
            @PathVariable String nodeId, @PathVariable String op, @RequestParam("course_id") String course,
            @RequestBody BattleService.Action action,HttpServletRequest request) {
        check(studentNo,course,request);
        if (!nodeId.equals(action.nodeId())) throw new ResponseStatusException(BAD_REQUEST);
        try {
            return Result.ok(battles.apply(studentNo,course,runId,op,action));
        } catch (IllegalArgumentException invalid) {
            return Result.conflict(invalid.getMessage());
        }
    }

    @PostMapping("/students/{studentNo}/tower-run/v2/{runId}/nodes/{nodeId}/tutor")
    public Result<TutorService.Reply> ask(@PathVariable String studentNo, @PathVariable String runId,
            @PathVariable String nodeId, @RequestParam("course_id") String course,
            @RequestBody TutorService.Ask ask, HttpServletRequest request) {
        check(studentNo,course,request);
        return Result.ok(tutor.ask(studentNo,course,runId,nodeId,ask));
    }

    private void check(String studentNo,String course,HttpServletRequest request) {
        var session = request.getSession(false);
        var student = session == null ? null : auth.getStudent(session);
        if (student == null) throw new ResponseStatusException(UNAUTHORIZED);
        if (!studentNo.equals(student.getStudentNo()) || session.getAttribute("teacher") != null)
            throw new ResponseStatusException(FORBIDDEN);
        if (course == null || course.isBlank()) throw new ResponseStatusException(BAD_REQUEST);
        // The platform course catalog is shared by all signed-in students.
        if (db.queryForList("select course_code from course where course_code=?", course).isEmpty())
            throw new ResponseStatusException(NOT_FOUND);
    }

    private Map<String,Object> read(String studentNo,String course) {
        var rows = db.queryForList("""
            select run_id, status, current_node_id, route_source, ai_snapshot_json, version from student_tower_run
            where student_no=? and course_code=? and status in ('active','completed','failed')
            order by case when status='active' then 0 else 1 end, version desc, updated_at desc, run_id desc
            limit 1
            """, studentNo, course);
        if (rows.isEmpty()) return null;
        var row = rows.get(0);
        String run = (String) row.get("run_id");
        Map<String,Object> snapshot = new LinkedHashMap<>();
        snapshot.put("runId", run);
        snapshot.put("courseCode", course);
        snapshot.put("currentNodeId", row.get("current_node_id"));
        snapshot.put("status", row.get("status"));
        snapshot.put("version",row.get("version"));
        if ("t62".equals(row.get("route_source"))) {
            snapshot.put("battle",battles.view(run));
            snapshot.putAll(routes.snapshot(run,(String)row.get("ai_snapshot_json")));
            return snapshot;
        }
        snapshot.put("graphVersion", "legacy");
        var edges = new ArrayList<Map<String,String>>();
        var nodes = db.query("""
            select n.*, k.name as kp_name from student_tower_node n
            left join knowledge_point k on k.knowledge_point_id=n.knowledge_point_id and k.course_code=?
            where n.run_id=? order by n.node_order,n.node_id
            """, (rs, index) -> {
            Map<String,Object> node = new LinkedHashMap<>();
            String id = rs.getString("node_id");
            String type = rs.getString("room_type");
            String parent = rs.getString("unlock_after_node_id");
            if ((parent == null || parent.isBlank()) && Set.of("shop","rest","treasure").contains(type))
                parent = rs.getString("parent_node_id");
            boolean optional = "shop".equals(type) || "rest".equals(type);
            boolean linked = parent != null && !parent.isBlank();
            node.put("nodeId", id);
            node.put("roomType", type);
            node.put("nodeOrder", rs.getInt("node_order"));
            node.put("row", rs.getInt("row_no"));
            node.put("col", rs.getInt("col_no"));
            node.put("kpId", rs.getString("knowledge_point_id"));
            node.put("kpName", rs.getString("kp_name"));
            node.put("status", rs.getString("status"));
            node.put("optional", optional);
            node.put("requires", linked && !optional ? List.of(parent) : List.of());
            if (linked) edges.add(Map.of("fromNodeId", parent, "toNodeId", id,
                    "kind", optional ? "optional" : "requires"));
            return node;
        }, course, run);
        snapshot.put("nodes", nodes);
        snapshot.put("edges", edges);
        snapshot.put("pendingRewards", db.query("""
            select distinct o.node_id from tower_node_option o
            join student_tower_node n on n.run_id=o.run_id and n.node_id=o.node_id
            where o.run_id=? and o.option_kind='reward' and n.status='cleared'
            and not exists (select 1 from tower_node_option s
              where s.run_id=o.run_id and s.node_id=o.node_id and s.selected=true)
            order by o.node_id
            """, (rs,i) -> Map.of("nodeId",rs.getString(1)), run));
        return snapshot;
    }
}
