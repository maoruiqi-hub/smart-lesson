package com.smartcourse.backend.service;

import java.util.*;
import static java.lang.Math.*;

/** Video coordinates in seconds. Wall clock bounds are epoch milliseconds. All intervals are half open. */
public final class VideoMath {
    private VideoMath() {}
    public record Range(double start,double end) {
        double length(){return max(0,end-start);}
        double intersect(double a,double b){return max(0,min(b,end)-max(a,start));}
    }
    public record Play(long student,String session,double start,double end,long began,long ended) {
        Play clip(long lo,long hi){
            long a=max(lo,began), b=min(hi,ended);
            if(a>=b || end<=start)return null;
            if(a==began && b==ended)return this;
            double scale=(end-start)/(ended-began);
            return new Play(student,session,start+(a-began)*scale,start+(b-began)*scale,a,b);
        }
    }
    public record Progress(double covered,double content,double repeated,double seconds,Double percent,
                           boolean complete,int sessions,int reviews,long first,long last,double farthest,
                           List<Range> watched,List<Range> gaps,List<Range> repeatedRanges) {}
    public record Bucket(double start,double end,int expected,int viewers,double covered,Double rate,
                         double content,double repeated,int reviewers,Double average) {}
    public record Summary(int expected,int started,int completed,int learning,int untouched,Double completion,
                          Double average, Double meanSeconds) {}
    public static double round(double n){return Math.round(n*100d)/100d;}
    static Double rate(double part,double total){return total>0?round(part*100/total):null;}
    static List<Range> merge(Collection<Range> source){
        var list=source.stream().filter(x->Double.isFinite(x.start+x.end)&&x.end>x.start)
            .sorted(Comparator.comparingDouble(Range::start)).toList();
        List<Range> out=new ArrayList<>();
        for(var x:list){
            if(out.isEmpty()||out.get(out.size()-1).end<x.start)out.add(x);
            else {
                var old=out.get(out.size()-1);
                if(x.end>old.end)out.set(out.size()-1,new Range(old.start,x.end));
            }
        }
        return out;
    }
    static double length(Collection<Range> list){double sum=0;for(var r:list)sum+=r.length();return sum;}
    static double within(List<Range> watched,List<Range> target){
        double n=0;
        for(var r:watched)for(var t:target)n+=r.intersect(t.start,t.end);
        return n;
    }
    static Progress progress(double duration,double threshold,List<Play> plays){
        List<Range> media=new ArrayList<>(), real=new ArrayList<>(), repeats=new ArrayList<>(), gaps=new ArrayList<>();
        Map<String,Long> sessions=new HashMap<>();
        long first=Long.MAX_VALUE,last=0;
        double content=0;
        for(var p:plays){
            var span=new Range(max(0,p.start),min(duration,p.end));
            if(p.ended<=p.began || !(span.length()>0))continue;
            media.add(span);
            real.add(new Range(p.began,p.ended));
            content+=span.length();
            first=min(first,p.began);last=max(last,p.ended);
            sessions.merge(p.session,p.began,Math::min);
        }
        media.sort(Comparator.comparingDouble(Range::start));
        double edge=0;
        for(var x:media){
            if(x.start>edge)gaps.add(new Range(edge,x.start));
            if(x.start<edge)repeats.add(new Range(x.start,min(edge,x.end)));
            edge=max(edge,x.end);
        }
        if(edge<duration)gaps.add(new Range(edge,duration));
        var watched=merge(media);
        double covered=length(watched);
        int reviews=0;
        if(sessions.size()>1){
            List<Range> seen=new ArrayList<>();
            var grouped=new HashMap<String,List<Range>>();
            for(var p:plays)grouped.computeIfAbsent(p.session,k->new ArrayList<>()).add(new Range(p.start,p.end));
            for(String k:sessions.keySet().stream().sorted(Comparator.comparingLong(sessions::get)).toList()){
                if(within(seen,grouped.get(k))>0.001)reviews++;
                seen.addAll(grouped.get(k));
                seen=merge(seen);
            }
        }
        return new Progress(covered,content,max(0,content-covered),length(merge(real))/1000,rate(covered,duration),
                duration>0 && covered*100+1e-7>=threshold*duration,sessions.size(),reviews,last==0?0:first,last,
                edge,watched,gaps,merge(repeats));
    }
    static Summary summary(Collection<Progress> all){
        int n=all.size(),started=0,done=0;
        double covered=0,seconds=0;
        boolean known=true;
        for(var p:all){
            if(p.covered>0)started++;
            if(p.complete)done++;
            if(p.percent==null)known=false;else covered+=p.percent;
            seconds+=p.seconds;
        }
        return new Summary(n,started,done,started-done,n-started,known?rate(done,n):null,
                 known&&n>0?round(covered/n):null,n>0?round(seconds/n):null);
    }
    static List<Bucket> buckets(double duration,int step,Map<Long,List<Play>> byPerson){
        if(step<=0||duration<=0)return List.of();
        int n=(int)ceil(duration/step);
        double[] covered=new double[n],total=new double[n];
        int[] viewers=new int[n],reviews=new int[n];
        for(var plays:byPerson.values()){
            if(plays.isEmpty())continue;
            double[] sum=new double[n], net=new double[n];
            List<Range> ranges=new ArrayList<>();
            for(var p:plays){
                Range r=new Range(p.start,p.end);
                ranges.add(r);add(r,step,sum);
            }
            for(var r:merge(ranges))add(r,step,net);
            for(int i=0;i<n;i++){
                if(net[i]>0)viewers[i]++;
                if(sum[i]-net[i]>1e-6)reviews[i]++;
                total[i]+=sum[i];covered[i]+=net[i];
            }
        }
        List<Bucket> out=new ArrayList<>();
        int size=byPerson.size();
        for(int i=0;i<n;i++){
            double a=i*step,b=min(duration,a+step);
            out.add(new Bucket(a,b,size,viewers[i],round(covered[i]),rate(covered[i],(b-a)*size),
                    round(total[i]),round(max(0,total[i]-covered[i])),reviews[i],size>0?round(covered[i]/size):null));
        }
        return out;
    }
    private static void add(Range r,int step,double[] bins){
        for(int i=max(0,(int)(r.start/step));i<bins.length && i*step<r.end;i++)
            bins[i]+=r.intersect(i*step,(i+1)*step);
    }
}
