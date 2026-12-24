package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import static com.neu.CoursePlatform.student.study.StudySupport.*;

@Service
@RequiredArgsConstructor
class StudyEvents {
    private final StudySupport s;
    private final StudyTasks tasks;

    record Item(String eventId,String type,double fromSec,double toSec,double rate,long activeMs,OffsetDateTime at) {}
    record Batch(String courseCode,String kind,String id,String sessionId,String recId,List<Item> events) {}

    private Map<List<String>,List<Playback.Event>> history(String student,String course,String kind,String id) {
        Map<List<String>,List<Playback.Event>> map=new HashMap<>();
        String sql="select * from t62_study_event where student_no=? and course_code=?";
        Object[] args = {student,course};
        if (kind!=null) {
            sql+=" and kind=? and resource_id=?";
            args=new Object[]{student,course,kind,id};
        }
        s.db.query(sql+" order by happened_at,event_id",rs->{
            var key=List.of(rs.getString("kind"),rs.getString("resource_id"));
            var e=new Playback.Event(rs.getString("session_id"),rs.getString("event_type"),rs.getDouble("from_sec"),
                    rs.getDouble("to_sec"),rs.getDouble("rate"),rs.getLong("active_ms"),rs.getLong("happened_at"));
            map.computeIfAbsent(key,k->new ArrayList<>()).add(e);
        },args);
        return map;
    }

    ArrayNode enrich(String student,String course,ArrayNode resources) {
        var all=history(student,course,null,null);
        var behavior=s.array();
        for (JsonNode r : resources) {
            String kind=r.path("kind").asText(), id=r.path("id").asText();
            var entries=all.get(List.of(kind,id));
            if (entries==null) continue;
            var summary=Playback.summarize(entries,r,Instant.now().minus(Duration.ofDays(7)).toEpochMilli());
            ((ObjectNode)r).put("uniqueSec",summary.uniqueSec()).put("activeMs",summary.activeMs())
                    .put("lastSec",summary.lastSec()).put("lastAt",summary.lastAt());
            for (var w : summary.windows())
                behavior.addObject().put("kind",kind).put("id",id).put("kpId",w.kpId()).put("startSec",w.start())
                        .put("endSec",w.end()).put("passes",w.passes()).put("replays",Math.max(0,w.passes()-1))
                        .put("uniqueSec",w.unique());
            if (summary.visits()>0)
                behavior.addObject().put("kind",kind).put("id",id).put("kpId",Playback.attribute(r,0,0))
                        .put("visits",summary.visits()).put("revisits",summary.visits()-1);
        }
        return behavior;
    }

    @Transactional
    public ObjectNode record(String student,Batch b) {
        id(b.courseCode); id(b.id); id(b.sessionId);
        require("lesson".equals(b.kind)||"upload".equals(b.kind),400,"未知资源类型");
        require(b.events!=null && !b.events.isEmpty() && b.events.size()<=100,400,"每批允许 1 至 100 条事件");
        if (b.recId!=null) id(b.recId);
        String lookup = b.kind.equals("lesson")
                ? "select resource_type from lesson where course_code=? and lesson_no=? and resource_url is not null and resource_url<>''"
                : "select resource_type from course_resource where course_code=? and resource_id=? and file_url is not null and file_url<>''";
        var types=s.db.queryForList(lookup,String.class,b.courseCode,b.id);
        require(!types.isEmpty(),404,"材料已下架或不属于本课程");
        boolean video="video".equalsIgnoreCase(types.get(0));
        var lengths = s.db.queryForList("select duration_sec from t62_study_material where course_code=? and kind=? and resource_id=? and duration_sec>0",
                Double.class,b.courseCode,b.kind,b.id);
        double duration=lengths.isEmpty()?0:lengths.get(0);
        s.lock(student);
        int added=0;
        boolean finish=false;
        for (var item : b.events) {
            require(item!=null && item.at!=null && item.type!=null,400,"缺少事件时间或类型");
            id(item.eventId);
            long at=item.at.toInstant().toEpochMilli();
            require(at>0 && at<System.currentTimeMillis()+300000,400,"事件时间无效");
            Playback.validate(new Playback.Event(b.sessionId,item.type,item.fromSec,item.toSec,item.rate,item.activeMs,at),duration,video);
            String digest=s.hash(Arrays.asList(b.courseCode,b.kind,b.id,b.sessionId,b.recId,item));
            var previous=s.db.queryForList("select digest from t62_study_event where student_no=? and event_id=?",String.class,student,item.eventId);
            if (!previous.isEmpty()) {
                require(previous.get(0).equals(digest),409,"事件标识与内容不一致");
                continue;
            }
            added+=s.db.update("""
                    insert into t62_study_event(student_no,course_code,event_id,session_id,rec_id,kind,resource_id,event_type,
                      from_sec,to_sec,rate,active_ms,happened_at,digest) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """,student,b.courseCode,item.eventId,b.sessionId,b.recId,b.kind,b.id,item.type,item.fromSec,item.toSec,
                    item.rate,item.activeMs,at,digest);
            finish |= "finish_reading".equals(item.type);
        }
        var rows=history(student,b.courseCode,b.kind,b.id).getOrDefault(List.of(b.kind,b.id),List.of());
        var summary=Playback.summarize(rows,s.obj().put("durationSec",duration>0?duration:86400),
                Instant.now().minus(Duration.ofDays(7)).toEpochMilli());
        if (finish) require(rows.stream().anyMatch(e->e.type().equals("open") && e.session().equals(b.sessionId)),
                409,"请先打开指定文档再完成阅读");
        var result=s.obj().put("added",added).put("uniqueSec",summary.uniqueSec()).put("activeMs",summary.activeMs());
        if (video) {
            // Return only windows with actual replays, without refetching the whole course on pause.
            var replayWindows=result.putArray("replayWindows");
            for (var window : summary.windows()) {
                if (window.passes()>1) replayWindows.addObject()
                        .put("startSec",window.start()).put("endSec",window.end())
                        .put("replays",window.passes()-1);
            }
        }
        if (added>0 && (finish || (video && duration>0 && summary.uniqueSec()>=duration*tasks.ratio(b.courseCode))))
            result.set("completed",tasks.complete(student,b.courseCode,b.kind,b.id,video));
        return result;
    }
}
