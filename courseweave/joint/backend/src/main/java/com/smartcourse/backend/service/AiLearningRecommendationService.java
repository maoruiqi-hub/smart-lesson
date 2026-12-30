package com.smartcourse.backend.service;

import com.smartcourse.backend.repository.*;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class AiLearningRecommendationService {
    private static final String SYSTEM_PROMPT = """
            你是文枢智慧课程平台的个性化学习内容推荐助手。
            请根据学生已公布成绩、知识点掌握度和课程资源，
            生成学生可执行的个性化学习建议。
            只根据提供的记录分析，不要把无数据解释为未学习。只在提供了视频资源且有观看记录时讨论视频学习。
            任务列表仅供复习选题，不代表欠交。不得推断提交情况或要求再次提交。比较成绩只看百分比，不把原始分当作百分制。仅描述有数据的薄弱点，不能推断哪些章节掌握较好。最多推荐两项任务，列出两条可执行的复习动作，面向学生，不展示内部编号。
            推荐必须基于输入中的真实任务、资源和知识点，不要编造不存在的 resourceId 或 taskId。
            weakPoints 仅使用输入知识点的原名，无证据时返回空数组。只输出 JSON，不要 Markdown，不要解释，不要代码块。
            JSON 格式：
            {"summary":"一句话概述","priority":"最优先处理建议",
             "weakPoints":["知识点"],
             "resources":[{"resourceId":1,"title":"资源标题","type":"VIDEO","reason":"推荐原因"}],
             "tasks":[{"taskId":1,"title":"任务标题","reason":"建议原因"}],
             "actions":["可执行学习动作"]}
            """;

    private final AiRouter router;
    private final AiSuggestions history;
    private final GradebookService book;
    private final KnowledgeMasteryService mastery;
    private final VideoInsights videos;
    private final CourseResourceRepository resources;
    private final LearningTaskRepository tasks;
    private final PythonCourseService course;

    public AiLearningRecommendationService(AiRouter router,AiSuggestions history,GradebookService book,
            KnowledgeMasteryService mastery,VideoInsights videos,CourseResourceRepository resources,
            LearningTaskRepository tasks,PythonCourseService course){
        this.router=router;this.history=history;this.book=book;this.mastery=mastery;this.videos=videos;
        this.resources=resources;this.tasks=tasks;this.course=course;
    }
    public Map<String,Object> generateRecommendation(Long classId,Long studentId){
        var context=DirectModelClient.JSON.createObjectNode();
        context.put("course","Python");
        var grades=context.putArray("grades");
        book.studentRelease(classId,studentId).records().stream()
            .sorted(Comparator.comparing(com.smartcourse.backend.entity.GradeItem::getTaskId).reversed())
            .limit(30).forEach(g->grades.addObject().put("taskId",g.getTaskId()).put("score",g.getScore())
                    .put("totalScore",g.getTotalScore()).put("outcome",g.getOutcome()));
        for(var grade:grades){
            var maximum=grade.path("totalScore");
            if(maximum.isNumber() && maximum.decimalValue().signum()>0 && grade.path("score").isNumber())
                ((com.fasterxml.jackson.databind.node.ObjectNode)grade).put("percent",grade.get("score").decimalValue()
                    .movePointRight(2).divide(maximum.decimalValue(),1,java.math.RoundingMode.HALF_UP));
        }
        var points=context.putArray("knowledgePoints");
        Set<String> names=new HashSet<>();
        mastery.dashboard(new KnowledgeMasteryService.Scope(classId,studentId,null)).nodes().stream()
            .filter(m->m.stats().average()!=null).sorted(Comparator.comparing(m->m.stats().average()))
            .limit(30).forEach(m->{
                points.addObject().put("knowledgeNodeId",m.id()).put("name",m.name()).put("mastery",m.stats().average());names.add(m.name());
            });
        var video=videos.overview(new VideoInsights.Scope(classId,null,null,studentId,null,null,null,null));
        if(video.meanCoverage()!=null)context.putObject("videos").put("meanCoverage",video.meanCoverage()).put("completed",video.completed());
        Map<Long,Map<String,Object>> availableTasks=new TreeMap<>(),availableResources=new TreeMap<>();
        var now=ExamClock.now();
        for(var t:tasks.findByClassIdAndDeletedFalse(classId)){
            if(t.getStatus()==null||"DRAFT".equals(t.getStatus())||t.getStartAt()!=null&&t.getStartAt().isAfter(now)
                    ||t.getCatalogNodeId()!=null&&!course.chapterPublished(t.getCatalogNodeId()))continue;
            availableTasks.put(t.getId(),Map.of("taskId",t.getId(),"title",t.getTaskTitle()));
        }
        for(var r:resources.findByClassIdAndDeletedFalse(classId)){
            if(r.getCatalogNodeId()!=null&&!course.chapterPublished(r.getCatalogNodeId()))continue;
            availableResources.put(r.getId(),Map.of("resourceId",r.getId(),"title",r.getResourceTitle(),"type",r.getResourceType()));
        }
        while(availableResources.size()>30)availableResources.remove(availableResources.keySet().iterator().next());
        while(availableTasks.size()>30)availableTasks.remove(availableTasks.keySet().iterator().next());
        context.set("tasks",DirectModelClient.JSON.valueToTree(availableTasks.values()));
        context.set("resources",DirectModelClient.JSON.valueToTree(availableResources.values()));
        String input;
        try{
            input=DirectModelClient.JSON.writer().with(com.fasterxml.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                    .writeValueAsString(DirectModelClient.JSON.convertValue(context,Map.class));
        }catch(Exception ex){throw AiErrors.invalid();}
        return history.resolve(AiScene.RECOMMENDATION,classId,studentId,studentId,AiSuggestions.digest(SYSTEM_PROMPT,input,null),()->{
            if(grades.isEmpty() && points.isEmpty()){
                return Map.of("summary","暂无已公布的成绩和知识点记录，暂时无法判断薄弱点。",
                    "priority","先完成一次练习，待成绩公布后再生成个性化建议。",
                    "actions",List.of("选择本章一道例题，先预测输出，再核对实际结果。"),
                    "weakPoints",List.of(),"resources",List.of(),"tasks",List.of());
            }
            var root=AiOutput.object(router.generate(AiScene.RECOMMENDATION,SYSTEM_PROMPT,input));
            if(root.has("knowledgeNodeIds")||root.has("knowledgeNodeId"))throw AiErrors.invalid();
            var weak=AiOutput.strings(root,"weakPoints",20);
            if(!names.containsAll(weak))throw AiErrors.invalid();
            return Map.of("summary",AiOutput.text(root,"summary",1400),"priority",AiOutput.text(root,"priority",800),
                    "actions",AiOutput.strings(root,"actions",12),"weakPoints",weak,
                    "resources",checked(root,"resources","resourceId",availableResources),
                    "tasks",checked(root,"tasks","taskId",availableTasks));
        });
    }
    static List<Map<String,Object>> checked(com.fasterxml.jackson.databind.JsonNode root,String field,String key,
                                            Map<Long,Map<String,Object>> allowed){
        var result=new ArrayList<Map<String,Object>>();
        var seen=new HashSet<Long>();
        for(var node:AiOutput.array(root,field,12)){
            long id=AiOutput.id(node,key);
            if(!seen.add(id)||!allowed.containsKey(id)||node.has("url")||node.has("fileUrl"))throw AiErrors.invalid();
            var value=new LinkedHashMap<>(allowed.get(id));
            value.put("reason",AiOutput.text(node,"reason",800));result.add(value);
        }
        return result;
    }
}
