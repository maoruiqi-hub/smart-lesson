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
    private final TrialDiagnosis diagnosis;
    private final LearningEvidenceService evidence;
    private final ObjectProvider<BiFunction<String,String,JsonNode>> receipts;

    public BattleService(JdbcTemplate db, ObjectMapper json, BattlePack packs, LearningEvidenceService evidence, TrialDiagnosis diagnosis,
              @Qualifier("t62DrillV1") ObjectProvider<BiFunction<String,String,JsonNode>> receipts) {
        this.db=db;
        this.json=json;
        this.packs=packs;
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
        return rows.isEmpty() ? new Battle() : decode(rows.get(0),Battle.class);
    }

    Map<String,Object> view(String run) {
        var state=latest(run).view();
        // B's DrillPanel is standalone practice; event rooms run the built-in 3-question drill unless a receipt is supplied.
        state.put("externalDrill",false);
        return state;
    }

    // The only possible action after a settlement for the same attempt is dismiss.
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
            return Map.of("evaluationId", evaluation, "turns", state.answers,
                "ai",diagnosis.read(state,(java.sql.Timestamp)snapshot.get("created_at")),
                "dealt", state.answers.stream().mapToInt(Battle.Feedback::damageDealt).sum(),
                "taken", state.answers.stream().mapToInt(Battle.Feedback::damageTaken).sum(),
                "absorbed", state.answers.stream().mapToInt(Battle.Feedback::shieldAbsorbed).sum());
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
        var plan=decode((String)row.get("ai_snapshot_json"),TowerPlanner.Plan.class);
        var room=plan.nodes().stream().filter(n->n.nodeId().equals(a.nodeId())).findFirst()
                .orElseThrow(()->new ResponseStatusException(NOT_FOUND));
        String receipt=null;
        boolean supply = op.equals("actions");
        if (supply || op.equals("review") || op.equals("enter") || op.equals("event")) {
            require("map".equals(b.phase));
            b.lastDrillAnswer=null;
            var parents=new HashSet<>(room.requires());
            db.query("select node_id,status from student_tower_node where run_id=?",
                    (org.springframework.jdbc.core.RowCallbackHandler) r->{
                        if ("cleared".equals(r.getString(2))) parents.remove(r.getString(1));
                    },run);
            require(parents.isEmpty());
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
                if (event && !b.rush) {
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
                } else b.begin(target,packs.select(student,course,plan,target,false,Set.of()),false);
            }
        } else {
            require(Objects.equals(b.nodeId,a.nodeId()) && Objects.equals(b.evaluationId,a.evaluationId()));
            switch(op) {
                case "dismiss" -> {
                    require("settled".equals(b.phase));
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
                            var excluded=b.pack.stream().map(Battle.Card::questionId).collect(Collectors.toSet());
                            b.begin(room,packs.select(student,course,plan,room,false,excluded),false);
                        }
                        finishDrill(b,score);
                    }
                }
                default -> throw new ResponseStatusException(BAD_REQUEST);
            }
        }
        boolean reviewing = b.review;
        if (!reviewing && "settled".equals(b.phase)) settle(run,b);
        if ("map".equals(b.phase)) {
            b.review=false;
            b.evaluationId=null;
        }
        if (!reviewing && !(supply && "use".equals(a.choice()))) db.update("update student_tower_run set current_node_id=?,updated_at=current_timestamp where run_id=?",
                supply ? room.nodeId() : "drill".equals(b.phase) ? b.eventId : b.nodeId,run);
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
        if (score==2) b.shields.put(UUID.randomUUID().toString(),12);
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
        if (!packs.unchanged(card,course)) throw new IllegalArgumentException("题目已变更，本次未扣除资源，请替换失效题");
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

    private void settle(String run,Battle b) {
        boolean failed="failed".equals(b.outcome);
        if (b.eventId!=null) updateNode(run,b.eventId,failed?"failed":"cleared");
        updateNode(run,b.nodeId,failed ? b.eventId==null?"failed":"locked" : "cleared");
        if (b.life==0 || (!failed && "boss".equals(b.roomType)))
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
