package com.neu.CoursePlatform.student.guide;

import com.fasterxml.jackson.databind.JsonNode;
import com.neu.CoursePlatform.student.guide.service.GuideActionResolver;
import com.neu.CoursePlatform.student.guide.service.GuideCandidateRanker;
import com.neu.CoursePlatform.student.guide.service.GuideEvidenceAssembler;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuideRuleEngineTest {

    private final GuideEvidenceAssembler assembler = new GuideEvidenceAssembler();
    private final GuideCandidateRanker ranker = new GuideCandidateRanker();
    private final GuideActionResolver resolver = new GuideActionResolver();

    @Test
    void sample7701BaseMatchesPriorityAndAction() {
        JsonNode input = GuideTestFixtures.baseInput();
        GuideModels.StudySnapshot study = GuideTestFixtures.study(input);
        GuideModels.AssessmentSnapshot assessment = GuideTestFixtures.assessment(input);
        OffsetDateTime at = GuideTestFixtures.at();

        List<GuideModels.KpEvidence> evidences = assembler.assemble(study, assessment, at);
        GuideModels.KpEvidence kp102 = find(evidences, "102");
        assertNotNull(kp102);
        assertEquals(57.5, kp102.priority(), 0.0001);
        assertEquals(List.of("grade:82", "task:503", "video:701:120"), kp102.evidenceIds());

        GuideModels.RankingResult ranking = ranker.rank(evidences, study, at);
        assertNotNull(ranking.focus());
        assertEquals("102", ranking.focus().evidence().kpId());

        GuideModels.FocusRecommendation focus = resolver.resolve("rec-1", ranking.focus(), study, at, "rule", "mock");
        assertEquals("102", focus.kpId());
        assertEquals("列表切片", focus.kpName());
        assertEquals("resource", focus.steps().get(0).type());
        assertEquals("701", focus.steps().get(0).id());
        assertEquals(120, focus.steps().get(0).startSec());
        assertEquals(150, focus.steps().get(0).endSec());
        assertNotNull(focus.steps().get(1));
        assertEquals("drill", focus.steps().get(1).type());
        assertNotNull(focus.alternative());
        assertEquals("task", focus.alternative().type());
        assertEquals("503", focus.alternative().taskNo());
        assertTrue(focus.reason().contains("40%"));
        assertTrue(focus.reason().contains("2 次"));
    }

    @Test
    void sample7701AfterSubmitLowersPriorityTo475() {
        JsonNode input = GuideTestFixtures.scenarioInput(1);
        GuideModels.StudySnapshot study = GuideTestFixtures.study(input);
        GuideModels.AssessmentSnapshot assessment = GuideTestFixtures.assessment(input);
        List<GuideModels.KpEvidence> evidences = assembler.assemble(study, assessment, GuideTestFixtures.at());
        GuideModels.KpEvidence kp102 = find(evidences, "102");
        assertNotNull(kp102);
        assertEquals(47.5, kp102.priority(), 0.0001);
        assertFalse(kp102.evidenceIds().contains("task:503"));
    }

    @Test
    void sample7702FocusesSuccessor103() {
        JsonNode input = GuideTestFixtures.scenarioInput(2);
        GuideModels.StudySnapshot study = GuideTestFixtures.study(input);
        GuideModels.AssessmentSnapshot assessment = GuideTestFixtures.assessment(input);
        GuideModels.RankingResult ranking = ranker.rank(assembler.assemble(study, assessment, GuideTestFixtures.at()),
                study, GuideTestFixtures.at());
        assertNotNull(ranking.focus());
        assertEquals("103", ranking.focus().evidence().kpId());
        assertEquals("new", ranking.focus().category());
    }

    @Test
    void sample7703ColdStartStartsWith101() {
        JsonNode input = GuideTestFixtures.scenarioInput(3);
        GuideModels.StudySnapshot study = GuideTestFixtures.study(input);
        GuideModels.AssessmentSnapshot assessment = GuideTestFixtures.assessment(input);
        GuideModels.RankingResult ranking = ranker.rank(assembler.assemble(study, assessment, GuideTestFixtures.at()),
                study, GuideTestFixtures.at());
        assertNotNull(ranking.focus());
        assertEquals("101", ranking.focus().evidence().kpId());
        assertEquals("cold_start", ranking.focus().category());
    }

    @Test
    void weakPrerequisiteIsPromotedBeforeTargetWithRelation() {
        GuideModels.StudySnapshot study = weakPrereqStudy();
        GuideModels.AssessmentSnapshot assessment = weakPrereqAssessment();
        OffsetDateTime at = GuideTestFixtures.at();
        GuideModels.RankingResult ranking = ranker.rank(assembler.assemble(study, assessment, at), study, at);
        assertNotNull(ranking.focus());
        assertEquals("201", ranking.focus().evidence().kpId());
        assertEquals("目标", ranking.focus().relationTargetName());
        assertEquals(2, ranking.candidates().size());
    }

    @Test
    void prereqWithLearningMasteryAllowsNextNewPoint() {
        GuideModels.StudySnapshot study = new GuideModels.StudySnapshot("1", "g1", "e1",
                List.of(new GuideModels.StudyNode("201", "先修", 70, 3, true),
                        new GuideModels.StudyNode("202", "新点", null, 4, true)),
                List.of(new GuideModels.StudyEdge("201", "202", "prerequisite")),
                List.of(), List.of(), List.of(), List.of(), List.of());
        GuideModels.AssessmentSnapshot assessment = new GuideModels.AssessmentSnapshot("1", "v1", List.of(),
                List.of(), List.of(), "test", "ok", null, null);
        OffsetDateTime at = GuideTestFixtures.at();
        GuideModels.RankingResult ranking = ranker.rank(assembler.assemble(study, assessment, at), study, at);
        assertNotNull(ranking.focus());
        assertEquals("202", ranking.focus().evidence().kpId());
        assertEquals("new", ranking.focus().category());
    }

    @Test
    void relationReasonIsNotDuplicated() {
        GuideModels.StudySnapshot study = weakPrereqStudy();
        GuideModels.AssessmentSnapshot assessment = weakPrereqAssessment();
        OffsetDateTime at = GuideTestFixtures.at();
        GuideModels.RankingResult ranking = ranker.rank(assembler.assemble(study, assessment, at), study, at);
        GuideModels.FocusRecommendation focus = resolver.resolve("r", ranking.focus(), study, at, "rule", "mock");
        assertEquals("201", focus.kpId());
        assertTrue(focus.reason().contains("先补一补「先修」"));
        assertEquals(focus.reason().indexOf("先补一补「先修」"), focus.reason().lastIndexOf("先补一补「先修」"));
        assertTrue(focus.reason().contains("最近得分率为 59%"));
    }

    @Test
    void ruleCheckUsesUnifiedTemplate() {
        OffsetDateTime at = GuideTestFixtures.at();
        JsonNode input = GuideTestFixtures.baseInput();
        GuideModels.StudySnapshot study = GuideTestFixtures.study(input);
        GuideModels.AssessmentSnapshot assessment = GuideTestFixtures.assessment(input);
        GuideModels.RankingResult ranking = ranker.rank(assembler.assemble(study, assessment, at), study, at);
        GuideModels.FocusRecommendation focus = resolver.resolve("r", ranking.focus(), study, at, "rule", "mock");
        assertEquals("练完后，看看「列表切片」的掌握度有何变化。", focus.check());

        JsonNode coldInput = GuideTestFixtures.scenarioInput(3);
        GuideModels.StudySnapshot coldStudy = GuideTestFixtures.study(coldInput);
        GuideModels.AssessmentSnapshot coldAssessment = GuideTestFixtures.assessment(coldInput);
        GuideModels.RankingResult coldRanking = ranker.rank(
                assembler.assemble(coldStudy, coldAssessment, at), coldStudy, at);
        GuideModels.FocusRecommendation coldFocus = resolver.resolve("r", coldRanking.focus(), coldStudy, at,
                "rule", "mock");
        assertEquals("先做一次练习，看看自己会了多少。", coldFocus.check());
    }

    @Test
    void secondCandidatePrimaryBecomesAlternative() {
        GuideModels.StudySnapshot study = new GuideModels.StudySnapshot("1", "g1", "e1",
                List.of(new GuideModels.StudyNode("401", "主薄弱", 10, 3, true),
                        new GuideModels.StudyNode("402", "次薄弱", 40, 3, false)),
                List.of(), List.of(),
                List.of(new GuideModels.StudyResource("upload", "701", "视频", "video",
                        List.of("401"), 0, 10, null, true)),
                List.of(), List.of(), List.of());
        GuideModels.AssessmentSnapshot assessment = new GuideModels.AssessmentSnapshot("1", "v1", List.of(),
                List.of(), List.of(), "test", "ok", null, null);
        OffsetDateTime at = GuideTestFixtures.at();
        GuideModels.RankingResult ranking = ranker.rank(assembler.assemble(study, assessment, at), study, at);
        assertNotNull(ranking.focus());
        assertEquals("401", ranking.focus().evidence().kpId());
        GuideModels.Candidate secondCandidate = ranking.candidates().stream()
                .filter(c -> "402".equals(c.evidence().kpId())).findFirst().orElse(null);
        assertNotNull(secondCandidate);
        GuideModels.FocusRecommendation secondFocus = resolver.resolve("r2", secondCandidate, study, at,
                "rule", "mock");
        GuideModels.ActionStep secondPrimary = secondFocus.steps().get(0);
        GuideModels.FocusRecommendation focus = resolver.resolve("r", ranking.focus(), study, at, "rule", "mock",
                secondPrimary);
        assertNotNull(focus.alternative());
        assertEquals(secondPrimary.type(), focus.alternative().type());
        assertEquals("map", focus.alternative().type());
        assertEquals("402", focus.alternative().kpId());
        assertEquals("402", focus.alternative().id());

        GuideModels.FocusRecommendation noSecond = resolver.resolve("r", ranking.focus(), study, at, "rule", "mock");
        assertNotNull(noSecond.alternative());
        assertFalse("402".equals(noSecond.alternative().id()));
    }

    @Test
    void recentGoodDrillRequiresBothRecentDrillsGood() {
        JsonNode input = GuideTestFixtures.baseInput();
        GuideModels.StudySnapshot base = GuideTestFixtures.study(input);
        GuideModels.AssessmentSnapshot assessment = GuideTestFixtures.assessment(input);
        OffsetDateTime at = GuideTestFixtures.at();

        GuideModels.StudyDrill oldBad = new GuideModels.StudyDrill("D8", "102", "R7", "N4", 1, 3,
                "2026-12-18T11:00:00+08:00", 55, 55);
        GuideModels.StudyDrill latestGood = new GuideModels.StudyDrill("D9", "102", "R7", "N4", 2, 3,
                "2026-12-18T12:06:00+08:00", 55, 58);

        GuideModels.StudySnapshot oldFirst = withDrills(base, List.of(oldBad, latestGood));
        GuideModels.RankingResult rankingOldFirst = ranker.rank(
                assembler.assemble(oldFirst, assessment, at), oldFirst, at);
        GuideModels.FocusRecommendation focusOldFirst = resolver.resolve("r", rankingOldFirst.focus(), oldFirst, at,
                "rule", "mock");
        assertEquals("resource", focusOldFirst.steps().get(0).type());

        GuideModels.StudySnapshot newFirst = withDrills(base, List.of(latestGood, oldBad));
        GuideModels.RankingResult rankingNewFirst = ranker.rank(
                assembler.assemble(newFirst, assessment, at), newFirst, at);
        GuideModels.FocusRecommendation focusNewFirst = resolver.resolve("r", rankingNewFirst.focus(), newFirst, at,
                "rule", "mock");
        assertEquals("resource", focusNewFirst.steps().get(0).type());

        GuideModels.StudyDrill oldGood = new GuideModels.StudyDrill("D7", "102", "R7", "N4", 2, 3,
                "2026-12-18T10:00:00+08:00", 50, 55);
        GuideModels.StudyDrill latestGood3 = new GuideModels.StudyDrill("D9", "102", "R7", "N4", 3, 3,
                "2026-12-18T12:06:00+08:00", 55, 60);
        GuideModels.StudySnapshot bothGood = withDrills(base, List.of(oldGood, latestGood3));
        GuideModels.RankingResult rankingBothGood = ranker.rank(
                assembler.assemble(bothGood, assessment, at), bothGood, at);
        GuideModels.FocusRecommendation focusBothGood = resolver.resolve("r", rankingBothGood.focus(), bothGood, at,
                "rule", "mock");
        assertEquals("map", focusBothGood.steps().get(0).type());
        assertTrue(focusBothGood.reason().contains("专项答对了"));
    }

    @Test
    void prerequisiteCycleDoesNotLoop() {
        GuideModels.StudySnapshot study = new GuideModels.StudySnapshot("1", "g1", "e1",
                List.of(new GuideModels.StudyNode("301", "甲", 40, 3, true),
                        new GuideModels.StudyNode("302", "乙", 50, 3, true)),
                List.of(new GuideModels.StudyEdge("301", "302", "prerequisite"),
                        new GuideModels.StudyEdge("302", "301", "prerequisite")),
                List.of(), List.of(), List.of(), List.of(), List.of());
        GuideModels.AssessmentSnapshot assessment = new GuideModels.AssessmentSnapshot("1", "v1", List.of(),
                List.of(), List.of(), "test", "ok", null, null);
        OffsetDateTime at = GuideTestFixtures.at();
        GuideModels.RankingResult ranking = ranker.rank(assembler.assemble(study, assessment, at), study, at);
        assertNotNull(ranking.focus());
        assertTrue(List.of("301", "302").contains(ranking.focus().evidence().kpId()));
    }

    @Test
    void recentSuccessfulDrillSuppressesVideoAndReturnsToNode() {
        JsonNode input = GuideTestFixtures.baseInput();
        GuideModels.StudySnapshot base = GuideTestFixtures.study(input);
        GuideModels.StudySnapshot withDrill = new GuideModels.StudySnapshot(base.courseCode(), base.graphVersion(),
                base.evidenceVersion(), base.nodes(), base.edges(), base.abilities(), base.resources(), base.tasks(),
                base.behavior(), List.of(new GuideModels.StudyDrill("D9", "102", "R7", "N4", 2, 3,
                "2026-12-18T12:06:00+08:00", 55, 58)));
        GuideModels.AssessmentSnapshot assessment = GuideTestFixtures.assessment(input);
        OffsetDateTime at = GuideTestFixtures.at();
        GuideModels.RankingResult ranking = ranker.rank(assembler.assemble(withDrill, assessment, at), withDrill, at);
        GuideModels.FocusRecommendation focus = resolver.resolve("r", ranking.focus(), withDrill, at, "rule", "mock");
        assertEquals("map", focus.steps().get(0).type());
        assertTrue(focus.steps().stream().noneMatch(s -> "resource".equals(s.type())));
        assertTrue(focus.reason().contains("专项答对了 2 道"));
    }

    @Test
    void weakRecentDrillDoesNotSuppressVideo() {
        JsonNode input = GuideTestFixtures.baseInput();
        GuideModels.StudySnapshot base = GuideTestFixtures.study(input);
        GuideModels.StudySnapshot withDrill = new GuideModels.StudySnapshot(base.courseCode(), base.graphVersion(),
                base.evidenceVersion(), base.nodes(), base.edges(), base.abilities(), base.resources(), base.tasks(),
                base.behavior(), List.of(new GuideModels.StudyDrill("D8", "102", "R7", "N4", 1, 3,
                "2026-12-18T11:00:00+08:00", 55, 55)));
        GuideModels.AssessmentSnapshot assessment = GuideTestFixtures.assessment(input);
        OffsetDateTime at = GuideTestFixtures.at();
        GuideModels.RankingResult ranking = ranker.rank(assembler.assemble(withDrill, assessment, at), withDrill, at);
        GuideModels.FocusRecommendation focus = resolver.resolve("r", ranking.focus(), withDrill, at, "rule", "mock");
        assertEquals("resource", focus.steps().get(0).type());
    }

    @Test
    void unavailableResourceFilteredAndMissingBehaviorIsNullNotZero() {
        JsonNode input = GuideTestFixtures.baseInput();
        GuideModels.StudySnapshot base = GuideTestFixtures.study(input);
        GuideModels.StudySnapshot modified = new GuideModels.StudySnapshot(base.courseCode(), base.graphVersion(),
                base.evidenceVersion(), base.nodes(), base.edges(), base.abilities(),
                List.of(new GuideModels.StudyResource("upload", "701", "切片右边界", "video", List.of("102"),
                        120, 150, base.resources().get(0).segments(), false)),
                base.tasks(), null, base.recentDrills());
        GuideModels.AssessmentSnapshot assessment = GuideTestFixtures.assessment(input);
        OffsetDateTime at = GuideTestFixtures.at();
        List<GuideModels.KpEvidence> evidences = assembler.assemble(modified, assessment, at);
        GuideModels.KpEvidence kp102 = find(evidences, "102");
        assertNotNull(kp102);
        assertNull(kp102.r());
        assertFalse(kp102.behaviorCaptured());
        GuideModels.RankingResult ranking = ranker.rank(evidences, modified, at);
        GuideModels.FocusRecommendation focus = resolver.resolve("r", ranking.focus(), modified, at, "rule", "mock");
        assertTrue(focus.steps().stream().noneMatch(s -> "resource".equals(s.type())));
    }

    @Test
    void replayFactorUsesMaxAndCapsAtOne() {
        GuideModels.StudyBehavior b1 = new GuideModels.StudyBehavior("102", "video", "701", 1, 20, 1, 1, 0, 10);
        GuideModels.StudyBehavior b2 = new GuideModels.StudyBehavior("102", "doc", "702", null, null, null, null, 9, null);
        assertEquals(0.5, assembler.replayFactor(b1), 0.0001);
        assertEquals(1.0, assembler.replayFactor(b2), 0.0001);
        GuideModels.StudyBehavior noReplay = new GuideModels.StudyBehavior("102", "upload", "701", 1, 20, 5, 0, null, null);
        assertEquals(0.0, assembler.replayFactor(noReplay), 0.0001);
    }

    @Test
    void closedUnfinishedTaskExcludedFromTaskDenominator() {
        JsonNode input = GuideTestFixtures.baseInput();
        GuideModels.StudySnapshot base = GuideTestFixtures.study(input);
        List<GuideModels.StudyTask> tasks = new ArrayList<>(base.tasks());
        tasks.add(new GuideModels.StudyTask("999", List.of("102"), "pending", false, null, "quiz", "已关闭任务", "closed"));
        GuideModels.StudySnapshot study = new GuideModels.StudySnapshot(base.courseCode(), base.graphVersion(),
                base.evidenceVersion(), base.nodes(), base.edges(), base.abilities(), base.resources(), tasks,
                base.behavior(), base.recentDrills());
        List<GuideModels.KpEvidence> evidences = assembler.assemble(study, GuideTestFixtures.assessment(input),
                GuideTestFixtures.at());
        GuideModels.KpEvidence kp102 = find(evidences, "102");
        assertNotNull(kp102);
        assertEquals(57.5, kp102.priority(), 0.0001);
        assertEquals(2, kp102.taskDenominator());
        assertEquals(1, kp102.backlogCount());
        assertEquals(List.of("grade:82", "task:503", "video:701:120"), kp102.evidenceIds());
    }

    @Test
    void closedCompletedTaskStillCountsInTaskDenominator() {
        JsonNode input = GuideTestFixtures.baseInput();
        GuideModels.StudySnapshot base = GuideTestFixtures.study(input);
        List<GuideModels.StudyTask> tasks = new ArrayList<>(base.tasks());
        tasks.add(new GuideModels.StudyTask("999", List.of("102"), "graded", false, null, "quiz", "已关闭已完成", "closed"));
        GuideModels.StudySnapshot study = new GuideModels.StudySnapshot(base.courseCode(), base.graphVersion(),
                base.evidenceVersion(), base.nodes(), base.edges(), base.abilities(), base.resources(), tasks,
                base.behavior(), base.recentDrills());
        List<GuideModels.KpEvidence> evidences = assembler.assemble(study, GuideTestFixtures.assessment(input),
                GuideTestFixtures.at());
        GuideModels.KpEvidence kp102 = find(evidences, "102");
        assertNotNull(kp102);
        assertEquals(54.2, kp102.priority(), 0.0001);
        assertEquals(3, kp102.taskDenominator());
        assertEquals(1, kp102.backlogCount());
    }

    @Test
    void nonClosedUnsubmittableUnfinishedTaskExcludedFromDenominator() {
        JsonNode input = GuideTestFixtures.baseInput();
        GuideModels.StudySnapshot base = GuideTestFixtures.study(input);
        List<GuideModels.StudyTask> tasks = new ArrayList<>(base.tasks());
        tasks.add(new GuideModels.StudyTask("999", List.of("102"), "pending", false, null, "quiz", "不可提交", "published"));
        GuideModels.StudySnapshot study = new GuideModels.StudySnapshot(base.courseCode(), base.graphVersion(),
                base.evidenceVersion(), base.nodes(), base.edges(), base.abilities(), base.resources(), tasks,
                base.behavior(), base.recentDrills());
        List<GuideModels.KpEvidence> evidences = assembler.assemble(study, GuideTestFixtures.assessment(input),
                GuideTestFixtures.at());
        GuideModels.KpEvidence kp102 = find(evidences, "102");
        assertNotNull(kp102);
        assertEquals(57.5, kp102.priority(), 0.0001);
        assertEquals(2, kp102.taskDenominator());
    }

    @Test
    void replayFactorSupportsPassesAndDocReplaysFallback() {
        assertEquals(0.5, assembler.replayFactor(
                new GuideModels.StudyBehavior("102", "video", "701", 0, 20, 2, null, null, null)), 0.0001);
        assertEquals(0.0, assembler.replayFactor(
                new GuideModels.StudyBehavior("102", "video", "701", 0, 20, 1, null, null, null)), 0.0001);
        assertEquals(1.0, assembler.replayFactor(
                new GuideModels.StudyBehavior("102", "video", "701", 0, 20, 5, null, null, null)), 0.0001);
        assertEquals(0.0, assembler.replayFactor(
                new GuideModels.StudyBehavior("102", "video", "701", 0, 20, 5, 0, null, null)), 0.0001);
        assertEquals(1.0, assembler.replayFactor(
                new GuideModels.StudyBehavior("102", "doc", "702", null, null, null, 3, null, null)), 0.0001);
        assertEquals(0.3333, assembler.replayFactor(
                new GuideModels.StudyBehavior("102", "doc", "702", null, null, null, 1, null, null)), 0.0001);
        assertEquals(0.0, assembler.replayFactor(
                new GuideModels.StudyBehavior("102", "doc", "702", null, null, 3, null, null, null)), 0.0001);
    }

    @Test
    void behaviorOutsideSevenDaysIsIgnored() {
        JsonNode input = GuideTestFixtures.baseInput();
        GuideModels.StudySnapshot base = GuideTestFixtures.study(input);
        GuideModels.AssessmentSnapshot assessment = GuideTestFixtures.assessment(input);
        OffsetDateTime at = GuideTestFixtures.at();

        GuideModels.StudyBehavior oldBehavior = new GuideModels.StudyBehavior("102", "upload", "701", 120, 150,
                3, 2, null, 30, at.minusDays(8).toString());
        GuideModels.KpEvidence oldKp = find(assembler.assemble(withBehavior(base, oldBehavior), assessment, at), "102");
        assertNotNull(oldKp);
        assertEquals(0.0, oldKp.r(), 0.0001);
        assertEquals(0, oldKp.replayCount());
        assertTrue(oldKp.kpBehaviors().isEmpty());
        assertTrue(oldKp.evidenceIds().stream().noneMatch(id -> id.startsWith("video:")));
        assertEquals(47.5, oldKp.priority(), 0.0001);

        GuideModels.StudyBehavior recent = new GuideModels.StudyBehavior("102", "upload", "701", 120, 150,
                3, 2, null, 30, at.minusDays(1).toString());
        GuideModels.KpEvidence recentKp = find(assembler.assemble(withBehavior(base, recent), assessment, at), "102");
        assertNotNull(recentKp);
        assertEquals(1.0, recentKp.r(), 0.0001);
        assertEquals(2, recentKp.replayCount());
        assertTrue(recentKp.evidenceIds().contains("video:701:120"));
        assertEquals(57.5, recentKp.priority(), 0.0001);

        GuideModels.StudyBehavior legacy = new GuideModels.StudyBehavior("102", "upload", "701", 120, 150,
                3, 2, null, 30, null);
        GuideModels.KpEvidence legacyKp = find(assembler.assemble(withBehavior(base, legacy), assessment, at), "102");
        assertNotNull(legacyKp);
        assertEquals(57.5, legacyKp.priority(), 0.0001);
    }

    @Test
    void stateFromEvidenceUsesBothGradeAndMastery() {
        assertEquals("weak", GuideEvidenceAssembler.stateFromEvidence(null, 40.0, 0.6, null));
        assertEquals("learning", GuideEvidenceAssembler.stateFromEvidence(null, 70.0, 0.3, null));
        assertEquals("learning", GuideEvidenceAssembler.stateFromEvidence(null, 90.0, 0.1, null));
        assertEquals("mastered", GuideEvidenceAssembler.stateFromEvidence(90, 70.0, 0.3, 0.1));
        assertEquals("weak", GuideEvidenceAssembler.stateFromEvidence(90, 40.0, 0.6, 0.1));
        assertEquals("mastered", GuideEvidenceAssembler.stateFromEvidence(90, 90.0, 0.1, 0.1));
        assertEquals("mastered", GuideEvidenceAssembler.stateFromEvidence(85, null, null, 0.15));
        assertEquals("learning", GuideEvidenceAssembler.stateFromEvidence(84, null, null, 0.16));
        assertEquals("unknown", GuideEvidenceAssembler.stateFromEvidence(null, null, null, null));
        assertEquals("weak", GuideEvidenceAssembler.stateFromEvidence(30, 80.0, 0.2, 0.7));
    }

    @Test
    void assembleStateUsesGradeWhenMasteryMissing() {
        GuideModels.StudySnapshot study = new GuideModels.StudySnapshot("1", "g1", "e1",
                List.of(new GuideModels.StudyNode("102", "列表切片", null, 3, true)),
                List.of(), List.of(), List.of(), List.of(), null, List.of());
        GuideModels.AssessmentSnapshot assessment = new GuideModels.AssessmentSnapshot("1", "v1", List.of(), List.of(),
                List.of(new GuideModels.KpScoreRecord("102", "列表切片", 90.0, 3, null, null, "test")),
                "test", "ok", null, null);
        List<GuideModels.KpEvidence> evidences = assembler.assemble(study, assessment, GuideTestFixtures.at());
        GuideModels.KpEvidence kp102 = find(evidences, "102");
        assertNotNull(kp102);
        assertEquals("learning", kp102.state());
        assertEquals(10.0, kp102.priority(), 0.0001);
        assertTrue(kp102.evidenceIds().contains("grade:kp:102"));
    }

    private GuideModels.StudySnapshot withBehavior(GuideModels.StudySnapshot base, GuideModels.StudyBehavior behavior) {
        return new GuideModels.StudySnapshot(base.courseCode(), base.graphVersion(), base.evidenceVersion(),
                base.nodes(), base.edges(), base.abilities(), base.resources(), base.tasks(),
                List.of(behavior), base.recentDrills());
    }

    private GuideModels.StudySnapshot withDrills(GuideModels.StudySnapshot base, List<GuideModels.StudyDrill> drills) {
        return new GuideModels.StudySnapshot(base.courseCode(), base.graphVersion(), base.evidenceVersion(),
                base.nodes(), base.edges(), base.abilities(), base.resources(), base.tasks(),
                base.behavior(), drills);
    }

    private GuideModels.StudySnapshot weakPrereqStudy() {
        return new GuideModels.StudySnapshot("1", "g1", "e1",
                List.of(new GuideModels.StudyNode("201", "先修", null, 3, true),
                        new GuideModels.StudyNode("202", "目标", null, 3, true)),
                List.of(new GuideModels.StudyEdge("201", "202", "prerequisite")),
                List.of(), List.of(), List.of(), List.of(), List.of());
    }

    private GuideModels.AssessmentSnapshot weakPrereqAssessment() {
        return new GuideModels.AssessmentSnapshot("1", "v1", List.of(),
                List.of(), List.of(new GuideModels.KpScoreRecord("201", "先修", 59.0, 3, null, null, "test"),
                new GuideModels.KpScoreRecord("202", "目标", 20.0, 3, null, null, "test")),
                "test", "ok", null, null);
    }

    private GuideModels.KpEvidence find(List<GuideModels.KpEvidence> list, String kpId) {
        return list.stream().filter(e -> kpId.equals(e.kpId())).findFirst().orElse(null);
    }

    @Test void singlePracticeMistakeIsNotReportedAsAZeroGrade() {
        var input=GuideTestFixtures.baseInput();
        var study=GuideTestFixtures.study(input);
        var assessment=GuideTestFixtures.assessment(input);
        var score=new GuideModels.KpScoreRecord("102","列表切片",0.0,1,1,assessment.updatedAt(),"answer_evidence");
        var local=new GuideModels.AssessmentSnapshot("1","demo",assessment.results(),assessment.pending(),List.of(score),
                "legacy","ok",assessment.updatedAt(),null);
        var at=GuideTestFixtures.at();
        var evidence=find(assembler.assemble(study,local,at),"102");
        assertTrue(evidence.evidenceIds().contains("practice:102"));
        assertFalse(evidence.evidenceIds().contains("grade:82"));
        var focus=resolver.resolve("test",new GuideModels.Candidate(evidence,"weak",null),study,at,"rule","mock");
        assertTrue(focus.reason().contains("答错"));
        assertFalse(focus.reason().contains("得分率"));
        assertTrue(focus.reason().contains("02:00"));
        assertTrue(focus.reason().contains("02:30"));
    }


    @Test void preferReplayedSectionEvenWhenAnotherVideoStartsEarlier() {
        var input = GuideTestFixtures.baseInput();
        var base = GuideTestFixtures.study(input);
        var clips = new ArrayList<>(base.resources());
        clips.add(new GuideModels.StudyResource("upload", "709", "切片专题", "video", List.of("102"), null, null,
                List.of(new GuideModels.StudySegment("102", 0, 25, "定义"),
                        new GuideModels.StudySegment("102", 180, 210, "负步长")), true));
        var study = new GuideModels.StudySnapshot(base.courseCode(), base.graphVersion(), base.evidenceVersion(),
                base.nodes(), base.edges(), base.abilities(), clips, base.tasks(),
                List.of(new GuideModels.StudyBehavior("102", "upload", "709", 180, 210, 4, 3, 1, 30)), List.of());
        var evidence = find(assembler.assemble(study, GuideTestFixtures.assessment(input), GuideTestFixtures.at()), "102");
        var focus = resolver.resolve("rec", new GuideModels.Candidate(evidence, "weak", null), study,
                GuideTestFixtures.at(), "rule", "mock");
        assertEquals("709", focus.steps().get(0).id());
        assertEquals(180, focus.steps().get(0).startSec());
        assertTrue(focus.reason().contains("03:00"));
        assertTrue(focus.reason().contains("回看 3 次"));
        var fallback = resolver.resolve("rec", new GuideModels.Candidate(evidence, "weak", null), base,
                GuideTestFixtures.at(), "rule", "mock");
        assertEquals("701", fallback.steps().get(0).id());
        assertFalse(fallback.reason().contains("回看 3 次"));
        assertTrue(fallback.reason().contains("其他片段"));
    }

    @Test void recentSuccessDoesNotSendTheStudentBackToTheSameClip() {
        var input = GuideTestFixtures.baseInput();
        var base = GuideTestFixtures.study(input);
        var at = GuideTestFixtures.at();
        var drill = new GuideModels.StudyDrill("test-1", "102", null, null, 3, 3, at.toString(),55,68);
        var study = new GuideModels.StudySnapshot(base.courseCode(), base.graphVersion(), base.evidenceVersion(),
                base.nodes(), base.edges(), base.abilities(), base.resources(), base.tasks(),
                List.of(new GuideModels.StudyBehavior("102", "upload", "701", 120, 150, 2, 1, 1, 30)), List.of(drill));
        var ev = find(assembler.assemble(study,GuideTestFixtures.assessment(input),at),"102");
        for (String category : List.of("behavior", "weak")) {
            var focus = resolver.resolve("rec",new GuideModels.Candidate(ev,category,null),study,at,"rule","mock");
            assertEquals("map",focus.steps().get(0).type());
            assertTrue(focus.reason().contains("地图上选下一站"));
            assertFalse(focus.reason().contains("其他片段"));
            assertFalse(focus.reason().contains("塔图"));
        }
    }
}
