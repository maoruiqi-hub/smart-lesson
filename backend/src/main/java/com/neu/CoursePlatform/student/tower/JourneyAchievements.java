package com.neu.CoursePlatform.student.tower;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;

/** Read-only projection over committed records, including prior runs. Never trust client counters. */
@Service
public class JourneyAchievements {
    public record Badge(String id,String name,String description,int progress,int goal,Long earnedAt) {}
    private record Clear(String run,String type,String mark,long time) {}
    private final JdbcTemplate db;
    public JourneyAchievements(JdbcTemplate db) { this.db=db; }

    private static Badge badge(String id,String name,String description,int goal,List<Long> times) {
        return new Badge(id,name,description,Math.min(times.size(),goal),goal,times.size()>=goal?times.get(goal-1):null);
    }

    List<Badge> read(String student,String course) {
        var clears=db.query("""
            select n.run_id,n.room_type,n.payload_json,n.cleared_at
            from student_tower_node n join student_tower_run r on r.run_id=n.run_id
            where r.student_no=? and r.course_code=? and r.route_source='t62' and n.status='cleared'
            and n.room_type in ('battle','elite','boss') and n.cleared_at is not null
            order by n.cleared_at,n.node_order
            """,(r,i)->new Clear(r.getString(1),r.getString(2),r.getString(3),r.getTimestamp(4).getTime()),student,course);
        var runs=new HashMap<String,List<Long>>();
        List<Long> best=List.of();
        for (var clear:clears) {
            var run=runs.computeIfAbsent(clear.run(),key->new ArrayList<>());
            run.add(clear.time());
            if (best.size()<3 && run.size()>best.size()) best=run;
        }
        var practice=db.queryForList("""
            select finished_at from t62_drill where student_no=? and course_code=? and finished_at is not null
            and run_id is null order by finished_at limit 10
            """,Long.class,student,course);
        var study=db.query("""
            select finished_at from t62_study_completion where student_no=? and course_code=? order by finished_at limit 2
            """,(r,i)->r.getTimestamp(1).getTime(),student,course);
        var tasks=db.query("""
            select s.submit_time from task_submission s join learning_task t on t.task_no=s.task_no
            where s.student_no=? and t.course_code=? and s.submit_time is not null
            and s.status in ('submitted','graded','superseded') order by s.submit_time limit 3
            """,(r,i)->r.getTimestamp(1).getTime(),student,course);
        var topics=db.queryForList("""
            select min(finished_at) as first_time from t62_drill where student_no=? and course_code=?
            and finished_at is not null and run_id is null group by kp_id order by first_time limit 5
            """,Long.class,student,course);
        var wins=clears.stream().map(Clear::time).toList();
        var elites=clears.stream().filter(c->"elite".equals(c.type())).map(Clear::time).toList();
        return List.of(
            badge("first","踏上石阶","通过第一场挑战",1,wins),
            badge("perfect","一笔不错","首关试炼全部答对",1,clears.stream().filter(c->PERFECT.equals(c.mark())).map(Clear::time).toList()),
            badge("three","步步登高","同一局通过 3 关",3,best),
            badge("elite","守书鸮的认可","通过一次精英关，备战全对也算",1,elites),
            badge("summit","塔顶的风","击败最终首领，完成一次登塔",1,clears.stream().filter(c->SUMMIT.equals(c.mark()) || HARD.equals(c.mark())).map(Clear::time).toList()),
            badge("hard","迎难而上","在困难难度下击败最终首领",1,clears.stream().filter(c->HARD.equals(c.mark())).map(Clear::time).toList()),
            badge("practice","小试身手","完成一次自主专项练习",1,practice),
            badge("habit","熟能生巧","完成 3 次自主专项练习",3,practice),
            badge("study","学有所获","完成一项视频或阅读任务",1,study),
            badge("task","交卷时刻","成功提交一份课程作业或测验",1,tasks),
            badge("road","长路初明","累计通过 5 场登塔挑战",5,wins),
            badge("veteran","百炼之刃","累计通过 15 场登塔挑战",15,wins),
            badge("hunter","精英猎手","累计通过 3 次精英关",3,elites),
            badge("scholar","博览群书","完成 2 项视频或阅读任务",2,study),
            badge("quill","笔耕不辍","累计提交 3 次作业或测验",3,tasks),
            badge("devotion","持之以恒","完成 10 次自主专项练习",10,practice),
            badge("explore","触类旁通","在 3 个不同知识点完成自主专项",3,topics),
            badge("atlas","群星相连","在 5 个不同知识点完成自主专项",5,topics));
    }

    private static final String PERFECT="{\"achievement\":\"perfect\"}";
    private static final String SUMMIT="{\"achievement\":\"summit\"}";
    private static final String HARD="{\"achievement\":\"hard\"}";
    static String mark(Battle b,TowerPlanner.Plan plan) {
        if (b.placement && b.correctCount==b.pack.size()) return PERFECT;
        if ("boss".equals(b.roomType) && plan.remaining().isEmpty())
            return plan.journey()!=null && "hard".equals(plan.journey().difficulty())?HARD:SUMMIT;
        return null;
    }
}
