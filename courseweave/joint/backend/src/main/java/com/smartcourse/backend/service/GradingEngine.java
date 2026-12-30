package com.smartcourse.backend.service;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import static com.smartcourse.backend.service.GradingRules.*;
import static com.smartcourse.backend.service.ReviewLedger.*;

/** The same request builder and parser are used by production, loopback tests and the opt-in smoke. */
@Service
public class GradingEngine {
    final AiRouter router;
    public GradingEngine(AiRouter router){this.router=router;}
    record Input(AiScene scene,String prompt,String context,Rubric rubric,BigDecimal max,
                 List<AiDocuments.Block> blocks,Map<Long,String> nodes,String scope,
                 List<QuestionInput> questions,AiDocuments.FileInput file,boolean local,boolean interactive){}
    record Result(Map<String,Object> value,AiRouter.Meter meter){}
    static Input reportInput(String title,String requirement,Rubric r,BigDecimal max,Map<Long,String> nodes,
                             List<AiDocuments.Block> blocks,AiDocuments.FileInput file){
        var data=new LinkedHashMap<String,Object>();
        data.put("taskTitle",title);data.put("requirement",requirement);data.put("totalScore",max);
        data.put("requirements",r.requirements());data.put("reference",r.reference());data.put("deductions",r.deductions());
        data.put("weights",r.weights());data.put("knowledgePoints",nodes.entrySet().stream().map(e->
            Map.of("knowledgeNodeId",e.getKey(),"name",e.getValue())).toList());
        String range=(file==null?"提交正文":"提交正文及附件可提取文字")+" · "+blocks.size()+" 处";
        data.put("analysisScope",range);data.put("submitText",blocks);
        return new Input(AiScene.HOMEWORK,REPORT,encode(data),r,max,blocks,nodes,range,List.of(),file,false,false);
    }
    // Build a transient request after the submission/version check. Never truncate original evidence.
    static Input interactive(Input base,String teacherNote,List<Map<String,Object>> reviewHistory){
        boolean exam=base.scene()==AiScene.EXAM;
        if((!exam&&base.scene()!=AiScene.HOMEWORK)||base.interactive())throw bad("请从原始提交发起交互批改。");
        String note=Objects.toString(teacherNote,"").strip();
        if(note.length()>1000)throw bad("教师点评最多 1000 字。");
        if(base.local())return base;
        var material=AiOutput.object(base.context());
        // The UI uses full-paper positions. Keep those separate from grading IDs and out of the legacy version digest.
        var numbers=new HashMap<Long,Integer>();
        if(exam){
            int index=0;
            for(var q:base.questions()){
                index++;
                if(!q.studentAnswer().isBlank())numbers.put(q.questionId(),q.questionNumber()>0?q.questionNumber():index);
            }
            for(var q:material.path("questions"))
                ((com.fasterxml.jackson.databind.node.ObjectNode)q).put("questionNumber",numbers.get(q.path("questionId").asLong()));
        }
        var data=map(material);
        data.put("teacherNote",note);
        var history=new ArrayList<Map<String,Object>>();
        data.put("reviewHistory",history);
        for(int i=Math.max(0,reviewHistory.size()-3);i<reviewHistory.size();i++){
            var row=reviewHistory.get(i);
            var summary=new LinkedHashMap<String,Object>();
            summary.put("teacherNote",excerpt(row.get("teacherNote"),500));
            summary.put("teacherReply",excerpt(row.get("teacherReply"),500));
            summary.put("score",row.get("score"));
            summary.put("overallComment",excerpt(row.get("overallComment"),300));
            if(i==reviewHistory.size()-1){
                if(!exam&&row.get("dimensions") instanceof List<?> dims&&!dims.isEmpty())summary.put("dimensions",dims);
                if(exam&&row.get("questions") instanceof List<?> rows){
                    var previous=new ArrayList<Map<String,Object>>();
                    for(var item:rows){
                        if(item instanceof Map<?,?> q&&q.get("questionId") instanceof Number id
                            &&numbers.containsKey(id.longValue())&&q.get("score") instanceof Number score){
                            previous.add(Map.of("questionId",id.longValue(),"score",score,"comment",excerpt(q.get("comment"),140)));
                        }
                    }
                    summary.put("questions",previous);
                }
            }
            history.add(summary);
        }
        String context=encode(data);
        while(context.length()>base.scene().input&&history.size()>1){
            history.remove(0);
            context=encode(data);
        }
        if(context.length()>base.scene().input)
            throw bad("原文与点评超出单次分析范围，请精简点评或人工评分。");
        String prompt=base.prompt()+(exam?EXAM_DIALOGUE:DIALOGUE+"始终返回完整四维评分。");
        return new Input(base.scene(),prompt,context,base.rubric(),base.max(),base.blocks(),
                base.nodes(),base.scope(),base.questions(),base.file(),false,true);
    }
    private static String excerpt(Object value,int limit){
        String text=Objects.toString(value,"");
        return text.codePointCount(0,text.length())<=limit?text:text.substring(0,text.offsetByCodePoints(0,limit-1))+"…";
    }
    static Input examInput(List<QuestionInput> questions,Rubric r,BigDecimal max){
        var toMark=questions.stream().filter(q->!q.studentAnswer().isBlank()).toList();
        var data=Map.of("questions",toMark,"requirements",r.requirements(),"deductions",r.deductions(),"reference",r.reference());
        return new Input(AiScene.EXAM,SHORT,encode(data),r,max,List.of(),Map.of(),"主观题静态评阅",questions,null,toMark.isEmpty(),false);
    }
    String provider(Input in){return in.local()?"LOCAL":router.provider(in.scene()).name();}
    String model(Input in){return in.local()?"empty":router.model(in.scene(),router.provider(in.scene()));}
    Result run(Input in){return run(in,m->{});}
    Result run(Input in,java.util.function.Consumer<AiRouter.Meter> usage){
        AiRouter.Meter[] meter={new AiRouter.Meter(provider(in),model(in),0,null)};
        var upload=router.provider(in.scene())==AiRouter.Provider.DIFY?in.file():null;
        String prompt=in.prompt()+(router.provider(in.scene())==AiRouter.Provider.GEMINI?"":"\n仅输出符合以下结构的 JSON "+in.scene().schema);
        String response=in.local()?null:router.generate(in.scene(),prompt,in.context(),upload,null,m->{meter[0]=m;usage.accept(m);});
        var value=in.scene()==AiScene.EXAM?exam(response,in.questions(),in.interactive()):
                report(response,in.rubric(),in.max(),in.blocks(),in.nodes(),in.scope(),in.interactive());
        return new Result(value,meter[0]);
    }
}
