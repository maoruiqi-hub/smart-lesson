package com.smartcourse.backend.service;

import com.smartcourse.backend.common.*;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import java.util.*;
import java.time.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.transaction.annotation.*;
import static com.smartcourse.backend.service.TeachingWorkspace.*;
import static com.smartcourse.backend.service.LessonExtraction.*;

@RestController
@RequestMapping("/api/teacher/teaching")
public class TeachingController {
    private final TeachingWorkspace ws;
    private final LessonExtraction extraction;
    private final KnowledgeGraphService graph;
    private final CourseResourceRepository resources;
    TeachingController(TeachingWorkspace ws, LessonExtraction extraction, KnowledgeGraphService graph, CourseResourceRepository resources) {
        this.ws=ws;this.extraction=extraction;this.graph=graph;this.resources=resources;
    }
    @PostMapping(value="/inspect", consumes="multipart/form-data")
    public ApiResponse<?> inspect(@RequestParam MultipartFile file) throws Exception {
        ws.access.teacherId();
        var parts=read(file);
        var snap=ws.snapshot();
        return ApiResponse.success(Map.of("localModel",false,"courseConfigured",extraction.courseConfigured(),"difyConfigured",extraction.difyConfigured(),"version",snap.version(),
            "batches",split(parts).stream().map(b->Map.of("first",b.get(0).location(),"last",b.get(b.size()-1).location(),
                "excerpt",excerpt(b.get(0),"").text())).toList(),"matches",matches(parts,snap.nodes(),String.valueOf(file.getOriginalFilename()))));
    }
    @PostMapping(value="/preview", consumes="multipart/form-data")
    public ApiResponse<?> preview(@RequestParam MultipartFile file,@RequestParam(defaultValue="0") int batch,
            @RequestParam(defaultValue="false") boolean ai,@RequestParam(defaultValue="") String focus,
            @RequestParam(defaultValue="auto") String engine) throws Exception {
        var teacher=ws.access.teacherId();
        var snap=ws.snapshot();
        var parts=read(file);
        var batches=split(parts);
        check((batch>=0 || (!ai && batch==-1)) && batch<batches.size() && focus.length()<=500,"请检查批次或教学侧重");
        var preview=extraction.propose(snap,String.valueOf(file.getOriginalFilename()),batch==-1?parts:batches.get(batch),ai,focus,engine,new CourseMarkdown(String.valueOf(file.getOriginalFilename()),parts));
        var row=ws.save(teacher,"PREVIEW",UUID.randomUUID().toString(),preview,LocalDateTime.now().plusHours(2));
        return ApiResponse.success(Map.of("ticket",row.recordKey,"preview",preview));
    }
    public record Pick(String code,String name,Long existingId,Long chapterId,String description) {}
    public record Decision(String ticket,List<Pick> nodes,List<Link> edges,boolean shareSources) {
        public Decision(String ticket,List<Pick> nodes,List<Link> edges){this(ticket,nodes,edges,false);}
    }
    @PostMapping("/confirm")
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public ApiResponse<?> confirm(@RequestBody Decision input) throws Exception {
        ws.binding.lock();
        var teacher=ws.access.teacherId();
        ws.course.requireEditor(teacher);
        check(input.ticket()!=null && input.nodes()!=null && !input.nodes().isEmpty() && input.edges()!=null,"请选择候选点");
        var old=ws.records.findByTeacherAndCourseAndKindAndRecordKey(teacher,ws.course.courseId(),"IMPORT",input.ticket());
        if(old.isPresent()){
            if(!data(old.get()).path("decision").asText().equals(digest(encode(input))))throw new BusinessException(409,"此预览已采用，请重新提取");
            return ApiResponse.success(body(old.get()));
        }
        var preview=JSON.readValue(ws.find(teacher,"PREVIEW",input.ticket()).payload,Preview.class);
        if(preview.version()!=ws.snapshot().version())throw new BusinessException(409,"图谱已变化，请重新核对本批材料");
        var g=graph.editable();
        Map<String,Long> ids=new LinkedHashMap<>();
        var sources=new ArrayList<Object>();
        for(var pick:input.nodes()){
            check(pick!=null && pick.name()!=null && !pick.name().isBlank() && !ids.containsKey(pick.code()),"候选重复或未命名");
            var candidate=preview.nodes().stream().filter(n->n.code().equals(pick.code())).findFirst()
                .orElseThrow(()->new BusinessException(400,"请选择本次材料中的候选"));
            KnowledgeNode node;
            if(pick.existingId()!=null){
                node=g.node(pick.existingId());
                check("CONFIRMED".equals(node.getStatus()),"复用时只能选已确认点");
            }else{
                var f=new KnowledgeGraphService.Form();
                f.catalogNodeId=pick.chapterId();f.nodeName=pick.name();f.description=pick.description();
                check(f.description==null||f.description.length()<=1000,"说明过长");
                node=g.save(null,f,preview.method().equals("本地提取")?"MANUAL":"AI");
            }
            check(!ids.containsValue(node.getId()),"同一知识点仅需保留一项");
            ids.put(pick.code(),node.getId());
            sources.add(Map.of("nodeId",node.getId(),"name",node.getNodeName(),"source",candidate.evidence()));
        }
        for(var link:input.edges()){
            check(link!=null && ids.containsKey(link.from())&&ids.containsKey(link.to()),"请移除未选点的关联");
            Long from=ids.get(link.from()),to=ids.get(link.to());
            if(g.links.stream().noneMatch(e->e.getRelationType().equals(link.type()) &&
                    (from.equals(e.getSourceNodeId()) && to.equals(e.getTargetNodeId()) ||
                     "RELATED".equals(link.type()) && to.equals(e.getSourceNodeId()) && from.equals(e.getTargetNodeId()))))
                g.add(from,to,link.type(),null,"MANUAL");
        }
        var result=Map.of("ids",ids,"sources",sources,"filename",preview.filename(),"method",preview.method(),
            "decision",digest(encode(input)),"version",ws.snapshot().version());
        ws.save(teacher,"IMPORT",input.ticket(),result,null);
        if(input.shareSources())ws.save(teacher,"COURSE_SOURCE",input.ticket(),
            Map.of("sources",sources,"filename",preview.filename(),"method",preview.method()),null);
        return ApiResponse.success(result);
    }
    public static final int MAX_SOURCES=50;
    @GetMapping("/sources")
    public ApiResponse<?> sources(){
        var teacher=ws.access.teacherId();
        var courseId=ws.course.courseId();
        var limit=PageRequest.of(0,MAX_SOURCES);
        var own=ws.records.findByTeacherAndCourseAndKindAndDeletedFalseOrderByIdDesc(teacher,courseId,"IMPORT",limit);
        var sharedKeys=new HashSet<String>();
        if(!own.isEmpty()){
            var keys=own.stream().map(r->r.recordKey).toList();
            ws.records.findByTeacherAndCourseAndKindAndRecordKeyInAndDeletedFalse(teacher,courseId,"COURSE_SOURCE",keys)
                .forEach(r->sharedKeys.add(r.recordKey));
        }
        var result=new ArrayList<Object>();
        for(var r:own){
            var item=new LinkedHashMap<String,Object>();
            if(body(r) instanceof Map<?,?> m)m.forEach((k,v)->item.put(String.valueOf(k),v));
            item.put("ticket",r.recordKey);
            item.put("mine",true);
            item.put("shared",sharedKeys.contains(r.recordKey));
            result.add(item);
        }
        if(!ws.rooms(teacher).isEmpty()){
            ws.records.findByCourseAndKindAndTeacherNotAndDeletedFalseOrderByIdDesc(courseId,"COURSE_SOURCE",teacher,limit)
                .forEach(r->result.add(body(r)));
        }
        return ApiResponse.success(result);
    }
    public record SharedBatch(long id,String ticket,String filename,List<String> nodes) {}
    public record SharedPage(List<SharedBatch> items,Long nextBefore) {}
    @GetMapping("/shared-sources")
    public ApiResponse<SharedPage> sharedSources(@RequestParam(required=false) Long before){
        var rows=ws.records.findByTeacherAndCourseAndKindAndDeletedFalseAndIdLessThanOrderByIdDesc(
            ws.access.teacherId(),ws.course.courseId(),"COURSE_SOURCE",before==null?Long.MAX_VALUE:before,
            PageRequest.of(0,MAX_SOURCES+1));
        var items=rows.stream().limit(MAX_SOURCES).map(row->{
            var payload=data(row);
            var names=new ArrayList<String>();
            for(var source:payload.path("sources")){
                if(names.size()==3)break;
                if(!source.path("name").isNull())names.add(source.path("name").asText());
            }
            return new SharedBatch(row.getId(),row.recordKey,payload.path("filename").asText(),names);
        }).toList();
        return ApiResponse.success(new SharedPage(items,rows.size()>MAX_SOURCES?items.get(MAX_SOURCES-1).id():null));
    }
    @DeleteMapping("/sources/{ticket}/share")
    @Transactional
    public ApiResponse<Void> unshare(@PathVariable String ticket){
        ws.binding.lock();
        var teacher=ws.access.teacherId();
        var row=ws.records.findByTeacherAndCourseAndKindAndRecordKey(teacher,ws.course.courseId(),"COURSE_SOURCE",ticket)
            .filter(r->!r.getDeleted())
            .orElseThrow(()->new BusinessException(404,"未找到可撤回的共享记录"));
        row.setDeleted(true);
        return ApiResponse.success();
    }
    public record Location(Long resourceId,String fileVersion,List<Match> matches) {}
    @PostMapping("/locations/{resourceId}")
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public ApiResponse<?> mark(@PathVariable Long resourceId,@RequestBody List<Match> matches){
        ws.binding.lock();
        var resource=resources.findById(resourceId).filter(r->!r.getDeleted()).orElseThrow(ClassAccess::denied);
        ws.access.manage(resource.getClassId());
        var allowed=KnowledgeBindingService.parse(resource.getKnowledgeNodeIdsJson());
        check(resource.getFileUrl()!=null && !matches.isEmpty() && matches.size()<=100,"请核对资源标注数量");
        for(var m:matches){
            check(m!=null && allowed.contains(m.id()) && m.evidence()!=null,"知识点未与本资源关联");
            ProposalRules.text(m.name(),128,true);
            ProposalRules.text(m.evidence().location(),100,true);
            ProposalRules.text(m.evidence().text(),300,true);
        }
        var location=new Location(resourceId,digest(resource.getFileUrl()),matches);
        var teacher=ws.access.teacherId();
        var existing=ws.records.findByTeacherAndCourseAndKindAndRecordKey(teacher,ws.course.courseId(),"LOCATION",resourceId.toString());
        if(existing.isPresent())existing.get().payload=encode(location);
        else ws.save(teacher,"LOCATION",resourceId.toString(),location,null);
        return ApiResponse.success();
    }
    @GetMapping("/locations")
    public ApiResponse<?> locations(@RequestParam Long classId,@RequestParam Long nodeId){
        ws.access.manage(classId);
        var marked=ws.mine(ws.access.teacherId(),"LOCATION").stream().map(r->JSON.convertValue(data(r),Location.class))
            .filter(r->r.matches().stream().anyMatch(m->m.id()==nodeId)).toList();
        var byId=new HashMap<Long,CourseResource>();
        for(var r:resources.findAllById(marked.stream().map(Location::resourceId).toList())){
            if(!r.getDeleted() && classId.equals(r.getClassId()) && r.getFileUrl()!=null
                && KnowledgeBindingService.parse(r.getKnowledgeNodeIdsJson()).contains(nodeId))byId.put(r.getId(),r);
        }
        var result=new LinkedHashMap<Long,Source>();
        for(var mark:marked){
            var r=byId.get(mark.resourceId());
            if(r!=null && digest(r.getFileUrl()).equals(mark.fileVersion()))
                mark.matches().stream().filter(m->m.id()==nodeId).findFirst().ifPresent(m->result.put(r.getId(),m.evidence()));
        }
        return ApiResponse.success(result);
    }
    public record Lesson(Long classId,String title,LocalDateTime start,LocalDateTime end,Long nodeId,Long resourceId,String note,Long revision,String sourceCheck) {
        public Lesson(Long c,String t,LocalDateTime start,LocalDateTime end,Long n,Long r,String note,Long revision){
            this(c,t,start,end,n,r,note,revision,null);
        }
    }
    @GetMapping("/lessons")
    public ApiResponse<?> lessons(@RequestParam Long classId){
        ws.access.manage(classId);
        return ApiResponse.success(ws.mine(ws.access.teacherId(),"LESSON").stream().filter(r->data(r).path("classId").asLong()==classId)
            .map(r->Map.of("key",r.recordKey,"lesson",body(r))).toList());
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    @PostMapping("/lessons")
    public ApiResponse<?> saveLesson(@RequestBody Lesson l,@RequestParam(required=false) String key){
        ws.binding.lock();
        var teacher=ws.access.teacherId();ws.access.manage(l.classId());
        check(l.title()!=null&&!l.title().isBlank()&&l.title().length()<=100&&l.start()!=null&&l.end()!=null&&l.start().isBefore(l.end()),"检查课次名称及起止时间");
        if(l.nodeId()!=null)ws.binding.directory().validate(List.of(l.nodeId()),List.of(),true);
        if(l.resourceId()!=null) resources.findById(l.resourceId()).filter(r->!r.getDeleted()&&l.classId().equals(r.getClassId()))
            .orElseThrow(()->new BusinessException(400,"请使用本班资料"));
        for(var r:ws.mine(teacher,"LESSON")){
            if(r.recordKey.equals(key))continue;
            var prior=JSON.convertValue(data(r),LessonData.class);
            if(l.start().isBefore(LocalDateTime.parse(prior.end())) && l.end().isAfter(LocalDateTime.parse(prior.start())))
                throw new BusinessException(409,"与课次「"+prior.title()+"」时间冲突");
        }
        var rec=key==null?null:ws.find(teacher,"LESSON",key);
        if(rec!=null && (data(rec).path("classId").asLong()!=l.classId()||!Objects.equals(l.revision(),data(rec).path("revision").asLong())))
            throw new BusinessException(409,"课次已更新，请刷新后再编辑");
        String source=l.sourceCheck();
        if(source!=null){
            var report=data(ws.find(teacher,"CHECK",source)).path("preview");
            check(Objects.equals(l.nodeId(),report.path("nodeId").asLong()) && report.path("draft").path("classId").asLong()==l.classId(),"补讲须对应同班同知识点的练习");
        }
        var item=new LessonData(l.classId(),l.title(),l.start().toString(),l.end().toString(),l.nodeId(),l.resourceId(),
            ProposalRules.text(l.note(),2000,false),rec==null?1:l.revision()+1,source);
        if(rec==null)rec=ws.save(teacher,"LESSON",UUID.randomUUID().toString(),item,null);
        else {
            ws.save(teacher,"LESSON_HISTORY",key+"-"+l.revision(),data(rec),null);
            rec.payload=encode(item);
        }
        return ApiResponse.success(rec.recordKey);
    }
    record LessonData(Long classId,String title,String start,String end,Long nodeId,Long resourceId,String note,long revision,String sourceCheck){
        LessonData(Long c,String t,String start,String end,Long n,Long r,String note,long revision){
            this(c,t,start,end,n,r,note,revision,null);
        }
    }
    @DeleteMapping("/lessons/{key}")
    @Transactional
    public ApiResponse<?> cancel(@PathVariable String key,@RequestParam long revision){
        ws.binding.lock();
        var row=ws.find(ws.access.teacherId(),"LESSON",key);
        ws.access.manage(data(row).path("classId").asLong());
        if(data(row).path("revision").asLong()!=revision)throw new BusinessException(409,"课次已更新");
        row.setDeleted(true);
        return ApiResponse.success();
    }
}
