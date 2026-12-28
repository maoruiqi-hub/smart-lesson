package com.neu.CoursePlatform.student.tower;

import java.util.*;

@com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
final class Battle {
    record Card(String questionId, String type, String stem, Map<String,String> options,
                List<String> key, String kpId) {}
    record Feedback(int turnIndex, String stem, List<String> answer, List<String> correctOptionIds,
                    boolean correct, int damageDealt, int damageTaken, int shieldAbsorbed, int lifeRecovered, int goldEarned) {}

    public String phase = "map", outcome, reason, nodeId, eventId, evaluationId, packId, roomType, title;
    static final int MAX_POTIONS = 3;
    public long revision;
    public int life = 100, coins, winStreak, stamina, enemyHp, maxEnemyHp, maxStamina = 30, bonusGold, correctCount;
    public int baseGold, rushGold, killGold, lifeBefore, drillScore = -1;
    public boolean rush, drill, review, resumedLegacy;
    public int smallPotions, largePotions;
    @com.fasterxml.jackson.annotation.JsonAlias("potion")
    public int potions; // 旧档字段，加载后清零

    void migrate() {
        if (maxStamina <= 0) maxStamina = 30;
        if (potions > 0) {
            smallPotions += potions;
            potions = 0;
        }
    }

    static int enemyHealth(int n) { return 10 * ((3*n + 4) / 5); }
    static boolean usingPotion(String choice) {
        return "use".equals(choice) || "use_small".equals(choice) || "use_large".equals(choice);
    }
    // Persist the first choice per event. Re-entering cannot create another practice reward.
    public Map<String,String> strategies = new LinkedHashMap<>();
    public String practiceId;
    public List<Map<String,Object>> practiceTurns = new ArrayList<>();

    void clearPractice() {
        practiceId=null;
        practiceTurns.clear();
        lastDrillAnswer=null;
    }

    void grantPracticePotion() {
        if (smallPotions + largePotions < MAX_POTIONS) smallPotions++;
        else coins += 15;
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
            row.put("goldEarned",f.goldEarned());
            row.put("lifeRecovered",f.lifeRecovered());
            row.put("kpId",c.kpId());
            row.put("options",c.options());
            played.add(row);
        }
        return played;
    }
    public Set<String> tutorRewardedNodes = new LinkedHashSet<>();
    public Set<String> rested = new LinkedHashSet<>();

    enum Product {
        small_potion(15,20), large_potion(25,40);
        public final int price, power;
        Product(int price,int power) { this.price=price; this.power=power; }
    }

    void supply(TowerPlanner.Room room, String choice) {
        if (choice == null) throw new IllegalArgumentException("请选择操作");
        if (usingPotion(choice) || "rest".equals(choice)) {
            if (life >= 100) throw new IllegalArgumentException("生命值已满");
            int heal = 20;
            if ("rest".equals(choice)) {
                if (!"rest".equals(room.roomType()) || !rested.add(room.nodeId()))
                    throw new IllegalArgumentException("此处无法再次恢复");
            } else if ("use_large".equals(choice) || ("use".equals(choice) && smallPotions==0)) {
                if (largePotions<=0) throw new IllegalArgumentException("没有大恢复药");
                largePotions--;
                heal = Product.large_potion.power;
            } else {
                if (smallPotions<=0) throw new IllegalArgumentException("没有小恢复药");
                smallPotions--;
                heal = Product.small_potion.power;
            }
            life = Math.min(100, life+heal);
            return;
        }
        if (!"shop".equals(room.roomType())) throw new IllegalArgumentException("请先进入商店");
        Product product;
        try { product = Product.valueOf(choice); }
        catch (IllegalArgumentException unknown) { throw new IllegalArgumentException("商品不存在"); }
        if (smallPotions + largePotions >= MAX_POTIONS) {
            throw new IllegalArgumentException("恢复药已达上限（最多 " + MAX_POTIONS + " 瓶）");
        }
        if (coins < product.price) throw new IllegalArgumentException("金币不足");
        coins -= product.price;
        if (product == Product.small_potion) smallPotions++;
        else largePotions++;
    }
    public Feedback lastDrillAnswer;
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
        correctCount = bonusGold = baseGold = rushGold = killGold = 0;
        lifeBefore = life;
        int n = cards.size();
        stamina = maxStamina = 10 * (2*n/5 + 1);
        enemyHp = maxEnemyHp = enemyHealth(n);
    }

    void answer(List<String> choice, boolean correct) {
        Card card = pack.get(answers.size());
        int dealt = 0, taken = 0, healed = 0, earned = 0;
        if (correct) correctCount++;
        if (!drill) {
            if (enemyHp == 0) {
                if (correct && !review) {
                    healed = Math.min(5,100-life);
                    life += healed;
                    earned = 5;
                    bonusGold += earned;
                    coins += earned; // 追击立即到账，win 只发结算奖励
                }
            } else if (correct) {
                dealt = Math.min(10,enemyHp);
                enemyHp -= dealt;
                if (enemyHp==0) phase = "bonus";
            } else if (!placement) {
                taken = Math.min(stamina,10);
                stamina -= taken;
            }
        }
        answers.add(new Feedback(answers.size()+1,card.stem(),choice,card.key(),correct,dealt,taken,0,healed,earned));
        if (drill) return;
        if (stamina==0) fail("stamina_depleted");
        else if (answers.size()==pack.size()) {
            if (!placement && enemyHp>0) fail("enemy_alive");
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
        migrate();
        Map<String,Object> v = new LinkedHashMap<>();
        v.put("revision",revision);
        v.put("phase",phase);
        if (resumedLegacy) v.put("resumedLegacy",true);
        v.put("life",life);
        v.put("coins",coins);
        v.put("winStreak",winStreak);
        v.put("smallPotions",smallPotions);
        v.put("largePotions",largePotions);
        v.put("potions",smallPotions+largePotions);
        v.put("maxPotions",MAX_POTIONS);
        v.put("rested",rested);
        v.put("strategies",strategies);
        if ("map".equals(phase)) {
            v.put("products",Arrays.stream(Product.values()).map(p ->
                Map.of("id",p.name(),"price",p.price,"power",p.power)).toList());
            return v;
        }
        v.put("review",review);
        v.put("tutorRewarded",tutorRewardedNodes.contains(nodeId));
        v.put("placement",placement);
        v.put("evaluationId",evaluationId);
        v.put("packId",packId);
        v.put("nodeId",nodeId);
        v.put("roomType",roomType);
        v.put("title",title);
        v.put("drillScore",drillScore);
        if (lastDrillAnswer!=null && answers.isEmpty()) v.put("lastDrillAnswer",lastDrillAnswer);
        v.put("rush",rush);
        v.put("maxStamina",maxStamina);
        v.put("stamina",stamina);
        v.put("bonusGold",bonusGold);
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
            v.put("gold",Map.of("base",baseGold,"rush",rushGold,"kill",killGold,"bonus",bonusGold));
            v.put("coinsEarned",baseGold+rushGold+killGold+bonusGold);
        } else {
            var card = pack.get(answers.size());
            v.put("turnIndex",answers.size()+1);
            v.put("question",Map.of("questionId",card.questionId(),"stem",card.stem(),"kpId",Objects.toString(card.kpId(),""),
                    "options",card.options(),"type",card.type(),"intentDamage",enemyHp==0 || drill || placement ? 0 : 10));
        }
        return v;
    }
}
