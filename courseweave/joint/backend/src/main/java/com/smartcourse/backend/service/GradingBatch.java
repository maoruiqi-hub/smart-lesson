package com.smartcourse.backend.service;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.LearningTask;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import static com.smartcourse.backend.service.ReviewLedger.*;

@Service
public class GradingBatch {
    public record Selection(List<Long> ids,String token){}
    public record Line(long id,String state,String revision){}
    public record Plan(String token,int selected,long reused,long calls,long errors,List<Line> items){}
    private final GradingDesk desk;
    private final ReviewLedger ledger;
    private final long gap;
    private final Map<Long,AtomicBoolean> active=new ConcurrentHashMap<>();
    private final ExecutorService worker=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(8),r->{var thread=new Thread(r,"grading-queue");thread.setDaemon(true);return thread;});
    public GradingBatch(GradingDesk desk,ReviewLedger ledger,@Value("${ai.per-user-minute:3}") int rate){
        this.desk=desk;this.ledger=ledger;this.gap=60000L/Math.max(1,rate)+50;
    }
    @jakarta.annotation.PreDestroy
    public void stop(){worker.shutdownNow();}
    public Plan preview(long tid,Selection request){
        var task=ledger.scope().manage(tid);GradingDesk.writable(task);
        var ids=request.ids();
        if(ids==null||ids.isEmpty()||ids.size()>50||ids.stream().anyMatch(Objects::isNull)||new HashSet<>(ids).size()!=ids.size())
            throw GradingRules.bad("每批请选择 1 至 50 份不同提交");
        var items=new ArrayList<Line>();
        for(long id:ids){
            var w=desk.read(tid,id);
            String state=w.confirmed()?"CONFIRMED":!w.warning().isEmpty()?"INVALID":w.suggestion()!=null?"REUSED":
                !w.input().rubric().enabled()?"DISABLED":w.input().local()?"LOCAL":"QUEUED";
            items.add(new Line(id,state,w.revision()));
        }
        return new Plan(GradingDesk.digest(List.of(tid,items)),ids.size(),count(items,"REUSED"),
            count(items,"QUEUED"),count(items,"INVALID"),items);
    }
    private static long count(List<Line> list,String status){return list.stream().filter(l->status.equals(l.state)).count();}
    public Plan start(long tid,Selection selection){
        var task=ledger.scope().manage(tid);
        var plan=preview(tid,selection);
        if(!plan.token.equals(selection.token))throw stale();
        var cancel=new AtomicBoolean();
        if(active.putIfAbsent(tid,cancel)!=null)throw new BusinessException(409,"已有批次在处理");
        var context=SecurityContextHolder.createEmptyContext();
        context.setAuthentication(SecurityContextHolder.getContext().getAuthentication());
        try{
            snapshot(task,plan.items,"RUNNING");
            worker.execute(()->{
                SecurityContextHolder.setContext(context);
                try{process(task,new ArrayList<>(plan.items),cancel);}
                finally{active.remove(tid);SecurityContextHolder.clearContext();}
            });
        }catch(RuntimeException ex){
            active.remove(tid);throw new BusinessException(409,"暂时无法加入队列，请稍后重试");
        }
        return plan;
    }
    private void snapshot(LearningTask task,List<Line> list,String state){
        ledger.add(task,task.getId(),null,"BATCH",Map.of("state",state,"items",list));
    }
    private void process(LearningTask task,List<Line> items,AtomicBoolean cancel){
        long next=0;
        for(int i=0;i<items.size();i++){
            Line l=items.get(i);
            if(!Set.of("QUEUED","LOCAL").contains(l.state))continue;
            while("QUEUED".equals(l.state)&&!cancel.get()&&next>System.currentTimeMillis()){
                try{Thread.sleep(200);}catch(InterruptedException ex){Thread.currentThread().interrupt();cancel.set(true);}
            }
            String result="CANCELLED";
            if(!cancel.get()){
                items.set(i,new Line(l.id,"GENERATING",l.revision));snapshot(task,items,"RUNNING");
                if("QUEUED".equals(l.state))next=System.currentTimeMillis()+gap;
                try{desk.generate(task.getId(),l.id,false,l.revision);result="SUGGESTED";}
                catch(BusinessException e){result=e.getCode()==409?"STALE":"FAILED";}
                catch(RuntimeException e){result="FAILED";}
            }
            items.set(i,new Line(l.id,result,l.revision));
            if(!cancel.get())snapshot(task,items,"RUNNING");
        }
        snapshot(task,items,cancel.get()?"CANCELLED":"DONE");
    }
    public Map<String,Object> latest(long tid){
        var t=ledger.scope().manage(tid);
        var result=ledger.rows().findFirstByClassIdAndTargetTypeAndResultTypeOrderByIdDesc(t.getClassId(),target(t),type("BATCH"))
            .map(r->map(data(r))).orElseGet(LinkedHashMap::new);
        if("RUNNING".equals(result.get("state"))&&!active.containsKey(tid))result.put("state","INTERRUPTED");
        return result;
    }
    public void cancel(long tid){
        ledger.scope().manage(tid);
        var flag=active.get(tid);
        if(flag!=null)flag.set(true);
    }
}
