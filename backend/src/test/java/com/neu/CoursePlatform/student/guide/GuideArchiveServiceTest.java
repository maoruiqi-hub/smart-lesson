package com.neu.CoursePlatform.student.guide;

import com.neu.CoursePlatform.entity.KnowledgeMastery;
import com.neu.CoursePlatform.entity.KnowledgeMasteryHistory;
import com.neu.CoursePlatform.entity.KnowledgePoint;
import com.neu.CoursePlatform.entity.LearningAnswerEvidence;
import com.neu.CoursePlatform.entity.LearningTask;
import com.neu.CoursePlatform.entity.StudentTowerAttempt;
import com.neu.CoursePlatform.entity.TaskAssignment;
import com.neu.CoursePlatform.entity.TaskSubmission;
import com.neu.CoursePlatform.mapper.KnowledgeMasteryHistoryMapper;
import com.neu.CoursePlatform.mapper.KnowledgeMasteryMapper;
import com.neu.CoursePlatform.mapper.KnowledgePointMapper;
import com.neu.CoursePlatform.mapper.LearningAnswerEvidenceMapper;
import com.neu.CoursePlatform.mapper.StudentTowerAttemptMapper;
import com.neu.CoursePlatform.mapper.TaskAssignmentMapper;
import com.neu.CoursePlatform.profile.entity.Achievement;
import com.neu.CoursePlatform.profile.entity.CompetencyScoreHistory;
import com.neu.CoursePlatform.profile.entity.GrowthHistory;
import com.neu.CoursePlatform.profile.entity.StudentProfile;
import com.neu.CoursePlatform.profile.mapper.AchievementMapper;
import com.neu.CoursePlatform.profile.mapper.CompetencyScoreHistoryMapper;
import com.neu.CoursePlatform.profile.mapper.GrowthHistoryMapper;
import com.neu.CoursePlatform.profile.mapper.StudentProfileMapper;
import com.neu.CoursePlatform.profile.rule.TierTitleEngine;
import com.neu.CoursePlatform.service.LearningTaskService;
import com.neu.CoursePlatform.service.TaskSubmissionService;
import com.neu.CoursePlatform.student.guide.service.AssessmentGateway;
import com.neu.CoursePlatform.student.guide.service.GuideArchiveService;
import com.neu.CoursePlatform.student.guide.service.GuideSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GuideArchiveServiceTest {

    private static final Clock FIXED = Clock.fixed(Instant.parse("2026-12-18T04:00:00Z"),
            ZoneId.of("Asia/Shanghai"));

    private AssessmentGateway assessmentGateway;
    private LearningTaskService learningTaskService;
    private TaskSubmissionService submissionService;
    private KnowledgePointMapper knowledgePointMapper;
    private KnowledgeMasteryMapper masteryMapper;
    private KnowledgeMasteryHistoryMapper masteryHistoryMapper;
    private LearningAnswerEvidenceMapper answerEvidenceMapper;
    private TaskAssignmentMapper taskAssignmentMapper;
    private StudentTowerAttemptMapper towerAttemptMapper;
    private StudentProfileMapper studentProfileMapper;
    private AchievementMapper achievementMapper;
    private GrowthHistoryMapper growthHistoryMapper;
    private CompetencyScoreHistoryMapper competencyHistoryMapper;
    private GuideArchiveService service;

    @BeforeEach
    void setUp() {
        assessmentGateway = mock(AssessmentGateway.class);
        learningTaskService = mock(LearningTaskService.class);
        submissionService = mock(TaskSubmissionService.class);
        knowledgePointMapper = mock(KnowledgePointMapper.class);
        masteryMapper = mock(KnowledgeMasteryMapper.class);
        masteryHistoryMapper = mock(KnowledgeMasteryHistoryMapper.class);
        answerEvidenceMapper = mock(LearningAnswerEvidenceMapper.class);
        taskAssignmentMapper = mock(TaskAssignmentMapper.class);
        towerAttemptMapper = mock(StudentTowerAttemptMapper.class);
        studentProfileMapper = mock(StudentProfileMapper.class);
        achievementMapper = mock(AchievementMapper.class);
        growthHistoryMapper = mock(GrowthHistoryMapper.class);
        competencyHistoryMapper = mock(CompetencyScoreHistoryMapper.class);
        service = new GuideArchiveService(assessmentGateway, learningTaskService, submissionService,
                knowledgePointMapper, masteryMapper, masteryHistoryMapper, answerEvidenceMapper,
                taskAssignmentMapper, towerAttemptMapper, studentProfileMapper, achievementMapper,
                growthHistoryMapper, competencyHistoryMapper, new TierTitleEngine());
        service.setClock(FIXED);
    }

    private static KnowledgePoint kp(String id, String name) {
        KnowledgePoint k = new KnowledgePoint();
        k.setKnowledgePointId(id);
        k.setCourseCode("1");
        k.setName(name);
        return k;
    }

    private static OffsetDateTime asOf() {
        return OffsetDateTime.parse("2026-12-18T12:00:00+08:00");
    }

    private void stubHappyData() {
        when(knowledgePointMapper.selectList(any())).thenReturn(List.of(kp("101", "索引"), kp("102", "切片")));
        LearningTask task = new LearningTask();
        task.setTaskNo("503");
        task.setCourseCode("1");
        task.setTaskName("切片变式");
        task.setStatus("published");
        task.setDeadline(asOf().minusDays(1).toLocalDateTime());
        when(learningTaskService.listByCourseCode("1")).thenReturn(List.of(task));
        TaskAssignment assignment = new TaskAssignment();
        assignment.setTaskNo("503");
        assignment.setStudentNo("7701");
        assignment.setCourseCode("1");
        assignment.setStatus("assigned");
        when(taskAssignmentMapper.selectList(any())).thenReturn(List.of(assignment));
        TaskSubmission sub = new TaskSubmission();
        sub.setSubmissionId("sub-1");
        sub.setTaskNo("503");
        sub.setStatus("graded");
        sub.setScore(80);
        sub.setAttemptNumber(1);
        sub.setSubmitTime(asOf().minusDays(2).toLocalDateTime());
        when(submissionService.listByStudentNoAndCourse("7701", "1")).thenReturn(List.of(sub));

        LearningAnswerEvidence ev = new LearningAnswerEvidence();
        ev.setQuestionId("q1");
        ev.setKnowledgePointId("101");
        ev.setCorrect(true);
        ev.setFirstAttempt(true);
        ev.setAnsweredAt(asOf().minusDays(1).toLocalDateTime());
        when(answerEvidenceMapper.selectList(any())).thenReturn(List.of(ev));

        KnowledgeMastery m1 = new KnowledgeMastery();
        m1.setKnowledgePointId("101");
        m1.setMasteryScore(90);
        when(masteryMapper.selectList(any())).thenReturn(List.of(m1));

        KnowledgeMasteryHistory h1 = new KnowledgeMasteryHistory();
        h1.setHistoryId("h1");
        h1.setKnowledgePointId("101");
        h1.setBeforeScore(50);
        h1.setAfterScore(70);
        h1.setCreatedAt(asOf().minusDays(1).toLocalDateTime());
        when(masteryHistoryMapper.selectList(any())).thenReturn(List.of(h1));

        when(towerAttemptMapper.selectList(any())).thenReturn(List.of());

        when(assessmentGateway.fetch(any(), any(), any())).thenReturn(new GuideModels.AssessmentSnapshot(
                "1", "g-1",
                List.of(new GuideModels.GradeRecord("sub-1", "503", "切片变式", 1, 1, "graded", true, 80, 100,
                        80.0, GuideSupport.formatTime(asOf().minusDays(1)), null, List.of("102"), "test")),
                List.of(), List.of(), "external", "ok", GuideSupport.formatTime(asOf()), null));

        StudentProfile profile = new StudentProfile();
        profile.setStudentNo(7701);
        profile.setCourseCode(1);
        profile.setLevel(2);
        profile.setExp(320);
        profile.setCoins(120);
        profile.setHp(90);
        profile.setAtk(72);
        profile.setDef(60);
        profile.setEnergy(4);
        profile.setStatus("正常学习");
        when(studentProfileMapper.selectList(any())).thenReturn(List.of(profile));

        Achievement a = new Achievement();
        a.setId("ach-1");
        a.setName("连击王");
        a.setDescription("连续答对10题");
        a.setAchievementType("badge");
        a.setBadgeCode("combo_10");
        a.setEarnedAt(java.sql.Timestamp.valueOf(LocalDateTime.parse("2026-12-16T10:00:00")));
        when(achievementMapper.selectList(any())).thenReturn(List.of(a));

        GrowthHistory g = new GrowthHistory();
        g.setType("exp");
        g.setAmount(40);
        g.setSource("quiz");
        g.setCreatedAt(java.sql.Timestamp.valueOf(LocalDateTime.parse("2026-12-16T10:00:00")));
        when(growthHistoryMapper.selectList(any())).thenReturn(List.of(g));

        CompetencyScoreHistory c = new CompetencyScoreHistory();
        c.setAbilityPointId("A1");
        c.setOldScore(60);
        c.setNewScore(75);
        c.setChangeReason("专项练习");
        c.setChangedAt(java.sql.Timestamp.valueOf(LocalDateTime.parse("2026-12-16T10:00:00")));
        when(competencyHistoryMapper.selectList(any())).thenReturn(List.of(c));
    }

    @Test
    void aggregatesDimensionsRoleLegacySectionsAndTimeline() {
        stubHappyData();
        GuideArchiveModels.ArchiveResponse res = service.archive("7701", "1");

        assertEquals("1", res.courseCode());
        assertEquals("2026-12-18T12:00:00+08:00", res.asOf());
        assertEquals(30, res.windowDays());
        assertEquals("archive-v1", res.formulaVersion());

        assertNotNull(res.role());
        assertEquals(2, res.role().level());
        assertEquals("初级", res.role().levelName());
        assertEquals("编程学徒", res.role().title());
        assertEquals(500, res.role().nextLevelExp());
        assertEquals(4, res.dimensions().size());
        assertNotNull(res.summary().overallScore());

        assertEquals(1, res.achievements().size());
        assertEquals("连击王", res.achievements().get(0).name());
        assertEquals(1, res.growthHistory().size());
        assertEquals(1, res.competencyHistory().size());
        assertEquals("A1", res.competencyHistory().get(0).abilityPointId());

        assertTrue(res.timeline().stream().anyMatch(e -> "mastery_up".equals(e.type()) && e.title().contains("50 → 70")));
        assertTrue(res.timeline().stream().anyMatch(e -> "achievement".equals(e.type())));
        assertTrue(res.timeline().stream().anyMatch(e -> "task_submit".equals(e.type())));
        assertTrue(res.sourceStatus().stream().anyMatch(s -> "profile".equals(s.source()) && "ok".equals(s.status())));
        assertTrue(res.sourceStatus().stream().anyMatch(s -> "learning".equals(s.source()) && "ok".equals(s.status())));
    }

    @Test
    void missingLegacyRowsDegradeOnlyLegacySections() {
        stubHappyData();
        when(studentProfileMapper.selectList(any())).thenReturn(List.of());
        when(achievementMapper.selectList(any())).thenReturn(List.of());
        when(growthHistoryMapper.selectList(any())).thenReturn(List.of());
        when(competencyHistoryMapper.selectList(any())).thenReturn(List.of());
        GuideArchiveModels.ArchiveResponse res = service.archive("7701", "1");
        assertNull(res.role());
        assertTrue(res.achievements().isEmpty());
        assertTrue(res.growthHistory().isEmpty());
        assertTrue(res.competencyHistory().isEmpty());
        assertEquals(4, res.dimensions().size());
        assertTrue(res.sourceStatus().stream()
                .anyMatch(s -> "profile".equals(s.source()) && "ok".equals(s.status()) && "暂无角色档案".equals(s.message())));
    }

    @Test
    void profileFailureIsIsolatedFromOtherSources() {
        stubHappyData();
        when(studentProfileMapper.selectList(any())).thenThrow(new RuntimeException("db down"));
        GuideArchiveModels.ArchiveResponse res = service.archive("7701", "1");
        assertNull(res.role());
        assertEquals(1, res.achievements().size());
        assertTrue(res.sourceStatus().stream()
                .anyMatch(s -> "profile".equals(s.source()) && "unavailable".equals(s.status())));
        assertTrue(res.sourceStatus().stream()
                .anyMatch(s -> "achievements".equals(s.source()) && "ok".equals(s.status())));
        assertNotNull(res.summary().overallScore());
    }

    @Test
    void assessmentFailureDegradesToUnavailableSnapshot() {
        stubHappyData();
        when(assessmentGateway.fetch(any(), any(), any())).thenThrow(new RuntimeException("remote down"));
        GuideArchiveModels.ArchiveResponse res = service.archive("7701", "1");
        assertTrue(res.sourceStatus().stream()
                .anyMatch(s -> "assessment".equals(s.source()) && "unavailable".equals(s.status())));
        assertNotNull(res.role());
        assertEquals(4, res.dimensions().size());
    }

    @Test
    void timelineIsSortedDescAndCappedAtTwenty() {
        stubHappyData();
        List<KnowledgeMasteryHistory> rows = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            KnowledgeMasteryHistory h = new KnowledgeMasteryHistory();
            h.setHistoryId("h-" + i);
            h.setKnowledgePointId("101");
            h.setBeforeScore(40);
            h.setAfterScore(41);
            h.setCreatedAt(LocalDateTime.parse("2026-12-17T10:00:00").plusDays(-i % 5).plusMinutes(i));
            rows.add(h);
        }
        when(masteryHistoryMapper.selectList(any())).thenReturn(rows);
        GuideArchiveModels.ArchiveResponse res = service.archive("7701", "1");
        assertTrue(res.timeline().size() <= 20);
        assertFalse(res.timeline().isEmpty());
        for (int i = 1; i < res.timeline().size(); i++) {
            OffsetDateTime prev = GuideSupport.parseOffset(res.timeline().get(i - 1).occurredAt());
            OffsetDateTime cur = GuideSupport.parseOffset(res.timeline().get(i).occurredAt());
            assertFalse(cur.isAfter(prev));
        }
    }
}
