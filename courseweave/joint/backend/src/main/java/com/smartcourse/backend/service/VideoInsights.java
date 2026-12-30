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
import static com.smartcourse.backend.service.VideoCatalog.*;

@Service
@Transactional(readOnly=true)
public class VideoInsights {
    final VideoCatalog catalog;
    final VideoStudyService study;
    final KnowledgeMasteryService mastery;
    @PersistenceContext EntityManager em;
    public VideoInsights(VideoCatalog c,VideoStudyService s,KnowledgeMasteryService m){catalog=c;study=s;mastery=m;}

    VideoCatalog catalog(){return catalog;}
    KnowledgeMasteryService mastery(){return mastery;}
    public record Scope(Long classId,String asset,Long taskId,Long studentId,Long since,Long until,Long chapterId,Long nodeId){}
    public record Filter(Integer step,String keyword,String status,Integer page,Integer pageSize,Integer left,Integer right){}
    public record Metrics(double seconds,double covered,double repeated,double duration,Double percent,int count,int completed,int sessions){}
    public record Topic(long id,String name,Double coverage,Double mastery,int questions){}
    public record Video(Asset asset,int threshold,Summary stats,Progress mine,List<Topic> topics,long latest){}
    public record Chapter(Long id,String title,int videos,int assigned,Double coverage,Double completion,double seconds,Double mastery){}
    public record Day(String day,double seconds,int students,int sessions,int completed){}
    public record Exam(long id,String title,LocalDateTime start){}
    public record Overview(Long classId,String className,List<Video> videos,List<Chapter> chapters,
            List<Day> trend,List<Exam> exams,int people,int active,int assigned,Double meanCompletion,
            Double meanCoverage,Double meanSeconds,int completed,long legacyRows,List<Outstanding> outstanding){}
    public record Outstanding(Person person,int count,Double coverage,double remaining,long last,LocalDateTime deadline){}
    static List<Outstanding> outstanding(Data data,Long task){
        List<Outstanding> out=new ArrayList<>();
        for(var person:data.context.people().values()){
            int count=0;
            double covered=0,duration=0;
            long last=0;
            LocalDateTime due=null;
            for(var unit:data.units){
                var p=unit.stats.get(person.id());
                if(p==null||p.complete()||unit.asset.duration()<=0||unit.asset.tasks().isEmpty())continue;
                count++;covered+=p.covered();duration+=unit.asset.duration();last=Math.max(last,p.last());
                for(var link:unit.asset.tasks()){
                    if(task!=null&&link.id()!=task||link.deadline()==null)continue;
                    if(due==null||link.deadline().isBefore(due))due=link.deadline();
                }
            }
            if(count>0)out.add(new Outstanding(person,count,rate(covered,duration),round(duration-covered),last,due));
        }
        out.sort(Comparator.comparingInt(Outstanding::count).reversed());
        return out;
    }
    public record Learner(Person person,Progress progress,List<Bucket> cells){}
    public record Detail(Video video,List<Bucket> timeline,List<Learner> rows,int total,double position,
                         List<Play> history,int step){}
    record Unit(Asset asset,int threshold,Map<Long,List<Play>> raw,Map<Long,Progress> stats){}
    record Data(Context context,List<Unit> units,long lo,long hi){}
    Data data(Scope s){
        var ctx=catalog.context(s.classId,s.studentId);
        if(s.asset!=null)ctx.asset(s.asset).task(s.taskId);
        if(s.taskId!=null&&ctx.assets().values().stream().flatMap(a->a.tasks().stream()).noneMatch(t->t.id()==s.taskId))
            throw ClassAccess.denied();
        long lo=s.since==null?0:s.since,hi=s.until==null?System.currentTimeMillis():s.until;
        if(lo<0||lo>=hi||hi>4102444800000L)throw bad("请选择有效时间范围");
        Map<String,Asset> selected=new LinkedHashMap<>();
        for(Asset a:ctx.assets().values()){
            if(s.asset!=null&&!a.key().equals(s.asset)||s.chapterId!=null&&!s.chapterId.equals(a.chapterId())||
                s.nodeId!=null&&a.nodes().stream().noneMatch(n->n.id()==s.nodeId)||
                s.taskId!=null&&a.tasks().stream().noneMatch(t->t.id()==s.taskId))continue;
            selected.put(a.key(),a);
        }
        if(s.taskId!=null&&!selected.isEmpty()){
            Assignment link=selected.values().iterator().next().task(s.taskId);
            lo=Math.max(lo,VideoStudyService.from(link));hi=Math.min(hi,VideoStudyService.until(link));
        }
        Long who=catalog.access().isTeacher()?s.studentId:catalog.access().studentId();
        var spans=study.load(s.classId,who,selected,lo,hi);
        Set<Long> exempt=s.taskId==null?Set.of():new HashSet<>(em.createQuery(
            "select g.studentId from GradeItem g where g.classId=:cid and g.taskId=:tid and g.outcome='EXEMPT'",Long.class)
            .setParameter("cid",s.classId).setParameter("tid",s.taskId).getResultList());
        List<Unit> units=new ArrayList<>();
        for(var a:selected.values()){
            Map<Long,List<Play>> raw=new LinkedHashMap<>();Map<Long,Progress> stats=new LinkedHashMap<>();
            for(long uid:ctx.people().keySet()){
                if(exempt.contains(uid))continue;
                var list=spans.getOrDefault(a.key(),Map.of()).getOrDefault(uid,new ArrayList<>());
                list.sort(Comparator.comparingLong(Play::began));
                raw.put(uid,list);stats.put(uid,progress(a.duration(),a.threshold(s.taskId),list));
            }
            units.add(new Unit(a,a.threshold(s.taskId),raw,stats));
        }
        return new Data(ctx,units,lo,hi);
    }
    static List<Range> slices(Asset a,long node){
        return merge(a.markers().stream().filter(m->m.nodeId()==node).map(m->new Range(m.start(),m.end())).toList());
    }
    static Metrics metrics(List<Unit> units,long uid,Long node){
        double sec=0,covered=0,repeat=0,duration=0;
        int done=0,count=0,sessions=0;
        for(var u:units){
            var p=u.stats.get(uid);
            if(p==null||u.asset.duration()<=0)continue;
            if(node==null){
                duration+=u.asset.duration();covered+=p.covered();repeat+=p.repeated();sec+=p.seconds();
            }else{
                var target=slices(u.asset,node);
                if(target.isEmpty())continue;
                duration+=length(target);covered+=within(p.watched(),target);
                sec+=p.seconds();repeat+=p.repeated();
            }
            if(p.complete())done++;
            sessions+=p.sessions();count++;
        }
        return new Metrics(round(sec),covered,round(repeat),duration,rate(covered,duration),count,done,sessions);
    }
    private Video video(Unit u,KnowledgeMasteryService.Dashboard board,boolean personal){
        List<Topic> topics=new ArrayList<>();
        for(var n:u.asset.nodes()){
            var metric=board.nodes().stream().filter(m->m.id()==n.id()).findFirst().orElse(null);
            var clips=slices(u.asset,n.id());
            double total=u.stats.values().stream().mapToDouble(p->within(p.watched(),clips)).sum();
            topics.add(new Topic(n.id(),n.name(),rate(total,length(clips)*u.stats.size()),metric==null||metric.stats().average()==null?null:metric.stats().average().doubleValue(),
                    metric==null?0:metric.stats().questionCount()));
        }
        return new Video(u.asset,u.threshold,summary(u.stats.values()),personal?u.stats.values().stream().findFirst().orElse(null):null,topics,
                u.stats.values().stream().mapToLong(Progress::last).max().orElse(0));
    }
    private static class Daily {
        double seconds;
        Set<Long> users=new HashSet<>(),complete=new HashSet<>();
        Set<String> sessions=new HashSet<>();
    }
    private static List<Day> trend(Data d){
        Map<LocalDate,Daily> days=new TreeMap<>();
        var zone=ZoneId.of("Asia/Shanghai");
        for(var u:d.units)for(var entry:u.raw.entrySet()){
            var uid=entry.getKey();var plays=entry.getValue();
            for(var play:plays){
                long start=play.began();
                while(start<play.ended()){
                    var day=Instant.ofEpochMilli(start).atZone(zone).toLocalDate();
                    long stop=Math.min(day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),play.ended());
                    var daily=days.computeIfAbsent(day,k->new Daily());
                    daily.sessions.add(play.session());daily.users.add(uid);
                    daily.seconds+=(stop-start)/1000d;start=stop;
                }
            }
            if(u.stats.get(uid).complete()&&!u.asset.tasks().isEmpty()){
                int left=1,right=plays.size();
                while(left<right){
                    int mid=(left+right)/2;
                    if(progress(u.asset.duration(),u.threshold,plays.subList(0,mid)).complete())right=mid;
                    else left=mid+1;
                }
                var day=Instant.ofEpochMilli(plays.get(left-1).ended()-1).atZone(zone).toLocalDate();
                days.get(day).complete.add(uid);
            }
        }
        return days.entrySet().stream().map(e->new Day(e.getKey().toString(),round(e.getValue().seconds),
                e.getValue().users.size(),e.getValue().sessions.size(),e.getValue().complete.size())).toList();
    }
    private static Double avg(List<Double> nums){
        var mean=nums.stream().filter(Objects::nonNull).mapToDouble(x->x).average();
        return mean.isEmpty()?null:round(mean.getAsDouble());
    }
    public Overview overview(Scope s){
        var d=data(s);var ctx=d.context;
        boolean personal=!catalog.access().isTeacher()||s.studentId!=null;
        var board=mastery.dashboard(new KnowledgeMasteryService.Scope(s.classId,s.studentId,null));
        var videos=d.units.stream().map(u->video(u,board,personal)).toList();
        List<Chapter> chapters=new ArrayList<>();
        for(var group:d.units.stream().collect(Collectors.groupingBy(u->u.asset.chapter(),LinkedHashMap::new,Collectors.toList())).entrySet()){
            var list=group.getValue();Long id=list.get(0).asset.chapterId();
            var mark=board.chapters().stream().filter(c->Objects.equals(c.id(),id)).findFirst().orElse(null);
            var done=list.stream().map(u->summary(u.stats.values()).completion()).toList();
            var totals=ctx.people().keySet().stream().map(uid->metrics(list,uid,null)).toList();
            chapters.add(new Chapter(id,group.getKey(),list.size(),(int)list.stream().filter(u->!u.asset.tasks().isEmpty()).count(),
                avg(totals.stream().map(Metrics::percent).toList()),avg(done),round(totals.stream().mapToDouble(Metrics::seconds).sum()),
                mark==null||mark.stats().average()==null?null:mark.stats().average().doubleValue()));
        }
        var totals=ctx.people().keySet().stream().map(uid->metrics(d.units,uid,null)).toList();
        var assigned=videos.stream().filter(v->!v.asset.tasks().isEmpty()).toList();
        List<Exam> exams=personal?List.of():ctx.tasks().stream()
          .filter(t->GradeSource.published(t)&&Set.of("EXAM","QUIZ").contains(t.getTaskType())&&t.getStartAt()!=null)
          .sorted(Comparator.comparing(LearningTask::getStartAt).reversed()).map(t->new Exam(t.getId(),t.getTaskTitle(),t.getStartAt())).toList();
        long legacy=legacy(ctx).values().stream().mapToLong(Long::longValue).sum();
        return new Overview(s.classId,ctx.section().getClassName(),videos,chapters,trend(d),exams,
            totals.size(),(int)totals.stream().filter(t->t.seconds>0).count(),assigned.size(),
            avg(assigned.stream().map(v->v.stats.completion()).toList()),avg(totals.stream().map(Metrics::percent).toList()),
            avg(totals.stream().map(Metrics::seconds).toList()),totals.stream().mapToInt(Metrics::completed).sum(),legacy,personal?List.of():outstanding(d,s.taskId));
    }
    Map<Long,Long> legacy(Context ctx){
        Map<Long,Long> historical=new HashMap<>();
        if(ctx.people().isEmpty())return historical;
        for(var r:em.createQuery("select v.studentId,v.resourceId,v.videoId,count(v) from VideoLearningLog v where v.deleted=false and v.studentId in :ids group by v.studentId,v.resourceId,v.videoId",Object[].class)
                .setParameter("ids",ctx.people().keySet()).getResultList()){
            Long video=(Long)r[2];
            String key=r[1]!=null?"RESOURCE:"+r[1]:video==null?"":video<0?"RESOURCE:"+(-video):"VIDEO:"+video;
            if(ctx.assets().containsKey(key))historical.merge((Long)r[0],(Long)r[3],Long::sum);
        }
        return historical;
    }
    static boolean match(Person p,Progress v,Filter f){
        if(f.keyword!=null&&!(p.number()+" "+p.name()).toLowerCase(Locale.ROOT).contains(f.keyword.trim().toLowerCase(Locale.ROOT)))return false;
        return switch(Objects.toString(f.status,"")){
            case "DONE"->v.complete();case "NEW"->v.covered()==0;case "ACTIVE"->v.covered()>0&&!v.complete();
            case "LOW"->v.percent()!=null&&v.percent()<50;case "INCOMPLETE"->!v.complete();
            case ""->true;default->throw bad("未知完成状态");
        };
    }
    public Detail detail(Scope s,Filter f,boolean export){
        if(s.asset==null)throw bad("请选择视频");
        var data=data(s);
        if(data.units.isEmpty())throw ClassAccess.denied();
        var u=data.units.get(0);
        boolean personal=!catalog.access().isTeacher()||s.studentId!=null;
        var board=mastery.dashboard(new KnowledgeMasteryService.Scope(s.classId,s.studentId,null));
        int step=f.step==null?(u.asset.duration()>1800?60:u.asset.duration()>300?30:10):f.step;
        int page=Objects.requireNonNullElse(f.page,1),size=Objects.requireNonNullElse(f.pageSize,12);
        if(!Set.of(5,10,15,30,60).contains(step)||page<1||size<1||size>100||u.asset.duration()>86400)
            throw bad("时间粒度、视频时长或分页参数无效");
        if((f.left!=null && f.left<0) || (f.right!=null && f.right<=Objects.requireNonNullElse(f.left,0)))
            throw bad("时间片结束位置必须大于起始位置");
        var axis=buckets(u.asset.duration(),step,u.raw);
        if(export)axis=axis.stream().filter(b->(f.left==null||b.end()>f.left)&&(f.right==null||b.start()<f.right)).toList();
        var filtered=u.stats.keySet().stream().filter(uid->match(data.context.people().get(uid),u.stats.get(uid),f)).toList();
        List<Learner> rows=new ArrayList<>();
        for(var uid:export?filtered:filtered.stream().skip((long)(page-1)*size).limit(size).toList()){
            List<Bucket> cells=export?List.of():buckets(u.asset.duration(),step,Map.of(uid,u.raw.get(uid))).stream()
                .filter(b->(f.left==null||b.end()>f.left)&&(f.right==null||b.start()<f.right)).toList();
            rows.add(new Learner(data.context.people().get(uid),u.stats.get(uid),cells));
        }
        Long uid=personal?data.context.people().keySet().stream().findFirst().orElse(null):null;
        return new Detail(video(u,board,personal),axis,rows,filtered.size(),uid==null?0:study.position(s.classId,uid,u.asset),
            uid==null?List.of():u.raw.getOrDefault(uid,List.of()),step);
    }

    /** Compact projection for existing student home, calendar, outline and report endpoints. */
    public record Activity(Map<String,Progress> progress,List<Day> days,Map<String,Asset> assets) {
        public double seconds(){return progress.values().stream().mapToDouble(Progress::seconds).sum();}
        public long watched(){return progress.values().stream().filter(x->x.covered()>0).count();}
    }
    public Activity activity(Long cid){
        Long uid=catalog.access().studentId();
        Data d=data(new Scope(cid,null,null,uid,null,null,null,null));
        Map<String,Progress> progress=new LinkedHashMap<>();
        for(var unit:d.units)if(unit.stats.containsKey(uid))progress.put(unit.asset.key(),unit.stats.get(uid));
        return new Activity(progress,trend(d),d.context.assets());
    }
    public Map<String,Object> resume(List<TeachingClass> classes){
        long latest=0;
        Map<String,Object> result=new LinkedHashMap<>();
        for(var tc:classes){
            var state=activity(tc.getId());
            for(var item:state.progress.entrySet()){
                var value=item.getValue();
                if(value.last()<=latest)continue;
                latest=value.last();
                var a=state.assets.get(item.getKey());
                boolean standalone=a.key().startsWith("VIDEO:");
                long id=Long.parseLong(a.key().split(":")[1]);
                result.clear();result.put("classId",tc.getId());
                if(standalone)result.put("videoId",id);else result.put("resourceId",id);
                result.put("asset",a.key());result.put("courseName",tc.getClassName());
                result.put("chapterTitle",a.chapter());result.put("lastLearn",a.title());result.put("progress",value.percent());
                result.put("link","/student/reports?asset="+a.key());
            }
        }
        return result;
    }
}
