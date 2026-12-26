package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.entity.Question;
import com.neu.CoursePlatform.mapper.QuestionMapper;
import com.neu.CoursePlatform.service.QuestionAnswerEvaluator;
import org.springframework.stereotype.Component;
import java.util.*;
import java.util.regex.Pattern;
import static com.neu.CoursePlatform.student.tower.Battle.Card;

@Component
class BattlePack {
    private final QuestionMapper questions;
    private final QuestionAnswerEvaluator judge;
    private final ObjectMapper json;
    private final TowerStudyReader studies;
    private static final Pattern MARK = Pattern.compile("^\\s*([A-Za-z])(?:[.)：:、．]\\s*|\\s+)(.+)$");

    BattlePack(QuestionMapper questions, QuestionAnswerEvaluator judge, ObjectMapper json, TowerStudyReader studies) {
        this.questions=questions;
        this.judge=judge;
        this.json=json;
        this.studies=studies;
    }

    Card card(Question q) {
        if (q==null || !judge.isAutoGradable(q) || "fill".equals(q.getType()) || q.getOptions()==null) return null;
        Map<String,String> options = new LinkedHashMap<>();
        List<String> lines = new ArrayList<>(), keys = new ArrayList<>();
        try {
            var raw = json.readTree(q.getOptions());
            if (raw==null || (!raw.isArray() && !raw.isObject())) return null;
            raw.forEach(v -> lines.add(v.asText("")));
            raw.fieldNames().forEachRemaining(keys::add);
        } catch (com.fasterxml.jackson.core.JsonProcessingException badJson) {
            lines.addAll(q.getOptions().lines().filter(s->!s.isBlank()).toList());
        }
        if (lines.size()<2 || lines.size()>26) return null;
        for (int i=0;i<lines.size();i++) {
            String label = lines.get(i).trim();
            String id = !keys.isEmpty() && keys.get(i).matches("[a-zA-Z]") ?
                    keys.get(i).toUpperCase(Locale.ROOT) : String.valueOf((char)('A'+i));
            var m = MARK.matcher(label);
            if (m.matches()) {
                id=m.group(1).toUpperCase(Locale.ROOT);
                label=m.group(2);
            }
            if (label.isBlank() || options.put(id,label)!=null) return null;
        }
        var key = new ArrayList<String>();
        if ("single".equals(q.getType())) {
            for (String id:options.keySet()) if (judge.isCorrect(q,id)) key.add(id);
            if (key.size()!=1) return null;
        } else {
            if (q.getAnswer()==null) return null;
            for (String token:q.getAnswer().split("[,，;；]")) {
                Question part = new Question();
                part.setType("single");
                part.setOptions(q.getOptions());
                part.setAnswer(token);
                for (String id:options.keySet()) if (judge.isCorrect(part,id)) key.add(id);
            }
            if (!judge.isCorrect(q,key)) return null;
        }
        return new Card(q.getQuestionId(),q.getType(),q.getStem(),options,key,q.getKnowledgePointId());
    }

    boolean unchanged(Card expected, String course, String student) {
        var question = questions.selectById(expected.questionId());
        return question!=null && course.equals(question.getCourseCode()) && expected.equals(card(question))
                && studies.candidates(student,course).getOrDefault(expected.kpId(),List.of()).contains(expected.questionId());
    }

    void replaceInvalid(Battle battle,String student,String course,TowerPlanner.Plan plan,TowerPlanner.Room room) {
        int index=battle.answers.size();
        var old=battle.pack.get(index);
        if (unchanged(old,course,student)) throw new IllegalArgumentException("当前题仍有效，请继续答题");
        var used=new HashSet<String>();
        for (var item:battle.pack) used.add(item.questionId());
        var pool=studies.candidates(student,course);
        var alternatives=new LinkedHashSet<String>(pool.getOrDefault(old.kpId(),List.of()));
        if ("boss".equals(room.roomType())) {
            for (var n:plan.nodes()) alternatives.addAll(pool.getOrDefault(n.kpId(),List.of()));
        }
        for (var id:alternatives) {
            if (used.contains(id) && !id.equals(old.questionId())) continue;
            var candidate=card(questions.selectById(id));
            if (candidate==null) continue;
            battle.pack.set(index,candidate);
            battle.packId=UUID.randomUUID().toString();
            return;
        }
        throw new IllegalArgumentException("暂无替补题，进度已保留，请联系教师补充题库");
    }

    Map<String,List<TowerJourney.QuestionRef>> catalog(String student,String course) {
        var ids=studies.candidates(student,course).values().stream().flatMap(Collection::stream).toList();
        var bank=new HashMap<String,List<TowerJourney.QuestionRef>>();
        for (int i=0;i<ids.size();i+=500) {
            for (var q:questions.selectByIds(ids.subList(i,Math.min(i+500,ids.size())))) {
                if (card(q)==null) continue;
                bank.computeIfAbsent(q.getKnowledgePointId(),key->new ArrayList<>())
                        .add(new TowerJourney.QuestionRef(q.getQuestionId(),q.getDifficulty()==null?1:q.getDifficulty()));
            }
        }
        return bank;
    }

    List<Card> select(String student,String course,TowerPlanner.Plan plan,TowerPlanner.Room room,
                      boolean drill, Set<String> exclude) {
        var ranked = studies.ranked(student,course);
        var pool = ranked.byPoint();
        boolean boss = room.roomType().equals("boss");
        List<String> ids = new ArrayList<>();
        if (boss) {
            var points = plan.nodes().stream().filter(n->n.enemyHp()>0).map(TowerPlanner.Room::kpId).distinct().toList();
            for (String kp:points) ids.addAll(pool.getOrDefault(kp,List.of()));
        } else ids.addAll(pool.getOrDefault(room.kpId(),List.of()));
        // Merge knowledge points without letting earlier rooms crowd out unseen variants.
        ids.sort(Comparator.<String,Boolean>comparing(exclude::contains).thenComparingInt(ranked.priority()::get));
        int limit = drill ? 3 : boss ? 8 : room.roomType().equals("elite") ? 6 : 5;
        if (plan.journey()!=null) {
            var frozen=plan.journey().packs().getOrDefault(room.nodeId(),List.of());
            limit=drill?3:room.total();
            // Prefer the saved pack. Eligibility is still checked live, including formal exams.
            ids.sort(Comparator.<String,Boolean>comparing(exclude::contains)
                    .thenComparingInt(id->frozen.contains(id)?frozen.indexOf(id):Integer.MAX_VALUE));
        }
        var cards = new ArrayList<Card>();
        for (String id:ids) {
            var candidate = card(questions.selectById(id));
            if (candidate!=null) cards.add(candidate);
            if (cards.size()==limit) break;
        }
        if (cards.isEmpty() || (drill && cards.size()<3)) throw new IllegalArgumentException("有效练习不足，请返回地图或直接挑战");
        return cards;
    }
}
