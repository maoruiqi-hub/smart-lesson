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
public class VideoStudyService {
    private final VideoCatalog catalog;
    private final TaskSubmissionRepository submissions;
    @PersistenceContext EntityManager em;

    public VideoStudyService(VideoCatalog c,TaskSubmissionRepository s){catalog=c;submissions=s;}
    public record Open(String asset,String revision,Long taskId,Long studentId){}
    public record Ticket(String session,long serverTime,double position,Progress progress){}
    public record Report(String session,String eventKey,Long began,Long ended,Long fromMs,Long toMs,
                         Double speed,Long positionMs,Boolean close,Long studentId){}
    public record Receipt(boolean duplicate,boolean closed,double position,Progress progress){}
    public void validateAssignment(List<Long> ids){
        if(ids==null||ids.isEmpty()||em.createQuery("select count(r) from CourseResource r where r.id in :ids and r.deleted=false and r.resourceType='VIDEO'",Long.class)
                .setParameter("ids",ids).getSingleResult()!=new HashSet<>(ids).size())throw bad("请选择有效的视频资源");
    }
    static long from(Assignment t){return t==null?0:stamp(t.start(),0);}
    static long until(Assignment t){return t==null?Long.MAX_VALUE:stamp(t.deadline(),Long.MAX_VALUE);}
    static void check(Asset a,String version){
        if(!a.revision().equals(version))throw conflict("视频已更新，请重新进入");
        if(a.duration()<1||a.duration()>86400)throw conflict("视频时长暂不可用，请联系教师确认");
    }
    @Transactional
    public Ticket open(Long cid,Open req){
        long uid=catalog.access().self(req.studentId);
        var ctx=catalog.context(cid,uid);
        var asset=ctx.asset(req.asset);
        check(asset,req.revision);
        asset.task(req.taskId);
        double position=position(cid,uid,asset);
        var s=new VideoSession();
        s.id=UUID.randomUUID().toString();s.classId=cid;s.asset=asset.key();s.revision=asset.revision();
        s.studentId=uid;s.taskId=req.taskId;
        s.openedAt=System.currentTimeMillis();s.lastAt=0;s.positionMs=Math.round(position*1000);
        em.persist(s);
        return new Ticket(s.id,s.openedAt,position,personal(cid,uid,asset,req.taskId));
    }
    double position(Long cid,Long uid,Asset a){
        return em.createQuery("select s.positionMs from VideoSession s where s.studentId=:uid and s.classId=:cid and s.asset=:key and s.revision=:rev and s.lastAt>0 order by s.lastAt desc",Long.class)
                .setParameter("cid",cid).setParameter("uid",uid).setParameter("key",a.key()).setParameter("rev",a.revision())
                .setMaxResults(1).getResultStream().findFirst().orElse(0L)/1000d;
    }
    static void validate(Report r,long opened,long now,int duration){
        if(r.began==null||r.ended==null||r.fromMs==null||r.toMs==null||r.speed==null||r.positionMs==null
                ||r.positionMs<0||r.positionMs>duration*1000L||r.began<opened-100||r.began>r.ended||r.ended>now+1500
                ||r.ended-r.began>30000||r.fromMs<0||r.fromMs>r.toMs||r.toMs>duration*1000L
                ||!Set.of(0.5,0.75,1.0,1.25,1.5,2.0).contains(r.speed))throw bad("无效的播放位置、时间或倍速");
        long elapsed=r.ended-r.began,content=r.toMs-r.fromMs;
        if(content>0 && (elapsed<=0||Math.abs(content-r.speed*elapsed)>Math.min(480,40+elapsed*0.12))
                ||content==0&&elapsed!=0)throw bad("观看区间与实际播放时间不一致");
    }
    @Transactional
    public Receipt report(Long cid,Report r){
        long uid=catalog.access().self(r.studentId);
        if(r.session==null||r.eventKey==null||!r.eventKey.matches("[a-zA-Z0-9_-]{1,64}"))throw bad("缺少播放会话或上报标识");
        // Serialize only this learner's writes, including concurrent windows and devices.
        em.find(User.class,uid,LockModeType.PESSIMISTIC_WRITE);
        var s=em.find(VideoSession.class,r.session,LockModeType.PESSIMISTIC_WRITE);
        if(s==null||uid!=s.studentId||!cid.equals(s.classId))throw ClassAccess.denied();
        var ctx=catalog.context(cid,uid);
        var a=ctx.asset(s.asset);check(a,s.revision);
        a.task(s.taskId);
        boolean duplicate=em.createQuery("select count(v) from VideoSpan v where v.sessionId=:s and v.eventKey=:e",Long.class)
                .setParameter("s",s.id).setParameter("e",r.eventKey).getSingleResult()>0;
        if(!duplicate){
            long now=System.currentTimeMillis();
            if(now-s.openedAt>12*3600000L||s.closed)throw conflict("会话已结束，请重新播放");
            validate(r,s.openedAt,now,a.duration());
            if(r.toMs>r.fromMs){
                long cursor=r.began;
                // First arrival wins the wall-clock overlap. Do not award two simultaneous players.
                var overlaps=em.createQuery("select v.began,v.ended from VideoSpan v where v.studentId=:uid and v.ended>:lo and v.began<:hi order by v.began",Object[].class)
                        .setParameter("uid",uid).setParameter("lo",cursor).setParameter("hi",r.ended).getResultList();
                int part=0;
                for(var row:overlaps){
                    long stop=(Long)row[0];
                    if(stop>cursor)save(s,r,cursor,stop,part++);
                    cursor=Math.max(cursor,(Long)row[1]);
                }
                if(cursor<r.ended)save(s,r,cursor,r.ended,part);
                else if(part==0)save(s,r,r.ended,r.ended,0);
            }else save(s,r,r.ended,r.ended,0);
            if(r.ended>=s.lastAt){s.lastAt=r.ended;s.positionMs=r.positionMs;}
            s.closed=Boolean.TRUE.equals(r.close);
            em.flush();
            if(r.toMs>r.fromMs)credit(ctx,uid,a);
        }
        return new Receipt(duplicate,s.closed,s.positionMs/1000d,personal(cid,uid,a,s.taskId));
    }
    private void save(VideoSession s,Report r,long start,long end,int part){
        var v=new VideoSpan();
        v.asset=s.asset;v.revision=s.revision;v.studentId=s.studentId;v.classId=s.classId;
        v.sessionId=s.id;v.eventKey=part==0?r.eventKey:r.eventKey+"."+part;
        v.began=start;v.ended=end;v.speed=r.speed;
        double factor=(r.toMs-r.fromMs)/(double)Math.max(1L,r.ended-r.began);
        v.fromMs=r.fromMs+Math.round((start-r.began)*factor);v.toMs=r.fromMs+Math.round((end-r.began)*factor);
        em.persist(v);
    }
    private void credit(Context ctx,long uid,Asset a){
        for(var link:a.tasks().stream().sorted(Comparator.comparingLong(Assignment::id)).toList()){
            if(!link.monitored()||!"PUBLISHED".equals(link.status()))continue;
            var task=catalog.tasks().lockTask(link.id()).orElseThrow(ClassAccess::denied);
            if(!"PUBLISHED".equals(task.getStatus()))continue;
            if(submissions.findByTaskIdAndStudentId(link.id(),uid).isPresent())continue;
            var keys=ids(task);
            if(keys.isEmpty()||!keys.stream().allMatch(id->{
                var video=ctx.assets().get("RESOURCE:"+id);
                return video!=null&&personal(task.getClassId(),uid,video,link.id()).complete();
            }))continue;
            var row=new TaskSubmission();row.setTaskId(task.getId());row.setStudentId(uid);
            row.setSubmitText("全部关联视频均已达到 "+link.threshold()+"% 覆盖要求");
            row.setStatus("SUBMITTED");row.setSubmitAt(ExamClock.now());
            submissions.save(row);
        }
    }
    private Progress personal(Long cid,Long uid,Asset a,Long task){
        var link=a.task(task);
        var rows=load(cid,uid,Map.of(a.key(),a),from(link),until(link));
        return progress(a.duration(),a.threshold(task),rows.getOrDefault(a.key(),Map.of()).getOrDefault(uid,List.of()));
    }
    // Project scalar columns instead of attaching the historical event table to the persistence context.
    Map<String,Map<Long,List<Play>>> load(Long cid,Long uid,Map<String,Asset> assets,long lo,long hi){
        Map<String,Map<Long,List<Play>>> result=new HashMap<>();
        if(assets.isEmpty()||lo>=hi)return result;
        var query=em.createQuery("select v.asset,v.revision,v.studentId,v.sessionId,v.fromMs,v.toMs,v.began,v.ended from VideoSpan v "
            +"where v.classId=:cid and v.asset in :keys and v.ended>:lo and v.began<:hi and v.toMs>v.fromMs"
            +(uid==null?"":" and v.studentId=:uid"),Object[].class)
            .setParameter("cid",cid).setParameter("keys",assets.keySet()).setParameter("lo",lo).setParameter("hi",hi);
        if(uid!=null)query.setParameter("uid",uid);
        try(var stream=query.getResultStream()){
            stream.forEach(r->{
                String key=(String)r[0];Asset a=assets.get(key);
                if(a==null||!a.revision().equals(r[1]))return;
                var p=new Play((Long)r[2],(String)r[3],(Long)r[4]/1000d,(Long)r[5]/1000d,(Long)r[6],(Long)r[7]).clip(lo,hi);
                if(p!=null)result.computeIfAbsent(key,k->new HashMap<>()).computeIfAbsent(p.student(),k->new ArrayList<>()).add(p);
            });
        }
        return result;
    }
}
