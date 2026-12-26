package com.neu.CoursePlatform.student.tower;

import java.util.*;

final class Battle {
    record Card(String questionId, String type, String stem, Map<String,String> options,
                List<String> key, String kpId) {}
    record Feedback(int turnIndex, String stem, List<String> answer, List<String> correctOptionIds,
                    boolean correct, int damageDealt, int damageTaken, int shieldAbsorbed, int lifeRecovered) {}

    public String phase = "map", outcome, reason, nodeId, eventId, evaluationId, packId, roomType, title;
    static final int MAX_SHIELDS = 4;
    static final int MAX_POTIONS = 2;
    public long revision;
    public int life = 100, coins, winStreak, stamina, enemyHp, maxEnemyHp, combo, maxCombo, correctCount;
    public int baseGold, rushGold, killGold, lifeBefore, drillScore = -1;
    public boolean rush, drill, review, resumedLegacy, shieldUsed;
    public int potions;
    // Persist the first choice per event. Re-entering cannot create another practice reward.
    public Map<String,String> strategies = new LinkedHashMap<>();
    public String practiceShield, practiceId;
    // An unspent, legacy practice shield belongs to one elite, never to the global inventory.
    public Set<String> legacyPracticeShields = new LinkedHashSet<>();
    public List<Map<String,Object>> practiceTurns = new ArrayList<>();

    void clearPractice() {
        practiceShield=practiceId=null;
        practiceTurns.clear();
        lastDrillAnswer=null;
    }

    void grantPracticeShield() {
        if (shields.size() < MAX_SHIELDS) {
            practiceShield = UUID.randomUUID().toString();
            shields.put(practiceShield, 12);
            return;
        }
        var weakId = shields.entrySet().stream()
                .filter(e -> e.getValue() < 12)
                .map(Map.Entry::getKey)
                .findFirst().orElse(null);
        if (weakId != null) {
            shields.remove(weakId);
            practiceShield = UUID.randomUUID().toString();
            shields.put(practiceShield, 12);
            return;
        }
        coins += 10;
    }

    // A report may contain only cards that have already been graded.
    List<Map<String,Object>> answeredCards() {
        var played = new ArrayList<Map<String,Object>>();
        for (int i=0; i<answers.size(); i++) {
            Feedback f=answers.get(i);
            Card c=pack.get(i);
            Map<String,Object> row=new LinkedHashMap<>();
            row.put("turnIndex",f.turnIndex());
            row.put("stem",f.stem());
            row.put("answer",f.answer());
            row.put("correctOptionIds",f.correctOptionIds());
            row.put("correct",f.correct());
            row.put("damageDealt",f.damageDealt());
            row.put("damageTaken",f.damageTaken());
            row.put("shieldAbsorbed",f.shieldAbsorbed());
            row.put("lifeRecovered",f.lifeRecovered());
            row.put("kpId",c.kpId());
            row.put("options",c.options());
            played.add(row);
        }
        return played;
    }
    public Set<String> rested = new LinkedHashSet<>();

    enum Product {
        weak(10,8), strong(20,12), potion(20,0);
        public final int price, power;
        Product(int price,int power) { this.price=price; this.power=power; }
    }

    void supply(TowerPlanner.Room room, String choice) {
        if (choice == null) throw new IllegalArgumentException("请选择操作");
        if ("use".equals(choice) || "rest".equals(choice)) {
            if (life >= 100) throw new IllegalArgumentException("生命值已满");
            if ("use".equals(choice)) {
                if (potions <= 0) throw new IllegalArgumentException("没有恢复道具");
                potions--;
            } else if (!"rest".equals(room.roomType()) || !rested.add(room.nodeId())) {
                throw new IllegalArgumentException("此处无法再次恢复");
            }
            life = Math.min(100, life+20);
            return;
        }
        if (!"shop".equals(room.roomType())) throw new IllegalArgumentException("请先进入商店");
        Product product;
        try { product = Product.valueOf(choice); }
        catch (IllegalArgumentException unknown) { throw new IllegalArgumentException("商品不存在"); }
        if (product == Product.potion && potions >= MAX_POTIONS) {
            throw new IllegalArgumentException("恢复药已达上限（最多 " + MAX_POTIONS + " 瓶）");
        }
        if (product != Product.potion && shields.size() >= MAX_SHIELDS) {
            throw new IllegalArgumentException("护盾已达上限（最多 " + MAX_SHIELDS + " 张）");
        }
        if (coins < product.price) throw new IllegalArgumentException("金币不足");
        coins -= product.price;
        if (product == Product.potion) potions++;
        else shields.put(UUID.randomUUID().toString(), product.power);
    }
    public Feedback lastDrillAnswer;
    public Map<String,Integer> shields = new LinkedHashMap<>();
    public Map<String,Integer> masteryChanges = new LinkedHashMap<>();
    public List<Card> pack = new ArrayList<>();
    public List<Feedback> answers = new ArrayList<>();

    public boolean placement;

    void begin(TowerPlanner.Room room, List<Card> cards, boolean practice) {
        placement = false;
        drill = practice;
        phase = practice ? "drill" : "answering";
        evaluationId = UUID.randomUUID().toString();
        packId = UUID.randomUUID().toString();
        roomType = room.roomType();
        nodeId = room.nodeId();
        title = roomType.equals("boss") ? "综合试炼" : room.kpName();
        pack = cards;
        answers.clear();
        masteryChanges.clear();
        reason = outcome = null;
        correctCount = combo = maxCombo = baseGold = rushGold = killGold = 0;
        shieldUsed = false;
        lifeBefore = life;
        stamina = 30;
        int target = switch(roomType) { case "boss" -> 8; case "elite" -> 6; default -> 5; };
        int hp = switch(roomType) { case "boss" -> 54; case "elite" -> 42; default -> 30; };
        enemyHp = maxEnemyHp = (hp * cards.size() + target-1)/target;
    }

    void answer(List<String> choice, String shield, boolean correct) {
        Card card = pack.get(answers.size());
        int dealt = 0, taken = 0, absorbed = 0, healed = 0;
        int power = shield == null ? 0 : shields.remove(shield);
        if (shield != null && !drill) shieldUsed = true;
        if (correct) correctCount++;
        if (!drill) {
            combo = correct ? combo+1 : 0;
            maxCombo = Math.max(maxCombo,combo);
            if (enemyHp == 0) {
                healed = correct && !review ? Math.min(5,100-life) : 0;
                life += healed;
            } else if (correct) {
                dealt = Math.min(enemyHp,Math.min(16,8+combo*2));
                enemyHp -= dealt;
                if (enemyHp==0) phase = "bonus";
            } else {
                absorbed = Math.min(power,12);
                taken = placement ? 0 : Math.min(stamina,12-absorbed);
                stamina -= taken;
            }
        }
        answers.add(new Feedback(answers.size()+1,card.stem(),choice,card.key(),correct,dealt,taken,absorbed,healed));
        if (drill) return;
        if (stamina==0) fail("stamina_depleted");
        else if (answers.size()==pack.size()) {
            if (enemyHp>0 && roomType.equals("boss")) fail("boss_alive");
            else win(false);
        }
    }

    void fail(String why) {
        phase = "settled";
        outcome = "failed";
        reason = why;
        if (review) return;
        winStreak = 0;
        life = Math.max(0,life-25);
    }

    void win(boolean skip) {
        phase = "settled";
        outcome = skip ? "skipped" : enemyHp==0 ? "defeated" : "survived";
        if (review) return;
        baseGold = switch(roomType) { case "boss" -> 20; case "elite" -> 15; default -> 10; };
        rushGold = rush && !skip ? 10 : 0;
        killGold = !skip && enemyHp==0 ? 5 : 0;
        coins += baseGold + rushGold + killGold;
        if (!skip) {
            if (++winStreak % 3 == 0) life = Math.min(100, life + 10);
            if ("boss".equals(roomType)) life = 100;
        }
    }

    // Explicit allowlist: never serialize a private pack into an HTTP response.
    Map<String,Object> view() {
        Map<String,Object> v = new LinkedHashMap<>();
        v.put("revision",revision);
        v.put("phase",phase);
        if (resumedLegacy) v.put("resumedLegacy",true);
        v.put("life",life);
        v.put("coins",coins);
        v.put("winStreak",winStreak);
        v.put("shields",shields);
        v.put("potions",potions);
        v.put("maxShields",MAX_SHIELDS);
        v.put("maxPotions",MAX_POTIONS);
        v.put("rested",rested);
        v.put("strategies",strategies);
        if (practiceShield!=null && shields.containsKey(practiceShield)) v.put("practiceShield",practiceShield);
        if ("map".equals(phase)) {
            v.put("products",Arrays.stream(Product.values()).map(p ->
                Map.of("id",p.name(),"price",p.price,"power",p.power)).toList());
            return v;
        }
        v.put("review",review);
        v.put("placement",placement);
        v.put("evaluationId",evaluationId);
        v.put("packId",packId);
        v.put("nodeId",nodeId);
        v.put("roomType",roomType);
        v.put("title",title);
        v.put("drillScore",drillScore);
        if (lastDrillAnswer!=null && answers.isEmpty()) v.put("lastDrillAnswer",lastDrillAnswer);
        v.put("rush",rush);
        v.put("combo",combo);
        v.put("maxCombo",maxCombo);
        v.put("stamina",stamina);
        v.put("shieldUsed",shieldUsed);
        v.put("enemyHp",enemyHp);
        v.put("maxEnemyHp",maxEnemyHp);
        v.put("total",pack.size());
        v.put("correctCount",correctCount);
        v.put("answeredCount",answers.size());
        v.put("correctRate",answers.isEmpty() ? null : (double)correctCount/answers.size());
        v.put("answers",answeredCards());
        v.put("practiceTurns",practiceTurns);
        v.put("practiceId",practiceId);
        if ("settled".equals(phase)) {
            v.put("masteryChanges",masteryChanges);
            v.put("outcome",outcome);
            v.put("reason",reason);
            v.put("lifeDelta",life-lifeBefore);
            v.put("gold",Map.of("base",baseGold,"rush",rushGold,"kill",killGold));
        } else {
            var card = pack.get(answers.size());
            v.put("turnIndex",answers.size()+1);
            v.put("question",Map.of("questionId",card.questionId(),"stem",card.stem(),
                    "options",card.options(),"type",card.type(),"intentDamage",enemyHp==0 || drill || placement ? 0 : 12));
        }
        return v;
    }
}
