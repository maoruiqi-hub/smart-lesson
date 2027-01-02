package com.smartcourse.backend.service;

import static com.smartcourse.backend.service.MasteryMath.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class MasteryMathTest {
    private static Observation given(long student, long task, int score, int full) {
        return new Observation(student,new Key(task,101),BigDecimal.valueOf(score),BigDecimal.valueOf(full),null);
    }

    @Test void weightedEvidenceUsesTheActualPointValues() {
        var node = new Bucket();
        node.add(given(1,10,4,5));
        node.add(new Observation(1,new Key(11,102),BigDecimal.valueOf(6),BigDecimal.valueOf(15),null));
        assertThat(node.cell(1).mastery()).isEqualByComparingTo("50");
        assertThat(node.cell(1).small()).isFalse();
        assertThat(node.summary(1,true).weak()).isTrue();
    }

    @Test void repeatedItemPreservesPointsButCannotEstablishWeakness(){
        var node=new Bucket();
        for(int i=1;i<=5;i++){
            node.add(given(i,10,0,5));
            node.add(given(i,11,2,5));
        }
        var s=node.summary(5,false);
        assertThat(s.rate()).isEqualByComparingTo("20");
        assertThat(s.questionCount()).isEqualTo(2);
        assertThat(s.taskCount()).isEqualTo(2);
        assertThat(s.small()).isTrue();
        assertThat(s.weak()).isFalse();
        assertThat(node.cell(1).small()).isTrue();
    }

    @Test void realZeroIsValidEvidence() {
        var node = new Bucket();
        node.add(given(1,10,0,5));
        node.add(given(1,11,0,15));
        var stats = node.summary(1,true);
        assertThat(stats.average()).isEqualByComparingTo("0");
        assertThat(stats.weakCount()).isOne();
        assertThat(stats.noData()).isZero();
    }

    @Test void emptyAndInvalidSamplesHaveNoRateAndAreNotWeak() {
        var node = new Bucket();
        node.add(given(1,10,5,0));
        node.add(given(1,11,20,10));
        var stats = node.summary(2,false);
        assertThat(stats.average()).isNull();
        assertThat(stats.rate()).isNull();
        assertThat(stats.level()).isEqualTo("NONE");
        assertThat(stats.weak()).isFalse();
        assertThat(stats.noData()).isEqualTo(2);
        assertThat(node.cell(1)).isNull();
    }

    @Test void oneSharedQuestionCountsOnceWithinTheChapter() {
        var chapter = new Bucket();
        var shared = given(1,10,8,10);
        for (var topic : List.of(new Bucket(),new Bucket())) {
            topic.add(shared);
            topic.add(shared);
            assertThat(topic.cell(1).mastery()).isEqualByComparingTo("80");
            assertThat(topic.cell(1).questionCount()).isOne();
            chapter.add(shared);
        }
        assertThat(chapter.cell(1).score()).isEqualByComparingTo("8");
        assertThat(chapter.cell(1).full()).isEqualByComparingTo("10");
        assertThat(chapter.cell(1).small()).isTrue();
    }

    @Test void classAverageDoesNotDiluteGradesOfParticipantsWithMissingStudents() {
        var node = new Bucket();
        node.add(given(1,10,8,10));
        node.add(given(2,10,6,10));
        var stats = node.summary(3,false);
        assertThat(stats.average()).isEqualByComparingTo("70");
        assertThat(stats.valid()).isEqualTo(2);
        assertThat(stats.noData()).isOne();
        assertThat(stats.coverage()).isEqualByComparingTo("66.67");
    }

    @Test void averageOfStudentsAndPooledPointsDiffer() {
        var node = new Bucket();
        node.add(given(1,10,4,5));
        node.add(given(2,11,6,15));
        var stats = node.summary(2,false);
        assertThat(stats.average()).isEqualByComparingTo("60");
        assertThat(stats.rate()).isEqualByComparingTo("50");
    }

    @Test void classLevelBoundariesAreExhaustive() {
        var points = List.of("0","59.99","60","79.99","80","89.99","90","100");
        var node = new Bucket();
        for (int i=0;i<points.size();i++) {
            node.add(new Observation(i,new Key(10,101),new BigDecimal(points.get(i)),new BigDecimal("100"),null));
        }
        var stats = node.summary(8,false);
        assertThat(List.of(stats.fluent(),stats.good(),stats.basic(),stats.weakCount())).containsExactly(2,2,2,2);
        assertThat(stats.noData()).isZero();
    }

    @Test void exactlyHalfBelowSixtyCountsEvenWithAHighAverage() {
        var node = new Bucket();
        for (int task = 1; task <= 2; task++) {
            for (int student = 1; student <= 4; student++)
                node.add(new Observation(student, new Key(task,100+task),
                        BigDecimal.valueOf(student <= 2 ? 5 : 10), BigDecimal.TEN, null));
        }
        var stats = node.summary(4,false);
        assertThat(stats.average()).isEqualByComparingTo("75");
        assertThat(stats.weak()).isTrue();
        assertThat(meetsWeakThreshold(stats.level(),stats.weakCount(),stats.valid())).isTrue();
    }

    @Test void smallSampleUsesTheUnroundedAverageOnlyAsAProvisionalSignal() {
        var node = new Bucket();
        node.add(given(1,10,5999,10000));
        node.add(given(2,10,6000,10000));
        node.add(given(3,10,6000,10000));
        var stats = node.summary(3,false);
        assertThat(stats.average()).isEqualByComparingTo("60.00");
        assertThat(stats.weakCount()).isOne();
        assertThat(stats.small()).isTrue();
        assertThat(stats.weak()).isFalse();
        assertThat(meetsWeakThreshold(stats.level(),stats.weakCount(),stats.valid())).isTrue();
    }
}
