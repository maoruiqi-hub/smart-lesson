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
import static com.smartcourse.backend.service.VideoInsights.*;
import static java.lang.Math.max;
import static java.lang.Math.min;
import static java.lang.Math.sqrt;

@Service
@Transactional(readOnly=true)
public class VideoCorrelation {
    private final VideoInsights insights;
    private final GradebookService book;
    public VideoCorrelation(VideoInsights insights,GradebookService book){this.insights=insights;this.book=book;}
    public record Point(Person person,double x,double score,double coverage,Double completion,double seconds,
                        double repeated,int reviews,int questions){}
    public record Stats(Double pearson,Double spearman,Double slope,Double intercept,Double meanX,Double meanY,
                        Double medianCoverage,Double medianScore,String message){}
    public record Group(String label,int count,Double mean,Double median,Double passRate,Double seconds){}
    public record Result(String exam,long examId,String metric,long since,long until,int total,
                         Map<String,Integer> excluded,List<Point> points,Stats stats,List<Group> groups,List<Group> quadrants){}
    static double mean(double[] v){return Arrays.stream(v).average().orElse(0);}
    static double median(double[] v){
        var copy=v.clone();Arrays.sort(copy);
        return (copy[(copy.length-1)/2]+copy[copy.length/2])/2;
    }
    static double[] ranks(double[] v){
        var order=IntStream.range(0,v.length).boxed().sorted(Comparator.comparingDouble(i->v[i])).toList();
        var ranks=new double[v.length];
        for(int i=0,j;i<order.size();i=j){
            j=i+1;while(j<v.length&&v[order.get(j)]==v[order.get(i)])j++;
            for(int k=i;k<j;k++)ranks[order.get(k)]=(i+j+1)/2d;
        }
        return ranks;
    }
    private record Fit(double r,double slope,double intercept){}
    private static Fit fit(double[] x,double[] y){
        if(x.length<2||x.length!=y.length)return null;
        double a=mean(x),b=mean(y),xx=0,yy=0,xy=0;
        for(int i=0;i<x.length;i++){
            double u=x[i]-a,v=y[i]-b;
            xx+=u*u;yy+=v*v;xy+=u*v;
        }
        if(!(xx>1e-12&&yy>1e-12)||!Double.isFinite(xx+yy+xy))return null;
        return new Fit(max(-1,min(1,xy/sqrt(xx*yy))),xy/xx,b-a*xy/xx);
    }
    static Stats stats(List<Point> points){
        double[] x=points.stream().mapToDouble(Point::x).toArray(),y=points.stream().mapToDouble(Point::score).toArray();
        var f=x.length<10?null:fit(x,y);
        Double a=x.length>0?round(mean(x)):null,b=y.length>0?round(mean(y)):null;
        if(f==null)return new Stats(null,null,null,null,a,b,null,null,
                x.length<10?"样本不足 10 人，暂不判断相关性":"学习指标或成绩没有变化，无法计算相关系数");
        double abs=Math.abs(f.r);
        String strength=abs<.2?"较弱":abs<.4?"一定程度的":abs<.6?"中等":abs<.8?"较强":"很强";
        double[] cov=points.stream().mapToDouble(Point::coverage).toArray();
        var rank=fit(ranks(x),ranks(y));
        return new Stats(f.r,rank==null?null:rank.r,f.slope,f.intercept,a,b,
                Arrays.stream(cov).distinct().count()>1?median(cov):null,median(y),
                abs<1e-10?"样本中未见线性相关":strength+(f.r>0?"正相关":"负相关"));
    }
    private static Group group(String label,List<Point> p){
        if(p.isEmpty())return new Group(label,0,null,null,null,null);
        double[] scores=p.stream().mapToDouble(Point::score).toArray();
        return new Group(label,p.size(),round(mean(scores)),round(median(scores)),
            rate(p.stream().filter(v->v.score>=60).count(),p.size()),round(p.stream().mapToDouble(Point::seconds).average().orElseThrow()));
    }
    static List<Group> groups(List<Point> points,Stats stats,boolean quadrant){
        String[] labels=quadrant?new String[]{"覆盖较低 · 分数较低","覆盖较低 · 分数较高","覆盖较高 · 分数较低","覆盖较高 · 分数较高"}:
                new String[]{"0–<25%","25–<50%","50–<75%","75–<100%","100%"};
        if(quadrant&&stats.medianCoverage==null)return List.of();
        List<Group> out=new ArrayList<>();
        for(int i=0;i<labels.length;i++){
            int index=i;
            out.add(group(labels[i],points.stream().filter(p->(quadrant?
               (p.coverage>=stats.medianCoverage?2:0)+(p.score>=stats.medianScore?1:0):(int)(p.coverage/25))==index).toList()));
        }
        return out;
    }
    public Result analyze(Scope s,Long examId,String metric){
        insights.catalog().access().manage(s.classId());
        if(s.studentId()!=null)throw bad("关联分析按教学班统计");
        var test=insights.catalog().tasks().findById(examId).filter(t->s.classId().equals(t.getClassId())&&
                Set.of("EXAM","QUIZ").contains(t.getTaskType())&&GradeSource.published(t)&&t.getStartAt()!=null)
                .orElseThrow(ClassAccess::denied);
        if(!Set.of("coverage","completion","seconds","repeated","reviews","node","chapter").contains(metric))throw bad("请选择学习指标");
        boolean node="node".equals(metric),chapter="chapter".equals(metric);
        if(node&&s.nodeId()==null||chapter&&s.chapterId()==null)throw bad("请指定对应知识点或章节");
        long end=Math.min(stamp(test.getStartAt(),0),Objects.requireNonNullElse(s.until(),Long.MAX_VALUE));
        var data=insights.data(new Scope(s.classId(),s.asset(),s.taskId(),null,s.since(),end,s.chapterId(),s.nodeId()));
        var ctx=data.context();
        var eligible=data.units().stream().filter(u->u.asset().tasks().stream().anyMatch(a->
            (s.taskId()==null||a.id()==s.taskId())&&VideoStudyService.from(a)<end)).toList();
        Map<Long,GradeItem> published=book.officialFor(s.classId(),null).stream().filter(g->examId.equals(g.getTaskId()))
                .collect(Collectors.toMap(GradeItem::getStudentId,g->g));
        Map<Long,MasteryMath.Cell> outcomes=new HashMap<>();
        if((node||chapter)&&"EXAM".equals(test.getTaskType())){
            var matrix=insights.mastery().export(new KnowledgeMasteryService.Scope(s.classId(),null,examId),null,null,chapter);
            for(var row:matrix.rows()){
                var cell=row.cells().get(node?s.nodeId():s.chapterId());
                if(cell!=null)outcomes.put(row.student().id(),cell);
            }
        }
        Map<String,Integer> reasons=new LinkedHashMap<>();
        var legacy=insights.legacy(ctx);
        List<Point> points=new ArrayList<>();
        for(var person:ctx.people().values()){
            long uid=person.id();var g=published.get(uid);
            var m=metrics(eligible,uid,node?s.nodeId():null);
            var cell=outcomes.get(uid);
            String reason=null;
            if(g==null)reason="免考或无有效正式成绩";
            else if(Set.of("ABSENT","MISSING").contains(Objects.toString(g.getOutcome(),"")))reason="缺考或未交";
            else if(eligible.isEmpty())reason="无考前视频任务";
            else if(eligible.stream().anyMatch(u->u.asset().duration()<=0||!u.stats().containsKey(uid)))reason="时长未知或免学";
            else if(m.percent()==null)reason="无有效时间标注";
            else if(legacy.containsKey(uid)&&m.seconds()==0)reason="仅有旧版记录";
            else if((chapter||node)&&(cell==null||cell.mastery()==null))reason="无对应逐题证据";
            if(reason!=null){reasons.merge(reason,1,Integer::sum);continue;}
            double score=chapter||node?cell.mastery().doubleValue():GradeMath.out(GradeMath.ratio(g.getScore(),g.getTotalScore())).doubleValue();
            var completion=rate(m.completed(),m.count());
            int reviews=eligible.stream().mapToInt(u->u.stats().get(uid).reviews()).sum();
            double x=switch(metric){
                case "seconds"->round(m.seconds()/60);case "repeated"->round(m.repeated()/60);
                case "completion"->completion;case "reviews"->reviews;default->m.percent();
            };
            points.add(new Point(person,x,score,m.percent(),completion,m.seconds(),m.repeated(),reviews,cell==null?0:cell.questionCount()));
        }
        var summary=stats(points);
        return new Result(test.getTaskTitle(),examId,metric,data.lo(),data.hi(),ctx.people().size(),reasons,points,
                summary,groups(points,summary,false),groups(points,summary,true));
    }
}
