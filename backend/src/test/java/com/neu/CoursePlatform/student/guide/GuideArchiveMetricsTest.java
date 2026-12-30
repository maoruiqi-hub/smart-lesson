package com.neu.CoursePlatform.student.guide;

import com.neu.CoursePlatform.student.guide.service.GuideArchiveMetrics;
import com.neu.CoursePlatform.student.guide.service.GuideArchiveMetrics.AnswerFact;
import com.neu.CoursePlatform.student.guide.service.GuideArchiveMetrics.Facts;
import com.neu.CoursePlatform.student.guide.service.GuideArchiveMetrics.GradeFact;
import com.neu.CoursePlatform.student.guide.service.GuideArchiveMetrics.MasteryFact;
import com.neu.CoursePlatform.student.guide.service.GuideArchiveMetrics.MasteryHistoryFact;
import com.neu.CoursePlatform.student.guide.service.GuideArchiveMetrics.SubmissionFact;
import com.neu.CoursePlatform.student.guide.service.GuideArchiveMetrics.TaskOpportunity;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuideArchiveMetricsTest {

    private static final OffsetDateTime AS_OF = OffsetDateTime.parse("2026-12-18T12:00:00+08:00");

    private static Facts empty() {
        return new Facts(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), 4);
    }

    private static Map<String, GuideArchiveModels.DimensionView> dims(Facts f) {
        return GuideArchiveMetrics.dimensions(f, AS_OF).stream()
                .collect(java.util.stream.Collectors.toMap(GuideArchiveModels.DimensionView::key, d -> d));
    }

    @Test
    void emptyDataNeverProducesFakeZeroScores() {
        Facts f = empty();
        List<GuideArchiveModels.DimensionView> dims = GuideArchiveMetrics.dimensions(f, AS_OF);
        assertEquals(4, dims.size());
        for (GuideArchiveModels.DimensionView d : dims) {
            assertNull(d.score(), d.key());
            assertEquals("unavailable", d.status());
            assertEquals(0, d.subMetrics().stream().filter(s -> s.score() != null).count());
        }
        GuideArchiveModels.ArchiveSummary summary = GuideArchiveMetrics.summarize(f, AS_OF);
        assertNull(summary.overallScore());
        assertEquals("insufficient", summary.status());
        assertEquals(0.0, summary.coverage());
        assertTrue(summary.reason().contains("过程证据不足"));
    }

    @Test
    void dimensionScoreDoesNotMultiplyByHundredAgain() {
        Facts f = new Facts(
                List.of(new TaskOpportunity("503", AS_OF.minusDays(1), false)),
                List.of(new SubmissionFact("503", AS_OF.minusDays(2), 1, "submitted")),
                List.of(),
                List.of(new MasteryFact("101", 80)),
                List.of(),
                List.of(new GradeFact("501", 80.0, AS_OF.minusDays(2), true)),
                List.of(),
                4);
        Map<String, GuideArchiveModels.DimensionView> d = dims(f);
        assertEquals(100.0, d.get("selfDiscipline").subMetrics().get(0).score());
        // 实际水平：masteryAvg=80(0.35) recentGrade=80(0.30) 覆盖 0(0.15) => (28+24+0)/0.80 = 65.0
        assertEquals(65.0, d.get("actualProficiency").score());
        GuideArchiveModels.ArchiveSummary summary = GuideArchiveMetrics.summarize(f, AS_OF);
        assertNotNull(summary.overallScore());
        assertTrue(summary.overallScore() <= 100.0, "overall must stay in 0-100: " + summary.overallScore());
    }

    @Test
    void onTimeUsesFirstDeliveryAndDueOpportunitiesInWindow() {
        Facts f = new Facts(
                List.of(
                        new TaskOpportunity("501", AS_OF.minusDays(2), false),
                        new TaskOpportunity("502", AS_OF.plusDays(2), false),     // not due yet
                        new TaskOpportunity("503", AS_OF.minusDays(1), true),     // closed but due -> stays in denominator
                        new TaskOpportunity("504", null, false)),                 // no deadline -> excluded
                List.of(
                        new SubmissionFact("501", AS_OF.minusDays(5), 1, "superseded"), // first on time, later superseded must still count
                        new SubmissionFact("501", AS_OF.minusDays(1), 2, "graded"),    // later re-submit after deadline
                        new SubmissionFact("502", AS_OF.minusDays(1), 1, "graded")),
                List.of(), List.of(), List.of(), List.of(), List.of(), 4);
        Map<String, GuideArchiveModels.DimensionView> d = dims(f);
        GuideArchiveModels.SubMetricView onTime = d.get("selfDiscipline").subMetrics().get(0);
        assertEquals(50.0, onTime.score());
        assertEquals(1, onTime.raw().get("onTime"));
        assertEquals(2, onTime.raw().get("total"));
    }

    @Test
    void consistencyRequiresSevenDaysHistoryAndDeduplicatesDays() {
        // only 1 day history -> unavailable (no first-day full score)
        Facts young = new Facts(List.of(), List.of(), List.of(
                new AnswerFact("q1", "101", AS_OF.minusHours(1), true, true),
                new AnswerFact("q2", "101", AS_OF.minusHours(2), true, true),
                new AnswerFact("q3", "101", AS_OF.minusHours(3), true, true)), List.of(), List.of(), List.of(),
                List.of(), 4);
        GuideArchiveModels.SubMetricView c1 = dims(young).get("selfDiscipline").subMetrics().get(1);
        assertNull(c1.score());
        assertEquals("学习记录不足 7 天", c1.reason());

        // 10 days history, 5 active days in last 14 -> 5/10 = 50
        Facts f = new Facts(List.of(), List.of(), List.of(
                new AnswerFact("q0", "101", AS_OF.minusDays(9), true, true),
                new AnswerFact("q1", "101", AS_OF.minusDays(3), true, true),
                new AnswerFact("q2", "102", AS_OF.minusDays(3), true, true),
                new AnswerFact("q3", "102", AS_OF.minusDays(2), true, true),
                new AnswerFact("q4", "102", AS_OF.minusDays(1), true, true),
                new AnswerFact("q5", "102", AS_OF.minusHours(2), true, true)), List.of(), List.of(), List.of(),
                List.of(), 4);
        GuideArchiveModels.SubMetricView c2 = dims(f).get("selfDiscipline").subMetrics().get(1);
        assertEquals(50.0, c2.score());
    }

    @Test
    void practiceVolumeDeduplicatesQuestionsAndFirstAttemptOnlyUsesFlag() {
        Facts f = new Facts(List.of(), List.of(), List.of(
                new AnswerFact("q1", "101", AS_OF.minusDays(1), true, true),
                new AnswerFact("q1", "101", AS_OF.minusDays(1), false, false),
                new AnswerFact("q1", "101", AS_OF.minusDays(1), false, false),
                new AnswerFact("q2", "102", AS_OF.minusDays(2), false, true),
                new AnswerFact("q3", "102", AS_OF.minusDays(2), true, null)), List.of(), List.of(), List.of(),
                List.of(), 4);
        Map<String, GuideArchiveModels.DimensionView> d = dims(f);
        GuideArchiveModels.SubMetricView volume = d.get("engagement").subMetrics().get(1);
        assertEquals(3, volume.raw().get("distinctQuestions"));
        assertEquals(10.0, volume.score());
        GuideArchiveModels.SubMetricView first = d.get("actualProficiency").subMetrics().get(2);
        assertEquals(50.0, first.score());
        assertEquals(2, first.raw().get("total"));
    }

    @Test
    void correctionRateCountsWrongThenLaterCorrectOncePerQuestion() {
        Facts f = new Facts(List.of(), List.of(), List.of(
                new AnswerFact("q1", "101", AS_OF.minusDays(1), false, true),
                new AnswerFact("q1", "101", AS_OF.minusDays(1).plusHours(1), true, false),
                new AnswerFact("q1", "101", AS_OF.minusDays(1).plusHours(2), false, false),
                new AnswerFact("q2", "101", AS_OF.minusDays(1), false, true),
                new AnswerFact("q3", "101", AS_OF.minusDays(1), true, true)), List.of(), List.of(), List.of(),
                List.of(), 4);
        GuideArchiveModels.SubMetricView cr = dims(f).get("growthMomentum").subMetrics().get(2);
        assertEquals(50.0, cr.score());
        assertEquals(1, cr.raw().get("corrected"));
        assertEquals(2, cr.raw().get("wrongQuestions"));
    }

    @Test
    void masteryHistoryUsesEarliestBeforeAndLatestAfterPerKp() {
        Facts f = new Facts(List.of(), List.of(), List.of(), List.of(), List.of(
                new MasteryHistoryFact("101", 50, 60, AS_OF.minusDays(3)),
                new MasteryHistoryFact("101", 60, 70, AS_OF.minusDays(2)),
                new MasteryHistoryFact("101", 70, 80, AS_OF.minusDays(1)),
                new MasteryHistoryFact("102", 80, 80, AS_OF.minusDays(1))), List.of(), List.of(), 4);
        GuideArchiveModels.SubMetricView gain = dims(f).get("growthMomentum").subMetrics().get(0);
        // kp101: 80 - 50 = 30; kp102: 0; avg 15 -> 50 + 15*2.5 = 87.5
        assertEquals(87.5, gain.score());
        assertEquals(15.0, gain.raw().get("avgDelta"));
    }

    @Test
    void gradeTrendUsesRecentAndPreviousCappedGroupsWithinWindow() {
        Facts f = new Facts(List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(
                        new GradeFact("old", 20.0, AS_OF.minusDays(40), true), // outside window
                        new GradeFact("a", 60.0, AS_OF.minusDays(8), true),
                        new GradeFact("b", 60.0, AS_OF.minusDays(7), true),
                        new GradeFact("c", 80.0, AS_OF.minusDays(3), true),
                        new GradeFact("d", 80.0, AS_OF.minusDays(2), true),
                        new GradeFact("e", 80.0, AS_OF.minusDays(1), true),
                        new GradeFact("unpub", 100.0, AS_OF.minusDays(1), false)),
                List.of(), 4);
        GuideArchiveModels.SubMetricView trend = dims(f).get("growthMomentum").subMetrics().get(1);
        assertEquals(90.0, trend.score()); // delta +20 -> 50 + 40
        assertEquals(3, trend.raw().get("recentCount"));
        assertEquals(2, trend.raw().get("previousCount"));
        GuideArchiveModels.SubMetricView recent = dims(f).get("actualProficiency").subMetrics().get(1);
        assertEquals(72.0, recent.score()); // (60+60+80+80+80)/5 = 72
    }

    @Test
    void overallRequiresProcessEvidenceAndReturnsEffectiveWeights() {
        Facts onlyResult = new Facts(List.of(), List.of(), List.of(), List.of(new MasteryFact("101", 90)),
                List.of(), List.of(), List.of(), 4);
        GuideArchiveModels.ArchiveSummary resultOnly = GuideArchiveMetrics.summarize(onlyResult, AS_OF);
        assertNull(resultOnly.overallScore());
        assertEquals("insufficient", resultOnly.status());

        Facts processOnly = new Facts(
                List.of(new TaskOpportunity("501", AS_OF.minusDays(1), false)),
                List.of(new SubmissionFact("501", AS_OF.minusDays(2), 1, "submitted")),
                List.of(), List.of(), List.of(), List.of(), List.of(), 4);
        GuideArchiveModels.ArchiveSummary summary = GuideArchiveMetrics.summarize(processOnly, AS_OF);
        // 自律 100（0.30）+ 投入 10（0.25，1 个活跃日/目标 10 天）= 32.5 / 0.55 = 59.1
        assertEquals(59.1, summary.overallScore());
        assertEquals(1.0, summary.processWeight());
        assertEquals(0.545, summary.effectiveWeights().get("selfDiscipline"));
        assertEquals(0.455, summary.effectiveWeights().get("engagement"));
        assertTrue(summary.summaryText().contains("自律程度"));
    }

    @Test
    void missingSubmissionQueryMakesOnTimeUnavailableInsteadOfZero() {
        Facts f = new Facts(
                List.of(new TaskOpportunity("501", AS_OF.minusDays(1), false)),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), 4,
                false, null);
        GuideArchiveModels.SubMetricView onTime = dims(f).get("selfDiscipline").subMetrics().get(0);
        assertNull(onTime.score());
        assertEquals("提交记录暂不可用", onTime.reason());
    }

    @Test
    void oldHistoryOnlyStudentGetsZeroConsistencyNotUnavailable() {
        OffsetDateTime earliest = AS_OF.minusDays(31);
        Facts f = new Facts(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), 4,
                true, earliest);
        Map<String, GuideArchiveModels.DimensionView> d = dims(f);
        GuideArchiveModels.SubMetricView consistency = d.get("selfDiscipline").subMetrics().get(1);
        assertEquals(0.0, consistency.score());
        GuideArchiveModels.SubMetricView active = d.get("engagement").subMetrics().get(0);
        assertEquals(0.0, active.score());
    }
}
