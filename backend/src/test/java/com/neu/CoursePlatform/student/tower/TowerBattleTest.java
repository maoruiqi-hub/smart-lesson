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
        for(int i=0;i<4;i++) b.answer(List.of("A"),null,true);
        assertThat(b.phase).isEqualTo("bonus");
        assertThat(b.coins).isZero();
        b.answer(List.of("B"),null,false);
        b.answer(List.of("A"),null,true);
        assertThat(b.life).isEqualTo(75);
        assertThat(b.stamina).isEqualTo(30);
        assertThat(b.coins).isEqualTo(30);
        assertThat(b.correctCount).isEqualTo(5);
    }

    @Test void shieldAndStamina() {
        for (int power:List.of(0,8,12)) {
            var b=start("elite",42,6);
            b.stamina=11;
            b.combo=2;
            b.shields.put("shield",power);
            b.answer(List.of("B"),"shield",false);
            assertThat(b.shields).isEmpty();
            assertThat(b.stamina).isEqualTo(Math.max(0,power-1));
            assertThat(b.combo).isZero();
            assertThat(b.life).isEqualTo(power==0?45:70);
        }
    }

    @Test void onlyBossRequiresKill() {
        for(String type:List.of("elite","boss")) {
            boolean boss=type.equals("boss");
            var b=start(type,boss?54:42,boss?8:6);
            for(int i=0;i<b.pack.size();i++) {
                boolean shield=i==1 || (boss && i==3);
                if(shield) b.shields.put("s",12);
                b.answer(List.of(i%2==0?"A":"B"),shield?"s":null,i%2==0);
            }
            assertThat(b.stamina).isEqualTo(6);
            assertThat(b.outcome).isEqualTo(boss?"failed":"survived");
            assertThat(b.life).isEqualTo(boss?45:70);
        }
    }

    @Test void shieldDoesNotSaveComboAndCorrectAnswersConsumeIt() {
        var b=start("boss",54,8);
        b.shields.put("weak",8);
        b.shields.put("strong",12);
        b.answer(List.of("A"),"weak",true);
        b.answer(List.of("A"),null,true);
        b.answer(List.of("B"),"strong",false);
        assertThat(b.shields).isEmpty();
        assertThat(b.combo).isZero();
        assertThat(b.stamina).isEqualTo(30);
        assertThat(b.answers.get(2).correct()).isFalse();
        b.answer(List.of("A"),null,true);
        assertThat(b.answers).extracting(Battle.Feedback::damageDealt).containsExactly(10,12,0,10);
    }

    @Test void cappedComboAndBossFullHeal() {
        var b=start("boss",54,8);
        b.winStreak=2;
        for (int i=0;i<8;i++) b.answer(List.of("A"),null,true);
        assertThat(b.answers).extracting(Battle.Feedback::damageDealt).containsExactly(10,12,14,16,2,0,0,0);
        assertThat(b.winStreak).isEqualTo(3);
        assertThat(b.life).isEqualTo(100);
    }

    @Test void nonBossThreeWinStreakRecoversTenLife() {
        var b=start("battle",30,5);
        b.winStreak=2;
        for (int i=0;i<5;i++) b.answer(List.of("A"),null,true);
        assertThat(b.winStreak).isEqualTo(3);
        assertThat(b.life).isEqualTo(90);
    }
}
