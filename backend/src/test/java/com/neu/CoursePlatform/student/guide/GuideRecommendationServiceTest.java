package com.neu.CoursePlatform.student.guide;

import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.agentic.AgenticClient;
import com.neu.CoursePlatform.entity.Course;
import com.neu.CoursePlatform.entity.KnowledgeMasteryHistory;
import com.neu.CoursePlatform.entity.LearningAnswerEvidence;
import com.neu.CoursePlatform.mapper.KnowledgeMasteryHistoryMapper;
import com.neu.CoursePlatform.mapper.LearningAnswerEvidenceMapper;
import com.neu.CoursePlatform.service.CourseService;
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
import org.mockito.InOrder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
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
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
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
        final LearningAnswerEvidenceMapper answerMapper = mock(LearningAnswerEvidenceMapper.class);
        final CourseService courseService = mock(CourseService.class);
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
            when(courseService.getById(anyString())).thenReturn(new Course());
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
            when(recMapper.claimFailedRetry(any(GuideRecommendation.class), anyString())).thenAnswer(inv -> {
                GuideRecommendation r = inv.getArgument(0);
                String composite = inv.getArgument(1);
                GuideRecommendation stored = recs.get(r.getRecId());
                if (stored == null || "replaced".equals(stored.getStatus())
                        || !composite.equals(stored.getCompositeVersion())
                        || !"failed".equals(stored.getModelStatus())) {
                    return 0;
                }
                stored.setSource("rule");
                stored.setStatus("pending");
                stored.setModelStatus("pending");
                stored.setFailureCategory(null);
                stored.setKpId(r.getKpId());
                stored.setReason(r.getReason());
                stored.setCheckText(r.getCheckText());
                stored.setPriority(r.getPriority());
                stored.setEvidenceIdsJson(r.getEvidenceIdsJson());
                stored.setStepsJson(r.getStepsJson());
                stored.setAlternativeJson(r.getAlternativeJson());
                stored.setUpdatedAt(r.getUpdatedAt());
                return 1;
            });
            when(recMapper.updateOutcomeIfCurrent(any(GuideRecommendation.class), anyString())).thenAnswer(inv -> {
                GuideRecommendation r = inv.getArgument(0);
                String composite = inv.getArgument(1);
                GuideRecommendation stored = recs.get(r.getRecId());
                if (stored == null || "replaced".equals(stored.getStatus())
                        || !composite.equals(stored.getCompositeVersion())) {
                    return 0;
                }
                recs.put(r.getRecId(), r);
                return 1;
            });
            when(recMapper.deleteById(anyString())).thenAnswer(inv -> recs.remove(inv.getArgument(0)) != null ? 1 : 0);
            when(recMapper.selectById(any())).thenAnswer(inv -> recs.get(inv.getArgument(0)));
            when(recMapper.markReplaced(anyString(), anyString(), anyString(), any())).thenAnswer(inv -> {
                String studentNo = inv.getArgument(0);
                String courseCode = inv.getArgument(1);
                String newRecId = inv.getArgument(2);
                int count = 0;
                for (GuideRecommendation r : recs.values()) {
                    if (studentNo.equals(r.getStudentNo()) && courseCode.equals(r.getCourseCode())
                            && !newRecId.equals(r.getRecId()) && !"replaced".equals(r.getStatus())) {
                        r.setStatus("replaced");
                        r.setReplacedBy(newRecId);
                        r.setUpdatedAt(inv.getArgument(3));
                        count++;
                    }
                }
                return count;
            });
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
            when(fbMapper.updateEventIfAllowed(anyString(), anyString(), any(), anyString(), any())).thenAnswer(inv -> {
                String recId = inv.getArgument(0);
                String actionId = inv.getArgument(1);
                String stepId = inv.getArgument(2);
                String event = inv.getArgument(3);
                LocalDateTime updatedAt = inv.getArgument(4);
                GuideRecommendationFeedback row = null;
                for (GuideRecommendationFeedback fb : feedbacks) {
                    if (recId.equals(fb.getRecId()) && actionId.equals(fb.getActionId())) {
                        row = fb;
                        break;
                    }
                }
                if (row == null) return 0;
                if (row.getEvent() != null && !"open".equalsIgnoreCase(row.getEvent()) && "open".equals(event)) {
                    return 0;
                }
                row.setEvent(event);
                row.setStepId(stepId);
                row.setUpdatedAt(updatedAt);
                return 1;
            });

            when(fbMapper.selectList(any())).thenAnswer(inv -> new ArrayList<>(feedbacks));
            when(fbMapper.selectOne(any())).thenAnswer(inv -> feedbacks.isEmpty() ? null : feedbacks.get(0));
            when(histMapper.selectList(any())).thenReturn(List.of());
            when(answerMapper.selectList(any())).thenReturn(List.of());
            when(modelClient.analyze(anyList(), anyMap())).thenReturn(GuideModels.ModelOutcome.failure("unavailable"));
            GuideProperties props = new GuideProperties();
            this.service = new GuideRecommendationService(reader, gateway, new GuideEvidenceAssembler(),
                    new GuideCandidateRanker(), new GuideActionResolver(), modelClient, agentic, recMapper, fbMapper,
                    histMapper, answerMapper, new ObjectMapper(), executor, props, courseService);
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
        when(h.reader.read("7701", "1")).thenReturn(new GuideStudyReader.ReadResult(h.studyRef.get(), false, "知识图谱加载失败"));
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
        assertTrue(payload.contains("列表切片"), "发给模型的输入包含知识点名称");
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
    void sanitizedInputContainsNamesPrereqDirectionAndActionTitles() {
        Harness h = new Harness(Runnable::run);
        h.setRealModel();
        AtomicReference<Map<String, Object>> captured = new AtomicReference<>();
        when(h.modelClient.analyze(anyList(), anyMap())).thenAnswer(inv -> {
            captured.set(inv.getArgument(1));
            return GuideModels.ModelOutcome.failure("unavailable");
        });
        h.setInput(GuideTestFixtures.baseInput());
        h.service.home("7701", "1");

        Map<String, Object> input = captured.get();
        assertNotNull(input);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> candidates = (List<Map<String, Object>>) input.get("candidates");
        assertTrue(candidates.stream().anyMatch(c -> "102".equals(c.get("kpId")) && "列表切片".equals(c.get("name"))));
        @SuppressWarnings("unchecked")
        Map<String, List<String>> prereqs = (Map<String, List<String>>) input.get("prerequisites");
        assertEquals(List.of("101"), prereqs.get("102"));
        assertEquals(List.of("102"), prereqs.get("103"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> actions = (List<Map<String, Object>>) input.get("actions");
        assertTrue(actions.stream().anyMatch(a -> "切片右边界".equals(a.get("title"))
                && "s0".equals(a.get("stepId")) && "resource".equals(a.get("type"))));
        assertTrue(actions.stream().anyMatch(a -> "alt".equals(a.get("stepId"))
                && a.get("title") != null && !String.valueOf(a.get("title")).isBlank()));
        @SuppressWarnings("unchecked")
        List<String> targetIds = (List<String>) input.get("targetCandidateIds");
        assertTrue(targetIds.contains("102"));
        assertTrue(!String.valueOf(input).contains("7701"));
    }

    @Test
    void skippedCandidateIsNotSentToModel() {
        Harness h = new Harness(Runnable::run);
        h.setRealModel();
        List<Map<String, Object>> inputs = new ArrayList<>();
        when(h.modelClient.analyze(anyList(), anyMap())).thenAnswer(inv -> {
            inputs.add(inv.getArgument(1));
            return GuideModels.ModelOutcome.failure("unavailable");
        });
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
        assertNotNull(first.focus().alternative());
        assertEquals("drill", first.focus().alternative().type());
        assertEquals("103", first.focus().alternative().kpId());
        assertEquals(1, inputs.size());
        List<String> firstKpIds = candidateKpIds(inputs.get(0));
        assertTrue(firstKpIds.contains("102"));
        assertTrue(firstKpIds.contains("103"));

        String recId = first.focus().recId();
        h.service.feedback("7701", recId, new GuideModels.FeedbackRequest("s0", "skip", null));

        GuideModels.HomeResponse second = h.service.home("7701", "1");
        assertEquals("103", second.focus().kpId());
        assertEquals(2, inputs.size());
        assertEquals(List.of("103"), candidateKpIds(inputs.get(1)));
    }

    @Test
    void newVersionMarksOldRecommendationReplaced() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse first = h.service.home("7701", "1");
        String recId1 = first.focus().recId();

        h.setInput(GuideTestFixtures.scenarioInput(1));
        GuideModels.HomeResponse second = h.service.home("7701", "1");
        String recId2 = second.focus().recId();
        assertTrue(!recId1.equals(recId2));

        GuideRecommendation old = h.recs.get(recId1);
        assertEquals("replaced", old.getStatus());
        assertEquals(recId2, old.getReplacedBy());
        assertEquals("replaced", h.service.getRecommendation("7701", recId1).status());
        assertTrue(!"replaced".equals(h.recs.get(recId2).getStatus()));
    }

    @Test
    void newRecordInsertedBeforeOldMarkedReplaced() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        h.service.home("7701", "1");
        clearInvocations(h.recMapper);

        h.setInput(GuideTestFixtures.scenarioInput(1));
        h.service.home("7701", "1");
        InOrder order = inOrder(h.recMapper);
        order.verify(h.recMapper).insert(any(GuideRecommendation.class));
        order.verify(h.recMapper).markReplaced(anyString(), anyString(), anyString(), any());
    }

    @Test
    void insertFailureKeepsOldRecommendationActive() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse first = h.service.home("7701", "1");
        String recId1 = first.focus().recId();
        clearInvocations(h.recMapper);

        h.setInput(GuideTestFixtures.scenarioInput(1));
        when(h.recMapper.insert(any(GuideRecommendation.class))).thenThrow(new RuntimeException("insert failed"));
        assertThrows(RuntimeException.class, () -> h.service.home("7701", "1"));

        GuideRecommendation old = h.recs.get(recId1);
        assertEquals("ready", old.getStatus());
        assertNull(old.getReplacedBy());
        verify(h.recMapper, never()).markReplaced(anyString(), anyString(), anyString(), any());
        assertEquals("ready", h.service.getRecommendation("7701", recId1).status());
    }

    @Test
    void markReplacedFailureRollsBackInsertedRecommendation() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse first = h.service.home("7701", "1");
        String recId1 = first.focus().recId();

        h.setInput(GuideTestFixtures.scenarioInput(1));
        when(h.recMapper.markReplaced(anyString(), anyString(), anyString(), any()))
                .thenThrow(new RuntimeException("mark failed"));
        assertThrows(RuntimeException.class, () -> h.service.home("7701", "1"));

        assertEquals(1, h.recs.size());
        assertEquals("ready", h.recs.get(recId1).getStatus());
        assertNull(h.recs.get(recId1).getReplacedBy());
    }

    @Test
    void concurrentReplacementBeforeWritebackCannotReviveOldRecord() {
        List<Runnable> queued = new ArrayList<>();
        Harness h = new Harness(queued::add);
        h.setRealModel();
        when(h.modelClient.analyze(anyList(), anyMap())).thenAnswer(inv -> {
            List<GuideModels.FocusRecommendation> fs = inv.getArgument(0);
            GuideModels.FocusRecommendation b = fs.get(0);
            return new GuideModels.ModelOutcome(true, new GuideModels.FocusRecommendation(b.recId(), b.kpId(),
                    b.kpName(), "llm", b.priority(), b.reason(), b.evidenceIds(), b.steps(), b.alternative(),
                    b.check(), "succeeded", "结果", null), "结果", null);
        });
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        String recId = home.focus().recId();
        GuideRecommendation activeSnapshot = new GuideRecommendation();
        org.springframework.beans.BeanUtils.copyProperties(h.recs.get(recId), activeSnapshot);
        // 模拟 applyModelOutcome 查出记录之后、写回之前，记录已被并发 markReplaced 的真实库状态
        GuideRecommendation stored = h.recs.get(recId);
        stored.setStatus("replaced");
        stored.setReplacedBy("rec-newer");
        when(h.recMapper.selectById(recId)).thenReturn(activeSnapshot);

        queued.get(0).run();

        assertEquals("replaced", stored.getStatus());
        assertEquals("rec-newer", stored.getReplacedBy());
        assertEquals("rule", stored.getSource());
        assertEquals("pending", stored.getModelStatus());
        verify(h.recMapper, times(1)).updateOutcomeIfCurrent(any(GuideRecommendation.class), anyString());
    }

    @Test
    void replacedRecordIgnoresAsyncOutcome() {
        List<Runnable> queued = new ArrayList<>();
        Harness h = new Harness(queued::add);
        h.setRealModel();
        when(h.modelClient.analyze(anyList(), anyMap())).thenAnswer(inv -> {
            List<GuideModels.FocusRecommendation> fs = inv.getArgument(0);
            GuideModels.FocusRecommendation b = fs.get(0);
            return new GuideModels.ModelOutcome(true, new GuideModels.FocusRecommendation(b.recId(), b.kpId(),
                    b.kpName(), "llm", b.priority(), b.reason(), b.evidenceIds(), b.steps(), b.alternative(),
                    b.check(), "succeeded", "结果", null), "结果", null);
        });
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        String recId = home.focus().recId();
        assertEquals(1, queued.size());
        GuideRecommendation rec = h.recs.get(recId);
        rec.setStatus("replaced");

        queued.get(0).run();
        assertEquals("rule", rec.getSource());
        assertEquals("pending", rec.getModelStatus());
    }

    @Test
    void taskCountsUseDeadlineAndDoneRules() {
        Harness h = new Harness(Runnable::run);
        List<GuideModels.StudyTask> tasks = List.of(
                new GuideModels.StudyTask("T1", List.of(), "pending", true, "2026-12-17T12:00:00+08:00",
                        "quiz", "逾期", "published"),
                new GuideModels.StudyTask("T2", List.of(), "pending", true, "2026-12-19T20:00:00+08:00",
                        "quiz", "未到期", "published"),
                new GuideModels.StudyTask("T3", List.of(), "returned", true, "2026-12-19T20:00:00+08:00",
                        "quiz", "退回", "published"),
                new GuideModels.StudyTask("T4", List.of(), "submitted", false, "2026-12-17T12:00:00+08:00",
                        "quiz", "待批", "published"),
                new GuideModels.StudyTask("T5", List.of(), "graded", false, null, "quiz", "已评", "published"),
                new GuideModels.StudyTask("T6", List.of(), "completed", false, null, "quiz", "已完成", "published"),
                new GuideModels.StudyTask("T7", List.of(), "pending", true, null, "quiz", "无截止", "published"));
        h.studyRef.set(new GuideModels.StudySnapshot("1", "g1", "e1", List.of(), List.of(), List.of(),
                List.of(), tasks, List.of(), List.of()));
        h.assessmentRef.set(new GuideModels.AssessmentSnapshot("1", "v1", List.of(), List.of(), List.of(),
                "test", "ok", null, null));

        GuideModels.TaskCounts counts = h.service.home("7701", "1").taskCounts();
        assertEquals(7, counts.total());
        assertEquals(3, counts.done());
        assertEquals(1, counts.awaitingReview());
        assertEquals(1, counts.returned());
        assertEquals(1, counts.overdue());
        assertEquals(2, counts.pending());
    }

    @Test
    void progressUsesEvidenceStateAndCourseConfigured() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.ProgressSummary progress = h.service.home("7701", "1").progress();
        assertEquals(1, progress.mastered());
        assertEquals(3, progress.total());
        assertEquals(2, progress.evidenced());
        assertEquals(Boolean.TRUE, progress.courseConfigured());
        assertEquals(1, progress.statusCounts().get("weak"));
        assertEquals(1, progress.statusCounts().get("mastered"));
        assertEquals(0, progress.statusCounts().get("learning"));
        assertEquals(1, progress.statusCounts().get("unknown"));

        Harness empty = new Harness(Runnable::run);
        empty.studyRef.set(new GuideModels.StudySnapshot("1", "g1", "e1", List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of()));
        empty.assessmentRef.set(new GuideModels.AssessmentSnapshot("1", "v1", List.of(), List.of(), List.of(),
                "test", "ok", null, null));
        GuideModels.ProgressSummary emptyProgress = empty.service.home("7701", "1").progress();
        assertNotNull(emptyProgress);
        assertEquals(0, emptyProgress.total());
        assertEquals(0, emptyProgress.mastered());
        assertEquals(0, emptyProgress.evidenced());
        assertEquals(Boolean.FALSE, emptyProgress.courseConfigured());
        assertTrue(emptyProgress.statusCounts().values().stream().allMatch(v -> v == 0));

        Harness single = new Harness(Runnable::run);
        single.studyRef.set(new GuideModels.StudySnapshot("1", "g1", "e1",
                List.of(new GuideModels.StudyNode("102", "列表切片", null, 3, true)),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));
        single.assessmentRef.set(new GuideModels.AssessmentSnapshot("1", "v1", List.of(), List.of(),
                List.of(new GuideModels.KpScoreRecord("102", "列表切片", 90.0, 3, 0,
                        "2026-12-17T16:00:00+08:00", "test")),
                "test", "ok", null, null));
        GuideModels.ProgressSummary singleProgress = single.service.home("7701", "1").progress();
        assertEquals(1, singleProgress.statusCounts().get("learning"));
        assertEquals(0, singleProgress.mastered());
        assertEquals(1, singleProgress.evidenced());
        assertEquals(Boolean.TRUE, singleProgress.courseConfigured());
    }

    @Test
    void trendExcludesUnpublishedResults() {
        Harness h = new Harness(Runnable::run);
        h.studyRef.set(new GuideModels.StudySnapshot("1", "g1", "e1", List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of()));
        List<GuideModels.GradeRecord> results = List.of(
                new GuideModels.GradeRecord("81", "501", "索引练习", 1, 1, "graded", true, 16, 20, 80.0,
                        "2026-12-15T16:00:00+08:00", null, List.of(), "test"),
                new GuideModels.GradeRecord("82", "502", "切片测验", 1, 1, "graded", false, 8, 20, 40.0,
                        "2026-12-16T16:00:00+08:00", null, List.of(), "test"),
                new GuideModels.GradeRecord("83", "503", "切片变式", 1, 1, "graded", true, 14, 20, 70.0,
                        "2026-12-17T16:00:00+08:00", null, List.of(), "test"));
        h.assessmentRef.set(new GuideModels.AssessmentSnapshot("1", "v1", results, List.of(), List.of(),
                "test", "ok", null, null));

        GuideModels.HomeResponse home = h.service.home("7701", "1");
        assertEquals(List.of("501", "503"), home.trend().stream().map(GuideModels.TrendPoint::taskNo).toList());
    }

    @Test
    void recentChangePrefersDrillThenEvidenceHistoryThenLatestHistory() {
        GuideModels.StudySnapshot base = GuideTestFixtures.study(GuideTestFixtures.baseInput());
        GuideModels.AssessmentSnapshot assessment = GuideTestFixtures.assessment(GuideTestFixtures.baseInput());

        Harness a = new Harness(Runnable::run);
        a.studyRef.set(withDrills(base, List.of(new GuideModels.StudyDrill("D9", "102", "R7", "N4", 2, 3,
                "2026-12-18T12:06:00+08:00", 55, 58))));
        a.assessmentRef.set(assessment);
        GuideModels.RecentChange drillChange = a.service.home("7701", "1").recentChange();
        assertEquals("D9", drillChange.attemptId());
        assertEquals(2, drillChange.correctCount());
        assertEquals(3, drillChange.total());
        assertEquals(55, drillChange.masteryBefore());
        assertEquals(58, drillChange.masteryAfter());
        assertEquals("drill", drillChange.source());
        assertEquals("列表切片", drillChange.kpName());
        verify(a.answerMapper, never()).selectList(any());

        Harness b = new Harness(Runnable::run);
        b.studyRef.set(withDrills(base, List.of(new GuideModels.StudyDrill("D5", "102", "R7", "N4", 2, 3,
                "2026-12-18T12:06:00+08:00", null, null))));
        b.assessmentRef.set(assessment);
        LearningAnswerEvidence evidence = new LearningAnswerEvidence();
        evidence.setEvidenceId("ev-1");
        evidence.setStudentNo("7701");
        evidence.setCourseCode("1");
        evidence.setKnowledgePointId("102");
        evidence.setSourceId("D5");
        when(b.answerMapper.selectList(any())).thenReturn(List.of(evidence));
        KnowledgeMasteryHistory history = new KnowledgeMasteryHistory();
        history.setEvidenceId("ev-1");
        history.setStudentNo("7701");
        history.setCourseCode("1");
        history.setKnowledgePointId("102");
        history.setBeforeScore(55);
        history.setAfterScore(58);
        history.setCreatedAt(LocalDateTime.of(2026, 12, 18, 12, 5));
        when(b.histMapper.selectList(any())).thenReturn(List.of(history));
        GuideModels.RecentChange evidenceChange = b.service.home("7701", "1").recentChange();
        assertEquals("D5", evidenceChange.attemptId());
        assertEquals(2, evidenceChange.correctCount());
        assertEquals(3, evidenceChange.total());
        assertEquals(55, evidenceChange.masteryBefore());
        assertEquals(58, evidenceChange.masteryAfter());
        assertEquals("history", evidenceChange.source());
        assertEquals("列表切片", evidenceChange.kpName());

        Harness c = new Harness(Runnable::run);
        c.studyRef.set(withDrills(base, List.of()));
        c.assessmentRef.set(assessment);
        when(c.histMapper.selectList(any())).thenReturn(List.of(history));
        GuideModels.RecentChange historyChange = c.service.home("7701", "1").recentChange();
        assertNotNull(historyChange);
        assertEquals("history", historyChange.source());
        assertEquals(55, historyChange.masteryBefore());
        assertEquals(58, historyChange.masteryAfter());
        assertEquals("ev-1", historyChange.attemptId());
        assertEquals("102", historyChange.kpId());
    }

    @Test
    void feedbackAltRejectedWhenAlternativeJsonIsNull() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        String recId = home.focus().recId();
        assertNotNull(h.recs.get(recId).getAlternativeJson());
        assertTrue(!h.recs.get(recId).getAlternativeJson().isBlank());

        GuideModels.FeedbackResponse response = h.service.feedback("7701", recId,
                new GuideModels.FeedbackRequest("alt", "open", null));
        assertEquals("alt", response.actionId());

        h.recs.get(recId).setAlternativeJson("null");
        GuideApiException ex = assertThrows(GuideApiException.class,
                () -> h.service.feedback("7701", recId, new GuideModels.FeedbackRequest("alt", "open", null)));
        assertEquals(400, ex.getCode());
    }

    @Test
    void executorRejectionFallsBackWithoutFailingHome() {
        Harness h = new Harness(r -> {
            throw new RejectedExecutionException("pool full");
        });
        h.setRealModel();
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        assertNotNull(home.focus());
        GuideRecommendation rec = h.recs.get(home.focus().recId());
        assertEquals("fallback", rec.getSource());
        assertEquals("failed", rec.getModelStatus());
        assertEquals("rejected", rec.getFailureCategory());
    }

    private static GuideModels.StudySnapshot withDrills(GuideModels.StudySnapshot base,
                                                        List<GuideModels.StudyDrill> drills) {
        return new GuideModels.StudySnapshot(base.courseCode(), base.graphVersion(), base.evidenceVersion(),
                base.nodes(), base.edges(), base.abilities(), base.resources(), base.tasks(), base.behavior(),
                drills);
    }

    @SuppressWarnings("unchecked")
    private static List<String> candidateKpIds(Map<String, Object> input) {
        List<Map<String, Object>> candidates = (List<Map<String, Object>>) input.get("candidates");
        List<String> out = new ArrayList<>();
        for (Map<String, Object> c : candidates) {
            out.add(String.valueOf(c.get("kpId")));
        }
        return out;
    }

    @Test
    void openFeedbackDoesNotOverwriteExistingSkipEvent() {
        Harness h = new Harness(Runnable::run);
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        String recId = home.focus().recId();
        h.service.feedback("7701", recId, new GuideModels.FeedbackRequest("s0", "skip", "s0"));
        GuideModels.FeedbackResponse again = h.service.feedback("7701", recId,
                new GuideModels.FeedbackRequest("s0", "open", "s0"));
        assertEquals("skip", again.event());
        assertEquals("skip", h.feedbacks.get(0).getEvent());
    }

    @Test
    void retryClaimMissDoesNotEnqueueModelAgain() {
        Harness h = new Harness(Runnable::run);
        h.setRealModel();
        when(h.modelClient.analyze(anyList(), anyMap())).thenReturn(GuideModels.ModelOutcome.failure("invalid_json"));
        h.setInput(GuideTestFixtures.baseInput());
        GuideModels.HomeResponse home = h.service.home("7701", "1");
        // 模拟并发重试已被其他请求认领 / 记录已替换：条件 UPDATE 返回 0，不得重复入队
        when(h.recMapper.claimFailedRetry(any(GuideRecommendation.class), anyString())).thenReturn(0);
        GuideModels.RefreshResponse response = h.service.refresh("7701", "1",
                new GuideModels.RefreshRequest("1", home.version().key(), "s0"));
        assertEquals("ready", response.status());
        verify(h.modelClient, times(1)).analyze(anyList(), anyMap());
    }

}
