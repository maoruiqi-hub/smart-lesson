package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

import static com.neu.CoursePlatform.student.study.StudySupport.*;

@Service
@RequiredArgsConstructor
class BountyService {
    private final StudySupport s;
    private final StudyService study;
    private final DrillService drills;
    static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    static final int ACCEPT = 5, CLEAR = 25;
    static final String PREFIX = "bounty:";
    record Claim(String courseCode, String kpId, String day) {}
    record Entry(String day, String kpId, String name, String medal, String drillId,
                 long expiresAt, Integer correct, int points, Long finishedAt) {}

    private List<Entry> history(String student, String course) {
        return s.db.query("""
                select * from t62_bounty where student_no=? and course_code=? order by accepted_at desc
                """, (r,i) -> new Entry(r.getString("event_day"), r.getString("kp_id"), r.getString("kp_name"),
                r.getString("medal"), r.getString("drill_id"), r.getLong("expires_at"),
                r.getObject("correct_count",Integer.class), r.getInt("points"), r.getObject("finished_at",Long.class)),
                student,course);
    }

    private List<ObjectNode> offers(JsonNode data) {
        var available = new ArrayList<ObjectNode>();
        for (var point : data.path("nodes")) {
            if (!point.path("canDrill").asBoolean() || "mastered".equals(point.path("state").asText())) continue;
            String kind = switch (point.path("state").asText()) {
                case "weak" -> "flame";
                case "learning" -> "blade";
                default -> "star";
            };
            available.add(s.obj().put("kpId",point.path("kpId").asText()).put("name",point.path("name").asText())
                    .put("medal",kind).put("state",point.path("state").asText()).set("mastery",point.path("mastery")));
        }
        available.sort(Comparator.comparingInt(n -> n.path("mastery").asInt(101)));
        return available;
    }

    ObjectNode board(String student, String course) {
        return render(student,course,study.graphSnapshot(student,id(course)));
    }

    private ObjectNode render(String student,String course,JsonNode data) {
        var rows = history(student,course);
        long now = System.currentTimeMillis();
        var day = Instant.ofEpochMilli(now).atZone(ZONE).toLocalDate();
        var result = s.obj().put("now",now).put("day",day.toString())
                .put("closesAt",day.plusDays(1).atStartOfDay(ZONE).toInstant().toEpochMilli())
                .put("acceptPoints",ACCEPT).put("clearPoints",CLEAR)
                .put("points",rows.stream().mapToInt(Entry::points).sum());
        result.set("unavailable",data.path("unavailable"));
        var items=result.putArray("items");
        var badges=result.putArray("badges");
        attachContests(result,student,course);
        Set<String> today=new HashSet<>();
        Set<String> earned=new HashSet<>();
        for (var row: rows) {
            if (row.correct!=null && row.correct==3 && earned.add(row.medal)) {
                badges.addObject().put("medal",row.medal).put("kpId",row.kpId).put("name",row.name)
                        .put("earnedAt",row.finishedAt).put("day",row.day);
            }
            if (!day.toString().equals(row.day)) continue;
            today.add(row.kpId);
            var card=(ObjectNode)s.json.valueToTree(row);
            card.put("status", row.correct!=null ? (row.correct>=2?"won":"lost")
                    : now>=row.expiresAt ? "expired":"active");
            items.add(card);
        }
        for (var card:offers(data)) {
            if (items.size()>=3) break;
            if (!today.contains(card.path("kpId").asText())) items.add(card.put("status","open"));
        }
        return result;
    }

    private void attachContests(ObjectNode result, String student, String course) {
        var contests=result.putArray("contests");
        var badges=result.withArray("badges");
        s.db.query("""
                select c.contest_id,c.title,c.description,c.venue,c.opens_at,c.closes_at,c.starts_at,c.is_demo,
                       coalesce(r.medal,c.medal) medal, coalesce(r.medal_title,c.medal_title) medal_title,
                       r.registered_at,r.title original_title
                from t62_contest c left join t62_contest_registration r
                  on r.course_code=c.course_code and r.contest_id=c.contest_id and r.student_no=?
                where c.course_code=? order by c.closes_at,c.contest_id
                """, r -> {
            String id=r.getString("contest_id"), kind=r.getString("medal"), title=r.getString("medal_title");
            Long joined=r.getObject("registered_at",Long.class);
            var card=contests.addObject().put("contestId",id).put("name",r.getString("title"))
                    .put("description",r.getString("description")).put("venue",r.getString("venue"))
                    .put("demo",r.getBoolean("is_demo")).put("opensAt",r.getTimestamp("opens_at").getTime())
                    .put("closesAt",r.getTimestamp("closes_at").getTime()).put("startsAt",r.getTimestamp("starts_at").getTime())
                    .put("medal",kind).put("medalTitle",title);
            if (joined!=null) {
                card.put("registeredAt",joined);
                badges.addObject().put("contestId",id).put("medal",kind).put("medalTitle",title)
                        .put("name",r.getString("original_title")).put("earnedAt",joined)
                        .put("day",Instant.ofEpochMilli(joined).atZone(ZONE).toLocalDate().toString());
            }
        },student,course);
    }

    @Transactional
    public ObjectNode register(String student, String course, String contestId) {
        id(course);
        id(contestId);
        var data=study.graphSnapshot(student,course);
        s.lock(student);
        // Replays return the original award even if the window has meanwhile closed.
        if (s.db.queryForList("""
                select 1 from t62_contest_registration where student_no=? and course_code=? and contest_id=?
                """,student,course,contestId).isEmpty()) {
            var window=s.db.query("""
                    select opens_at,closes_at from t62_contest where course_code=? and contest_id=? for update
                    """,(r,i)->new long[]{r.getTimestamp(1).getTime(),r.getTimestamp(2).getTime()},course,contestId);
            require(!window.isEmpty(),404,"本课程没有这项竞赛");
            long now=System.currentTimeMillis();
            require(now>=window.get(0)[0],409,"报名尚未开始");
            require(now<window.get(0)[1],409,"报名已截止");
            s.db.update("""
                    insert into t62_contest_registration(student_no,course_code,contest_id,registered_at,title,medal,medal_title)
                    select ?,course_code,contest_id,?,title,medal,medal_title
                    from t62_contest where course_code=? and contest_id=?
                    """,student,now,course,contestId);
        }
        return render(student,course,data);
    }

    @Transactional
    public ObjectNode claim(String student,Claim input) {
        String course=id(input.courseCode), kp=id(input.kpId);
        s.lock(student);
        var data=study.graphSnapshot(student,course);
        var board=render(student,course,data);
        require(board.path("day").asText().equals(input.day),409,"悬赏已更新，请刷新公告板");
        JsonNode offer=null;
        for (var card:board.path("items")) if (kp.equals(card.path("kpId").asText())) offer=card;
        require(offer!=null,409,"该悬赏当前不可接取");
        if (!"open".equals(offer.path("status").asText())) return board;
        var packet=drills.start(student,new DrillService.Start(course,kp,null,null,null,PREFIX+UUID.randomUUID()));
        long now=System.currentTimeMillis();
        long deadline=Math.min(Instant.parse(packet.path("expiresAt").asText()).toEpochMilli(),board.path("closesAt").asLong());
        require(now<deadline,409,"今日悬赏已经结束");
        String drill=packet.path("drillId").asText();
        s.db.update("update t62_drill set expires_at=? where student_no=? and drill_id=?",deadline,student,drill);
        s.db.update("""
                insert into t62_bounty(student_no,course_code,event_day,kp_id,kp_name,medal,drill_id,accepted_at,expires_at,points)
                values(?,?,?,?,?,?,?,?,?,?)
                """,student,course,input.day,kp,offer.path("name").asText(),offer.path("medal").asText(),drill,now,deadline,ACCEPT);
        return render(student,course,data);
    }

    // Called inside the grading transaction, after the student's row lock and before freezing the receipt.
    static void settle(StudySupport s,String student,String drill,ObjectNode receipt,long now) {
        int score=receipt.path("correctCount").asInt(), bonus=score>=2?CLEAR:0;
        int count=s.db.update("""
                update t62_bounty set correct_count=?, points=points+?, finished_at=?
                where student_no=? and drill_id=? and correct_count is null and expires_at>?
                """,score,bonus,now,student,drill,now);
        require(count==1,409,"悬赏已到期或已结算");
        var award=receipt.putObject("bounty").put("bonus",bonus).put("points",ACCEPT+bonus);
        if (score==3) award.put("medal",s.db.queryForObject(
                "select medal from t62_bounty where student_no=? and drill_id=?",String.class,student,drill));
    }
}
