package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.service.LearningEvidenceService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.*;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import static org.springframework.http.HttpStatus.*;

@Service
public class BattleService {
    public record Action(String actionId, long revision, String nodeId, String evaluationId,
                         String packId, Integer turnIndex, String questionId, JsonNode studentAnswer,
                         String shieldItemId, String choice, String attemptId) {}
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final BattlePack packs;
    private final TowerRoutes routes;
    private final TrialDiagnosis diagnosis;
    private final LearningEvidenceService evidence;
    private final ObjectProvider<BiFunction<String,String,JsonNode>> receipts;

    public BattleService(JdbcTemplate db, ObjectMapper json, BattlePack packs, TowerRoutes routes, LearningEvidenceService evidence, TrialDiagnosis diagnosis,
              @Qualifier("t62DrillV1") ObjectProvider<BiFunction<String,String,JsonNode>> receipts) {
        this.db=db;
        this.json=json;
        this.packs=packs;
        this.routes=routes;
        this.diagnosis=diagnosis;
        this.evidence=evidence;
        this.receipts=receipts;
    }

    private String encode(Object value) {
        try { return json.writeValueAsString(value); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private <T> T decode(String value,Class<T> type) {
        try { return json.readValue(value,type); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private Battle latest(String run) {
        var rows = db.queryForList("select snapshot_json from tower_v2_action where run_id=? order by revision desc limit 1",String.class,run);
        if (!rows.isEmpty()) return decode(rows.get(0),Battle.class);
        var b=new Battle();
        // Pre-integration saves wrapped the route and inventory together. Never forward the old private pack.
        var plans=db.queryForList("select ai_snapshot_json from student_tower_run where run_id=?",String.class,run);
        if (!plans.isEmpty() && plans.get(0)!=null && plans.get(0).contains("\"game\"")) {
            var old=decode(plans.get(0),JsonNode.class).path("game");
            b.life=old.path("hp").asInt(100);
            b.coins=old.path("gold").asInt(0);
            b.winStreak=old.path("streak").asInt(0);
            b.potions=old.path("inventory").path("potion").asInt(0);
            for (String type:List.of("light","strong"))
                for(int i=0;i<old.path("inventory").path(type).asInt(0);i++)
                    b.shields.put("legacy-"+type+"-"+i,"light".equals(type)?8:12);
            for (var id:old.path("shields")) b.legacyPracticeShields.add(id.asText());
            b.rested.addAll(db.queryForList("select node_id from student_tower_node where run_id=? and room_type='rest' and status='cleared'",String.class,run));
            for (var room:routes.plan(plans.get(0)).nodes()) {
                if (room.boundEliteId()==null) continue;
                String choice=old.path("strategy").path(room.boundEliteId()).asText("");
                if (!choice.isBlank()) b.strategies.put(room.nodeId(),"direct".equals(choice)?"rush":"drill");
            }
            b.resumedLegacy=true;
        }
        return b;
    }

    Map<String,Object> view(String run) {
        var state=latest(run).view();
        // B's DrillPanel is standalone practice; event rooms run the built-in 3-question drill unless a receipt is supplied.
        state.put("externalDrill",false);
        return state;
    }

    private Map<String,Object> summary(Battle b, String run, Object date) {
        Map<String,Object> entry=new LinkedHashMap<>();
        entry.put("runId",run);
        entry.put("nodeId",b.nodeId);
        entry.put("evaluationId",b.evaluationId);
        entry.put("title",b.title);
        entry.put("roomType",b.roomType);
        entry.put("outcome",b.outcome);
        entry.put("reason",b.reason);
        entry.put("review",b.review);
        entry.put("placement",b.placement);
        entry.put("correctCount",b.correctCount);
        entry.put("answeredCount",b.answers.size());
        entry.put("coinsEarned",b.baseGold+b.rushGold+b.killGold);
        entry.put("lifeDelta",b.life-b.lifeBefore);
        entry.put("gold",Map.of("base",b.baseGold,"rush",b.rushGold,"kill",b.killGold));
        entry.put("createdAt",date.toString());
        return entry;
    }

    // The compact snapshot is written by encode(). Filter before paging so unfinished
    // attempts and the practice-to-battle transition never occupy a history slot.
    Map<String,Object> history(String student,String course,int page) {
        if (page<1 || page>100000) throw new ResponseStatusException(BAD_REQUEST);
        int size=20;
        var rows=db.queryForList("""
            select a.run_id,a.evaluation_id,a.created_at,a.snapshot_json from tower_v2_action a
            join student_tower_run r on r.run_id=a.run_id
            where r.student_no=? and r.course_code=? and r.route_source='t62'
              and a.evaluation_id is not null and a.snapshot_json like '%"phase":"settled"%'
              and not exists (
                select 1 from tower_v2_action newer where newer.run_id=a.run_id
                and newer.evaluation_id=a.evaluation_id and newer.revision>a.revision)
            order by a.created_at desc,r.version desc,a.revision desc limit ? offset ?
            """,student,course,size+1,(page-1)*size);
        var items=new ArrayList<Map<String,Object>>();
        for (var row:rows.subList(0,Math.min(size,rows.size()))) {
            var b=decode((String)row.get("snapshot_json"),Battle.class);
            if ("settled".equals(b.phase) && b.evaluationId.equals(row.get("evaluation_id")))
                items.add(summary(b,(String)row.get("run_id"),row.get("created_at")));
        }
        return Map.of("items",items,"page",page,"hasNext",rows.size()>size);
    }

    // Read committed history only. Never generate rewards or expose unplayed cards.
    Map<String,Object> report(String student, String course, String run, String evaluation) {
        var snapshots = db.queryForList("""
            select a.snapshot_json,a.created_at from tower_v2_action a join student_tower_run r on a.run_id=r.run_id
            where r.student_no=? and r.course_code=? and r.route_source='t62'
              and a.run_id=? and a.evaluation_id=? order by a.revision desc limit 2
            """, student, course, run, evaluation);
        for (var snapshot : snapshots) {
            String raw=(String)snapshot.get("snapshot_json");
            Battle state = decode(raw, Battle.class);
            if (!"settled".equals(state.phase) || !evaluation.equals(state.evaluationId)) continue;
            var result=summary(state,run,snapshot.get("created_at"));
            result.put("turns",state.answeredCards());
            result.put("practiceId",state.practiceId);
            result.put("practiceTurns",state.practiceTurns);
            result.put("masteryChanges",state.masteryChanges);
            result.put("ai",diagnosis.read(state,(java.sql.Timestamp)snapshot.get("created_at")));
            result.put("dealt",state.answers.stream().mapToInt(Battle.Feedback::damageDealt).sum());
            result.put("taken",state.answers.stream().mapToInt(Battle.Feedback::damageTaken).sum());
            result.put("absorbed",state.answers.stream().mapToInt(Battle.Feedback::shieldAbsorbed).sum());
            return result;
        }
        throw new ResponseStatusException(NOT_FOUND);
    }

    private static void require(boolean ok) {
        if (!ok) throw new ResponseStatusException(CONFLICT,"进度有变化，请恢复存档");
    }

    @Transactional
    public Map<String,Object> apply(String student,String course,String run,String op,Action a) {
        require(a.actionId()!=null && a.actionId().matches("[a-zA-Z0-9_-]{1,80}"));
        db.queryForList("select student_no from student where student_no=? for update",student);
        var rows=db.queryForList("""
            select status,ai_snapshot_json,created_at from student_tower_run
            where run_id=? and student_no=? and course_code=? and route_source='t62' for update
            """,run,student,course);
        if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        String request=encode(List.of(op,a));
        var replay=db.queryForList("select request_json,snapshot_json from tower_v2_action where run_id=? and action_id=?",run,a.actionId());
        if (!replay.isEmpty()) {
            require(request.equals(replay.get(0).get("request_json")));
            return decode((String)replay.get(0).get("snapshot_json"),Battle.class).view();
        }
        var row=rows.get(0);
        Battle b=latest(run);
        require(b.revision==a.revision() && "active".equals(row.get("status")));
        var plan=routes.plan((String)row.get("ai_snapshot_json"));
        if (b.resumedLegacy) {
            // Normalize only on the first successful write under the run lock. A GET
            // or a rejected action leaves the original save untouched.
            for (var n:plan.nodes()) {
                if (n.boundEliteId()==null) continue;
                db.update("""
                    update student_tower_node set status='failed', cleared_at=null
                    where run_id=? and node_id=? and status='cleared' and exists (
                      select 1 from student_tower_node elite where elite.run_id=?
                      and elite.node_id=? and elite.status<>'cleared')
                    """,run,n.nodeId(),run,n.boundEliteId());
            }
            b.resumedLegacy=false;
        }
        var room=plan.nodes().stream().filter(n->n.nodeId().equals(a.nodeId())).findFirst()
                .orElseThrow(()->new ResponseStatusException(NOT_FOUND));
        String receipt=null;
        boolean supply = op.equals("actions");
        boolean first=plan.journey()!=null && plan.journey().difficulty().isEmpty();
        String newTarget=null;
        if (op.equals("difficulty")) {
            require(plan.journey()!=null && !b.review);
            if (first) {
                require("settled".equals(b.phase) && !"failed".equals(b.outcome) && b.placement
                        && Objects.equals(b.nodeId,a.nodeId()) && Objects.equals(b.evaluationId,a.evaluationId()));
            } else require("map".equals(b.phase) && Objects.equals(a.nodeId(),routes.next(run,plan,null)));
            newTarget=routes.choose(student,course,run,plan,a.choice(),first?b.correctCount==b.pack.size():plan.journey().firstPerfect());
            require(newTarget!=null);
            b.strategies.keySet().retainAll(db.queryForList("select node_id from student_tower_node where run_id=? and status='cleared'",String.class,run));
            b.phase="map";
        } else if (supply || op.equals("review") || op.equals("enter") || op.equals("event")) {
            require("map".equals(b.phase));
            b.clearPractice();
            var parents=new HashSet<>(room.requires());
            db.query("select node_id,status from student_tower_node where run_id=?",
                    (org.springframework.jdbc.core.RowCallbackHandler) r->{
                        if ("cleared".equals(r.getString(2))) parents.remove(r.getString(1));
                    },run);
            require(parents.isEmpty() || (supply && "use".equals(a.choice())));
            String status=db.queryForObject("select status from student_tower_node where run_id=? and node_id=?",String.class,run,a.nodeId());
            if (supply) {
                require("use".equals(a.choice()) || room.optional() && Set.of("available","locked").contains(status));
                b.supply(room,a.choice());
            } else if (op.equals("review")) {
                require("cleared".equals(status) && Set.of("battle","elite").contains(room.roomType()));
                b.review=true;
                b.eventId=null;
                b.rush=false;
                b.drillScore=-1;
                b.begin(room,packs.select(student,course,plan,room,false,Set.of()),false);
            } else {
                require(!room.optional() && Set.of("available","failed","locked").contains(status));
                b.review=false;
                boolean event="event".equals(room.roomType());
                require(event==op.equals("event") && !"elite".equals(room.roomType()));
                b.eventId=event ? room.nodeId() : null;
                b.rush=event && "rush".equals(a.choice());
                b.drillScore=-1;
                var target=event ? elite(plan,room) : room;
                String previous = event ? b.strategies.get(room.nodeId()) : null;
                if (event) {
                    require("rush".equals(a.choice()) || "drill".equals(a.choice()));
                    require(previous==null || (previous.equals(a.choice()) && a.attemptId()==null));
                    b.strategies.put(room.nodeId(),a.choice());
                }
                if (event && !b.rush && previous==null) {
                    require("drill".equals(a.choice()));
                    var reader=receipts.getIfAvailable();
                    if (reader==null || a.attemptId()==null) {
                        b.begin(target,packs.select(student,course,plan,target,true,Set.of()),true);
                    } else {
                        receipt=a.attemptId();
                        require(receipt!=null && !receipt.isBlank());
                        JsonNode record=reader.apply(student,receipt);
                        var since=db.queryForObject("select coalesce(max(created_at),?) from tower_v2_action where run_id=?",
                                java.sql.Timestamp.class,row.get("created_at"),run);
                        var policy=new DrillEligibility(student,course,run,target.nodeId(),target.kpId(),
                                since.toInstant().atOffset(java.time.ZoneOffset.UTC));
                        require(record!=null && receipt.equals(record.path("attemptId").asText()));
                        boolean consumed=!db.queryForList("select revision from tower_v2_action where run_id=? and receipt_id=?",run,receipt).isEmpty();
                        require(policy.valid(record,OffsetDateTime.now(),consumed));
                        int score=record.path("correctCount").asInt();
                        b.begin(target,score==3?List.of():packs.select(student,course,plan,target,false,Set.of()),false);
                        finishDrill(b,score);
                    }
                } else {
                    b.begin(target,packs.select(student,course,plan,target,false,Set.of()),false);
                    b.placement=first;
                    if (event && b.legacyPracticeShields.remove(target.nodeId())) {
                        b.practiceShield=UUID.randomUUID().toString();
                        b.shields.put(b.practiceShield,12);
                    }
                }
            }
        } else {
            require(Objects.equals(b.nodeId,a.nodeId()) && Objects.equals(b.evaluationId,a.evaluationId()));
            switch(op) {
                case "dismiss" -> {
                    require("settled".equals(b.phase) && (!first || "failed".equals(b.outcome)));
                    b.phase="map";
                }
                case "repair" -> {
                    require(Set.of("answering","drill","bonus").contains(b.phase));
                    require(Objects.equals(a.packId(),b.packId));
                    packs.replaceInvalid(b,student,course,plan,room);
                }
                case "abandon" -> {
                    require("answering".equals(b.phase));
                    b.fail("abandoned");
                }
                case "turns" -> {
                    require(Set.of("drill","answering","bonus").contains(b.phase));
                    turn(b,a,student,course,plan);
                    if (b.drill && b.answers.size()==3) {
                        int score=b.correctCount;
                        if (score<3) {
                            b.lastDrillAnswer=b.answers.get(2);
                            b.practiceId=b.evaluationId;
                            b.practiceTurns=b.answeredCards();
                            var practiceChanges=new LinkedHashMap<>(b.masteryChanges);
                            var excluded=b.pack.stream().map(Battle.Card::questionId).collect(Collectors.toSet());
                            b.begin(room,packs.select(student,course,plan,room,false,excluded),false);
                            b.masteryChanges.putAll(practiceChanges);
                        }
                        finishDrill(b,score);
                    }
                }
                default -> throw new ResponseStatusException(BAD_REQUEST);
            }
        }
        boolean reviewing = b.review;
        if (!reviewing && "settled".equals(b.phase)) {
            if (b.practiceShield!=null) b.shields.remove(b.practiceShield);
            settle(run,b,plan);
        }
        if ("map".equals(b.phase)) {
            b.review=false;
            b.evaluationId=null;
        }
        if (!reviewing && !supply) {
            String destination="drill".equals(b.phase) ? b.eventId : b.nodeId;
            if (newTarget!=null) destination=newTarget;
            else if ("dismiss".equals(op) && "boss".equals(b.roomType) && !"failed".equals(b.outcome)
                    && !plan.remaining().isEmpty()) {
                destination=routes.advance(student,course,run,plan);
            } else if ("settled".equals(b.phase) || "dismiss".equals(op)) {
                destination=routes.next(run,plan,destination);
            }
            db.update("update student_tower_run set current_node_id=?,updated_at=current_timestamp where run_id=?",destination,run);
        }
        b.revision++;
        db.update("""
            insert into tower_v2_action(run_id,revision,action_id,evaluation_id,turn_index,receipt_id,request_json,snapshot_json)
            values (?,?,?,?,?,?,?,?)
            """,run,b.revision,a.actionId(),"turns".equals(op)?a.evaluationId():b.evaluationId,
                "turns".equals(op)?a.turnIndex():null,receipt,request,encode(b));
        if ("settled".equals(b.phase)) diagnosis.schedule(course,room.kpId(),b);
        return b.view();
    }

    private TowerPlanner.Room elite(TowerPlanner.Plan plan,TowerPlanner.Room event) {
        return plan.nodes().stream().filter(n->n.nodeId().equals(event.boundEliteId()) &&
                n.kpId().equals(event.kpId()) && "elite".equals(n.roomType()) &&
                n.requires().equals(List.of(event.nodeId()))).findFirst().orElseThrow();
    }

    private void finishDrill(Battle b,int score) {
        b.drillScore=score;
        if (score==3) b.win(true);
        if (score==2) {
            b.practiceShield=UUID.randomUUID().toString();
            b.shields.put(b.practiceShield,12);
        }
    }

    private void turn(Battle b,Action a,String student,String course,TowerPlanner.Plan plan) {
        require(Objects.equals(a.packId(),b.packId) && Objects.equals(a.turnIndex(),b.answers.size()+1));
        var card=b.pack.get(b.answers.size());
        require(card.questionId().equals(a.questionId()) && a.studentAnswer()!=null);
        require(a.shieldItemId()==null || (!b.review && "answering".equals(b.phase) && b.shields.containsKey(a.shieldItemId())));
        List<String> choice=new ArrayList<>();
        if ("single".equals(card.type())) {
            require(a.studentAnswer().isTextual());
            choice.add(a.studentAnswer().textValue());
        } else {
            require(a.studentAnswer().isArray());
            for (var item:a.studentAnswer()) {
                require(item.isTextual());
                choice.add(item.textValue());
            }
        }
        require(!choice.isEmpty() && new HashSet<>(choice).size()==choice.size() && card.options().keySet().containsAll(choice));
        if (!packs.unchanged(card,course,student)) throw new IllegalArgumentException("题目已变更，本次未扣除资源，请替换失效题");
        var result=evidence.recordVerifiedAnswers(student,course,b.evaluationId,b.review?"tower_review":b.drill?"tower_drill":"tower",
                List.of(Map.of("questionId",card.questionId(),"studentAnswer",String.join(",",choice))),Set.of(card.questionId()));
        boolean correct=new HashSet<>(choice).equals(new HashSet<>(card.key()));
        require(result.gradedCount()==1 && result.answers().get(0).correct()==correct);
        var scored=result.answers().get(0);
        if (scored.applied()) {
            var point=plan.nodes().stream().filter(n->card.kpId().equals(n.kpId()))
                    .map(TowerPlanner.Room::kpName).filter(Objects::nonNull).findFirst().orElse(card.kpId());
            b.masteryChanges.merge(point,scored.afterMastery()-scored.beforeMastery(),Integer::sum);
        }
        b.answer(choice,a.shieldItemId(),correct);
    }

    private void settle(String run,Battle b,TowerPlanner.Plan plan) {
        boolean failed="failed".equals(b.outcome);
        if (b.eventId!=null) updateNode(run,b.eventId,failed?"failed":"cleared");
        updateNode(run,b.nodeId,failed ? b.eventId==null?"failed":"locked" : "cleared");
        String mark=failed?null:JourneyAchievements.mark(b,plan);
        if (mark!=null) db.update("update student_tower_node set payload_json=? where run_id=? and node_id=? and payload_json is null",mark,run,b.nodeId);
        if (b.life==0 || (!failed && "boss".equals(b.roomType) && plan.remaining().isEmpty()))
            db.update("update student_tower_run set status=? where run_id=?",b.life==0?"failed":"completed",run);
    }

    private void updateNode(String run,String node,String status) {
        int count=db.update("""
            update student_tower_node set status=?,cleared_at=case when ?='cleared' then current_timestamp else null end
            where run_id=? and node_id=? and status<>'cleared'
            """,status,status,run,node);
        require(count==1);
    }
}
