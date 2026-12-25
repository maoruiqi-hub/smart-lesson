package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.neu.CoursePlatform.entity.Question;
import com.neu.CoursePlatform.service.LearningEvidenceService;
import com.neu.CoursePlatform.service.QuestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import static com.neu.CoursePlatform.student.study.StudySupport.*;

@Service
@RequiredArgsConstructor
public class DrillService {
    private final StudySupport s;
    private final StudyTasks tasks;
    private final QuestionService questions;
    private final LearningEvidenceService evidence;
    record Start(String courseCode,String kpId,String runId,String nodeId,String recId,String actionId) {}
    record Answer(String questionId,JsonNode studentAnswer) {}
    record Submit(String actionId,List<Answer> answers) {}
    record Drill(String id,String action,String course,String kp,String run,String node,String digest,List<String> ids,String version,
                 long expires,String submitKey,String submitHash,String result) {}

    // A dedicated allowlist is needed because the legacy question table has no publication flag.
    private Map<String,List<String>> available(String student,String course) {
        var reserved=new HashSet<String>();
        for (var json:s.db.queryForList("""
                select p.question_ids_json from student_tower_question_pack p
                join student_tower_run r on r.run_id=p.run_id
                where p.student_no=? and p.course_code=? and r.status='active'
                """,String.class,student,course)) {
            for (var q : s.parse(json)) reserved.add(q.asText());
        }
        Map<String,List<String>> result=new HashMap<>();
        s.db.query("""
                select q.question_id,q.knowledge_point_id, max(e.answered_at) recent
                from question q inner join t62_practice_question p on p.question_id=q.question_id and p.course_code=q.course_code
                inner join knowledge_point k on q.knowledge_point_id=k.knowledge_point_id and q.course_code=k.course_code
                left join learning_answer_evidence e on e.question_id=q.question_id and e.student_no=?
                where q.course_code=? and q.type in ('single','multi','fill') and q.answer is not null and trim(q.answer)<>''
                and (q.type='fill' or (q.options is not null and q.options<>'[]'))
                and not exists(select 1 from task_question t where t.question_id=q.question_id)
                and not exists(select 1 from exam_question x where x.question_id=q.question_id)
                group by q.question_id,q.knowledge_point_id
                order by case when max(e.answered_at) is null then 0 else 1 end, max(e.answered_at), q.question_id
                """,rs->{
            String key=rs.getString(1);
            if (!reserved.contains(key)) result.computeIfAbsent(rs.getString(2),k->new ArrayList<>()).add(key);
        },student,course);
        return result;
    }

    Set<String> trainable(String student,String course) {
        return available(student,course).entrySet().stream().filter(e->e.getValue().size()>=3)
                .map(Map.Entry::getKey).collect(Collectors.toSet());
    }

    private List<Question> load(List<String> ids) {
        var bank=questions.listByIds(ids).stream().collect(Collectors.toMap(Question::getQuestionId,q->q));
        require(bank.keySet().containsAll(ids),409,"题目已撤下，请重新开始");
        return ids.stream().map(bank::get).toList();
    }

    private Drill find(String student,String value,boolean byKey) {
        var rows=s.db.query("select * from t62_drill where student_no=? and "+(byKey?"action_id":"drill_id")+"=?",
                (rs,i)->new Drill(rs.getString("drill_id"),rs.getString("action_id"),rs.getString("course_code"),rs.getString("kp_id"),
                        rs.getString("run_id"),rs.getString("node_id"),rs.getString("digest"),
                        s.json.convertValue(s.parse(rs.getString("question_ids")),new com.fasterxml.jackson.core.type.TypeReference<List<String>>(){}),
                        rs.getString("version_hash"),rs.getLong("expires_at"),rs.getString("submit_key"),
                        rs.getString("submit_hash"),rs.getString("receipt")),student,value);
        return rows.isEmpty()?null:rows.get(0);
    }

    private List<Question> validate(String student,Drill d) {
        require(d.expires>System.currentTimeMillis(),409,"专项已过期，请重新开始");
        require(available(student,d.course).getOrDefault(d.kp,List.of()).containsAll(d.ids),409,"题目状态已变更，请重新开始");
        var list=load(d.ids);
        require(s.hash(list).equals(d.version),409,"题目版本已变更，请重新开始");
        return list;
    }

    @Transactional
    public JsonNode start(String student,Start input) {
        id(input.actionId); id(input.courseCode); id(input.kpId);
        require((input.runId==null)==(input.nodeId==null),400,"回塔需要同时指定局和节点");
        if (input.runId!=null) { id(input.runId); id(input.nodeId); }
        if (input.recId!=null) id(input.recId);
        s.lock(student);
        var existing=find(student,input.actionId,true);
        String digest=s.hash(input);
        if (existing!=null) {
            require(existing.digest.equals(digest),409,"本次请求标识已使用");
            return view(student,existing);
        }
        var choices=available(student,input.courseCode).getOrDefault(input.kpId,List.of());
        require(choices.size()>=3,409,"可练习的客观题不足三道，请先复习资源或直接挑战，本次无法获得护盾");
        var ids=choices.subList(0,3);
        var bank=load(ids);
        String drillId=UUID.randomUUID().toString();
        long end=System.currentTimeMillis()+1800000;
        s.db.update("""
                insert into t62_drill(drill_id,student_no,course_code,kp_id,run_id,node_id,rec_id,action_id,digest,question_ids,version_hash,expires_at)
                values(?,?,?,?,?,?,?,?,?,?,?,?)
                """,drillId,student,input.courseCode,input.kpId,input.runId,input.nodeId,input.recId,input.actionId,digest,
                s.json.valueToTree(ids).toString(),s.hash(bank),end);
        return packet(drillId,end,bank);
    }

    // Only this server-issued drill id can settle the bound event.
    public JsonNode prepare(String student,String course,String kp,String run,String node) {
        try { return start(student,new Start(course,kp,run,node,null,UUID.randomUUID().toString())); }
        catch (Problem e) { throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatusCode.valueOf(e.code),e.getMessage()); }
    }

    public JsonNode complete(String student,String drillId,String key,JsonNode answers) {
        try { return submit(student,drillId,new Submit(key,Arrays.asList(s.json.convertValue(answers,Answer[].class)))); }
        catch (Problem e) { throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatusCode.valueOf(e.code),e.getMessage()); }
    }

    private ObjectNode packet(String id,long end,List<Question> list) {
        var result=s.obj().put("drillId",id).put("expiresAt",Instant.ofEpochMilli(end).toString());
        var items=result.putArray("questions");
        list.forEach(q->items.add(tasks.publicQuestion(q)));
        return result;
    }

    JsonNode resumeBounty(String student,String course,String drill) {
        var d=find(student,drill,false);
        require(d!=null && d.action.startsWith(BountyService.PREFIX) && d.course.equals(course),404,"未找到已接取的悬赏");
        return view(student,d);
    }

    private JsonNode view(String student,Drill d) {
        if (d.result!=null) return s.parse(d.result);
        return packet(d.id,d.expires,validate(student,d));
    }

    @Transactional
    public JsonNode submit(String student,String drillId,Submit input) {
        id(input.actionId); id(drillId);
        s.lock(student);
        var d=find(student,drillId,false);
        require(d!=null,404,"专项不存在");
        String digest=s.hash(input);
        if (d.result!=null) {
            require(input.actionId.equals(d.submitKey) && digest.equals(d.submitHash),409,"已经提交过本专项，请查看历史记录");
            return s.parse(d.result);
        }
        require(s.db.queryForList("select 1 from t62_drill where student_no=? and submit_key=?",student,input.actionId).isEmpty(),
                409,"提交标识已用于其他专项");
        var bank=validate(student,d);
        require(input.answers!=null && input.answers.size()==3,400,"请答完三题");
        Map<String,JsonNode> answers=new HashMap<>();
        for (var a:input.answers) {
            require(a!=null && d.ids.contains(a.questionId) && !answers.containsKey(a.questionId),400,"题目缺失、重复或不属于本专项");
            var value=a.studentAnswer;
            require(value!=null && value.toString().length()<=4000,400,"请逐题填写有效答案");
            if ("multi".equals(bank.get(d.ids.indexOf(a.questionId)).getType())) {
                require(value.isArray() && !value.isEmpty(),400,"多选题需要选择至少一项");
                for (var entry:value) require(entry.isTextual() && !entry.asText().isBlank(),400,"选项无效");
            } else require(value.isTextual() && !value.asText().isBlank(),400,"请逐题填写有效答案");
            answers.put(a.questionId,value);
        }
        var data=new ArrayList<Map<String,Object>>();
        for (String key:d.ids) data.add(Map.of("questionId",key,"studentAnswer",s.json.convertValue(answers.get(key),Object.class)));
        String attempt=UUID.randomUUID().toString();
        var batch=evidence.recordVerifiedAnswers(student,d.course,attempt,"study_drill",data,new LinkedHashSet<>(d.ids));
        require(batch.gradedCount()==3 && batch.answers().size()==3,409,"判题结果不完整，未保存");
        long now=System.currentTimeMillis();
        var receipt=s.obj().put("attemptId",attempt).put("studentNo",student).put("courseCode",d.course)
                .put("kpId",d.kp).put("runId",d.run).put("nodeId",d.node).put("correctCount",batch.correctCount())
                .put("total",3).put("finishedAt",Instant.ofEpochMilli(now).toString())
                .put("masteryBefore",batch.answers().get(0).beforeMastery()).put("masteryAfter",batch.answers().get(2).afterMastery());
        var wrong=receipt.putArray("wrongKpIds");
        if (batch.correctCount()<3) wrong.add(d.kp);
        var results=receipt.putArray("results");
        // Freeze the three graded practice items in the student's own receipt. A formal question
        // cannot enter this pool, and neither a start packet nor an unfinished attempt contains keys.
        for (var answer:batch.answers()) {
            var question=bank.get(d.ids.indexOf(answer.questionId()));
            var row=tasks.publicQuestion(question).put("correct",answer.correct())
                    .put("masteryBefore",answer.beforeMastery()).put("masteryAfter",answer.afterMastery())
                    .put("solution",question.getAnswer());
            row.set("studentAnswer",answers.get(answer.questionId()));
            results.add(row);
        }
        if (d.action.startsWith(BountyService.PREFIX)) BountyService.settle(s,student,d.id,receipt,now);
        s.db.update("update t62_drill set submit_key=?, submit_hash=?,attempt_id=?,receipt=?,finished_at=? where drill_id=?",
                input.actionId,digest,attempt,receipt.toString(),now,d.id);
        return receipt;
    }

    JsonNode receipt(String student,String attempt) {
        var rows=s.db.queryForList("select receipt from t62_drill where student_no=? and attempt_id=?",String.class,student,attempt);
        return rows.isEmpty()?null:s.parse(rows.get(0));
    }

    List<JsonNode> recent(String student,String course,String run,String node) {
        String sql="select receipt from t62_drill where student_no=? and course_code=? and receipt is not null";
        Object[] args={student,course};
        if (run!=null) {
            sql+=" and run_id=? and node_id=?";
            args=new Object[]{student,course,run,id(node)};
        }
        return s.db.queryForList(sql+" order by finished_at desc limit 30",String.class,args).stream().map(s::parse).toList();
    }
}
