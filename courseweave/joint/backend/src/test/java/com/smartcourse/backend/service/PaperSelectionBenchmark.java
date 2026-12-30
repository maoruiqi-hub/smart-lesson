package com.smartcourse.backend.service;

import com.smartcourse.backend.service.PaperSelection.*;
import java.math.BigDecimal;
import java.util.*;

/** In-memory, synthetic inputs only. No database or web calls. Run main to measure this JVM. */
public final class PaperSelectionBenchmark {
    static final Map<String,Quota> STRUCTURE = Map.of(
            "SINGLE",new Quota(8,BigDecimal.valueOf(4)),
            "MULTIPLE",new Quota(4,BigDecimal.valueOf(5)),
            "JUDGE",new Quota(4,BigDecimal.valueOf(2)),
            "FILL",new Quota(2,BigDecimal.valueOf(5)),
            "SHORT",new Quota(2,BigDecimal.valueOf(15)));
    static final Map<String,BigDecimal> RATIOS = Map.of("EASY",BigDecimal.valueOf(30),
            "MEDIUM",BigDecimal.valueOf(50),"HARD",BigDecimal.valueOf(20));

    static List<Candidate> synthetic(int size) {
        List<Candidate> pool = new ArrayList<>();
        Random random = new Random(317L);
        for (int i=0; i<size; i++) {
            String type = PaperSelection.TYPES.get(i%5);
            String difficulty = PaperSelection.LEVELS.get(random.nextInt(3));
            long tag = 1 + i%120;
            List<Long> tags = (i%4==0) ? List.of(tag,tag%120+1) : List.of(tag);
            pool.add(new Candidate(17L + i*13,type,difficulty,(tag-1)/10+1,tags,random.nextInt(6)));
        }
        return pool;
    }

    static Rules standard(long seed) {
        return new Rules("GENERATE",BigDecimal.valueOf(100),STRUCTURE,RATIOS,null,null,
                List.of(2L,11L,70L),null,null,null,null,true,true,seed,null,null);
    }

    private static void verify(Map<Long,Candidate> bank, Result result) {
        if (!result.feasible()) throw new AssertionError(result.messages());
        Set<Long> ids = new HashSet<>(), nodes = new HashSet<>();
        Map<String,Integer> types = new HashMap<>(), levels = new HashMap<>();
        BigDecimal points = BigDecimal.ZERO;
        for (Row item : result.questions()) {
            Candidate q = bank.get(item.id());
            if (q == null || !ids.add(item.id()) || item.questionScore().compareTo(STRUCTURE.get(q.type()).score()) != 0)
                throw new AssertionError("ID 或小题分值不符合规则");
            nodes.addAll(q.nodes());
            types.merge(q.type(),1,Integer::sum);
            levels.merge(q.difficulty(),1,Integer::sum);
            points = points.add(item.questionScore());
        }
        if (ids.size()!=20 || points.compareTo(BigDecimal.valueOf(100))!=0 ||
                !nodes.containsAll(List.of(2L,11L,70L)) ||
                !levels.equals(Map.of("EASY",6,"MEDIUM",10,"HARD",4)) ||
                !types.equals(Map.of("SINGLE",8,"MULTIPLE",4,"JUDGE",4,"FILL",2,"SHORT",2)))
            throw new AssertionError("题量、配分、难度或覆盖校验失败");
    }

    public static void main(String[] args) {
        for (int size : List.of(300,1000,5000)) {
            List<Candidate> data = synthetic(size);
            Map<Long,Candidate> lookup = new HashMap<>();
            data.forEach(c -> lookup.put(c.id(),c));
            long total = 0L, max = 0L;
            Set<Set<Long>> unique = new HashSet<>();
            for (int i=-10; i<50; i++) {
                Rules request = standard(i);
                long start = System.nanoTime();
                Result result = new PaperSelection(request,data,Map.of()).solve();
                long elapsed = System.nanoTime()-start;
                verify(lookup,result);
                if (i < 0) continue;
                unique.add(new HashSet<>(result.questions().stream().map(Row::id).toList()));
                total += elapsed;
                max = Math.max(max,elapsed);
            }
            System.out.printf(Locale.ROOT,"synthetic=%d passed=50 failed=0 avgMs=%.4f maxMs=%.4f distinct=%d%n",
                    size,total/50e6,max/1e6,unique.size());
        }
    }
}
