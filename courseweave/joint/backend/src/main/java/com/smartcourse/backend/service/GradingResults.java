package com.smartcourse.backend.service;
import com.fasterxml.jackson.databind.JsonNode;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.math.BigDecimal;
import static com.smartcourse.backend.service.ReviewLedger.*;
import static com.smartcourse.backend.service.GradingRules.*;
import static com.smartcourse.backend.service.GradeWorkbook.row;

@Service
@Transactional(readOnly=true)
public class GradingResults {
    private final ReviewLedger ledger;
    private final GradebookService book;
    private final VideoCatalog videos;
    private final CourseResourceRepository resources;
    private final CourseChapterRepository chapters;
    public GradingResults(ReviewLedger ledger, GradebookService book, VideoCatalog videos,
                          CourseResourceRepository resources,CourseChapterRepository chapters){
        this.ledger=ledger;this.book=book;this.videos=videos;this.resources=resources;this.chapters=chapters;
    }
    private static boolean matches(JsonNode meta,Object time){
        return time!=null&&time.toString().equals(meta.path("submittedAt").asText());
    }
    public Map<String,Object> feedback(long tid){
        long uid=ledger.access().studentId();
        var task=ledger.scope().read(tid);
        var out=new LinkedHashMap<>(book.record(task.getClassId(),tid,uid));
        if(task.getCatalogNodeId()!=null)chapters.findById(task.getCatalogNodeId()).filter(c->!Boolean.TRUE.equals(c.getDeleted()))
            .ifPresent(c->out.put("chapter",c.getTitle()));
        if(!(out.get("sourceId") instanceof Long id)||out.get("score")==null)return out;
        var row=ledger.entries(task,id,uid).stream().filter(r->kind(r,"CONFIRMED")).findFirst().orElse(null);
        if(row==null)return out;
        var meta=data(row);
        var review=meta.path("review");
        if(!matches(meta,out.get("submittedAt"))||!review.path("share").asBoolean())return out;
        var approved=meta.path("approved");
        Set<Long> weak=new LinkedHashSet<>();
        if("EXAM".equals(task.getTaskType())){
            var points=new ArrayList<Map<String,Object>>();
            JsonNode visible=JSON.valueToTree(out.get("questions"));
            for(var q:visible){
                if(q.path("score").decimalValue().compareTo(q.path("maxScore").decimalValue())<0)
                    q.path("knowledgeNodeIds").forEach(n->weak.add(n.asLong()));
                for(var a:approved.path("questions")){
                    if(a.path("questionId").asLong()!=q.path("questionId").asLong()
                            ||a.path("score").decimalValue().compareTo(q.path("score").decimalValue())!=0)continue;
                    int i=0;
                    // Never echo model text or rubrics which could disclose an unreleased answer.
                    for(var point:a.path("gradingPoints")){
                        points.add(Map.of("questionId",q.path("questionId").asLong(),"name","得分点 "+(++i),
                                "score",point.path("score").decimalValue(),"maxScore",point.path("maxScore").decimalValue()));
                    }
                }
            }
            out.put("points",points);
        }else if(meta.has("weighted")){
            var dims=new ArrayList<Map<String,Object>>();
            for(var code:CODES){
                Map<String,Object> d=new LinkedHashMap<>();
                d.put("dimensionName",NAMES.get(CODES.indexOf(code)));
                d.put("score",review.path("dimensions").path(code).decimalValue());
                d.put("weight",meta.path("rubric").path("weights").path(code).asInt());
                for(var item:approved.path("dimensions"))if(code.equals(item.path("dimensionCode").asText())){
                    for(var k:List.of("reason","improvement","strengths","issues"))d.put(k,item.path(k).asText());
                }
                dims.add(d);
            }
            out.put("dimensions",dims);out.put("weighted",meta.path("weighted").decimalValue());
            var coverage=new ArrayList<Map<String,Object>>();
            for(var k:approved.path("knowledgePoints")){
                long node=k.path("knowledgeNodeId").asLong();
                if(!"CORRECT".equals(k.path("coverageStatus").asText()))weak.add(node);
                coverage.add(Map.of("knowledgeNodeId",node,"name",k.path("knowledgeNodeName").asText(),
                        "status",k.path("correctness").asText(),"suggestion",k.path("suggestion").asText()));
            }
            out.put("coverage",coverage);
            for(var key:List.of("strengths","issues","improvements")){
                var items=new ArrayList<String>();
                for(var n:approved.path(key))if(items.size()<4)items.add(n.asText());
                out.put(key,items);
            }
        }
        out.put("resources",recommend(task.getClassId(),uid,weak));
        return out;
    }
    private List<Map<String,Object>> recommend(Long cid,long uid,Set<Long> ids){
        if(ids.isEmpty())return List.of();
        var items=new ArrayList<Map<String,Object>>();
        for(var a:videos.context(cid,uid).assets().values()){
            var m=a.markers().stream().filter(v->ids.contains(v.nodeId())).findFirst();
            if(m.isEmpty()&&a.nodes().stream().noneMatch(n->ids.contains(n.id())))continue;
            var item=new LinkedHashMap<String,Object>();
            item.put("video",true);item.put("asset",a.key());item.put("title",a.title());
            m.ifPresent(v->{item.put("start",v.start());item.put("end",v.end());item.put("node",v.name());});
            items.add(item);
            if(items.size()==3)break;
        }
        for(var r:resources.findByClassIdAndDeletedFalse(cid)){
            if("VIDEO".equals(r.getResourceType())||!ledger.scope().canReadResource(r))continue;
            if(KnowledgeBindingService.parse(r.getKnowledgeNodeIdsJson()).stream().anyMatch(ids::contains))
                items.add(Map.of("asset","RESOURCE:"+r.getId(),"title",r.getResourceTitle()));
            if(items.size()>=4)break;
        }
        return items;
    }
    public record ItemRow(Long id,String name,String number,String status,BigDecimal score,String comment,
                          boolean suggested,boolean confirmed,Map<String,BigDecimal> dimensions){}
    public record Stats(List<ItemRow> items,long submitted,long suggested,long confirmed,long pending,
                        Map<String,Double> averages,Map<String,Integer> weak){}
    public Stats stats(long tid){return collect(tid,null);}

    // Aggregate by stable node id, only for the confirmed version of the current submission.
    Map<Long,Map<String,BigDecimal>> coverage(long tid){
        var counts=new LinkedHashMap<Long,Map<String,BigDecimal>>();
        collect(tid,counts);
        return counts;
    }

    record TaskCoverage(Map<Long,Map<String,BigDecimal>> nodes,int unlinkedConfirmed) {}

    // Batch-read class roster and grading ledger once across all visible homework tasks to avoid N+1 queries.
    Map<Long,TaskCoverage> coverageByTask(Long classId,List<LearningTask> homeworkTasks){
        var result=new LinkedHashMap<Long,TaskCoverage>();
        if(homeworkTasks==null||homeworkTasks.isEmpty())return result;
        var filter=new GradebookService.Filter(null,"HOMEWORK",null,null,null,null,null,null,null,null);
        var people=book.read(classId,filter,true).students();
        Map<String,Map<Long,List<AiResult>>> byTask=new HashMap<>();
        for(var r:ledger.entries(classId,homeworkTasks)){
            if(r.getStudentId()==null)continue;
            byTask.computeIfAbsent(r.getTargetType(),x->new HashMap<>())
                .computeIfAbsent(r.getTargetId(),x->new ArrayList<>()).add(r);
        }
        Map<Long,Map<Long,GradebookService.Entry>> entriesByTask=new HashMap<>();
        for(var student:people){
            if(student.records()==null)continue;
            for(var e:student.records())
                entriesByTask.computeIfAbsent(e.taskId(),x->new HashMap<>()).put(student.studentId(),e);
        }
        for(var task:homeworkTasks){
            var counts=new LinkedHashMap<Long,Map<String,BigDecimal>>();
            int unlinkedConfirmed=0;
            var taskEntries=entriesByTask.getOrDefault(task.getId(),Map.of());
            var history=byTask.getOrDefault(target(task),Map.of());
            for(var student:people){
                var e=taskEntries.get(student.studentId());
                if(e==null||e.submittedAt()==null||e.sourceId()==null||e.score()==null)continue;
                boolean covered=false;
                for(var event:history.getOrDefault(e.sourceId(),List.of())){
                    if(!student.studentId().equals(event.getStudentId()))continue;
                    var meta=data(event);
                    if(!matches(meta,e.submittedAt()))continue;
                    if(kind(event,"CONFIRMED")){
                        if(meta.has("weighted")){
                            var recorded=new HashSet<Long>();
                            for(var k:meta.path("approved").path("knowledgePoints")){
                                long node=k.path("knowledgeNodeId").asLong();
                                if(node<=0||!recorded.add(node))continue;
                                var grouped=counts.computeIfAbsent(node,x->new TreeMap<>());
                                grouped.merge(k.path("coverageStatus").asText(),BigDecimal.ONE,BigDecimal::add);
                                for(var code:CODES){
                                    var score=meta.path("review").path("dimensions").path(code);
                                    if(score.isNumber()){
                                        grouped.merge(code,score.decimalValue(),BigDecimal::add);
                                        grouped.merge(code+"Count",BigDecimal.ONE,BigDecimal::add);
                                    }
                                }
                            }
                            covered=!recorded.isEmpty();
                        }
                        break;
                    }
                }
                if(!covered)unlinkedConfirmed++;
            }
            result.put(task.getId(),new TaskCoverage(counts,unlinkedConfirmed));
        }
        return result;
    }
    private Stats collect(long tid,Map<Long,Map<String,BigDecimal>> counts){
        var task=ledger.scope().manage(tid);
        var filter=new GradebookService.Filter(null,null,tid,null,null,null,null,null,null,null);
        var people=book.read(task.getClassId(),filter,true).students();
        Map<Long,List<AiResult>> history=new HashMap<>();
        for(var r:ledger.entries(task))if(r.getStudentId()!=null)
            history.computeIfAbsent(r.getTargetId(),x->new ArrayList<>()).add(r);
        var items=new ArrayList<ItemRow>();
        var weak=new TreeMap<String,Integer>();
        for(var student:people){
            var e=student.record();
            if(e==null||e.submittedAt()==null||e.sourceId()==null)continue;
            boolean suggested=false,confirmed=e.score()!=null;
            String status=null;
            var dimensions=new LinkedHashMap<String,BigDecimal>();
            boolean rejected=false,reviewed=false;
            for(var event:history.getOrDefault(e.sourceId(),List.of())){
                if(!student.studentId().equals(event.getStudentId()))continue;
                var meta=data(event);
                if(!matches(meta,e.submittedAt()))continue;
                if(status==null)status=event.getStatus();
                if(kind(event,"REJECTED"))rejected=true;
                if(kind(event,"SUGGESTED")&&!rejected)suggested=true;
                if(confirmed&&!reviewed&&kind(event,"CONFIRMED")){
                    reviewed=true;
                    if(meta.has("weighted"))for(var code:CODES)
                        dimensions.put(code,meta.path("review").path("dimensions").path(code).decimalValue());
                    if(counts!=null && meta.has("weighted")){
                        var recorded=new HashSet<Long>();
                        for(var k:meta.path("approved").path("knowledgePoints")){
                            long node=k.path("knowledgeNodeId").asLong();
                            if(node<=0||!recorded.add(node))continue;
                            var grouped=counts.computeIfAbsent(node,x->new TreeMap<>());
                            grouped.merge(k.path("coverageStatus").asText(),BigDecimal.ONE,BigDecimal::add);
                            for(var code:CODES){
                                var score=meta.path("review").path("dimensions").path(code);
                                if(score.isNumber()){
                                    grouped.merge(code,score.decimalValue(),BigDecimal::add);
                                    grouped.merge(code+"Count",BigDecimal.ONE,BigDecimal::add);
                                }
                            }
                        }
                    }
                    for(var k:meta.path("approved").path("knowledgePoints"))
                        if(Set.of("MISSING","ERROR","PARTIAL").contains(k.path("coverageStatus").asText()))
                            weak.merge(k.path("knowledgeNodeName").asText(),1,Integer::sum);
                }
            }
            items.add(new ItemRow(e.sourceId(),student.name(),student.studentNo(),e.published()?"PUBLISHED":
                confirmed?"CONFIRMED":Objects.requireNonNullElse(status,"PENDING"),e.score(),e.comment(),suggested,confirmed,dimensions));
        }
        var avg=new LinkedHashMap<String,Double>();
        for(var code:CODES)items.stream().map(r->r.dimensions.get(code)).filter(Objects::nonNull)
            .mapToDouble(BigDecimal::doubleValue).average().ifPresent(n->avg.put(code,Math.round(n*100)/100.0));
        long count=items.stream().filter(ItemRow::confirmed).count();
        return new Stats(items,items.size(),items.stream().filter(ItemRow::suggested).count(),count,items.size()-count,avg,weak);
    }
    public byte[] export(long tid) throws java.io.IOException {
        var stats=stats(tid);
        try(var wb=new XSSFWorkbook();var bytes=new java.io.ByteArrayOutputStream()){
            var sheet=wb.createSheet("已确认评分");
            row(sheet,null,"学号","姓名","状态","确认得分","内容相关性","逻辑结构","知识点覆盖度","创新性","教师评语");
            for(var r:stats.items)if(r.confirmed){
                var d=r.dimensions;
                row(sheet,null,r.number,r.name,"PUBLISHED".equals(r.status)?"已发布":"待发布",r.score,
                    d.get("R"),d.get("L"),d.get("K"),d.get("I"),r.comment);
            }
            for(int i=0;i<9;i++)sheet.setColumnWidth(i,(i==8?65:18)*256);
            sheet.createFreezePane(0,1);
            wb.write(bytes);return bytes.toByteArray();
        }
    }
}
