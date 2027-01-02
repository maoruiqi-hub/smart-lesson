package com.smartcourse.backend.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Pure rule solver. Required knowledge points branch only when the residual
 * type / difficulty transportation problem has a feasible integral flow.
 */
public final class PaperSelection {
    public static final List<String> TYPES = List.of("SINGLE","MULTIPLE","JUDGE","FILL","SHORT","CODING");
    public static final List<String> LEVELS = List.of("EASY","MEDIUM","HARD");
    private static final Map<String,String> LABEL = Map.of("SINGLE","单选题","MULTIPLE","多选题","JUDGE","判断题",
            "FILL","填空题","SHORT","简答题","CODING","编程题","EASY","简单","MEDIUM","中等","HARD","困难");

    public record Candidate(Long id, String type, String difficulty, Long chapter, List<Long> nodes, int usage) {}
    public record Quota(int count, BigDecimal score) {}
    public record Row(Long id, BigDecimal questionScore) {}
    public record Rules(String action, BigDecimal totalScore, Map<String,Quota> types,
                        Map<String,BigDecimal> difficultyRatios, List<Long> catalogNodeIds,
                        List<Long> knowledgeNodeIds, List<Long> requiredNodeIds, String source,
                        List<Long> excludedPaperIds, List<Long> excludedQuestionIds, List<Long> lockedQuestionIds,
                        Boolean balance, Boolean preferLessUsed, Long seed, List<Row> questions, Long replaceId) {
        public Rules {
            action = action == null ? "GENERATE" : action;
            types = types == null ? Map.of() : types;
            difficultyRatios = difficultyRatios == null ? Map.of() : difficultyRatios;
            catalogNodeIds = orEmpty(catalogNodeIds);
            knowledgeNodeIds = orEmpty(knowledgeNodeIds);
            requiredNodeIds = orEmpty(requiredNodeIds);
            source = source == null ? "ALL" : source;
            excludedPaperIds = orEmpty(excludedPaperIds);
            excludedQuestionIds = orEmpty(excludedQuestionIds);
            lockedQuestionIds = orEmpty(lockedQuestionIds);
            seed = seed == null ? java.util.concurrent.ThreadLocalRandom.current().nextLong(1L << 52) : seed;
            questions = orEmpty(questions);
        }

        public Rules validation(List<Row> actual) {
            return new Rules("VALIDATE",totalScore,types,difficultyRatios,catalogNodeIds,knowledgeNodeIds,
                    requiredNodeIds,source,excludedPaperIds,excludedQuestionIds,lockedQuestionIds,
                    balance,preferLessUsed,seed,actual,null);
        }

        private static <T> List<T> orEmpty(List<T> list) { return list == null ? List.of() : list; }
    }
    public record Summary(int questionCount, BigDecimal totalScore, Map<String,Integer> typeCounts,
                          Map<String,BigDecimal> typeScores, Map<String,Integer> difficultyCounts,
                          Set<Long> chapterIds, Set<Long> coveredNodeIds, Set<Long> targetNodeIds,
                          Set<Long> missingNodeIds, BigDecimal coverageRate) {}
    public record Result(boolean feasible, String reason, List<String> messages,
                         Map<String,Integer> available, Map<String,Integer> difficultyTargets,
                         Long seed, List<Row> questions, Summary summary) {}

    private static final class Invalid extends RuntimeException {
        final String reason;
        Invalid(String reason, String message) {
            super(message);
            this.reason = reason;
        }
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new Invalid("INVALID",message);
    }

    private static void compatible(boolean ok, String message) {
        if (!ok) throw new Invalid("CONFLICT",message);
    }

    public static boolean validPoints(BigDecimal amount) {
        return amount != null && amount.signum() > 0 && amount.scale() <= 2
                && amount.compareTo(new BigDecimal("9999.99")) <= 0;
    }

    private static Map<String,Integer> zero(List<String> labels) {
        Map<String,Integer> result = new LinkedHashMap<>();
        labels.forEach(s -> result.put(s,0));
        return result;
    }

    /** Largest remainder. Ties are settled EASY, then MEDIUM, then HARD. */
    static Map<String,Integer> allocate(int count, Map<String,BigDecimal> ratios) {
        require(LEVELS.containsAll(ratios.keySet()),"难度类别只能为简单、中等或困难。");
        Map<String,Integer> target = zero(LEVELS);
        Map<String,BigDecimal> residues = new HashMap<>();
        int left = count;
        BigDecimal sum = BigDecimal.ZERO;
        for (String level : LEVELS) {
            BigDecimal ratio = ratios.getOrDefault(level,BigDecimal.ZERO);
            require(ratio != null && ratio.signum() >= 0 && ratio.compareTo(BigDecimal.valueOf(100)) <= 0,
                    "难度比例必须在 0 到 100 之间。");
            sum = sum.add(ratio);
            BigDecimal exact = ratio.multiply(BigDecimal.valueOf(count)).movePointLeft(2);
            int whole = exact.intValue();
            left -= whole;
            target.put(level,whole);
            residues.put(level,exact.subtract(BigDecimal.valueOf(whole)));
        }
        require(sum.compareTo(BigDecimal.valueOf(100)) == 0,"简单、中等和困难比例合计必须为 100%。");
        List<String> order = new ArrayList<>(LEVELS);
        order.sort((a,b) -> residues.get(b).compareTo(residues.get(a)));
        for (int i=0; i<left; i++) target.merge(order.get(i),1,Integer::sum);
        return target;
    }

    private final Rules rules;
    private final Map<Long,Candidate> pool = new LinkedHashMap<>();
    private final Map<Long,String> nodeNames;
    private final Set<Long> target = new TreeSet<>();
    private final Set<Long> mandatory;
    private final Set<Long> locks;
    private final Map<String,Integer> available = zero(TYPES);
    private final Map<String,Integer> need = zero(TYPES);
    private Map<String,Integer> levels = zero(LEVELS);
    private int total;
    private final List<Candidate> ordered;
    private final Map<Long,Integer> preference = new LinkedHashMap<>();
    private final Map<Long,Integer> tieBreak = new HashMap<>();
    private Candidate replacing;

    // Service supplies only authorized, usable, in-scope questions with confirmed knowledge IDs.
    public PaperSelection(Rules rules, Collection<Candidate> candidates, Map<Long,String> nodeNames) {
        this(rules, candidates, nodeNames, List.of());
    }

    PaperSelection(Rules rules, Collection<Candidate> candidates, Map<Long,String> nodeNames, List<Long> preferredIds) {
        this.rules = rules;
        this.nodeNames = nodeNames;
        mandatory = new LinkedHashSet<>(rules.requiredNodeIds());
        locks = new LinkedHashSet<>(rules.lockedQuestionIds());
        Set<Long> excluded = new HashSet<>(rules.excludedQuestionIds());
        var scope = new HashSet<>(rules.knowledgeNodeIds());
        for (Candidate c : candidates) {
            if (excluded.contains(c.id()) || c.nodes().isEmpty() || !TYPES.contains(c.type())
                    || !LEVELS.contains(c.difficulty()) || !scope.isEmpty() && Collections.disjoint(scope,c.nodes())) continue;
            if (pool.putIfAbsent(c.id(),c) == null) available.merge(c.type(),1,Integer::sum);
        }
        if (scope.isEmpty()) pool.values().forEach(c -> target.addAll(c.nodes()));
        else target.addAll(scope);
        target.addAll(mandatory);
        ordered = new ArrayList<>(pool.values());
        ordered.sort(Comparator.comparing(Candidate::id));
        Random random = new Random(rules.seed());
        Collections.shuffle(ordered,random);
        for (Candidate candidate : ordered) tieBreak.put(candidate.id(),random.nextInt(4));
        for (Long id : preferredIds) if (pool.containsKey(id)) preference.putIfAbsent(id,preference.size());
    }

    private void checkRules() {
        require(Set.of("GENERATE","REPLACE","VALIDATE","CHECK").contains(rules.action()),"组卷操作类型无效。");
        require(TYPES.containsAll(rules.types().keySet()),"存在未支持的题型。");
        require(validPoints(rules.totalScore()),"目标总分须大于 0、低于 10000，最多两位小数。");
        BigDecimal points = BigDecimal.ZERO;
        total = 0;
        for (var entry : rules.types().entrySet()) {
            Quota q = entry.getValue();
            require(q != null && q.count() >= 0 && q.count() <= 500,"每种题量应为 0 到 500 的整数。");
            if (q.count() == 0) continue;
            require(validPoints(q.score()),LABEL.get(entry.getKey()) + "每题分值必须大于 0，最多两位小数。");
            need.put(entry.getKey(),q.count());
            total += q.count();
            points = points.add(q.score().multiply(BigDecimal.valueOf(q.count())));
        }
        require(total >= 1 && total <= 500, "试卷总题量应在 1 到 500 之间。");
        require(points.compareTo(rules.totalScore()) == 0,
                "题型分值合计 " + points + " 分，与目标总分 " + rules.totalScore() + " 分不一致。");
        levels = allocate(total,rules.difficultyRatios());
        require(locks.size() == rules.lockedQuestionIds().size(),"锁定题目列表重复。");
        for (Long id : locks) compatible(pool.containsKey(id),"锁定题目 #" + id + " 不在可用范围内，可能已被排除。");
    }

    public Result solve() {
        boolean validating = rules.action().equals("VALIDATE");
        List<Row> actual = validating ? rules.questions() : List.of();
        try {
            checkRules();
            if (!validating) {
                boolean replace = "REPLACE".equals(rules.action());
                if (replace) {
                    replacing = pool.get(rules.replaceId());
                    require(replacing != null && !locks.contains(replacing.id()), "换题前请确认该题有效且未被锁定。");
                    validate(rules.questions());
                }
                var solver = new Search();
                if (replace) {
                    require(rules.questions().stream().anyMatch(r -> r.id().equals(replacing.id())), "待换题不在试卷中。");
                    for (Row r : rules.questions()) if (!r.id().equals(replacing.id())) solver.lock(r.id());
                } else {
                    for (Long id : locks) solver.lock(id);
                }
                solver.checkAvailability();
                if (!solver.search()) throw new Invalid("CONFLICT","必考知识点与题型、难度或锁定题目冲突，无法同时满足。");
                actual = arrange(solver.chosen);
            }
            validate(actual);
            boolean preview = !"CHECK".equals(rules.action());
            return new Result(true,"OK",preview ? List.of() : scopeWarnings(),available,levels,rules.seed(),preview ? actual : List.of(),
                    preview ? summarize(actual) : null);
        } catch (Invalid problem) {
            return new Result(false,problem.reason,List.of(problem.getMessage()),available,levels,rules.seed(),
                    validating ? actual : List.of(),validating ? summarize(actual) : null);
        }
    }

    private List<String> scopeWarnings() {
        if (rules.knowledgeNodeIds().isEmpty()) return List.of();
        Set<Long> missing = new LinkedHashSet<>(rules.knowledgeNodeIds());
        for (Candidate c : pool.values()) if (need.get(c.type()) > 0 && levels.get(c.difficulty()) > 0)
            missing.removeAll(c.nodes());
        if (missing.isEmpty()) return List.of();
        List<String> names = missing.stream().limit(5).map(id -> nodeNames.getOrDefault(id,id.toString())).toList();
        return List.of("以下范围知识点缺少匹配题型及难度的候选题（共 " + missing.size() + " 个）：" +
                String.join("、",names) + "。仍可用其他选定知识点组卷。");
    }

    private List<Row> arrange(Map<Long,Candidate> chosen) {
        var sorted = new ArrayList<>(chosen.values());
        sorted.sort(Comparator.comparingInt(c -> TYPES.indexOf(c.type())));
        List<Row> rows = new ArrayList<>(Collections.nCopies(total,null));
        // Keep existing locks in place if rules still allow their positions.
        for (int i=0; i<Math.min(total,rules.questions().size()); i++) {
            Row old = rules.questions().get(i);
            if (old == null || old.id() == null) continue;
            Candidate fixed = chosen.get(old.id());
            if (fixed != null && (replacing != null || locks.contains(old.id())) && sorted.remove(fixed))
                rows.set(i,new Row(fixed.id(),rules.types().get(fixed.type()).score()));
        }
        Iterator<Candidate> next = sorted.iterator();
        for (int i=0; i<total; i++) if (rows.get(i) == null) {
            Candidate c = next.next();
            rows.set(i,new Row(c.id(),rules.types().get(c.type()).score()));
        }
        return rows;
    }

    private void validate(List<Row> rows) {
        Set<Long> ids = new HashSet<>();
        for (Row row : rows) {
            require(row != null && pool.containsKey(row.id()),"试卷中存在超出范围、被排除或不可用的题目。");
            require(ids.add(row.id()),"同一道题不能重复组卷。");
            Candidate c = pool.get(row.id());
            Quota quota = rules.types().get(c.type());
            compatible(quota != null && quota.count() > 0, "试卷包含未指定题型。");
            compatible(validPoints(row.questionScore()) && row.questionScore().compareTo(quota.score()) == 0,
                    LABEL.get(c.type()) + "应为每题 " + quota.score() + " 分。");
        }
        compatible(ids.containsAll(locks),"试卷缺少锁定题目。");
        Summary s = summarize(rows);
        for (String type : TYPES) compatible(need.get(type).equals(s.typeCounts().get(type)),
                LABEL.get(type) + "应为 " + need.get(type) + " 道，当前 " + s.typeCounts().get(type) + " 道。");
        compatible(levels.equals(s.difficultyCounts()), "试卷实际难度分布不符合规则。");
        compatible(s.totalScore().compareTo(rules.totalScore()) == 0, "试卷实际总分不符合规则。");
        compatible(s.coveredNodeIds().containsAll(mandatory),"必考知识点尚未全部覆盖。");
    }

    private Summary summarize(List<Row> rows) {
        var counts = zero(TYPES);
        var byLevel = zero(LEVELS);
        Map<String,BigDecimal> scores = new LinkedHashMap<>();
        TYPES.forEach(t -> scores.put(t,BigDecimal.ZERO));
        Set<Long> chapters = new TreeSet<>(), covered = new TreeSet<>(), seen = new HashSet<>();
        BigDecimal points = BigDecimal.ZERO;
        for (Row row : rows) {
            if (row == null) continue;
            Candidate c = pool.get(row.id());
            if (c == null || !seen.add(c.id())) continue;
            counts.merge(c.type(),1,Integer::sum);
            byLevel.merge(c.difficulty(),1,Integer::sum);
            if (row.questionScore() != null) {
                scores.merge(c.type(),row.questionScore(),BigDecimal::add);
                points = points.add(row.questionScore());
            }
            if (c.chapter() != null) chapters.add(c.chapter());
            covered.addAll(c.nodes());
        }
        Set<Long> missing = new TreeSet<>(target);
        missing.removeAll(covered);
        BigDecimal coverage = target.isEmpty() ? null : BigDecimal.valueOf((target.size()-missing.size())*100L)
                .divide(BigDecimal.valueOf(target.size()),2,RoundingMode.HALF_UP);
        return new Summary(seen.size(),points,counts,scores,byLevel,chapters,covered,target,missing,coverage);
    }

    private final class Search {
        final Map<Long,Candidate> chosen = new LinkedHashMap<>();
        final Map<Long,Integer> frequency = new HashMap<>(), chapterFrequency = new HashMap<>();
        final int[] remainingTypes = TYPES.stream().mapToInt(need::get).toArray();
        final int[] remainingLevels = LEVELS.stream().mapToInt(levels::get).toArray();
        final int[][] capacity = new int[TYPES.size()][LEVELS.size()];
        final Map<Long,List<Candidate>> support = new LinkedHashMap<>();
        final long started = System.nanoTime();
        final Comparator<Candidate> byPreference = Comparator
                .comparingInt((Candidate c) -> preference.getOrDefault(c.id(),Integer.MAX_VALUE))
                .thenComparingInt(this::cost);
        int branches;
        int bestHits = -1;
        List<Candidate> bestForced;
        int[][] bestAllocation;

        Search() {
            mandatory.forEach(id -> support.put(id,new ArrayList<>()));
            for (Candidate c : ordered) {
                if (c == replacing) continue;
                capacity[type(c)][level(c)]++;
                for (Long id : c.nodes()) if (mandatory.contains(id)) support.get(id).add(c);
            }
        }

        int type(Candidate c) { return TYPES.indexOf(c.type()); }
        int level(Candidate c) { return LEVELS.indexOf(c.difficulty()); }

        void lock(Long id) {
            Candidate c = pool.get(id);
            compatible(remainingTypes[type(c)] > 0,"锁定题目数量已超过" + LABEL.get(c.type()) + "配额。");
            compatible(remainingLevels[level(c)] > 0,"锁定题目数量已超过" + LABEL.get(c.difficulty()) + "题配额。");
            take(c,1);
        }

        void take(Candidate c, int direction) {
            if (direction == 1) chosen.put(c.id(),c); else chosen.remove(c.id());
            capacity[type(c)][level(c)] -= direction;
            remainingTypes[type(c)] -= direction;
            remainingLevels[level(c)] -= direction;
            for (Long node : c.nodes()) frequency.merge(node,direction,Integer::sum);
            if (c.chapter() != null) chapterFrequency.merge(c.chapter(),direction,Integer::sum);
        }

        void checkAvailability() {
            for (var entry : support.entrySet()) if (entry.getValue().isEmpty()) {
                throw new Invalid("INSUFFICIENT","必考知识点“" + nodeNames.getOrDefault(entry.getKey(),entry.getKey().toString()) +
                        "”没有可用题目，还缺 1 道。");
            }
            for (int i=0; i<remainingTypes.length; i++)
                enough(LABEL.get(TYPES.get(i)), remainingTypes[i],Arrays.stream(capacity[i]).sum());
            for (int j=0; j<remainingLevels.length; j++) {
                int availableCount = 0;
                for (int i=0; i<remainingTypes.length; i++) availableCount += Math.min(remainingTypes[i],capacity[i][j]);
                enough(LABEL.get(LEVELS.get(j)) + "题", remainingLevels[j],availableCount);
            }
            int deficit = remaining() - flow(null);
            if (deficit > 0) throw new Invalid("CONFLICT","题型与难度交叉配额冲突，当前组合至少还缺 " + deficit + " 道。");
        }

        void enough(String label, int required, int count) {
            if (count < required) throw new Invalid("INSUFFICIENT",label+"剩余需 "+required+" 道，可用 "+count+
                    " 道，还缺 "+(required-count)+" 道。");
        }

        int remaining() { return total - chosen.size(); }

        boolean eligible(Candidate c) {
            return remainingTypes[type(c)] > 0 && remainingLevels[level(c)] > 0 && !chosen.containsKey(c.id());
        }

        void limit() {
            if (branches > 30000) throw new Invalid("LIMIT","达到组合搜索次数上限，尚未找到可行结果，请简化必考知识点。");
            if (System.nanoTime() - started > 1_500_000_000L)
                throw new Invalid("TIMEOUT","组合搜索超时，尚未找到可行结果，可减少交叉约束再试。");
        }

        boolean search() {
            explore();
            if (bestAllocation == null) return false;
            for (Candidate c : bestForced) if (!chosen.containsKey(c.id())) take(c,1);
            complete(bestAllocation);
            return true;
        }

        void explore() {
            branches++;
            limit();
            int[][] allocation = new int[remainingTypes.length][remainingLevels.length];
            // Ignoring missing required nodes gives an upper bound for this branch.
            // With no focus this is zero, so we still stop at the first feasible paper.
            int bound = preference.isEmpty() ? flow(allocation) - remaining() : preferredFlow(allocation);
            if (bound <= bestHits) return;
            // Pick the as-yet-uncovered point with fewest eligible options.
            List<Candidate> best = null;
            int ordinary = (int) chosen.keySet().stream().filter(id -> !preference.containsKey(id)).count();
            Set<Long> reserved = new HashSet<>();
            for (var entry : support.entrySet()) {
                if (frequency.getOrDefault(entry.getKey(),0) > 0) continue;
                var options = entry.getValue().stream().filter(this::eligible).toList();
                if (options.isEmpty()) return;
                // Every disjoint set of ordinary-only options costs at least one
                // slot. Overlapping sets may share a multi-tag question.
                if (!preference.isEmpty() && options.stream().noneMatch(c ->
                        preference.containsKey(c.id()) || reserved.contains(c.id()))) {
                    options.forEach(c -> reserved.add(c.id()));
                    bound = Math.min(bound,total - ++ordinary);
                    if (bound <= bestHits) return;
                }
                if (best == null || options.size() < best.size()) best = options;
            }
            if (best == null) {
                bestHits = bound;
                bestForced = List.copyOf(chosen.values());
                bestAllocation = allocation;
                return;
            }
            var options = new ArrayList<>(best);
            options.sort(byPreference);
            // In the same type/level bucket, identical mandatory coverage is interchangeable.
            Set<List<Object>> seen = new HashSet<>();
            for (Candidate c : options) {
                limit();
                var covered = c.nodes().stream().filter(mandatory::contains)
                        .filter(id -> frequency.getOrDefault(id,0)==0).sorted().toList();
                if (!seen.add(List.of(c.type(),c.difficulty(),covered))) continue;
                take(c,1);
                explore();
                take(c,-1);
                if (bestHits >= bound) return;
            }
        }

        int cost(Candidate c) {
            int value = tieBreak.get(c.id()) + (Boolean.FALSE.equals(rules.preferLessUsed()) ? 0 : Math.min(c.usage(),100));
            if (!preference.isEmpty()) value = preference.getOrDefault(c.id(),100);
            if (replacing != null && !Collections.disjoint(c.nodes(),replacing.nodes())) value -= 10000;
            if (!Boolean.FALSE.equals(rules.balance())) {
                value += chapterFrequency.getOrDefault(c.chapter(),0) * 3;
                for (Long id : c.nodes()) if (frequency.getOrDefault(id,0) == 0) value -= 30;
            }
            for (Long id : c.nodes()) if (mandatory.contains(id) && frequency.getOrDefault(id,0) == 0) value -= 100;
            return value;
        }

        // Min-cost transportation on the six types and three difficulties. In each
        // bucket the next question costs its rank, or more than all ranks combined
        // for a non-priority question. A reverse edge can undo an earlier choice.
        int preferredFlow(int[][] allocation) {
            int n = remainingTypes.length, m = remainingLevels.length;
            long penalty = (long) total * preference.size() + 1;
            int[][][] ranks = new int[n][m][];
            int[][] size = new int[n][m];
            for (int i=0; i<n; i++) for (int j=0; j<m; j++)
                ranks[i][j] = new int[Math.min(capacity[i][j],remaining())];
            int hits = 0;
            for (Long id : preference.keySet()) {
                Candidate c = pool.get(id);
                if (chosen.containsKey(id)) { hits++; continue; }
                if (c == replacing || !eligible(c)) continue;
                int i = type(c), j = level(c);
                if (size[i][j] < ranks[i][j].length) ranks[i][j][size[i][j]++] = preference.get(id);
            }
            int[] supply = remainingTypes.clone(), demand = remainingLevels.clone();
            long[] distance = new long[n+m];
            int[] parent = new int[n+m];
            for (int unit=0; unit<remaining(); unit++) {
                Arrays.fill(parent,-1);
                Arrays.fill(distance,Long.MAX_VALUE);
                for (int i=0; i<n; i++) if (supply[i]>0) distance[i]=0;
                // Bellman-Ford handles negative reverse costs on this tiny graph.
                for (int pass=1; pass<n+m; pass++) {
                    boolean changed = false;
                    for (int i=0; i<n; i++) for (int j=0; j<m; j++) {
                        int used = allocation[i][j];
                        long add = used < size[i][j] ? ranks[i][j][used] : penalty;
                        if (used < capacity[i][j] && distance[i] != Long.MAX_VALUE
                                && distance[i]+add < distance[n+j]) {
                            distance[n+j] = distance[i]+add;
                            parent[n+j] = i;
                            changed = true;
                        }
                        if (used == 0 || distance[n+j] == Long.MAX_VALUE) continue;
                        long remove = used <= size[i][j] ? ranks[i][j][used-1] : penalty;
                        if (distance[n+j]-remove < distance[i]) {
                            distance[i] = distance[n+j]-remove;
                            parent[i] = n+j;
                            changed = true;
                        }
                    }
                    if (!changed) break;
                }
                int end = -1;
                for (int j=0; j<m; j++) if (demand[j]>0 && distance[n+j] != Long.MAX_VALUE
                        && (end<0 || distance[n+j]<distance[end])) end = n+j;
                if (end<0) return -1;
                demand[end-n]--;
                while (parent[end]>=0) {
                    int from = parent[end];
                    if (from<n) allocation[from][end-n]++;
                    else allocation[end][from-n]--;
                    end = from;
                }
                supply[end]--;
            }
            for (int i=0; i<n; i++) for (int j=0; j<m; j++)
                hits += Math.min(allocation[i][j],size[i][j]);
            return hits;
        }

        void complete(int[][] allocation) {
            // Optimize within each remaining bucket without affecting the proved margins.
            List<List<Candidate>> groups = new ArrayList<>();
            for (int i = 0; i < TYPES.size()*LEVELS.size(); i++) groups.add(new ArrayList<>());
            for (Candidate c : ordered) if (c != replacing && eligible(c))
                groups.get(type(c)*LEVELS.size()+level(c)).add(c);
            for (int i=0; i<remainingTypes.length; i++) for (int j=0; j<remainingLevels.length; j++) {
                var bucket = groups.get(i*LEVELS.size()+j);
                for (int k=0; k<allocation[i][j]; k++) {
                    limit();
                    Candidate best = Collections.min(bucket, byPreference);
                    bucket.remove(best);
                    take(best,1);
                }
            }
        }

        /** Integral s -> types -> difficulties -> t, using augmenting paths with reverse arcs. */
        int flow(int[][] allocation) {
            int n = remainingTypes.length, m = remainingLevels.length;
            int s = n+m, t = s+1;
            int[][] residual = new int[t+1][t+1];
            for (int i=0; i<n; i++) {
                residual[s][i] = remainingTypes[i];
                System.arraycopy(capacity[i],0,residual[i],n,m);
            }
            for (int j=0; j<m; j++) residual[n+j][t] = remainingLevels[j];
            int count = 0;
            int[] parent = new int[t+1], queue = new int[t+1];
            while (true) {
                Arrays.fill(parent,-1);
                int head=0, tail=0;
                queue[tail++] = s;
                parent[s] = s;
                while (head < tail && parent[t] < 0) {
                    int at = queue[head++];
                    for (int next=0; next<=t; next++) if (parent[next]<0 && residual[at][next]>0) {
                        parent[next] = at;
                        queue[tail++] = next;
                    }
                }
                if (parent[t]<0) break;
                int delta=Integer.MAX_VALUE;
                for (int v=t; v!=s; v=parent[v]) delta = Math.min(delta,residual[parent[v]][v]);
                for (int v=t; v!=s; v=parent[v]) {
                    residual[parent[v]][v] -= delta;
                    residual[v][parent[v]] += delta;
                }
                count += delta;
            }
            if (allocation != null)
                for (int i=0; i<n; i++) for (int j=0; j<m; j++) allocation[i][j] = residual[n+j][i];
            return count;
        }
    }
}
