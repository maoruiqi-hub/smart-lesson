package com.smartcourse.backend.service;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.core.type.TypeReference;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.smartcourse.backend.service.GradingRules.*;

/** Append-only grading events. Task lock serializes version checks, never surrounds a provider call. */
@Service
public class ReviewLedger {
    static final ObjectMapper JSON=new ObjectMapper()
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
        .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
        .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);
    final AiResultRepository rows;
    final LearningTaskRepository tasks;
    final ClassAccess access;
    final TeachingScope scope;
    final KnowledgeBindingService bindings;
    final ExamPublicationService exams;

    ClassAccess access(){return access;}
    TeachingScope scope(){return scope;}
    ExamPublicationService exams(){return exams;}
    KnowledgeBindingService bindings(){return bindings;}
    AiResultRepository rows(){return rows;}
    public ReviewLedger(AiResultRepository rows,LearningTaskRepository tasks,ClassAccess access,TeachingScope scope,
                        KnowledgeBindingService bindings,ExamPublicationService exams){
        this.rows=rows;this.tasks=tasks;this.access=access;this.scope=scope;this.bindings=bindings;this.exams=exams;
    }
    static String encode(Object data){
        try{return JSON.writeValueAsString(data);}catch(Exception ex){throw bad("无法保存评分内容，请检查输入");}
    }
    static JsonNode data(AiResult row){
        try{
            var n=JSON.readTree(row.getResultJson());
            return n.isTextual()?JSON.readTree(n.asText()):n;
        }catch(Exception e){throw bad("评分历史记录读取失败");}
    }
    static Map<String,Object> map(JsonNode node){
        return JSON.convertValue(node,new TypeReference<LinkedHashMap<String,Object>>(){});
    }
    static String target(LearningTask t){return "REVIEW7_"+t.getId();}
    static String type(String kind){return "ADVICE7_"+kind;}
    static boolean kind(AiResult row,String kind){return type(kind).equals(row.getResultType());}
    static BusinessException stale(){return new BusinessException(409,"提交、量规或批改记录已更新，请重新打开后复核。");}
    LearningTask lock(long id){
        tasks.lockTask(id).orElseThrow(ClassAccess::denied);
        return scope.manage(id);
    }
    List<AiResult> entries(LearningTask t){return rows.findByClassIdAndTargetTypeOrderByIdDesc(t.getClassId(),target(t));}
    List<AiResult> entries(Long classId,Collection<LearningTask> list){
        if(list==null||list.isEmpty())return List.of();
        return rows.findByClassIdAndTargetTypeInOrderByIdDesc(classId,list.stream().map(ReviewLedger::target).toList());
    }
    List<AiResult> entries(LearningTask t,long id,long student){
        return rows.findByClassIdAndTargetTypeAndTargetIdAndStudentIdOrderByIdDesc(t.getClassId(),target(t),id,student);
    }
    // Older exam suggestions have no subtotal. Only subjective questions are present in this list.
    static BigDecimal suggestionScore(JsonNode value){
        var questions=value.path("questions");
        if(!questions.isArray())return value.path("score").isNumber()?value.path("score").decimalValue():null;
        if(questions.isEmpty())return null;
        var subtotal=BigDecimal.ZERO;
        for(var question:questions){
            if(!question.path("score").isNumber())return null;
            subtotal=subtotal.add(question.path("score").decimalValue());
        }
        return subtotal;
    }
    // Teacher-only projection. Never copy the private discussion into an approved suggestion.
    static List<Map<String,Object>> rounds(List<AiResult> entries,Set<String> compatible,boolean forModel){
        var rounds=new ArrayList<Map<String,Object>>();
        for(var row:entries){
            if(forModel&&kind(row,"REJECTED"))break;
            if(!kind(row,"SUGGESTED"))continue;
            var meta=data(row);
            if(!compatible.contains(meta.path("version").asText()))continue;
            var value=meta.path("value");
            var score=suggestionScore(value);
            if(score==null)continue;
            var round=new LinkedHashMap<String,Object>();
            round.put("suggestionId",row.getId());
            round.put("teacherNote",meta.path("teacherNote").asText(""));
            round.put("teacherReply",meta.path("teacherReply").asText(""));
            round.put("score",score);
            round.put("overallComment",value.path("overallComment").asText(""));
            if(forModel&&rounds.isEmpty()&&value.path("questions").isArray()){
                var questions=new ArrayList<Map<String,Object>>();
                for(var q:value.path("questions"))
                    questions.add(Map.of("questionId",q.path("questionId").asLong(),
                            "score",q.path("score").decimalValue(),"comment",q.path("comment").asText()));
                round.put("questions",questions);
            }else if(forModel&&rounds.isEmpty()){
                var dimensions=new ArrayList<Map<String,Object>>();
                for(var d:value.path("dimensions"))
                    dimensions.add(Map.of("dimensionCode",d.path("dimensionCode").asText(),
                            "score",d.path("score").decimalValue(),"reason",d.path("reason").asText()));
                round.put("dimensions",dimensions);
            }
            rounds.add(round);
        }
        Collections.reverse(rounds);
        return rounds;
    }
    AiResult add(LearningTask task,Long item,Long sid,String code,Object value){
        var row=new AiResult();row.setClassId(task.getClassId());row.setTargetType(target(task));
        row.setTargetId(item);row.setStudentId(sid);row.setResultType(type(code));
        row.setResultJson(encode(value));row.setCreatedAt(ExamClock.now());row.setUpdatedAt(row.getCreatedAt());
        row.setReviewedBy(access.teacherId());
        if(Set.of("CONFIRMED","REJECTED").contains(code))row.setReviewedAt(row.getCreatedAt());
        row.setStatus(code);return rows.save(row);
    }
    public Rubric get(long tid){return rubric(scope.manage(tid));}
    Rubric rubric(LearningTask task){
        return rows.findFirstByClassIdAndTargetTypeAndResultTypeOrderByIdDesc(task.getClassId(),target(task),type("RUBRIC"))
            .map(row->withVersion(JSON.convertValue(data(row),Rubric.class),row.getId())).orElseGet(GradingRules::defaults);
    }
    static Rubric withVersion(Rubric r,Long id){
        return new Rubric(r.template(),r.enabled(),r.weights(),r.knowledgeNodeIds(),r.requirements(),r.reference(),r.deductions(),r.points(),id);
    }
    @Transactional
    public Rubric save(Long taskId,Rubric r){
        var t=lock(taskId);
        if(!Set.of("HOMEWORK","EXAM").contains(t.getTaskType())||"GRADED".equals(t.getStatus()))
            throw new BusinessException(409,"当前任务不允许调整评分标准");
        if(r==null||!Objects.equals(rubric(t).version(),r.version()))throw stale();
        Map<Long,BigDecimal> allowed=new HashMap<>();
        if("EXAM".equals(t.getTaskType()))
            for(var q:exams.version(t).questions())if(!q.objective())allowed.put(q.id(),q.questionScore());
        checkRubric(r,t.getTotalScore(),allowed);
        bindings.directory().validate(r.knowledgeNodeIds(),List.of(),false);
        return withVersion(r,add(t,t.getId(),null,"RUBRIC",r).getId());
    }
    public Rubric decode(Map<String,Object> input){
        try{
            var node=JSON.valueToTree(input);
            if(!node.path("enabled").isBoolean()||!node.path("weights").isObject())throw bad("请设置权重与辅助批改开关");
            for(var n:node.path("weights"))if(!n.isIntegralNumber())throw bad("权重必须是整数");
            return JSON.convertValue(node,Rubric.class);
        }catch(IllegalArgumentException ex){throw bad("请核对评分标准字段");}
    }
}
