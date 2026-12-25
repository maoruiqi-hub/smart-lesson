package com.neu.CoursePlatform.student.guide;

import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.agentic.AgenticClient;
import com.neu.CoursePlatform.mapper.KnowledgeMasteryHistoryMapper;
import com.neu.CoursePlatform.student.guide.config.GuideProperties;
import com.neu.CoursePlatform.student.guide.entity.GuideRecommendation;
import com.neu.CoursePlatform.student.guide.entity.GuideRecommendationFeedback;
import com.neu.CoursePlatform.student.guide.mapper.GuideRecommendationFeedbackMapper;
import com.neu.CoursePlatform.student.guide.mapper.GuideRecommendationMapper;
import com.neu.CoursePlatform.student.guide.service.AssessmentGateway;
import com.neu.CoursePlatform.student.guide.service.GuideActionResolver;
import com.neu.CoursePlatform.student.guide.service.GuideCandidateRanker;
import com.neu.CoursePlatform.student.guide.service.GuideEvidenceAssembler;
import com.neu.CoursePlatform.student.guide.service.GuideModelClient;
import com.neu.CoursePlatform.student.guide.service.GuideRecommendationService;
import com.neu.CoursePlatform.student.guide.service.GuideStudyReader;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GuideRecommendationServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-18T04:00:00Z"), ZoneId.of("Asia/Shanghai"));

    private static String feedbackVersionOf(List<GuideRecommendationFeedback> rows) {
        List<GuideRecommendationFeedback> sorted = new ArrayList<>();
        for (GuideRecommendationFeedback r : rows) {
            if (r == null || "open".equalsIgnoreCase(r.getEvent())) {
                continue;
            }
            sorted.add(r);
        }
        if (sorted.isEmpty()) {
            return "f0";
        }
        sorted.sort((a, b) -> {
            if (a.getUpdatedAt() == null && b.getUpdatedAt() == null) return 0;
            if (a.getUpdatedAt() == null) return 1;
            if (b.getUpdatedAt() == null) return -1;
            return b.getUpdatedAt().compareTo(a.getUpdatedAt());
        });
        StringBuilder sb = new StringBuilder();
        for (GuideRecommendationFeedback r : sorted) {
            sb.append(r.getRecId()).append('|').append(r.getActionId()).append('|').append(r.getEvent()).append('|')
                    .append(r.getStepId()).append('|')
                    .append(r.getUpdatedAt() == null ? "" : r.getUpdatedAt().toString()).append(';');
        }
        return "f" + sorted.size() + "-" + com.neu.CoursePlatform.student.guide.service.GuideSupport.shortHash(sb.toString(), 10);
    }

    static class Harness {
        final GuideStudyReader reader = mock(GuideStudyReader.class);
        final AssessmentGateway gateway = mock(AssessmentGateway.class);
        final GuideModelClient modelClient = mock(GuideModelClient.class);
        final AgenticClient agentic = mock(AgenticClient.class);
        final GuideRecommendationMapper recMapper = mock(GuideRecommendationMapper.class);
        final GuideRecommendationFeedbackMapper fbMapper = mock(GuideRecommendationFeedbackMapper.class);
        final KnowledgeMasteryHistoryMapper histMapper = mock(KnowledgeMasteryHistoryMapper.class);
        final Map<String, GuideRecommendation> recs = new HashMap<>();
        final List<GuideRecommendationFeedback> feedbacks = new ArrayList<>();
        final AtomicReference<GuideModels.StudySnapshot> studyRef = new AtomicReference<>();
        final AtomicReference<GuideModels.AssessmentSnapshot> assessmentRef = new AtomicReference<>();
        final GuideRecommendationService service;

        Harness(Executor executor) {
            when(reader.read(anyString(), anyString())).thenAnswer(inv -> studyRef.get() == null
                    ? GuideStudyReader.ReadResult.unavailable("学习证据快照服务暂未接入")
                    : new GuideStudyReader.ReadResult(studyRef.get(), true, null));
            when(gateway.fetch(anyString(), anyString(), any())).thenAnswer(inv -> assessmentRef.get());
            when(agentic.isMockMode()).thenReturn(true);
            when(agentic.isConfiguredForRealAi()).thenReturn(false);
            when(recMapper.insert(any(GuideRecommendation.class))).thenAnswer(inv -> {
                GuideRecommendation r = inv.getArgument(0);
                recs.put(r.getRecId(), r);
                return 1;
            });
            when(recMapper.updateById(any(GuideRecommendation.class))).thenAnswer(inv -> {
                GuideRecommendation r = inv.getArgument(0);
                recs.put(r.getRecId(), r);
                return 1;
            });
            when(recMapper.selectById(any())).thenAnswer(inv -> recs.get(inv.getArgument(0)));
            when(recMapper.selectList(any())).thenAnswer(inv -> {
                GuideModels.StudySnapshot s = studyRef.get();
                GuideModels.AssessmentSnapshot a = assessmentRef.get();
                String ev = s == null || s.evidenceVersion() == null ? "unavailable" : s.evidenceVersion();
                String gv = a == null || a.gradeVersion() == null ? "unavailable" : a.gradeVersion();
                String composite = ev + "|" + gv + "|" + GuideEvidenceAssembler.RULE_VERSION + "|" + feedbackVersionOf(feedbacks);
                return recs.values().stream().filter(r -> composite.equals(r.getCompositeVersion())).toList();
            });
            when(fbMapper.insert(any(GuideRecommendationFeedback.class))).thenAnswer(inv -> {
                feedbacks.add(inv.getArgument(0));
                return 1;
            });
            when(fbMapper.updateById(any(GuideRecommendationFeedback.class))).thenReturn(1);
            when(fbMapper.selectList(any())).thenAnswer(inv -> new ArrayList<>(feedbacks));
            when(fbMapper.selectOne(any())).thenAnswer(inv -> feedbacks.isEmpty() ? null : feedbacks.get(0));
            when(histMapper.selectList(any())).thenReturn(List.of());
            when(modelClient.analyze(anyList(), anyMap())).thenReturn(GuideModels.ModelOutcome.failure("unavailable"));
            GuideProperties props = new GuideProperties();
            this.service = new GuideRecommendationService(reader, gateway, new GuideEvidenceAssembler(),
                    new GuideCandidateRanker(), new GuideActionResolver(), modelClient, agentic, recMapper, fbMapper,
                    histMapper, new ObjectMapper(), executor, props);
            this.service.setClock(FIXED_CLOCK);
        }

        void setInput(com.fasterxml.jackson.databind.JsonNode input) {
            studyRef.set(GuideTestFixtures.study(input));
            assessmentRef.set(GuideTestFixtures.assessment(input));
        }

        void setRealModel() {
            when(agentic.isMockMode()).thenReturn(false);
            when(agentic.isConfiguredForRealAi()).thenReturn(true);
        }
    }

    @Test
    void homeBaseMatchesSampleAndNeverLabelsMockAsAi() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");

        assertEquals("102", home.focus().kpId());
        assertEquals(57.5, home.focus().priority(), 0.0001);
        assertEquals("resource", home.focus().steps().get(0).type());
        assertEquals("701", home.focus().steps().get(0).id());
        assertEquals(120, home.focus().steps().get(0).startSec());
        assertEquals("rule", home.focus().source());
        assertEquals("mock", home.focus().modelStatus());
        assertEquals(1, home.progress().mastered());
        assertEquals(2, home.progress().evidenced());
        assertEquals(2, home.taskCounts().done());
        assertEquals(3, home.taskCounts().total());
        assertEquals(List.of(80.0, 40.0), home.trend().stream().map(GuideModels.TrendPoint::scorePct).toList());
        assertTrue(home.sourceStatus().stream().anyMatch(s -> "mock".equals(s.status())));
        verify(h.modelClient, never()).analyze(anyList(), anyMap());
    }

    @Test
    void homeAfterSubmitUpdatesEvidenceAndTaskCountsWithoutReusingOldVersion() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse first = h.service.home("7701", "1");
        assertEquals("e12", first.version().evidenceVersion());

        h.setInput(GuideTestFixtures.scenarioInput(1));
        GuideModels.HomeResponse second = h.service.home("7701", "1");
        assertEquals("e13", second.version().evidenceVersion());
        assertEquals(47.5, second.focus().priority(), 0.0001);
        assertEquals(3, second.taskCounts().done());
        assertEquals(3, second.taskCounts().total());
        assertEquals(1, second.taskCounts().awaitingReview());
        assertEquals(2, h.recs.size());
        assertNotNull(first.focus().recId());
        assertTrue(!first.focus().recId().equals(second.focus().recId()));
    }

    @Test
    void homeMatchesSecondStudentAndColdStart() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.scenarioInput(2));
        GuideModels.HomeResponse second = h.service.home("7702", "1");
        assertEquals("103", second.focus().kpId());
        assertEquals(2, second.progress().mastered());
        assertEquals(List.of(80.0, 95.0), second.trend().stream().map(GuideModels.TrendPoint::scorePct).toList());

        h.setInput(GuideTestFixtures.scenarioInput(3));
        GuideModels.HomeResponse cold = h.service.home("7703", "1");
        assertEquals("101", cold.focus().kpId());
        assertEquals(0, cold.progress().mastered());
        assertTrue(cold.trend().isEmpty());
    }

    @Test
    void graphFailureKeepsAssignmentsAndGradesButNeverInventsProgressOrRecommendations() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        when(h.reader.read("7701", "1")).thenReturn(new GuideStudyReader.ReadResult(h.studyRef.get(), false, "知识地图加载失败"));
        var home = h.service.home("7701", "1");
        assertNull(home.progress());
        assertNull(home.focus());
        assertEquals(3, home.taskCounts().total());
        assertEquals(2, home.taskCounts().done());
        assertEquals(2, home.trend().size());
        assertEquals(1, home.urgentTasks().size());
        verify(h.modelClient, never()).analyze(anyList(), anyMap());
    }

    @Test
    void homeHandlesUnavailableStudyWithoutCrashing() {
        Harness h = new Harness(Runnable::run);
        h.assessmentRef.set(GuideTestFixtures.assessment(GuideTestFixtures.baseInput()));
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        assertNull(home.progress());
        assertNull(home.focus());
        assertTrue(home.sourceStatus().stream().anyMatch(s -> "study".equals(s.source()) && "unavailable".equals(s.status())));
    }

    @Test
    void modelSuccessMarksSourceLlmAndSendsSanitizedInput() {
        Harness h = new Harness(Runnable::run);
        h.setRealModel();
        when(h.modelClient.analyze(anyList(), anyMap())).thenAnswer(inv -> {
            List<GuideModels.FocusRecommendation> fs = inv.getArgument(0);
            GuideModels.FocusRecommendation b = fs.get(0);
            GuideModels.FocusRecommendation llm = new GuideModels.FocusRecommendation(b.recId(), b.kpId(), b.kpName(),
                    "llm", b.priority(), b.reason(), b.evidenceIds(), b.steps(), b.alternative(), b.check(),
                    "succeeded", "模型假设：先补薄弱点", null);
            return new GuideModels.ModelOutcome(true, llm, "模型假设：先补薄弱点", null);
        });
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        String recId = home.focus().recId();

        GuideModels.RecommendationView view = h.service.getRecommendation("7701", recId);
        assertEquals("llm", view.source());
        assertEquals("succeeded", view.modelStatus());
        assertEquals("模型假设：先补薄弱点", view.rec().hypothesis());
        assertEquals("列表切片", view.rec().kpName());

        GuideModels.HomeResponse again = h.service.home("7701", "1");
        assertEquals("llm", again.focus().source());

        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(h.modelClient).analyze(anyList(), captor.capture());
        String payload = String.valueOf(captor.getValue());
        assertTrue(!payload.contains("7701"));
        assertTrue(!payload.contains("列表切片"), "发给模型的输入只含匿名 ID，不含名称");
        assertTrue(payload.contains("grade:82"));
    }

    @Test
    void modelFailureFallsBackAndManualRefreshRetries() {
        Harness h = new Harness(Runnable::run);
        h.setRealModel();
        when(h.modelClient.analyze(anyList(), anyMap())).thenReturn(GuideModels.ModelOutcome.failure("invalid_json"));
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        String recId = home.focus().recId();

        GuideModels.RecommendationView failed = h.service.getRecommendation("7701", recId);
        assertEquals("fallback", failed.source());
        assertEquals("failed", failed.modelStatus());
        assertEquals("invalid_json", failed.failureCategory());

        GuideModels.HomeResponse again = h.service.home("7701", "1");
        assertEquals("fallback", again.focus().source());
        assertEquals("failed", again.focus().modelStatus());
        assertEquals("invalid_json", again.focus().failureCategory());

        when(h.modelClient.analyze(anyList(), anyMap())).thenAnswer(inv -> {
            List<GuideModels.FocusRecommendation> fs = inv.getArgument(0);
            GuideModels.FocusRecommendation b = fs.get(0);
            return new GuideModels.ModelOutcome(true, new GuideModels.FocusRecommendation(b.recId(), b.kpId(),
                    b.kpName(), "llm", b.priority(), b.reason(), b.evidenceIds(), b.steps(), b.alternative(),
                    b.check(), "succeeded", "重试成功", null), "重试成功", null);
        });
        GuideModels.RefreshResponse refresh = h.service.refresh("7701", "1",
                new GuideModels.RefreshRequest("1", again.version().key(), "s0"));
        assertEquals(recId, refresh.recId());
        verify(h.modelClient, times(2)).analyze(anyList(), anyMap());
        GuideModels.RecommendationView retried = h.service.getRecommendation("7701", recId);
        assertEquals("llm", retried.source());
        assertEquals("succeeded", retried.modelStatus());
    }

    @Test
    void staleAsyncResultCannotOverwriteNewerVersion() {
        List<Runnable> queued = new ArrayList<>();
        Harness h = new Harness(queued::add);
        h.setRealModel();
        when(h.modelClient.analyze(anyList(), anyMap())).thenAnswer(inv -> {
            List<GuideModels.FocusRecommendation> fs = inv.getArgument(0);
            GuideModels.FocusRecommendation b = fs.get(0);
            return new GuideModels.ModelOutcome(true, new GuideModels.FocusRecommendation(b.recId(), b.kpId(),
                    b.kpName(), "llm", b.priority(), b.reason(), b.evidenceIds(), b.steps(), b.alternative(),
                    b.check(), "succeeded", "旧结果", null), "旧结果", null);
        });
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        String recId = home.focus().recId();
        assertEquals(1, queued.size());
        GuideRecommendation rec = h.recs.get(recId);
        rec.setCompositeVersion("newer-composite");

        queued.get(0).run();
        assertEquals("rule", rec.getSource());
        assertEquals("pending", rec.getModelStatus());
    }

    @Test
    void refreshRejectsStaleVersionWith409() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        h.service.home("7701", "1");
        GuideApiException ex = assertThrows(GuideApiException.class,
                () -> h.service.refresh("7701", "1", new GuideModels.RefreshRequest("1", "old-version", "s0")));
        assertEquals(409, ex.getCode());
    }

    @Test
    void feedbackIsIdempotentAndValidated() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        String recId = home.focus().recId();

        GuideModels.FeedbackResponse first = h.service.feedback("7701", recId,
                new GuideModels.FeedbackRequest("s0", "open", "s0"));
        assertEquals("open", first.event());
        verify(h.fbMapper, times(1)).insert(any(GuideRecommendationFeedback.class));

        h.service.feedback("7701", recId, new GuideModels.FeedbackRequest("s0", "open", "s0"));
        verify(h.fbMapper, times(1)).insert(any(GuideRecommendationFeedback.class));
        verify(h.fbMapper, never()).updateById(any(GuideRecommendationFeedback.class));

        GuideApiException badEvent = assertThrows(GuideApiException.class,
                () -> h.service.feedback("7701", recId, new GuideModels.FeedbackRequest("s0", "click", null)));
        assertEquals(400, badEvent.getCode());

        GuideApiException other = assertThrows(GuideApiException.class,
                () -> h.service.feedback("7702", recId, new GuideModels.FeedbackRequest("s0", "open", "s0")));
        assertEquals(403, other.getCode());

        GuideApiException missing = assertThrows(GuideApiException.class,
                () -> h.service.feedback("7701", "rec-missing", new GuideModels.FeedbackRequest("s0", "open", "s0")));
        assertEquals(404, missing.getCode());
    }

    @Test
    void skipSwitchesToSecondWeakCandidateWithin24Hours() {
        Harness h = new Harness(Runnable::run);
        GuideModels.StudySnapshot study = new GuideModels.StudySnapshot("1", "g1", "e1",
                List.of(new GuideModels.StudyNode("102", "甲", 30, 3, true),
                        new GuideModels.StudyNode("103", "乙", 40, 3, true)),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        GuideModels.AssessmentSnapshot assessment = new GuideModels.AssessmentSnapshot("1", "v1", List.of(),
                List.of(), List.of(), "test", "ok", null, null);
        h.studyRef.set(study);
        h.assessmentRef.set(assessment);
        GuideModels.HomeResponse first = h.service.home("7701", "1");
        assertEquals("102", first.focus().kpId());
        String recId = first.focus().recId();
        h.service.feedback("7701", recId, new GuideModels.FeedbackRequest("s0", "skip", null));

        GuideModels.HomeResponse second = h.service.home("7701", "1");
        assertEquals("103", second.focus().kpId());
        assertTrue(!first.version().key().equals(second.version().key()));
    }

    @Test
    void openFeedbackDoesNotInvalidateRecommendationVersion() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        String recId = home.focus().recId();
        String versionKey = home.version().key();

        GuideModels.FeedbackResponse feedback = h.service.feedback("7701", recId,
                new GuideModels.FeedbackRequest("s0", "open", "s0"));
        assertEquals(versionKey, feedback.version());

        GuideModels.HomeResponse again = h.service.home("7701", "1");
        assertEquals(versionKey, again.version().key());
        assertEquals(recId, again.focus().recId());
        assertEquals(1, h.recs.size());

        GuideModels.RefreshResponse refresh = h.service.refresh("7701", "1",
                new GuideModels.RefreshRequest("1", versionKey, "s0"));
        assertEquals(recId, refresh.recId());
    }

    @Test
    void nonOpenFeedbackStillChangesFeedbackVersion() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        String recId = home.focus().recId();
        String versionKey = home.version().key();

        GuideModels.FeedbackResponse feedback = h.service.feedback("7701", recId,
                new GuideModels.FeedbackRequest("s0", "helpful", "s0"));
        assertTrue(!versionKey.equals(feedback.version()));
        var opened = h.service.feedback("7701", recId, new GuideModels.FeedbackRequest("s0", "open", "s0"));
        assertEquals(feedback.version(), opened.version(), "打开推荐不应清空评价");

        GuideModels.HomeResponse again = h.service.home("7701", "1");
        assertTrue(!versionKey.equals(again.version().key()));
    }

    @Test
    void gradesFiltersByTaskAndReturns404WhenUnpublished() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.GradeResponse all = h.service.grades("7701", "1", null);
        assertEquals(2, all.results().size());
        GuideModels.GradeResponse one = h.service.grades("7701", "1", "502");
        assertEquals(1, one.results().size());
        assertEquals("502", one.results().get(0).taskNo());
        GuideApiException ex = assertThrows(GuideApiException.class,
                () -> h.service.grades("7701", "1", "503"));
        assertEquals(404, ex.getCode());
        GuideApiException forbidden = assertThrows(GuideApiException.class,
                () -> h.service.getRecommendation("7702", "rec-x"));
        assertEquals(404, forbidden.getCode());
    }

    @Test
    void skipOnlyWeakPointContinuesWithConsolidationInsteadOfAnEmptyCamp() {
        Harness h = new Harness(Runnable::run);
        h.studyRef.set(new GuideModels.StudySnapshot("1", "g1", "e1",
                List.of(new GuideModels.StudyNode("102", "切片", 35, 3, true),
                        new GuideModels.StudyNode("104", "遍历", 73, 2, true)),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));
        h.assessmentRef.set(new GuideModels.AssessmentSnapshot("1", "v1", List.of(),
                List.of(), List.of(), "test", "ok", null, null));
        var first = h.service.home("7701", "1").focus();
        assertEquals("102", first.kpId());
        h.service.feedback("7701", first.recId(), new GuideModels.FeedbackRequest("s0", "skip", null));
        assertEquals("104", h.service.home("7701", "1").focus().kpId());
    }
}
