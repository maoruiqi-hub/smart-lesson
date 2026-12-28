package com.neu.CoursePlatform.student.tower;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class TowerBattleTest {
    Battle start(String type,int hp,int total) {
        var b=new Battle();
        b.life=70;
        b.begin(new TowerPlanner.Room("n","k","title",type,1,1,List.of(),false,null,"",null,total,hp),
                Collections.nCopies(total,new Battle.Card("q","single","?",Map.of(),List.of("A"),"k")),false);
        return b;
    }

    @Test void earlyKillStillRequiresRemainingAnswers() {
        var b=start("elite",42,6);
        b.rush=true;
        for(int i=0;i<4;i++) b.answer(List.of("A"),true);
        assertThat(b.phase).isEqualTo("bonus");
        assertThat(b.coins).isZero();
        b.answer(List.of("B"),false);
        b.answer(List.of("A"),true);
        assertThat(b.life).isEqualTo(75);
        assertThat(b.stamina).isEqualTo(30);
        assertThat(b.coins).isEqualTo(35);
        assertThat(b.correctCount).isEqualTo(5);
    }

    @Test void thresholdsAndLastQuestionForEveryPackSize() {
        for (int n=1;n<=100;n++) {
            int k=(int)Math.ceil(0.6*n), f=(int)Math.floor(0.4*n)+1;
            var b=start("battle",0,n);
            assertThat(b.maxStamina).isEqualTo(f*10);
            assertThat(b.maxEnemyHp).isEqualTo(k*10);
            assertThat(k+f).isEqualTo(n+1);
            for(int i=1;i<f;i++) b.answer(List.of("B"),false);
            for(int i=0;i<k;i++) b.answer(List.of("A"),true);
            assertThat(b.outcome).isEqualTo("defeated");
            assertThat(b.bonusGold).isZero();
            var lost=start("boss",0,n);
            for(int i=0;i<f;i++) lost.answer(List.of("B"),false);
            assertThat(lost.outcome).isEqualTo("failed");
            assertThat(lost.life).isEqualTo(45);
            assertThat(lost.stamina).isZero();
        }
    }

    @Test void trialAndReviewStayIsolated() {
        var b=start("battle",30,5);
        b.placement=true;
        for(int i=0;i<5;i++) b.answer(List.of("B"),false);
        assertThat(b.outcome).isEqualTo("survived");
        assertThat(b.stamina).isEqualTo(30);
        var review=start("battle",30,5);
        review.review=true;
        for(int i=0;i<5;i++) review.answer(List.of("A"),true);
        assertThat(review.coins).isZero();
        assertThat(review.life).isEqualTo(70);
    }

    @Test void oldInventoryMigratesOnceAndFullBagPaysGold() throws Exception {
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
        var b=mapper.readValue("{\"potions\":2,\"shields\":{},\"answers\":[{\"turnIndex\":1}]}",Battle.class);
        b.migrate();
        b=mapper.readValue(mapper.writeValueAsString(b),Battle.class);
        b.migrate();
        assertThat(b.potions).isZero();
        assertThat(b.maxStamina).isEqualTo(30);
        assertThat(b.answers.get(0).goldEarned()).isZero();
        b.grantPracticePotion();
        b.grantPracticePotion();
        assertThat(b.smallPotions).isEqualTo(3);
        assertThat(b.coins).isEqualTo(15);
        b.life=15; b.largePotions=1; b.smallPotions=1;
        b.supply(null,"use");
        assertThat(b.life).isEqualTo(35);
        b.supply(null,"use");
        assertThat(b.life).isEqualTo(75);
    }

    @Test void fixedDamageAndBossFullHeal() {
        var b=start("boss",54,8);
        b.winStreak=2;
        for (int i=0;i<8;i++) b.answer(List.of("A"),true);
        assertThat(b.answers).extracting(Battle.Feedback::damageDealt).containsExactly(10,10,10,10,10,0,0,0);
        assertThat(b.winStreak).isEqualTo(3);
        assertThat(b.life).isEqualTo(100);
    }

    @Test void nonBossThreeWinStreakRecoversTenLife() {
        var b=start("battle",30,5);
        b.winStreak=2;
        for (int i=0;i<5;i++) b.answer(List.of("A"),true);
        assertThat(b.winStreak).isEqualTo(3);
        assertThat(b.life).isEqualTo(90);
    }
}
