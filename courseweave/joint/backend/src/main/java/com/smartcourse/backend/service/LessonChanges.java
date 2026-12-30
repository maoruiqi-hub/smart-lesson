package com.smartcourse.backend.service;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.TeachingController.LessonData;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import static com.smartcourse.backend.service.TeachingWorkspace.*;
import static com.smartcourse.backend.service.KnowledgeBindingService.parse;

/** A class adopts an existing resource for selected future lessons. No task, file or other class is edited. */
@RestController
@RequestMapping("/api/teacher/teaching/changes")
public class LessonChanges {
    private final TeachingWorkspace ws;
    private final CourseResourceRepository resources;
    private final LearningTaskRepository tasks;
    private final TeachingScope scope;
    private final EditionComparison comparison;

    LessonChanges(TeachingWorkspace ws, CourseResourceRepository resources, LearningTaskRepository tasks,
                  TeachingScope scope, EditionComparison comparison) {
        this.ws=ws;
        this.resources=resources;
        this.tasks=tasks;
        this.scope=scope;
        this.comparison=comparison;
    }

    public record Selection(String key, long revision) {}
    public record Change(Long classId, List<Selection> rows, int days, Long replacementId) {}
    public record Confirmation(Change change, String stamp) {}
    record Step(String key, LessonData before, LessonData after, String resource) {}
    record Impact(Long id, String title, String deadline, boolean early, boolean usesFile) {}
    record Plan(Long classId, List<Step> steps, List<String> conflicts, List<String> warnings,
                List<Impact> tasks, EditionComparison.Result edition) {}
    public record Preview(Plan plan, String stamp) {}
    record Entry(String key, LessonData saved, LessonData proposed) {}

    @PostMapping("/preview")
    @Transactional(readOnly=true)
    public ApiResponse<Preview> preview(@RequestBody Change change) {
        return ApiResponse.success(prepare(change));
    }

    @PostMapping("/confirm")
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public ApiResponse<?> confirm(@RequestBody Confirmation request) {
        check(request.change()!=null && request.stamp()!=null && request.stamp().matches("[a-f0-9]{64}"),"请先预览变更");
        ws.binding.lock();
        var teacher=ws.access.teacherId();
        var change=request.change();
        ws.access.manage(change.classId());
        var old=ws.records.findByTeacherAndCourseAndKindAndRecordKey(teacher,ws.course.courseId(),"CHANGE",request.stamp());
        if(old.isPresent()) {
            var receipt=data(old.get());
            if(!receipt.path("request").asText().equals(digest(encode(change))))throw stale();
            return ApiResponse.success(body(old.get()));
        }
        var preview=prepare(change);
        if(!preview.stamp().equals(request.stamp()))throw stale();
        var plan=preview.plan();
        if(!plan.conflicts().isEmpty())throw new BusinessException(409,"仍有时间冲突，请调整课次");
        for(var step:plan.steps()){
            var row=ws.find(teacher,"LESSON",step.key());
            ws.save(teacher,"LESSON_HISTORY",step.key()+"-"+step.before().revision(),step.before(),null);
            row.payload=encode(step.after());
        }
        var result=Map.of("request",digest(encode(change)),"time",LocalDateTime.now().toString(),"plan",plan);
        ws.save(teacher,"CHANGE",preview.stamp(),result,null);
        return ApiResponse.success(result);
    }

    @GetMapping
    public ApiResponse<?> history(@RequestParam Long classId){
        ws.access.manage(classId);
        return ApiResponse.success(ws.mine(ws.access.teacherId(),"CHANGE").stream()
            .filter(r->data(r).path("plan").path("classId").asLong()==classId)
            .limit(30).map(TeachingWorkspace::body).toList());
    }

    private BusinessException stale(){
        return new BusinessException(409,"课次、关联任务或资料已变化，请刷新后重新预览");
    }

    private CourseResource file(long id,long room){
        var item=resources.findById(id).filter(r->!r.getDeleted() && Objects.equals(room,r.getClassId()))
            .orElseThrow(()->new BusinessException(400,"请选择当前班级的可用资料"));
        scope.ownResource(item);
        return item;
    }

    private Preview prepare(Change input){
        check(input!=null && input.classId()!=null && input.rows()!=null && !input.rows().isEmpty()
            && input.rows().size()<=100, "请勾选 1 至 100 个课次");
        var teacher=ws.access.teacherId();
        var room=input.classId();
        check("OPEN".equals(ws.access.manage(room).getStatus()),"只能调整开放教学班");
        boolean replacing=input.replacementId()!=null;
        check(replacing ? input.days()==0 : input.days()!=0 && input.days()>=-366 && input.days()<=366,
            "调课和换版请分开操作，调课幅度为 1 至 366 天");
        Map<String,Long> selected=new HashMap<>();
        for(var row:input.rows()){
            check(row!=null && row.key()!=null && selected.put(row.key(),row.revision())==null,"课次编号无效或重复");
        }
        var now=LocalDateTime.now();
        var nextFile=replacing?file(input.replacementId(),room):null;
        var all=new ArrayList<Entry>();
        var steps=new ArrayList<Step>();
        var warnings=new LinkedHashSet<String>();
        var conflicts=new LinkedHashSet<String>();
        Map<Long,CourseResource> files=new TreeMap<>();
        for(var row:ws.mine(teacher,"LESSON")){
            var before=JSON.convertValue(data(row),LessonData.class);
            var after=before;
            if(selected.containsKey(row.recordKey)){
                if(!room.equals(before.classId()) || before.revision()!=selected.get(row.recordKey))throw stale();
                var start=LocalDateTime.parse(before.start());
                var end=LocalDateTime.parse(before.end());
                check(start.isAfter(now) && start.plusDays(input.days()).isAfter(now),"只能调整尚未开始的课次，且新时间必须在将来");
                if(before.resourceId()!=null)files.computeIfAbsent(before.resourceId(),id->file(id,room));
                if(replacing){
                    check(before.resourceId()!=null && !before.resourceId().equals(nextFile.getId())
                        && files.size()==1,"请选择使用同一旧版的课次和另一份资料");
                    if(before.nodeId()!=null&&!parse(nextFile.getKnowledgeNodeIdsJson()).contains(before.nodeId()))
                        warnings.add("「"+before.title()+"」的知识点尚未关联新版资料");
                }
                after=new LessonData(room,before.title(),start.plusDays(input.days()).toString(),end.plusDays(input.days()).toString(),
                    before.nodeId(),replacing?nextFile.getId():before.resourceId(),before.note(),before.revision()+1,before.sourceCheck());
                steps.add(new Step(row.recordKey,before,after,before.resourceId()==null?"":files.get(before.resourceId()).getResourceTitle()));
            }
            all.add(new Entry(row.recordKey,before,after));
        }
        if(steps.size()!=selected.size())throw stale();
        steps.sort(Comparator.comparing(s->s.before().start()));
        var snap=ws.snapshot();
        for(var s:steps)for(var other:all){
            if(other.key().equals(s.key()))continue;
            var a=s.after();
            var b=other.proposed();
            if(a.start().compareTo(b.end())<0 && b.start().compareTo(a.end())<0){
                conflicts.add("「"+a.title()+"」与"+(room.equals(b.classId())?"「"+b.title()+"」":"其他班级课次")+"时间冲突");
            }
        }
        if(!replacing)orderWarnings(room,selected.keySet(),all,snap,warnings);
        var related=new ArrayList<Impact>();
        for(var task:tasks.findByClassIdAndDeletedFalse(room)){
            if(!scope.visible(task))continue;
            var ids=parse(task.getResourceIdsJson());
            var nodes=parse(task.getKnowledgeNodeIdsJson());
            boolean usesFile=ids.stream().anyMatch(files::containsKey);
            boolean matched=false, early=false;
            var deadline=task.getDeadlineAt();
            for(var step:steps){
                var l=step.after();
                if((l.nodeId()!=null && nodes.contains(l.nodeId())) ||
                    (step.before().resourceId()!=null && ids.contains(step.before().resourceId()))){
                    matched=true;
                    if(deadline!=null && deadline.isAfter(now) && deadline.isBefore(LocalDateTime.parse(l.end())))early=true;
                }
            }
            if(matched&&(usesFile || deadline==null || deadline.isAfter(now)))
                related.add(new Impact(task.getId(),task.getTaskTitle(),deadline==null?"":deadline.toString(),early,usesFile));
        }
        related.sort(Comparator.comparing(Impact::id));
        EditionComparison.Result edition=null;
        if(replacing){
            var old=files.values().iterator().next();
            var references=ws.records.findByTeacherAndCourseAndKindAndRecordKey(teacher,ws.course.courseId(),
                    "LOCATION",old.getId().toString()).filter(r->!r.getDeleted())
                .map(r->JSON.convertValue(data(r),TeachingController.Location.class))
                .filter(l->old.getFileUrl()!=null && digest(old.getFileUrl()).equals(l.fileVersion()))
                .map(l->l.matches().stream().filter(m->parse(old.getKnowledgeNodeIdsJson()).contains(m.id())).toList())
                .orElse(List.of());
            edition=comparison.compare(old,nextFile,references,warnings);
        }
        var plan=new Plan(room,steps,List.copyOf(conflicts),List.copyOf(warnings),related,edition);
        var versions=new ArrayList<String>();
        if(replacing)files.put(nextFile.getId(),nextFile);
        for(var item:files.values())versions.add(item.getId()+":"+item.getUpdatedAt()+":"+item.getFileUrl());
        return new Preview(plan,digest(encode(List.of(teacher,input,plan,versions,snap.version()))));
    }

    private void orderWarnings(Long room,Set<String> selected,List<Entry> all,Snapshot snap,Set<String> warnings){
        Map<Long,List<Entry>> byNode=new HashMap<>();
        for(var row:all){
            var item=row.proposed();
            if(room.equals(item.classId()) && item.nodeId()!=null)
                byNode.computeIfAbsent(item.nodeId(),k->new ArrayList<>()).add(row);
        }
        for(var edge:snap.edges()){
            if(!"PREREQUISITE".equals(edge.getRelationType()))continue;
            var before=byNode.getOrDefault(edge.getSourceNodeId(),List.of());
            if(before.isEmpty())continue;
            for(var target:byNode.getOrDefault(edge.getTargetNodeId(),List.of())){
                if(!selected.contains(target.key()) && before.stream().noneMatch(e->selected.contains(e.key())))continue;
                var first=Collections.min(before,Comparator.comparing(e->e.proposed().start())).proposed();
                if(first.start().compareTo(target.proposed().start())>0)
                    warnings.add("「"+target.proposed().title()+"」将早于先修课次「"+first.title()+"」（"+first.start().replace('T',' ')+"）");
            }
        }
    }
}
