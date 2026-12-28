package com.neu.CoursePlatform.student.tower;

import java.util.*;
import static com.neu.CoursePlatform.student.tower.TowerPlanner.*;
import static com.neu.CoursePlatform.student.tower.TowerStudyReader.*;

/** One seed per run. Only the server keeps the seed and the question manifest. */
final class TowerJourney {
    record QuestionRef(String id, int difficulty) {}
    record State(String difficulty, boolean firstPerfect, long seed, Map<String,List<String>> packs) {}
    enum Mode {
        EASY(5,6,5,1,3,4), MEDIUM(7,9,8,3,4,3), HARD(10,12,11,5,5,2);
        final int min, max, preset, rank, size, interval;
        Mode(int min,int max,int preset,int rank,int size,int interval) {
            this.min=min; this.max=max; this.preset=preset;
            this.rank=rank; this.size=size; this.interval=interval;
        }
        String key() { return name().toLowerCase(Locale.ROOT); }
        static Mode parse(String key) {
            return Arrays.stream(values()).filter(m->m.key().equals(key)).findFirst()
                    .orElseThrow(()->new IllegalArgumentException("请选择简单、中等或困难"));
        }
        int total(State state) {
            return state.firstPerfect()?preset:new Random(state.seed()+ordinal()).nextInt(min,max+1);
        }
    }

    private final Map<String,List<QuestionRef>> bank;
    private final List<Point> points;
    private final List<String> recommended;
    private final Map<String,List<String>> packs=new LinkedHashMap<>();
    private final List<Room> rooms=new ArrayList<>();

    TowerJourney(Study study,Map<String,List<QuestionRef>> bank) {
        this.bank=bank;
        recommended=study.recommended();
        points=study.points().stream().filter(p->!bank.getOrDefault(p.id(),List.of()).isEmpty())
                .sorted(Comparator.comparing(Point::id)).toList();
    }

    Plan first(String version,long seed) {
        // No mastery, focus or student-specific history in the placement round.
        var point=points.stream().min(Comparator.<Point>comparingLong(p->
                -bank.get(p.id()).stream().filter(q->q.difficulty()==1).count())
                .thenComparingInt(p->-bank.get(p.id()).size()).thenComparing(Point::id));
        point.ifPresent(p->fight(p,null,"battle",5,1,null,"首关试炼 · 答完选难度，答错不扣体力"));
        return new Plan(version,"journey-1",null,rooms,List.of(),rooms.isEmpty()?List.of("本课程暂缺有效练习"):List.of(),
                1,List.of(),new State("",false,seed,packs));
    }

    Plan extend(Plan old,Set<String> cleared,Mode mode,boolean perfect) {
        if (points.isEmpty()) throw new IllegalArgumentException("暂无有效练习，原进度已保留");
        var state=new State(mode.key(),perfect,old.journey().seed(),packs);
        // A supply already reachable from a cleared room keeps its original id (including spent rests).
        for (Room n:old.nodes()) {
            if (cleared.contains(n.nodeId()) || n.optional() && cleared.containsAll(n.requires())) {
                rooms.add(n);
                if (n.enemyHp()>0) packs.put(n.nodeId(),old.journey().packs().get(n.nodeId()));
            }
        }
        var completed=rooms.stream().filter(n->n.enemyHp()>0).toList();
        int total=mode.total(state);
        if (completed.isEmpty() || completed.size()>=total) throw new IllegalArgumentException("已超过这条路线的关数，请选择更长的路线");
        Room prev=completed.get(completed.size()-1);
        int offset=perfect?0:new Random(state.seed()).nextInt(mode.interval);
        var byId=new HashMap<String,Point>();
        for (Point point:points) byId.put(point.id(),point);
        var priorities=recommended.stream().distinct().map(byId::get).filter(Objects::nonNull).iterator();
        for (int number=completed.size()+1;number<=total;number++) {
            if ((number==2 || number==4) && !hasSupply(prev)) {
                rooms.add(new Room(id(),prev.kpId(),prev.kpName(),number==2?"shop":"rest",prev.row()+1,2,
                        List.of(prev.nodeId()),true,null,number==2?"用金币补充道具":"休整一次，恢复生命",null,0,0));
            }
            boolean fixed=perfect && number<=3;
            Random random=fixed?null:new Random(state.seed() ^ (mode.ordinal()+1)*1009L ^ number*1000003L);
            // Preserve the perfect-run defaults unless a goal matches a playable point.
            var candidates=new ArrayList<>(points);
            String excluded=fixed?old.focusKpId():prev.kpId();
            if (candidates.size()>1) candidates.removeIf(p->excluded.equals(p.id()));
            Point point=candidates.get(fixed?(number-2+mode.ordinal())%candidates.size():random.nextInt(candidates.size()));
            if (number<total && priorities.hasNext()) point=priorities.next();
            boolean boss=number==total;
            boolean elite=!boss && number>=3 && (number+offset-(mode==Mode.HARD?1:0))%mode.interval==0
                    && bank.get(point.id()).size()>=3;
            String type=boss?"boss":elite?"elite":"battle";
            int size=mode.size+(boss?mode.ordinal()+1:elite?1:0);
            prev=fight(point,prev,type,size,mode.rank,random,boss?"综合试炼 · 击败守关骑士即可登顶":
                    "第 "+number+" 关 · "+(elite?"精英挑战":"普通挑战"));
        }
        return new Plan(old.graphVersion(),old.rulesVersion(),old.focusKpId(),rooms,List.of(),List.of(),1,List.of(),state);
    }

    private boolean hasSupply(Room prev) {
        return rooms.stream().anyMatch(n->n.optional() && n.requires().contains(prev.nodeId()));
    }

    private Room fight(Point point,Room prev,String type,int size,int rank,Random random,String reason) {
        String node=id();
        int row=prev==null?1:prev.row()+1;
        List<String> requires=prev==null?List.of():List.of(prev.nodeId());
        if (type.equals("elite")) {
            String event=id();
            rooms.add(new Room(event,point.id(),point.name(),"event",row++,1,requires,false,node,
                    "备战三题，或直接迎战",point.mastery(),3,0));
            requires=List.of(event);
        }
        boolean boss=type.equals("boss");
        var pool=new ArrayList<QuestionRef>();
        if (boss) rooms.stream().filter(n->n.enemyHp()>0).map(Room::kpId).distinct()
                .forEach(kp->pool.addAll(bank.getOrDefault(kp,List.of())));
        if (pool.isEmpty()) pool.addAll(bank.getOrDefault(point.id(),List.of()));
        pool.sort(Comparator.comparing(QuestionRef::id));
        if (random!=null) Collections.shuffle(pool,random);
        var used=new HashSet<String>();
        packs.values().forEach(used::addAll);
        pool.sort(Comparator.<QuestionRef>comparingInt(q->Math.abs(q.difficulty()-rank))
                .thenComparing(q->random!=null && used.contains(q.id())));
        var ids=pool.stream().limit(size).map(QuestionRef::id).toList();
        packs.put(node,ids);
        int hp=Battle.enemyHealth(ids.size());
        var room=new Room(node,point.id(),point.name(),type,row,1,requires,false,null,reason,point.mastery(),ids.size(),hp);
        rooms.add(room);
        return room;
    }

    private static String id() { return UUID.randomUUID().toString(); }
}
