package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.neu.CoursePlatform.entity.Question;
import com.neu.CoursePlatform.service.LearningEvidenceService;
import com.neu.CoursePlatform.service.QuestionService;
import com.neu.CoursePlatform.student.study.DrillService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static com.neu.CoursePlatform.student.tower.TowerPlanner.*;
import static org.springframework.http.HttpStatus.*;

/** One locked run snapshot is the transaction boundary for all room effects. */
@Service
@RequiredArgsConstructor
public class TowerGame {
    private final JdbcTemplate db;
    private final TowerRoutes routes;
    private final TowerStudyReader studies;
    private final ObjectMapper json;
    private final QuestionService questions;
    private final LearningEvidenceService evidence;
    private final DrillService drills;

    public record Command(String actionId, Integer revision, String type, String nodeId, String item,
                          String evaluationId, String questionId, JsonNode answer) {}
    record Card(String questionId,String type,String stem,String options,String kpId) {
        static Card from(Question q) {
            return new Card(q.getQuestionId(),q.getType(),q.getStem(),q.getOptions(),q.getKnowledgePointId());
        }
    }
    record Turn(Card question, JsonNode answer, String solution, boolean correct, int damage,
                int lost, int healed, String shield, int masteryBefore, int masteryAfter) {}
    record Report(String id,String nodeId,String kpId,String title,String result,boolean won,boolean review,
                  int correct,int total,int gold,int hp,List<Turn> turns,long time) {}
    static class Fight {
        public String id=UUID.randomUUID().toString(), nodeId;
        public int stamina=30, enemy, maxEnemy, combo, index, total, correct, initialHp;
        public boolean review;
        public Card question;
        public Turn feedback;
        public List<Turn> turns=new ArrayList<>();
    }
    static class State {
        public int hp=100, gold, streak, revision, section=1;
        public Map<String,Integer> inventory=new HashMap<>();
        public Map<String,String> strategy=new HashMap<>();
        public Set<String> shields=new HashSet<>(), completedKps=new HashSet<>();
        public List<Report> reports=new ArrayList<>();
        public Fight fight;
        public ObjectNode training;
        public String eventId;
        public boolean nextSection;
        // Server-only material. Do not send the pack or replay keys to the browser.
        public List<Question> pack=new ArrayList<>();
        public Map<String,String> actions=new HashMap<>();
        Map<String,Object> view() {
            var out=new LinkedHashMap<String,Object>();
            out.put("hp",hp); out.put("gold",gold); out.put("streak",streak);
            out.put("revision",revision); out.put("section",section); out.put("inventory",inventory);
            out.put("strategy",strategy); out.put("shields",shields); out.put("reports",reports);
            out.put("fight",fight); out.put("training",training); out.put("eventId",eventId);
            out.put("nextSection",nextSection);
            return out;
        }
    }
    private static void require(boolean valid,String msg) {
        if (!valid) throw new ResponseStatusException(CONFLICT,msg);
    }
    private String encode(Object value) {
        try { return json.writeValueAsString(value); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    private static Room find(Plan plan,String id) {
        return plan.nodes().stream().filter(n->n.nodeId().equals(id)).findFirst()
                .orElseThrow(()->new ResponseStatusException(CONFLICT,"目标已失效，请重新查看地图"));
    }
    private void mark(String run,String id,String status) {
        db.update("update student_tower_node set status=?,updated_at=current_timestamp where run_id=? and node_id=?",status,run,id);
    }
    private static void spend(State s,String item) {
        int count=s.inventory.getOrDefault(item,0);
        require(count>0,"库存不足");
        s.inventory.put(item,count-1);
    }
    void execute(String student,String course,String run,Command c) {
        require(c.actionId()!=null && c.actionId().matches("[a-zA-Z0-9_-]{1,80}") && c.type()!=null,"操作标识无效");
        db.queryForList("select student_no from student where student_no=? for update",student);
        var rows=db.queryForList("select status,ai_snapshot_json,current_node_id,route_source from student_tower_run where student_no=? and course_code=? and run_id=? for update",student,course,run);
        if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND,"存档不存在");
        var row=rows.get(0);
        String status=(String)row.get("status"), current=(String)row.get("current_node_id");
        if ("archiveLegacy".equals(c.type())) {
            require(!"t62".equals(row.get("route_source")) && "active".equals(status),"旧局状态已更改");
            db.update("update student_tower_run set status='archived' where run_id=?",run);
            routes.start(student,course,null);
            return;
        }
        require("t62".equals(row.get("route_source")),"请使用旧版入口");
        var save=routes.decode((String)row.get("ai_snapshot_json"));
        var plan=save.plan(); var s=save.game();
        String digest=UUID.nameUUIDFromBytes(encode(c).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        if (s.actions.containsKey(c.actionId())) {
            require(digest.equals(s.actions.get(c.actionId())),"操作标识已被使用");
            return;
        }
        require("active".equals(status) && Objects.equals(c.revision(),s.revision),"进度已变化，请刷新");
        if (s.fight!=null) require(Set.of("turn","advance","abandon").contains(c.type()) && s.fight.id.equals(c.evaluationId()) && s.fight.nodeId.equals(c.nodeId()),"请继续当前战斗");
        if (s.training!=null) require(Set.of("submit","forfeit").contains(c.type()) && s.eventId.equals(c.nodeId()),"请先处理当前专项");
        boolean chooseNext=false;
        if ("next".equals(c.type())) {
            require(s.nextSection,"本段尚未完成");
            var study=studies.read(student,course);
            var points=study.points().stream().filter(p->!s.completedKps.contains(p.id())).toList();
            plan=new TowerPlanner().build(new TowerStudyReader.Study(study.version(),points,study.links()),studies.counts(student,course),null);
            if (plan.nodes().isEmpty()) status="completed";
            else {
                routes.insertRooms(run,plan); s.section++; current=plan.nodes().get(0).nodeId();
            }
            s.nextSection=false;
        } else if ("potion".equals(c.type())) {
            require(s.hp<100,"生命已满"); spend(s,"potion"); s.hp=Math.min(100,s.hp+20);
        } else {
            Room n=find(plan,c.nodeId());
            @SuppressWarnings("unchecked") var nodes=(List<Map<String,Object>>)routes.map(run,plan).get("nodes");
            String state=nodes.stream().filter(x->n.nodeId().equals(x.get("nodeId"))).findFirst().orElseThrow().get("status").toString();
            boolean review="review".equals(c.type()) || (s.fight!=null && s.fight.review);
            require(review ? "cleared".equals(state) : Set.of("available","failed").contains(state),"请先完成前置关卡，已通过的关卡可复习");
            if (!n.optional() && !review) current=n.nodeId();
            switch (c.type()) {
                case "direct", "prepare", "submit", "forfeit" -> {
                    require("event".equals(n.roomType()),"这里没有精英事件");
                    Room elite=find(plan,n.boundEliteId());
                    var id=elite.nodeId();
                    if ("prepare".equals(c.type())) {
                        s.training=(ObjectNode)drills.prepare(student,course,n.kpId(),run,id);
                        s.eventId=n.nodeId(); s.strategy.put(id,"prepared");
                    } else {
                        if ("direct".equals(c.type())) s.strategy.put(id,"direct");
                        else {
                            require(s.training!=null,"尚未领取专项");
                            if ("submit".equals(c.type())) {
                                require(c.answer()!=null && c.answer().isArray() && c.answer().size()==3,"请答完三题");
                                var receipt=drills.complete(student,s.training.path("drillId").asText(),c.actionId(),c.answer());
                                require(id.equals(receipt.path("nodeId").asText()) && run.equals(receipt.path("runId").asText()) && n.kpId().equals(receipt.path("kpId").asText()),"专项不属于当前关卡");
                                int correct=receipt.path("correctCount").asInt();
                                if (correct==2) s.shields.add(id);
                                if (correct==3) {
                                    s.gold+=15; mark(run,id,"cleared"); chooseNext=true;
                                }
                                s.reports.add(0,new Report(receipt.path("attemptId").asText(),id,n.kpId(),n.kpName(),
                                    correct==3?"专项通过":correct==2?"获得专项盾":"专项完成",correct==3,false,correct,3,correct==3?15:0,0,drillTurns(receipt,c.answer()),System.currentTimeMillis()));
                            }
                            s.training=null; s.eventId=null;
                        }
                        mark(run,n.nodeId(),"cleared"); current=id;
                    }
                }
                case "enter", "review" -> startFight(student,course,plan,n,s,review);
                case "turn", "advance", "abandon" -> {
                    require(s.fight!=null,"没有进行中的战斗");
                    Fight f=s.fight;
                    if ("turn".equals(c.type())) turn(student,course,c,s,n.roomType());
                    else if ("advance".equals(c.type())) {
                        require(f.feedback!=null,"请先作答");
                        f.index++; f.question=Card.from(s.pack.get(f.index)); f.feedback=null;
                    } else require(f.feedback==null,"请先查看当前反馈");
                    boolean quit="abandon".equals(c.type());
                    if (quit || f.stamina==0 || (f.index+1==f.total && f.feedback!=null)) {
                        boolean won=finish(s,n,quit);
                        if (!review) {
                            mark(run,n.nodeId(),won?"cleared":"failed"); chooseNext=won;
                            if (s.hp==0) status="failed";
                            if (won && "boss".equals(n.roomType())) {
                                plan.nodes().forEach(x->s.completedKps.add(x.kpId()));
                                s.nextSection=!plan.remaining().isEmpty();
                                if (!s.nextSection) status="completed";
                            }
                        }
                    }
                }
                case "buy" -> {
                    require("shop".equals(n.roomType()) && c.item()!=null && Set.of("light","strong","potion").contains(c.item()),"无效商品");
                    int price="light".equals(c.item())?10:20;
                    require(s.gold>=price,"金币不足"); s.gold-=price; s.inventory.merge(c.item(),1,Integer::sum);
                }
                case "rest" -> {
                    require("rest".equals(n.roomType()) && s.hp<100,"无法休息或生命已满");
                    s.hp=Math.min(100,s.hp+20); mark(run,n.nodeId(),"cleared");
                }
                default -> throw new ResponseStatusException(BAD_REQUEST,"未知操作");
            }
        }
        if (chooseNext) {
            @SuppressWarnings("unchecked") var nodes=(List<Map<String,Object>>)routes.map(run,plan).get("nodes");
            current=nodes.stream().filter(x->Boolean.FALSE.equals(x.get("optional")) && Set.of("available","failed").contains(x.get("status")))
                    .map(x->x.get("nodeId").toString()).findFirst().orElse(current);
        }
        s.revision++; s.actions.put(c.actionId(),digest);
        db.update("update student_tower_run set status=?,current_node_id=?,ai_snapshot_json=?,updated_at=current_timestamp where run_id=?",
                status,current,encode(new TowerRoutes.Save(plan,s)),run);
    }
    private List<Turn> drillTurns(JsonNode receipt, JsonNode answers) {
        Map<String, JsonNode> submitted = new HashMap<>();
        for (var item : answers) submitted.put(item.path("questionId").asText(), item.path("studentAnswer"));
        List<Turn> turns = new ArrayList<>();
        for (var result : receipt.path("results")) {
            String id = result.path("questionId").asText();
            var question = questions.getById(id);
            require(question != null && submitted.containsKey(id), "专项题目已变更，请重新加载");
            turns.add(new Turn(Card.from(question), submitted.get(id), question.getAnswer(),
                    result.path("correct").asBoolean(), 0, 0, 0, null,
                    result.path("masteryBefore").asInt(), result.path("masteryAfter").asInt()));
        }
        return turns;
    }

    private void startFight(String student,String course,Plan plan,Room n,State s,boolean review) {
        require(Set.of("battle","elite","boss").contains(n.roomType()),"这里不是战斗房间");
        var pool=studies.candidates(student,course);
        var ids=new LinkedHashSet<String>();
        if ("boss".equals(n.roomType())) {
            var points=plan.nodes().stream().map(Room::kpId).distinct().toList();
            for (int i=0;i<8;i++) for (String kp:points) {
                var options=pool.getOrDefault(kp,List.of());
                if (options.size()>i) ids.add(options.get(i));
            }
        } else ids.addAll(pool.getOrDefault(n.kpId(),List.of()));
        require(!ids.isEmpty(),"该关题目已撤下，请先复习其他知识点");
        int limit=switch(n.roomType()){case "battle" -> 5; case "elite" -> 6; default -> 8;};
        int hp=switch(n.roomType()){case "battle" -> 30; case "elite" -> 42; default -> 54;};
        s.pack=ids.stream().limit(limit).map(questions::getById).toList();
        Fight f=new Fight(); f.nodeId=n.nodeId(); f.review=review; f.initialHp=s.hp;
        f.total=s.pack.size(); f.enemy=f.maxEnemy=(hp*f.total+limit-1)/limit;
        f.question=Card.from(s.pack.get(0)); s.fight=f;
    }
    private void turn(String student,String course,Command c,State s,String type) {
        var f=s.fight;
        var q=s.pack.get(f.index);
        require(f.feedback==null && q.getQuestionId().equals(c.questionId()),"题目已变化，请重新加载");
        var actual=questions.getById(c.questionId());
        require(q.equals(actual) && studies.candidates(student,course).getOrDefault(q.getKnowledgePointId(),List.of()).contains(c.questionId()),"题目已变更，请退出本次挑战");
        boolean multi="multi".equals(q.getType());
        var a=c.answer();
        require(a!=null && (multi ? a.isArray() && !a.isEmpty() : a.isTextual()),"请选择答案");
        var selected=multi?json.convertValue(a,List.class):List.of(a.asText());
        int size;
        try { size=json.readTree(q.getOptions()).size(); }
        catch (Exception ex) { size=q.getOptions().split("\\R").length; }
        for(Object value:selected) require(value instanceof String x && x.matches("[A-Z]") && x.charAt(0)-'A'<size,"选项无效");
        int guard=0;
        if (c.item()!=null) {
            require(!f.review && f.enemy>0 && Set.of("special","light","strong").contains(c.item()),"本回合不能用盾");
            if ("special".equals(c.item())) require(s.shields.remove(f.nodeId),"没有本关专项盾");
            else spend(s,c.item());
            guard="light".equals(c.item())?8:12;
        }
        var result=evidence.recordVerifiedAnswers(student,course,f.id,type+"_room",List.of(Map.of("questionId",c.questionId(),
                "studentAnswer",json.convertValue(a,Object.class))),Set.of(c.questionId()));
        require(result.gradedCount()==1,"判题未完成");
        var answer=result.answers().get(0);
        int damage=0,lost=0,healed=0;
        if (answer.correct()) {
            f.correct++;
            if (f.enemy==0 && !f.review) { healed=Math.min(5,100-s.hp); s.hp+=healed; }
            damage=Math.min(f.enemy,Math.min(16,10+2*f.combo++)); f.enemy-=damage;
        } else {
            f.combo=0; lost=f.enemy==0?0:Math.min(f.stamina,12-guard); f.stamina-=lost;
        }
        f.feedback=new Turn(f.question,a,q.getAnswer(),answer.correct(),damage,lost,healed,c.item(),answer.beforeMastery(),answer.afterMastery());
        f.turns.add(f.feedback);
    }
    private boolean finish(State s,Room n,boolean quit) {
        Fight f=s.fight;
        boolean won=!quit && f.stamina>0 && (f.enemy==0 || !"boss".equals(n.roomType()));
        int gold=0;
        if (!f.review) {
            if (won) {
                gold=switch(n.roomType()){case "boss" -> 20; case "elite" -> 15; default -> 10;};
                if (f.enemy==0) gold+=5;
                if ("direct".equals(s.strategy.get(f.nodeId))) gold+=10;
                s.gold+=gold; s.shields.remove(f.nodeId);
                if (++s.streak%3==0) s.hp=Math.min(100,s.hp+10);
            } else { s.hp=Math.max(0,s.hp-25); s.streak=0; }
        }
        s.reports.add(0,new Report(f.id,f.nodeId,n.kpId(),"boss".equals(n.roomType())?"第 "+s.section+" 章 · 章节首领":n.kpName(),quit?"认输":!won?"挑战失败":f.enemy==0?"击败":"存活通过",
                won,f.review,f.correct,f.total,gold,s.hp-f.initialHp,f.turns,System.currentTimeMillis()));
        s.fight=null; s.pack=List.of();
        return won;
    }
}
