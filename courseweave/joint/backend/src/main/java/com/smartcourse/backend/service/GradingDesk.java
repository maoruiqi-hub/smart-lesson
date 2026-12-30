package com.smartcourse.backend.service;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.core.type.TypeReference;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.math.BigDecimal;
import static com.smartcourse.backend.service.ReviewLedger.*;
import static com.smartcourse.backend.service.GradingRules.*;

@Service
public class GradingDesk {
    final ReviewLedger ledger;
    final GradingEngine engine;
    final TaskSubmissionRepository submissions;
    final ExamAttemptRepository attempts;
    private final TransactionTemplate tx;
    private final String uploads;
    private final Map<String,String> running=new ConcurrentHashMap<>();
    public GradingDesk(ReviewLedger ledger,GradingEngine engine,TaskSubmissionRepository submissions,
            ExamAttemptRepository attempts,TransactionTemplate tx,@Value("${file.upload-dir:uploads}") String uploads){
        this.ledger=ledger;this.engine=engine;this.submissions=submissions;this.attempts=attempts;this.tx=tx;this.uploads=uploads;
    }
    record Work(LearningTask task,long id,long student,GradingEngine.Input input,String version,Set<String> compatible,String revision,
                String occurrence,String submission,String attachment,String warning,boolean confirmed,List<AiResult> entries){
        boolean exam(){return input.scene()==AiScene.EXAM;}
        AiResult latest(String event){return entries.stream().filter(r->kind(r,event)).findFirst().orElse(null);}
        AiResult suggestion(){
            var row=latest("SUGGESTED");
            if(row==null||!compatible.contains(data(row).path("version").asText()))return null;
            var rejected=latest("REJECTED");
            return rejected!=null&&rejected.getId()>row.getId()?null:row;
        }
    }
    public record Review(String revision,Long suggestionId,Map<String,BigDecimal> dimensions,BigDecimal score,
            String comment,String adjustment,boolean share,List<ExamMarking.Mark> answers,Integer examRevision){}
    public record Generation(String teacherNote,String revision,Long suggestionId){}
    private static String key(long tid,long item){return tid+"/"+item;}
    static String digest(Object value){return AiSuggestions.digest(VERSION,encode(value),null);}
    static void writable(LearningTask task){
        if("GRADED".equals(task.getStatus())||"DRAFT".equals(task.getStatus()))
            throw new BusinessException(409,"已发布成绩或尚未发布的任务不能修改评分");
    }
    Work read(long tid,long id){
        var task=ledger.scope().manage(tid);
        var rubric=ledger.rubric(task);
        long uid;String occurrence,submitted,formal,warning="",attachment="";
        GradingEngine.Input input;boolean confirmed;
        if("EXAM".equals(task.getTaskType())){
            var attempt=attempts.findById(id).filter(a->a.getTaskId().equals(tid)&&a.getSubmittedAt()!=null
                &&Objects.equals(a.getPaperId(),task.getPaperId())).orElseThrow(ClassAccess::denied);
            occurrence=attempt.getSubmittedAt().toString();uid=attempt.getStudentId();ledger.access().studentIn(task.getClassId(),uid);
            var paper=ledger.exams().version(task);
            var questions=questions(paper,attempt,rubric);
            input=GradingEngine.examInput(questions,rubric,task.getTotalScore());
            submitted=digest(List.of(id,attempt.getSubmittedAt().toString(),paper.revision(),questions.stream()
                    .map(q->List.of(q.questionId(),q.studentAnswer())).toList()));
            formal=Objects.toString(attempt.getSaveRevision())+attempt.getAnswerJson();
            confirmed="GRADED".equals(attempt.getStatus());
        }else{
            if(!"HOMEWORK".equals(task.getTaskType()))throw bad("只有作业和主观题支持辅助批改");
            var sub=submissions.findById(id).filter(r->r.getTaskId().equals(tid)&&!Boolean.TRUE.equals(r.getDeleted())
                &&r.getSubmitAt()!=null).orElseThrow(ClassAccess::denied);
            occurrence=sub.getSubmitAt().toString();uid=sub.getStudentId();ledger.access().studentIn(task.getClassId(),uid);
            var blocks=AiDocuments.paragraphs(sub.getSubmitText(),"正文第 ");
            AiDocuments.FileInput file=null;
            try{
                file=AiDocuments.load(uploads,sub);
                if(file!=null){
                    attachment=AiSuggestions.digest("attachment","",file);
                    blocks.addAll(file.blocks());
                    if(file.incomplete())warning="附件包含扫描页、图片或未解析的对象。仅展示可读取的内容，请对照原件人工评分。";
                }
            }catch(BusinessException e){warning="附件异常、过长或无法读取，请下载原件人工核对。";}
            if(blocks.isEmpty()&&warning.isEmpty())warning="缺少可核实的正文，请人工查看。";
            var ids=rubric.knowledgeNodeIds().isEmpty()?KnowledgeBindingService.parse(task.getKnowledgeNodeIdsJson()):rubric.knowledgeNodeIds();
            Map<Long,String> nodes=new TreeMap<>();
            var directory=ledger.bindings().directory();
            for(var node:ids){
                if(!directory.valid(node)){warning="评分所需知识点已失效，请检查评分标准。";continue;}
                nodes.put(node,directory.byId().get(node).getNodeName());
            }
            String requirement=Objects.toString(task.getDescription(),"").replaceAll("(?s)<!--TASK_META:.*?-->","").strip();
            input=GradingEngine.reportInput(task.getTaskTitle(),requirement,rubric,task.getTotalScore(),nodes,blocks,file);
            if(input.context().length()>24000)warning="正文或评分要求超出单次分析范围，未截断评分，请人工查看。";
            submitted=digest(Arrays.asList(id,sub.getSubmitAt().toString(),sub.getSubmitText(),sub.getSubmitFileUrl(),sub.getSubmitFileName(),attachment));
            formal=encode(Arrays.asList(sub.getScore(),sub.getTeacherComment(),Objects.toString(sub.getGradedAt())));
            confirmed="GRADED".equals(sub.getStatus());
        }
        var history=ledger.entries(task,id,uid);
        var material=map(AiOutput.object(input.context()));
        material.remove("weights");
        // Provider selection is provenance, not part of the student's work. Verify old
        // digests against the current evidence and the recorded generation route.
        String version=digest(List.of(submitted,material,input.prompt(),warning));
        Set<String> compatible=new HashSet<>();
        compatible.add(version);
        compatible.add(digest(List.of(submitted,material,input.prompt(),engine.provider(input),engine.model(input),warning)));
        for(var event:history){
            var meter=data(event).path("meter");
            if(meter.path("provider").isTextual() && meter.path("model").isTextual())
                compatible.add(digest(List.of(submitted,material,input.prompt(),meter.get("provider").asText(),
                    meter.get("model").asText(),warning)));
        }
        long last=history.stream().filter(r->!kind(r,"FAILED")).mapToLong(AiResult::getId).max().orElse(0);
        String revision=digest(List.of(version,rubric.version(),formal,last,task.getStatus()));
        return new Work(task,id,uid,input,version,Set.copyOf(compatible),revision,occurrence,submitted,attachment,warning,confirmed,history);
    }
    static List<QuestionInput> questions(ExamMarking.Paper paper,ExamAttempt attempt,Rubric rubric){
        try{
            Map<Long,String> answers=new HashMap<>();
            var array=JSON.readTree(attempt.getAnswerJson());
            if(array==null||!array.isArray())throw stale();
            for(var n:array){
                long q=AiOutput.id(n,"questionId");
                if(!n.path("answer").isTextual()||answers.put(q,n.get("answer").asText())!=null)throw stale();
            }
            var list=new ArrayList<QuestionInput>();
            int questionNumber=0;
            for(var q:paper.questions()){
                questionNumber++;
                if(q.objective())continue;
                if(!answers.containsKey(q.id())||q.stem()==null||q.stem().isBlank()||q.questionScore()==null
                    ||q.questionScore().signum()<=0)throw stale();
                list.add(new QuestionInput(q.id(),q.questionType(),q.stem(),q.answerJson(),q.analysis(),answers.get(q.id()),
                        q.questionScore(),q.knowledgeNodeIds(),q.knowledgeNodeNames(),rubric.points().getOrDefault(q.id(),List.of()),questionNumber));
            }
            if(list.isEmpty())throw bad("本卷没有需要人工评阅的题目。");
            return list;
        }catch(java.io.IOException|IllegalArgumentException ex){throw stale();}
    }
    static Map<String,Object> current(Work w){
        var row=w.suggestion();
        if(row==null)return Map.of();
        var meta=data(row);
        var value=map(meta.get("value"));
        value.put("suggestionId",row.getId());
        if(w.exam()){
            value.put("score",suggestionScore(meta.path("value")));
        }else{
            var r=w.input.rubric();
            var dims=JSON.convertValue(value.get("dimensions"),new TypeReference<List<Dimension>>(){});
            Map<String,BigDecimal> scores=new HashMap<>();
            value.put("dimensions",dims.stream().map(d->{
                scores.put(d.dimensionCode(),d.score());
                int weight=r.weights().get(d.dimensionCode());
                return new Dimension(d.dimensionCode(),d.dimensionName(),d.score(),weight,
                    contribution(d.score(),weight,w.input.max()),d.reason(),d.strengths(),d.issues(),d.evidence(),d.location(),d.improvement());
            }).toList());
            var score=weighted(scores,r.weights(),w.input.max());
            value.put("score",score);value.put("suggestedScore",score);
            value.put("reweighted",meta.path("rubric").path("version").asLong()!=r.version());
            value.put("rubricVersion",r.version());
        }
        return value;
    }
    public Map<String,Object> details(long tid,long item){
        Work w=read(tid,item);
        Map<String,Object> view=new LinkedHashMap<>();
        var rows=w.entries;
        var suggestion=current(w);
        var latest=rows.stream().filter(r->!kind(r,"FAILED")).findFirst().orElse(null);
        boolean expired=latest!=null&&!w.compatible.contains(data(latest).path("version").asText());
        String state="GRADED".equals(w.task.getStatus())?"PUBLISHED":w.confirmed?"CONFIRMED":expired?"STALE":
            latest!=null&&kind(latest,"REJECTED")?"REJECTED":!suggestion.isEmpty()?"SUGGESTED":
            !rows.isEmpty()&&kind(rows.get(0),"FAILED")?"FAILED":"PENDING";
        view.put("state",running.getOrDefault(key(tid,item),state));view.put("revision",w.revision);
        view.put("rubric",w.input.rubric());view.put("blocks",w.input.blocks());view.put("scope",w.input.scope());
        view.put("aiConfigured",w.input.local() || engine.router.configured(w.input.scene()));
        view.put("warning",w.warning);view.put("suggestion",suggestion);
        view.put("rounds",rounds(rows,w.compatible,false));
        // New AI suggestions do not replace a teacher's saved work or inherit consent to share it.
        var lastReview=rows.stream().filter(r->kind(r,"DRAFT")||kind(r,"CONFIRMED")||kind(r,"REJECTED")).findFirst().orElse(null);
        if(!w.confirmed&&lastReview!=null&&kind(lastReview,"DRAFT")){
            var draft=data(lastReview);
            if(w.compatible.contains(draft.path("version").asText())&&w.input.rubric().version()==draft.path("rubric").path("version").asLong()){
                var review=map(draft.path("review"));
                if(!Objects.equals(draft.path("review").path("suggestionId").asLong(0),suggestion.getOrDefault("suggestionId",0L))){
                    review.remove("suggestionId");
                    review.put("share",false);
                }
                view.put("draft",review);
            }
        }
        if(w.confirmed&&w.latest("CONFIRMED")!=null&&w.occurrence.equals(data(w.latest("CONFIRMED")).path("submittedAt").asText()))
            view.put("confirmed",map(data(w.latest("CONFIRMED")).path("review")));
        view.put("history",rows.stream().limit(40).map(r->Map.of("id",r.getId(),"time",r.getCreatedAt(),"state",r.getStatus(),
            "current",w.compatible.contains(data(r).path("version").asText()),"teacherId",r.getReviewedBy())).toList());
        return view;
    }
    public Map<String,Object> history(long tid,long id,long event){
        var w=read(tid,id);
        var row=w.entries.stream().filter(r->r.getId()==event).findFirst().orElseThrow(ClassAccess::denied);
        var data=map(data(row));data.remove("version");data.remove("submission");data.remove("attachment");return data;
    }
    public boolean usesDify(boolean exam){
        return engine.router.provider(exam?AiScene.EXAM:AiScene.HOMEWORK)==AiRouter.Provider.DIFY;
    }
    public Map<String,Object> advice(long tid,long id,boolean lookup,boolean force){
        if(lookup)return current(read(tid,id));
        return generate(tid,id,force,null);
    }
    public Map<String,Object> generateForTeacher(long tid,long id,boolean force,Generation request){
        // Older report and exam clients send either an empty body or {}.
        if(request==null||request.teacherNote()==null&&request.revision()==null&&request.suggestionId()==null)
            return generate(tid,id,force,null);
        if(request.teacherNote()!=null&&request.teacherNote().length()>1000)throw bad("教师点评不能超过 1000 字。");
        return generate(tid,id,force,null,request);
    }
    Map<String,Object> generate(long tid,long id,boolean force,String planned){
        return generate(tid,id,force,planned,null);
    }
    private Map<String,Object> generate(long tid,long id,boolean force,String planned,Generation request){
        var t=ledger.scope().manage(tid);
        String key=key(tid,id);
        if(running.putIfAbsent(key,"PARSING")!=null)throw new BusinessException(409,"该提交正在批改，请勿重复发起。");
        Work prepared=null;
        AiRouter.Meter[] measured={null};
        try{
            Work w=read(tid,id);prepared=w;
            if(planned!=null&&!planned.equals(w.revision))throw stale();
            writable(w.task);
            if(w.confirmed)throw new BusinessException(409,"本次提交已确认，不再重复生成。");
            var previous=w.suggestion();
            String note="";
            if(request!=null){
                if(!w.revision.equals(request.revision())||!Objects.equals(request.suggestionId(),previous==null?null:previous.getId()))throw stale();
                note=Objects.toString(request.teacherNote(),"").strip();
            }
            if(!force&&note.isEmpty()&&previous!=null)return current(w);
            if(!w.input.rubric().enabled())throw new BusinessException(409,"教师未启用辅助批改。");
            if(!w.warning.isEmpty())throw new BusinessException(422,w.warning);
            if(w.input.max()==null||w.input.max().signum()<=0)throw bad("请检查任务满分");
            running.put(key,"GENERATING");
            var input=request==null?w.input:GradingEngine.interactive(w.input,note,rounds(w.entries,w.compatible,true));
            var result=engine.run(input,m->measured[0]=m);
            var value=new LinkedHashMap<>(result.value());
            var reply=value.remove("teacherReply");
            var data=metadata(w);
            if(request!=null){
                data.put("teacherNote",note);
                data.put("teacherReply",Objects.toString(reply,""));
                if(previous!=null)data.put("previousSuggestionId",previous.getId());
            }
            data.put("value",value);data.put("meter",result.meter());
            return tx.execute(status->{
                ledger.lock(tid);
                var latest=read(tid,id);
                if(!latest.revision.equals(w.revision)||latest.confirmed)throw stale();
                var row=ledger.add(latest.task,id,w.student,"SUGGESTED",data);
                var response=new LinkedHashMap<>(value);response.put("suggestionId",row.getId());
                return response;
            });
        }catch(BusinessException ex){
            if(prepared!=null&&ex.getCode()!=409){
                var failed=prepared;
                var failure=metadata(failed);
                failure.put("errorCode",ex.getCode());
                failure.put("meter",measured[0]);
                failure.put("stage",measured[0]==null?"INPUT":measured[0].usage()!=null?"VALIDATION":"PROVIDER_OR_VALIDATION");
                tx.executeWithoutResult(s->ledger.add(t,id,failed.student,"FAILED",failure));
            }
            throw ex;
        }finally{running.remove(key);}
    }
    private static Map<String,Object> metadata(Work w){
        var meta=new LinkedHashMap<String,Object>();
        meta.put("submittedAt",w.occurrence);meta.put("version",w.version);meta.put("submission",w.submission);meta.put("attachment",w.attachment);
        meta.put("rubric",w.input.rubric());meta.put("promptVersion",VERSION);
        return meta;
    }
    public void review(long tid,long id,String action,Review r,Consumer<Boolean> save){
        tx.executeWithoutResult(status->{
            var t=ledger.lock(tid);writable(t);
            var w=read(tid,id);
            if(r==null||!w.revision.equals(r.revision()))throw stale();
            if(!Set.of("DRAFT","REJECTED","CONFIRMED").contains(action))throw bad("未知复核操作");
            if(w.confirmed&&!"CONFIRMED".equals(action))throw stale();
            var suggestion=w.suggestion();
            if(r.suggestionId()!=null&&(suggestion==null||!r.suggestionId().equals(suggestion.getId())))throw stale();
            var meta=metadata(w);
            if("REJECTED".equals(action)&&(r.suggestionId()==null||suggestion==null))throw stale();
            if(!"REJECTED".equals(action)){
                if(r.comment()!=null&&r.comment().length()>2000||r.adjustment()!=null&&r.adjustment().length()>500)
                    throw bad("评语或调整说明过长");
                if(!w.exam()){
                    if(r.dimensions()!=null&&!r.dimensions().isEmpty()){
                        var total=weighted(r.dimensions(),w.input.rubric().weights(),w.input.max());
                        meta.put("weighted",total);
                        if("CONFIRMED".equals(action)&&r.score()!=null&&total.compareTo(r.score())!=0
                            &&(r.adjustment()==null||r.adjustment().isBlank()))throw bad("最终分与加权分不同，请填写调整说明。");
                    }else if(r.share())throw bad("公开四维明细前请完整复核四项评分。");
                    if(r.score()!=null||"CONFIRMED".equals(action))GradePublicationService.validateMark(r.score(),w.input.max());
                }
                meta.put("review",r);
                if(r.share()&&r.suggestionId()!=null)meta.put("approved",current(w));
                if("CONFIRMED".equals(action))save.accept(w.exam());
            }
            ledger.add(t,id,w.student,action,meta);
        });
    }
}
