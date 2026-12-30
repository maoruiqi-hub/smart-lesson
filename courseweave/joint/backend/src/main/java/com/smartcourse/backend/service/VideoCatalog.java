package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import java.util.stream.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.smartcourse.backend.service.VideoMath.*;

/** Resolves a typed resource reference only inside a checked course and class. */
@Service
public class VideoCatalog {
    @PersistenceContext EntityManager em;
    final ClassAccess access;
    final LearningTaskRepository tasks;
    final KnowledgeBindingService bindings;
    private final CourseChapterRepository chapters;
    private final TeachingScope policy;
    private final PythonCourseService course;
    public VideoCatalog(ClassAccess a,LearningTaskRepository t,KnowledgeBindingService b,CourseChapterRepository ch,
                        TeachingScope policy,PythonCourseService course){
        access=a;tasks=t;bindings=b;chapters=ch;this.policy=policy;this.course=course;
    }
    ClassAccess access(){return access;}
    LearningTaskRepository tasks(){return tasks;}
    public record Assignment(long id,String title,int threshold,LocalDateTime start,LocalDateTime deadline,
                             boolean monitored,String status){}
    public record Node(long id,String name){}
    public record Marker(long id,long nodeId,String name,double start,double end){}
    public record Asset(String key,String title,String url,String revision,int duration,Long chapterId,String chapter,
                        List<Node> nodes,List<Marker> markers,List<Assignment> tasks){
        public Assignment task(Long id){
            return id==null?null:tasks.stream().filter(t->t.id==id).findFirst().orElseThrow(ClassAccess::denied);
        }
        public int threshold(Long id){return id==null?90:task(id).threshold;}
    }
    public record Person(Long id,String name,String number){}
    record Context(TeachingClass section,Map<String,Asset> assets,List<LearningTask> tasks,Map<Long,Person> people){
        Asset asset(String key){
            if(key==null || !assets.containsKey(key))throw ClassAccess.denied();
            return assets.get(key);
        }
    }
    static BusinessException bad(String s){return new BusinessException(400,s);}
    static BusinessException conflict(String s){return new BusinessException(409,s);}
    static long stamp(LocalDateTime t,long fallback){
        return t==null?fallback:t.atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli();
    }
    static String revision(String url,Long size,Integer duration){
        return UUID.nameUUIDFromBytes((url+"|"+size+"|"+duration).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }
    static List<Long> ids(LearningTask t){return KnowledgeBindingService.parse(t.getResourceIdsJson());}
    private Map<Long,Person> roster(Long cid,Long uid){
        var q=em.createQuery("""
             select distinct u.id,u.realName,coalesce(p.studentNo,u.username) from ClassStudent c
             join User u on u.id=c.studentId and u.deleted=false
             left join StudentProfile p on p.userId=u.id and p.deleted=false
             where c.classId=:cid and c.deleted=false and c.status='ACTIVE'
             """+(uid==null?"":" and u.id=:uid")+" order by 3,1",Object[].class).setParameter("cid",cid);
        if(uid!=null)q.setParameter("uid",uid);
        Map<Long,Person> out=new LinkedHashMap<>();
        for(var r:q.getResultList())out.put((Long)r[0],new Person((Long)r[0],Objects.toString(r[1],""),Objects.toString(r[2],"")));
        return out;
    }
    Context context(Long cid,Long student){
        var section=access.read(cid);
        boolean teacher=access.isTeacher();
        if(!teacher)student=access.self(student);
        else if(student!=null)access.studentIn(cid,student);
        var people=roster(cid,student);
        var ch=chapters.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(course.courseId()).stream()
                .collect(Collectors.toMap(CourseChapter::getId,x->x));
        var available=tasks.findByClassIdAndDeletedFalse(cid).stream().filter(t->!"DRAFT".equals(t.getStatus()))
                .filter(t->teacher?policy.visible(t):(t.getStartAt()==null||!t.getStartAt().isAfter(ExamClock.now()))
                        && visible(t.getCatalogNodeId(),ch)).toList();
        Map<Long,List<Assignment>> assigned=new HashMap<>();
        for(var t:available)if("VIDEO".equals(t.getTaskType())){
            var a=new Assignment(t.getId(),t.getTaskTitle(),Objects.requireNonNullElse(t.getVideoThreshold(),90),
                    t.getStartAt(),t.getDeadlineAt(),t.getVideoThreshold()!=null,t.getStatus());
            for(var id:new LinkedHashSet<>(ids(t)))assigned.computeIfAbsent(id,k->new ArrayList<>()).add(a);
        }
        var query=em.createQuery("from CourseResource r where r.deleted=false and r.resourceType='VIDEO' and "
                +"(r.classId=:cid"+(assigned.isEmpty()?"":" or r.id in :refs")+") order by r.sortOrder,r.id",CourseResource.class)
                .setParameter("cid",cid);
        if(!assigned.isEmpty())query.setParameter("refs",assigned.keySet());
        var directory=bindings.directory().byId();
        var marks=em.createQuery("from VideoMarker m where m.classId=:cid order by m.fromMs,m.id",VideoMarker.class)
                .setParameter("cid",cid).getResultList().stream().collect(Collectors.groupingBy(m->m.asset));
        Map<String,Asset> out=new LinkedHashMap<>();
        for(var r:query.getResultList()){
            if(!section.getTeacherId().equals(r.getUploaderId())||!teacher&&!visible(r.getCatalogNodeId(),ch))continue;
            var chapter=ch.get(r.getCatalogNodeId());
            int depth=0;
            while(depth++<ch.size() && chapter!=null && chapter.getParentId()!=null && ch.containsKey(chapter.getParentId())
                    && !chapter.getParentId().equals(chapter.getId()))chapter=ch.get(chapter.getParentId());
            add(out,"RESOURCE:"+r.getId(),r.getResourceTitle(),r.getFileUrl(),r.getFileSize(),r.getDurationSeconds(),
                    chapter==null?null:chapter.getId(),chapter==null?"未关联章节":chapter.getTitle(),
                    r.getKnowledgeNodeIdsJson(),assigned.getOrDefault(r.getId(),List.of()),directory,marks);
        }
        for(var v:em.createQuery("from CourseVideo v where v.deleted=false and v.classId=:cid order by v.sortOrder,v.id",CourseVideo.class)
                .setParameter("cid",cid).getResultList()){
            if(!section.getTeacherId().equals(v.getUploaderId()))continue;
            Long chapter=ch.values().stream().filter(c->c.getTitle().equals(v.getChapterTitle())).map(CourseChapter::getId).findFirst().orElse(null);
            if(!teacher&&!visible(chapter,ch))continue;
            add(out,"VIDEO:"+v.getId(),v.getTitle(),v.getFileUrl(),v.getFileSize(),v.getDurationSeconds(),chapter,
                    Objects.toString(v.getChapterTitle(),"未关联章节"),v.getKnowledgeNodeIdsJson(),List.of(),directory,marks);
        }
        return new Context(section,out,available,people);
    }
    private boolean visible(Long id,Map<Long,CourseChapter> chapters){
        for(int depth=0;id!=null;depth++){
            var chapter=chapters.get(id);
            if(chapter==null||depth>chapters.size()||!Boolean.TRUE.equals(chapter.getPublished()))return false;
            id=chapter.getParentId();
        }
        return true;
    }
    private void add(Map<String,Asset> out,String key,String title,String url,Long size,Integer duration,Long chapter,String name,
                     String json,List<Assignment> assigned,Map<Long,KnowledgeNode> directory,Map<String,List<VideoMarker>> marks){
        String rev=revision(url,size,duration);
        List<Node> nodes=KnowledgeBindingService.parse(json).stream().distinct().map(directory::get).filter(Objects::nonNull)
            .map(n->new Node(n.getId(),n.getNodeName())).toList();
        List<Marker> list=new ArrayList<>();
        for(var m:marks.getOrDefault(key,List.of()))if(m.revision.equals(rev))
            nodes.stream().filter(n->n.id==m.nodeId).findFirst()
                .ifPresent(n->list.add(new Marker(m.id,m.nodeId,n.name,m.fromMs/1000d,m.toMs/1000d)));
        out.put(key,new Asset(key,title,url,rev,duration==null?0:Math.max(0,duration),chapter,name,nodes,list,assigned));
    }
    public record MarkRequest(String asset,String revision,Long id,Long nodeId,Double start,Double end,Boolean remove){}
    @Transactional
    public List<Marker> mark(Long cid,MarkRequest r){
        var tc=access.manage(cid);
        em.lock(tc,LockModeType.PESSIMISTIC_WRITE);
        Asset a=context(cid,null).asset(r.asset);
        if(!a.revision.equals(r.revision))throw conflict("视频版本已更新，请刷新后再标注");
        VideoMarker m=r.id==null?new VideoMarker():em.find(VideoMarker.class,r.id);
        if(m==null||r.id!=null&&(!cid.equals(m.classId)||!a.key.equals(m.asset)||!a.revision.equals(m.revision)))throw ClassAccess.denied();
        if(Boolean.TRUE.equals(r.remove)){
            if(m.id==null)throw bad("请选择标注");
            em.remove(m);
        }else{
            if(r.nodeId==null||a.nodes.stream().noneMatch(n->n.id==r.nodeId))throw bad("请先在资源管理中关联知识点");
            if(r.start==null||r.end==null||!Double.isFinite(r.end+r.start)||r.start<0||r.end>a.duration||r.start>=r.end)
                throw bad("标注须位于视频时间范围内");
            m.classId=cid;m.asset=a.key;m.revision=a.revision;m.nodeId=r.nodeId;
            m.fromMs=Math.round(r.start*1000);m.toMs=Math.round(r.end*1000);
            if(m.toMs<=m.fromMs)throw bad("标注时间过短");
            if(a.markers.stream().anyMatch(x->!Objects.equals(x.id,m.id)&&x.nodeId==m.nodeId&&
                    Math.round(x.start*1000)==m.fromMs&&Math.round(x.end*1000)==m.toMs))throw conflict("此区间已有该知识点");
            if(m.id==null)em.persist(m);
        }
        em.flush();
        return context(cid,null).asset(a.key).markers;
    }
}
