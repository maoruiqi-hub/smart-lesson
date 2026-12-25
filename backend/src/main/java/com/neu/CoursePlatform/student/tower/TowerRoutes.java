package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import static org.springframework.http.HttpStatus.*;

@Service
public class TowerRoutes {
    private final JdbcTemplate db;
    private final TowerStudyReader studies;
    private final ObjectMapper json;

    public TowerRoutes(JdbcTemplate db, TowerStudyReader studies, ObjectMapper json) {
        this.db = db;
        this.studies = studies;
        this.json = json;
    }

    private String encode(Object value) {
        try { return json.writeValueAsString(value); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }

    TowerPlanner.Plan preview(String student, String course, String focus) {
        return new TowerPlanner().build(studies.read(student, course), studies.counts(student, course), focus);
    }

    // Replaying a failed route keeps its first room even if learning changed mastery.
    // Node IDs are global primary keys, so remap all references together.
    private TowerPlanner.Plan resetPlan(String raw) {
        TowerPlanner.Plan old=plan(raw);
        var ids=new HashMap<String,String>();
        old.nodes().forEach(n -> ids.put(n.nodeId(),UUID.randomUUID().toString()));
        var rooms=old.nodes().stream().map(n -> new TowerPlanner.Room(ids.get(n.nodeId()),n.kpId(),
                n.kpName(),n.roomType(),n.row(),n.col(),n.requires().stream().map(ids::get).toList(),
                n.optional(),ids.get(n.boundEliteId()),n.reason(),n.mastery(),n.total(),n.enemyHp())).toList();
        return new TowerPlanner.Plan(old.graphVersion(),old.rulesVersion(),old.focusKpId(),
                rooms,old.remaining(),old.warnings(),old.section(),old.remainingIds());
    }

    void start(String student, String course, String focus) {
        db.queryForList("select student_no from student where student_no=? for update",student);
        if (!db.queryForList("select run_id from student_tower_run where student_no=? and course_code=? and status='active'",
                student,course).isEmpty()) return;
        var previous = db.queryForList("""
            select route_source,status,ai_snapshot_json from student_tower_run
            where student_no=? and course_code=? order by version desc,updated_at desc limit 1
            """,student,course);
        boolean restart = !previous.isEmpty() && "t62".equals(previous.get(0).get("route_source"))
                && "failed".equals(previous.get(0).get("status"));
        var plan = restart ? resetPlan((String)previous.get(0).get("ai_snapshot_json"))
                : new TowerPlanner().build(studies.read(student,course),studies.counts(student,course),focus);
        if (plan.nodes().isEmpty()) throw new ResponseStatusException(CONFLICT,
                plan.warnings().isEmpty() ? "暂无待挑战知识点，请查看知识地图" : "本课程暂缺有效练习");
        String run = UUID.randomUUID().toString();
        Integer version = db.queryForObject("select coalesce(max(version),0)+1 from student_tower_run where student_no=? and course_code=?",
                Integer.class,student,course);
        var first = plan.nodes().get(0);
        db.update("""
            insert into student_tower_run(run_id,student_no,course_code,version,status,route_source,current_node_id,ai_snapshot_json)
            values (?,?,?,?,'active','t62',?,?)
            """,run,student,course,version,first.nodeId(),encode(plan));
        insertNodes(run,plan,0);
    }

    private void insertNodes(String run,TowerPlanner.Plan plan,int index) {
        for (var n : plan.nodes()) {
            db.update("""
                insert into student_tower_node(node_id,run_id,node_order,row_no,col_no,room_type,status,knowledge_point_id)
                values (?,?,?,?,?,?,?,?)
                """,n.nodeId(),run,++index,n.row(),n.col(),n.roomType(),
                    n.requires().isEmpty() ? "available" : "locked",n.kpId());
        }
    }

    TowerPlanner.Plan plan(String raw) {
        try {
            var root=json.readTree(raw);
            var route=root.has("plan") ? root.get("plan") : root;
            if (!route.path("nodes").isArray()) throw new ResponseStatusException(CONFLICT,"旧路线缺少关卡记录");
            var plan=json.treeToValue(route,TowerPlanner.Plan.class);
            if (plan.nodes().isEmpty()) throw new ResponseStatusException(CONFLICT,"旧路线缺少关卡记录");
            int section=root.path("game").path("section").asInt(plan.section());
            return section==plan.section()?plan:new TowerPlanner.Plan(plan.graphVersion(),plan.rulesVersion(),
                    plan.focusKpId(),plan.nodes(),plan.remaining(),plan.warnings(),section,plan.remainingIds());
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new ResponseStatusException(CONFLICT,"路线暂时无法读取，原进度已保留");
        }
    }

    String next(String run,TowerPlanner.Plan plan,String fallback) {
        var states=new HashMap<String,String>();
        db.query("select node_id,status from student_tower_node where run_id=?",
                (org.springframework.jdbc.core.RowCallbackHandler) r -> states.put(r.getString(1),r.getString(2)),run);
        return plan.nodes().stream().filter(n->!n.optional() && !"elite".equals(n.roomType()))
                .filter(n->Set.of("locked","failed","available").contains(states.getOrDefault(n.nodeId(),"")))
                .filter(n->n.requires().stream().allMatch(id->"cleared".equals(states.get(id))))
                .min(Comparator.comparing(n->!"failed".equals(states.get(n.nodeId()))))
                .map(TowerPlanner.Room::nodeId).orElse(fallback);
    }

    // Called once under the same run lock as the acknowledgement of the chapter boss.
    String advance(String student,String course,String run,TowerPlanner.Plan old) {
        var study=studies.read(student,course);
        Set<String> completed=new HashSet<>(db.queryForList("select knowledge_point_id from student_tower_node where run_id=? and status='cleared'",String.class,run));
        var pending=study.points().stream().filter(p->!completed.contains(p.id()))
                .filter(p->old.remainingIds().isEmpty() ? old.remaining().contains(p.name()) : old.remainingIds().contains(p.id())).toList();
        var part=new TowerPlanner().build(new TowerStudyReader.Study(study.version(),pending,study.links()),
                studies.counts(student,course),null);
        if (part.nodes().isEmpty()) {
            db.update("update student_tower_run set status='completed' where run_id=?",run);
            return old.nodes().get(old.nodes().size()-1).nodeId();
        }
        var plan=new TowerPlanner.Plan(part.graphVersion(),part.rulesVersion(),part.focusKpId(),part.nodes(),
                part.remaining(),part.warnings(),old.section()+1,part.remainingIds());
        int offset=db.queryForObject("select coalesce(max(node_order),0) from student_tower_node where run_id=?",Integer.class,run);
        insertNodes(run,plan,offset);
        db.update("update student_tower_run set ai_snapshot_json=? where run_id=?",encode(plan),run);
        return plan.nodes().get(0).nodeId();
    }

    Map<String,Object> snapshot(String run, String raw) {
        TowerPlanner.Plan plan=plan(raw);
        Map<String,String> states = new HashMap<>();
        db.query("select node_id,status from student_tower_node where run_id=?",
                (org.springframework.jdbc.core.RowCallbackHandler) r -> states.put(r.getString(1),r.getString(2)),run);
        // Older saves marked the event cleared at the start of combat. Until the
        // associated elite is beaten, the new entry point is the original event.
        if (raw.contains("\"game\"")) {
            for (var n:plan.nodes()) {
                if (n.boundEliteId()!=null && "cleared".equals(states.get(n.nodeId()))
                        && !"cleared".equals(states.get(n.boundEliteId()))) {
                    states.put(n.nodeId(),"failed");
                }
            }
        }
        var nodes = new ArrayList<Map<String,Object>>();
        var edges = new ArrayList<Map<String,String>>();
        for (var room : plan.nodes()) {
            var item = json.convertValue(room, new com.fasterxml.jackson.core.type.TypeReference<Map<String,Object>>(){});
            var missing = room.requires().stream().filter(id -> !"cleared".equals(states.get(id))).toList();
            String status = states.getOrDefault(room.nodeId(),"disabled");
            if (!missing.isEmpty()) status = "locked";
            else if ("locked".equals(status)) status = "available";
            item.put("status",status);
            item.put("missing",missing);
            nodes.add(item);
            for (String parent : room.requires()) edges.add(Map.of("fromNodeId",parent,"toNodeId",room.nodeId(),
                    "kind",room.optional() ? "optional" : "requires"));
        }
        return Map.of("graphVersion",plan.graphVersion(),"rulesVersion",plan.rulesVersion(),"focusKpId",plan.focusKpId(),
                "nodes",nodes,"edges",edges,"warnings",plan.warnings(),"remaining",plan.remaining(),"pendingRewards",List.of(),"section",plan.section());
    }

    void enter(String student, String course, String run, String node) {
        var plans = db.queryForList("""
            select ai_snapshot_json from student_tower_run where student_no=? and course_code=?
            and run_id=? and route_source='t62' and status='active' for update
            """,String.class,student,course,run);
        if (plans.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        var state = snapshot(run,plans.get(0));
        @SuppressWarnings("unchecked")
        var rooms = (List<Map<String,Object>>) state.get("nodes");
        var selected = rooms.stream().filter(n -> node.equals(n.get("nodeId"))).findFirst()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        if (!Set.of("available","failed").contains(selected.get("status")))
            throw new ResponseStatusException(CONFLICT,"节点不可进入，请刷新地图");
        if (!Boolean.TRUE.equals(selected.get("optional"))) {
            var counts = studies.counts(student,course);
            boolean playable = "boss".equals(selected.get("roomType"))
                    ? rooms.stream().anyMatch(n -> counts.containsKey(n.get("kpId")))
                    : counts.containsKey(selected.get("kpId"));
            if (!playable) throw new ResponseStatusException(CONFLICT,"练习已撤回，进度已保留");
        }
        db.update("update student_tower_run set current_node_id=?,updated_at=current_timestamp where run_id=?",node,run);
    }
}
