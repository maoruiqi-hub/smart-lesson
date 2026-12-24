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

    TowerPlanner.Plan preview(String student,String course,String focus) {
        return new TowerPlanner().build(studies.read(student,course),studies.counts(student,course),focus);
    }

    void start(String student, String course, String focus) {
        db.queryForList("select student_no from student where student_no=? for update",student);
        if (!db.queryForList("select run_id from student_tower_run where student_no=? and course_code=? and status='active'",
                student,course).isEmpty()) return;
        var plan = preview(student,course,focus);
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
        insertRooms(run,plan);
    }

    void insertRooms(String run, TowerPlanner.Plan plan) {
        int index = db.queryForObject("select count(*) from student_tower_node where run_id=?",Integer.class,run);
        for (var n : plan.nodes()) {
            db.update("""
                insert into student_tower_node(node_id,run_id,node_order,row_no,col_no,room_type,status,knowledge_point_id)
                values (?,?,?,?,?,?,?,?)
                """,n.nodeId(),run,++index,n.row(),n.col(),n.roomType(),
                    n.requires().isEmpty() ? "available" : "locked",n.kpId());
        }
    }

    Map<String,Object> snapshot(String run, String raw) {
        var data = decode(raw);
        var result = new LinkedHashMap<>(map(run,data.plan()));
        result.put("game",data.game().view());
        return result;
    }

    record Save(TowerPlanner.Plan plan, TowerGame.State game) {}
    Save decode(String raw) {
        try {
            var root = json.readTree(raw);
            if (root.has("game")) return json.treeToValue(root,Save.class);
            return new Save(json.treeToValue(root,TowerPlanner.Plan.class),new TowerGame.State());
        }
        catch (JsonProcessingException e) { throw new ResponseStatusException(CONFLICT,"路线快照不可用"); }
    }

    Map<String,Object> map(String run,TowerPlanner.Plan plan) {
        Map<String,String> states = new HashMap<>();
        db.query("select node_id,status from student_tower_node where run_id=?",
                (org.springframework.jdbc.core.RowCallbackHandler) r -> states.put(r.getString(1),r.getString(2)),run);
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
                "nodes",nodes,"edges",edges,"warnings",plan.warnings(),"remaining",plan.remaining(),"pendingRewards",List.of());
    }

    void enter(String student, String course, String run, String node) {
        var plans = db.queryForList("""
            select ai_snapshot_json from student_tower_run where student_no=? and course_code=?
            and run_id=? and route_source='t62' and status='active' for update
            """,String.class,student,course,run);
        if (plans.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        var save = decode(plans.get(0));
        if (save.game().fight != null || save.game().training != null)
            throw new ResponseStatusException(CONFLICT,"请先完成当前挑战");
        var state = map(run,save.plan());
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
