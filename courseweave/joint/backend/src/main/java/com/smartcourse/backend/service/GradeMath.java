package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import java.math.*;
import java.util.*;
import static java.math.BigDecimal.*;

public final class GradeMath {
    private GradeMath() {}
    static final BigDecimal HUNDRED = valueOf(100);
    private static final MathContext PRECISION = MathContext.DECIMAL128;
    public record Weight(String label, BigDecimal value, int taskCount) {}
    public record Mark(String label, BigDecimal score, BigDecimal total, boolean exempt) {}
    public record Component(String label, BigDecimal value, int taskCount, BigDecimal score,
                            BigDecimal totalScore, BigDecimal percent, BigDecimal contribution, int completed) {}
    public record Scores(List<Component> components, BigDecimal stageScore, BigDecimal finalScore,
                         BigDecimal completedWeight, BigDecimal contribution) {}
    public record Bin(String label,int min,int max,int count,BigDecimal rate) {}
    public record Stats(int size,int count,BigDecimal average,BigDecimal highest,BigDecimal lowest,
                        BigDecimal passRate,BigDecimal excellentRate,BigDecimal median,BigDecimal deviation,
                        int pending,int ready,List<Bin> distribution) {}

    public static BigDecimal out(BigDecimal x) { return x==null ? null : x.setScale(2,RoundingMode.HALF_UP); }

    public static BigDecimal ratio(BigDecimal a,BigDecimal b) {
        return a==null || b==null || b.signum()<=0 ? null : a.multiply(HUNDRED).divide(b,PRECISION);
    }

    private static BigDecimal rate(int n,int all) { return out(ratio(valueOf(n),valueOf(all))); }

    public static void validate(List<Weight> weights) {
        if (weights==null || weights.isEmpty() || weights.size()>80) throw invalid("请设置有效的成绩组成");
        Set<String> labels = new HashSet<>();
        BigDecimal sum = ZERO;
        for (var w:weights) {
            if (w==null || w.label()==null || w.label().isBlank() || w.label().strip().length()>80
                    || !labels.add(w.label().strip())) throw invalid("成绩组成名称为空、重复或过长");
            if (w.value()==null || w.value().signum()<0 || w.value().compareTo(HUNDRED)>0
                    || w.value().stripTrailingZeros().scale()>2) throw invalid("权重须为 0 至 100 的数值，最多两位小数");
            sum = sum.add(w.value());
        }
        if (sum.compareTo(HUNDRED)!=0) throw invalid("权重合计必须是 100%，当前为 "+sum.toPlainString()+"%");
    }

    static BusinessException invalid(String msg) { return new BusinessException(400,msg); }

    public static Scores calculate(List<Weight> weights,List<Mark> marks) {
        BigDecimal earned=ZERO, active=ZERO, exemptWeight=ZERO;
        boolean complete=true;
        List<Component> components=new ArrayList<>();
        for (Weight w:weights) {
            BigDecimal part=ZERO, full=ZERO;
            int done=0, exemptions=0;
            for (Mark m:marks) {
                if (!w.label().equals(m.label())) continue;
                if (m.exempt()) { exemptions++; continue; }
                if (m.score()==null || m.total()==null || m.total().signum()<=0 || m.score().signum()<0
                        || m.score().compareTo(m.total())>0) continue;
                part=part.add(m.score()); full=full.add(m.total()); done++;
            }
            BigDecimal percent=ratio(part,full);
            BigDecimal contribution=percent==null ? null : percent.multiply(w.value()).movePointLeft(2);
            if (contribution!=null) { active=active.add(w.value()); earned=earned.add(contribution); }
            if (w.value().signum()>0) {
                if (w.taskCount()>0 && w.taskCount()==exemptions) exemptWeight=exemptWeight.add(w.value());
                else if (done==0 || done+exemptions<w.taskCount()) complete=false;
            }
            components.add(new Component(w.label(),w.value(),w.taskCount(),done==0?null:part,full,out(percent),out(contribution),done));
        }
        BigDecimal stage=out(ratio(earned,active));
        return new Scores(components,stage,complete && active.add(exemptWeight).compareTo(HUNDRED)==0 ? stage:null,
                out(active),out(earned));
    }

    public static Stats stats(Collection<BigDecimal> values,int size,int pending,int ready) {
        var v=values.stream().filter(Objects::nonNull).sorted().toList();
        int n=v.size();
        int[] edges={0,60,70,80,90,100};
        int[] bins=new int[5];
        for (BigDecimal b:v) {
            int index=0;
            while(index<4 && b.compareTo(valueOf(edges[index+1]))>=0) index++;
            bins[index]++;
        }
        List<Bin> dist=new ArrayList<>();
        for(int i=0;i<5;i++) dist.add(new Bin(i==0?"不足 60":i==4?"90–100":edges[i]+"–<"+edges[i+1],
                edges[i],edges[i+1],bins[i],rate(bins[i],n)));
        if(n==0) return new Stats(size,0,null,null,null,null,null,null,null,pending,ready,dist);
        BigDecimal mean=v.stream().reduce(ZERO,BigDecimal::add).divide(valueOf(n),PRECISION);
        BigDecimal variance=v.stream().map(x->x.subtract(mean).pow(2)).reduce(ZERO,BigDecimal::add).divide(valueOf(n),PRECISION);
        var median=v.get(n/2).add(v.get((n-1)/2)).divide(valueOf(2));
        return new Stats(size,n,out(mean),out(v.get(n-1)),out(v.get(0)),rate(n-bins[0],n),rate(bins[4],n),
                out(median),out(variance.sqrt(PRECISION)),pending,ready,dist);
    }
}
