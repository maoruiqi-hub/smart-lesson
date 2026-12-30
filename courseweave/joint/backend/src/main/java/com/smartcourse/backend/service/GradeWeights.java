package com.smartcourse.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.common.BusinessException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.*;
import static com.smartcourse.backend.service.GradeMath.*;

@Service
public class GradeWeights {
    private static final ObjectMapper JSON=new ObjectMapper()
            .enable(com.fasterxml.jackson.databind.DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private final EntityManager em;

    public GradeWeights(EntityManager em) { this.em=em; }
    record Configuration(int version,List<Weight> weights,List<Weight> defaults) {}

    private static Map<String,Object> parse(String raw) {
        if(raw==null || raw.isBlank()) return new LinkedHashMap<>();
        try {
            if(raw.startsWith("\"")) raw=JSON.readValue(raw,String.class);
            return JSON.readValue(raw,new TypeReference<LinkedHashMap<String,Object>>(){});
        } catch(Exception e) { throw new BusinessException(409,"班级原有配置无法读取，请核实后再修改"); }
    }

    static List<Weight> defaults(Map<String,Integer> counts) {
        if(counts.isEmpty()) return List.of(new Weight("作业",BigDecimal.valueOf(40),0),new Weight("考试",BigDecimal.valueOf(60),0));
        List<Weight> result=new ArrayList<>();
        int i=0;
        for (var entry:counts.entrySet()) {
            int points=10000/counts.size() + (i++<10000%counts.size() ? 1:0);
            result.add(new Weight(entry.getKey(),BigDecimal.valueOf(points,2),entry.getValue()));
        }
        return result;
    }

    public static List<Weight> decode(Object values) {
        if (!(values instanceof List<?> list)) throw invalid("请传入成绩组成列表");
        List<Weight> weights=new ArrayList<>();
        for(Object item:list) {
            if(!(item instanceof Map<?,?> row) || !(row.get("label") instanceof String label)
                    || !(row.get("value") instanceof Number number)) throw invalid("请填写组成名称和权重数值");
            weights.add(new Weight(label.strip(),new BigDecimal(number.toString()),0));
        }
        validate(weights);
        return weights;
    }

    static Configuration read(TeachingClass teaching,List<LearningTask> tasks) {
        var info=parse(teaching.getCourseInfoJson());
        var counts=new TreeMap<String,Integer>();
        for (var t:tasks) if(!GradeSource.component(t).isEmpty()) counts.merge(GradeSource.component(t),1,Integer::sum);
        var defaults=defaults(counts);
        List<Weight> weights=new ArrayList<>();
        if(info.get("gradeWeights") instanceof List<?> list && !list.isEmpty()) {
            for(Weight w:decode(list)) {
                weights.add(new Weight(w.label(),w.value(),counts.getOrDefault(w.label(),0)));
                counts.remove(w.label());
            }
            counts.forEach((label,count)->weights.add(new Weight(label,BigDecimal.ZERO,count)));
        } else weights.addAll(defaults);
        return new Configuration(info.get("gradeVersion") instanceof Number n?n.intValue():0,weights,defaults);
    }

    // Called inside the owning write transaction, including the original settings API.
    public void save(TeachingClass teaching, Long teacherId, Integer revision, List<Weight> weights,
                     List<LearningTask> tasks) {
        validate(weights);
        em.refresh(teaching,LockModeType.PESSIMISTIC_WRITE);
        if(!teacherId.equals(teaching.getTeacherId())) throw ClassAccess.denied();
        Map<String,Object> info=parse(teaching.getCourseInfoJson());
        int version=info.get("gradeVersion") instanceof Number n?n.intValue():0;
        if(revision!=null && version!=revision) throw new BusinessException(409,"其他页面已修改权重，请刷新后再保存");
        var labels=new HashSet<String>();
        weights.forEach(w->labels.add(w.label().strip()));
        for(var t:tasks) {
            String label=GradeSource.component(t);
            if(!label.isBlank() && !labels.contains(label)) throw invalid("已有任务使用“"+label+"”，如不计入请将该项权重设为 0");
        }
        var next=weights.stream().map(w->Map.of("label",w.label().strip(),"value",w.value())).toList();
        try {
            em.persist(new GradeWeightChange(teaching.getId(),teacherId,version+1,
                    JSON.writeValueAsString(info.get("gradeWeights")),JSON.writeValueAsString(next)));
            info.put("gradeWeights",next);
            info.put("gradeVersion",version+1);
            teaching.setCourseInfoJson(JSON.writeValueAsString(info));
        } catch (java.io.IOException e) { throw invalid("无法保存成绩配置"); }
    }
}
