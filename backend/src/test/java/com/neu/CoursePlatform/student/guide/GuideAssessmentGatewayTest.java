package com.neu.CoursePlatform.student.guide;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.entity.KnowledgePoint;
import com.neu.CoursePlatform.entity.LearningAnswerEvidence;
import com.neu.CoursePlatform.entity.LearningTask;
import com.neu.CoursePlatform.entity.TaskSubmission;
import com.neu.CoursePlatform.mapper.LearningAnswerEvidenceMapper;
import com.neu.CoursePlatform.service.KnowledgePointService;
import com.neu.CoursePlatform.service.LearningTaskService;
import com.neu.CoursePlatform.service.TaskSubmissionService;
import com.neu.CoursePlatform.student.guide.config.GuideProperties;
import com.neu.CoursePlatform.student.guide.service.CompositeAssessmentGateway;
import com.neu.CoursePlatform.student.guide.service.HttpAssessmentGateway;
import com.neu.CoursePlatform.student.guide.service.LocalAssessmentGateway;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GuideAssessmentGatewayTest {

    private final OffsetDateTime at = OffsetDateTime.parse("2026-12-18T12:00:00+08:00");

    private static TaskSubmission sub(String id, String taskNo, int attempt, String status, Integer score, LocalDateTime time) {
        TaskSubmission s = new TaskSubmission();
        s.setSubmissionId(id);
        s.setTaskNo(taskNo);
        s.setStudentNo("7701");
        s.setAttemptNumber(attempt);
        s.setStatus(status);
        s.setScore(score);
        s.setSubmitTime(time);
        return s;
    }

    private static LearningTask task(String no, String kpJson, int score) {
        LearningTask t = new LearningTask();
        t.setTaskNo(no);
        t.setCourseCode("1");
        t.setTaskName("任务" + no);
        t.setKnowledgePoints(kpJson);
        t.setScore(score);
        t.setStatus("published");
        return t;
    }

    private static KnowledgePoint kp(String id, String name) {
        KnowledgePoint k = new KnowledgePoint();
        k.setKnowledgePointId(id);
        k.setName(name);
        return k;
    }

    private static GuideProperties httpProps() {
        GuideProperties props = new GuideProperties();
        props.setAssessmentBaseUrl("http://external.example/");
        props.setAssessmentToken("secret-token");
        props.setResultsPath("/api/v1/students/{studentNo}/results");
        props.setKnowledgeScoresPath("/api/v1/students/{studentNo}/knowledge-scores");
        return props;
    }

    private static HttpAssessmentGateway httpGateway(GuideProperties props, RestTemplate rt) {
        LearningTaskService taskSvc = mock(LearningTaskService.class);
        when(taskSvc.getById(any())).thenReturn(null);
        return new HttpAssessmentGateway(props, new ObjectMapper(), taskSvc) {
            @Override
            protected RestTemplate buildRestTemplate() {
                return rt;
            }
        };
    }

    private static void expectGetJson(MockRestServiceServer server, String url, String body) {
        server.expect(method(org.springframework.http.HttpMethod.GET))
                .andExpect(requestTo(url))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }

    @Test
    void localGatewayPicksLatestEffectiveSubmissionAndDoesNotCopyMultiKpScores() {
        TaskSubmissionService subSvc = mock(TaskSubmissionService.class);
        LearningTaskService taskSvc = mock(LearningTaskService.class);
        KnowledgePointService kpSvc = mock(KnowledgePointService.class);
        LearningAnswerEvidenceMapper evMapper = mock(LearningAnswerEvidenceMapper.class);

        List<TaskSubmission> subs = List.of(
                sub("1", "502", 1, "graded", 8, LocalDateTime.of(2026, 12, 17, 10, 0)),
                sub("2", "502", 2, "graded", 6, LocalDateTime.of(2026, 12, 17, 11, 0)),
                sub("3", "502", 3, "superseded", 20, LocalDateTime.of(2026, 12, 17, 12, 0)),
                sub("4", "503", 1, "submitted", null, LocalDateTime.of(2026, 12, 18, 9, 0)),
                sub("5", "504", 1, "graded", 10, LocalDateTime.of(2026, 12, 16, 9, 0)),
                sub("6", "506", 1, "graded", 5, LocalDateTime.of(2026, 12, 16, 10, 0)));
        when(subSvc.listByStudentNoAndCourse("7701", "1")).thenReturn(subs);
        when(taskSvc.listByCourseCode("1")).thenReturn(List.of(
                task("502", "[\"102\"]", 20),
                task("503", "[\"102\"]", 20),
                task("504", "[\"101\",\"103\"]", 20),
                task("506", "[\"102\"]", 0)));
        when(kpSvc.listByCourseCode(eq("1"), isNull())).thenReturn(List.of(kp("102", "列表切片")));
        when(evMapper.selectList(any(Wrapper.class))).thenReturn(List.of());

        GuideModels.AssessmentSnapshot snap = new LocalAssessmentGateway(subSvc, taskSvc, kpSvc, evMapper)
                .fetch("7701", "1", at);
        assertEquals("legacy", snap.source());
        assertTrue(snap.pending().stream().anyMatch(p -> "503".equals(p.taskNo()) && "submitted".equals(p.status())));

        GuideModels.GradeRecord r502 = snap.results().stream().filter(r -> "502".equals(r.taskNo())).findFirst().orElseThrow();
        assertEquals("2", r502.submissionId());
        assertEquals(6, r502.score());
        assertEquals(30.0, r502.scorePct(), 0.0001);
        assertTrue(r502.gradedAt().endsWith("+08:00"));

        GuideModels.GradeRecord r506 = snap.results().stream().filter(r -> "506".equals(r.taskNo())).findFirst().orElseThrow();
        assertNull(r506.scorePct(), "maxScore<=0 不计算百分比");

        GuideModels.KpScoreRecord kp102 = snap.kpScores().stream().filter(k -> "102".equals(k.kpId())).findFirst().orElseThrow();
        assertEquals(30.0, kp102.scorePct(), 0.0001);
        assertEquals("single_kp_task_approx", kp102.basis());
        assertFalse(snap.kpScores().stream().anyMatch(k -> "101".equals(k.kpId())), "多知识点任务不得复制总分");
    }

    @Test
    void localGatewayUsesAnswerEvidenceWhenAvailable() {
        TaskSubmissionService subSvc = mock(TaskSubmissionService.class);
        LearningTaskService taskSvc = mock(LearningTaskService.class);
        KnowledgePointService kpSvc = mock(KnowledgePointService.class);
        LearningAnswerEvidenceMapper evMapper = mock(LearningAnswerEvidenceMapper.class);
        when(subSvc.listByStudentNoAndCourse("7701", "1")).thenReturn(List.of());
        when(taskSvc.listByCourseCode("1")).thenReturn(List.of());
        when(kpSvc.listByCourseCode(eq("1"), isNull())).thenReturn(List.of(kp("102", "列表切片")));
        LearningAnswerEvidence e1 = new LearningAnswerEvidence();
        e1.setKnowledgePointId("102");
        e1.setCorrect(true);
        e1.setAnsweredAt(LocalDateTime.of(2026, 12, 17, 10, 0));
        LearningAnswerEvidence e2 = new LearningAnswerEvidence();
        e2.setKnowledgePointId("102");
        e2.setCorrect(false);
        e2.setAnsweredAt(LocalDateTime.of(2026, 12, 17, 11, 0));
        when(evMapper.selectList(any(Wrapper.class))).thenReturn(List.of(e1, e2));

        GuideModels.AssessmentSnapshot snap = new LocalAssessmentGateway(subSvc, taskSvc, kpSvc, evMapper)
                .fetch("7701", "1", at);
        GuideModels.KpScoreRecord kp102 = snap.kpScores().get(0);
        assertEquals(50.0, kp102.scorePct(), 0.0001);
        assertEquals(2, kp102.sampleCount());
        assertEquals(1, kp102.wrongCount());
        assertEquals("answer_evidence", kp102.basis());
    }

    @Test
    void compositeUsesExternalThenStaleCacheThenLocalFallback() {
        LocalAssessmentGateway local = mock(LocalAssessmentGateway.class);
        HttpAssessmentGateway http = mock(HttpAssessmentGateway.class);
        GuideProperties props = new GuideProperties();
        props.setAssessmentMode("auto");
        props.setAssessmentBaseUrl("http://external.example");

        GuideModels.AssessmentSnapshot fresh = new GuideModels.AssessmentSnapshot("1", "v9", List.of(), List.of(),
                List.of(), "external", "ok", "2026-12-18T12:00:00+08:00", null);
        when(http.fetch("7701", "1", at)).thenReturn(fresh);
        GuideModels.AssessmentSnapshot localSnap = new GuideModels.AssessmentSnapshot("2", "legacy-1", List.of(),
                List.of(), List.of(), "legacy", "ok", "2026-12-18T12:00:00+08:00", null);
        when(local.fetch("7702", "2", at)).thenReturn(localSnap);

        CompositeAssessmentGateway composite = new CompositeAssessmentGateway(local, http, props);
        assertEquals("external", composite.fetch("7701", "1", at).source());

        when(http.fetch("7701", "1", at)).thenThrow(new RuntimeException("timeout"));
        GuideModels.AssessmentSnapshot stale = composite.fetch("7701", "1", at);
        assertEquals("cache", stale.source());
        assertEquals("stale", stale.sourceStatus());
        assertEquals("2026-12-18T12:00:00+08:00", stale.updatedAt());
        assertTrue(stale.message().contains("最后成功"));

        GuideModels.AssessmentSnapshot fallback = composite.fetch("7702", "2", at);
        assertEquals("legacy_fallback", fallback.source());
        assertEquals("fallback", fallback.sourceStatus());
        assertTrue(fallback.message().contains("非正式"));
    }

    @Test
    void compositeRemoteModeWithoutConfigShowsUnavailableInsteadOfFakeData() {
        LocalAssessmentGateway local = mock(LocalAssessmentGateway.class);
        HttpAssessmentGateway http = mock(HttpAssessmentGateway.class);
        GuideProperties props = new GuideProperties();
        props.setAssessmentMode("remote");
        props.setAssessmentBaseUrl("");
        GuideModels.AssessmentSnapshot snap = new CompositeAssessmentGateway(local, http, props).fetch("7701", "1", at);
        assertEquals("unavailable", snap.source());
        assertEquals("unavailable", snap.sourceStatus());
        assertTrue(snap.results().isEmpty());
    }

    @Test
    void httpGatewayParsesPagedFormalResultsAndRejectsKpVersionMismatch() {
        GuideProperties props = new GuideProperties();
        props.setAssessmentBaseUrl("http://external.example/");
        props.setAssessmentToken("secret-token");
        props.setResultsPath("/api/v1/students/{studentNo}/results");
        props.setKnowledgeScoresPath("/api/v1/students/{studentNo}/knowledge-scores");
        LearningTaskService taskSvc = mock(LearningTaskService.class);
        when(taskSvc.getById(any())).thenReturn(null);

        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        server.expect(method(org.springframework.http.HttpMethod.GET))
                .andExpect(requestTo(org.hamcrest.Matchers.startsWith("http://external.example/api/v1/students/7701/results?courseCode=1")))
                .andRespond(withSuccess("""
                        {"courseCode":"1","gradeVersion":"v9","nextCursor":"p2","results":[
                          {"taskNo":"501","submissionId":"81","attemptNo":1,"revision":1,"status":"graded","published":true,"score":16,"maxScore":20,"gradedAt":"2026-12-15T16:00:00+08:00","feedback":"good"},
                          {"taskNo":"502","submissionId":"82","attemptNo":1,"revision":1,"status":"graded","published":true,"score":8,"maxScore":20,"gradedAt":"2026-12-17T16:00:00+08:00"},
                          {"taskNo":"503","submissionId":"83","attemptNo":1,"status":"submitted","published":false}
                        ]}""", MediaType.APPLICATION_JSON));
        server.expect(method(org.springframework.http.HttpMethod.GET))
                .andExpect(requestTo("http://external.example/api/v1/students/7701/results?courseCode=1&cursor=p2"))
                .andRespond(withSuccess("""
                        {"nextCursor":null,"results":[
                          {"taskNo":"502","submissionId":"82b","attemptNo":2,"revision":2,"status":"graded","published":true,"score":18,"maxScore":20,"gradedAt":"2026-12-18T10:00:00+08:00","feedback":"重批"},
                          {"taskNo":"504","submissionId":"84","attemptNo":1,"revision":1,"status":"withdrawn","published":false,"score":20,"maxScore":20}
                        ]}""", MediaType.APPLICATION_JSON));
        server.expect(method(org.springframework.http.HttpMethod.GET))
                .andExpect(requestTo("http://external.example/api/v1/students/7701/knowledge-scores?courseCode=1"))
                .andRespond(withSuccess("""
                        {"gradeVersion":"mismatch","kpScores":[{"kpId":"102","scorePct":40,"sampleCount":5}]}""",
                        MediaType.APPLICATION_JSON));
        HttpAssessmentGateway gateway = new HttpAssessmentGateway(props, new ObjectMapper(), taskSvc) {
            @Override
            protected RestTemplate buildRestTemplate() {
                return rt;
            }
        };
        GuideModels.AssessmentSnapshot snap = gateway.fetch("7701", "1", at);
        assertEquals("external", snap.source());
        assertEquals("v9", snap.gradeVersion());
        assertEquals(2, snap.results().size(), "撤回项过滤、同 taskNo 取重批最新");
        GuideModels.GradeRecord r502 = snap.results().stream().filter(r -> "502".equals(r.taskNo())).findFirst().orElseThrow();
        assertEquals("82b", r502.submissionId());
        assertEquals(90.0, r502.scorePct(), 0.0001);
        assertEquals(1, snap.pending().size());
        assertEquals("503", snap.pending().get(0).taskNo());
        assertNotNull(snap.message());
        assertTrue(snap.message().contains("知识点成绩暂未同步"));
        assertFalse(snap.message().contains("7701"));
        assertTrue(snap.kpScores().isEmpty(), "gradeVersion 不一致不拼接知识点分数");
    }

    @Test
    void httpGatewayRejectsPagedCourseOwnershipMismatch() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"courseCode":"1","gradeVersion":"v9","nextCursor":"p2","results":[
                  {"taskNo":"501","submissionId":"81","attemptNo":1,"revision":1,"status":"graded","published":true,"score":16,"maxScore":20}
                ]}""");
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1&cursor=p2", """
                {"courseCode":"2","gradeVersion":"v9","nextCursor":null,"results":[
                  {"taskNo":"502","submissionId":"82","attemptNo":1,"revision":1,"status":"graded","published":true,"score":18,"maxScore":20}
                ]}""");
        HttpAssessmentGateway.AssessmentValidationException ex = assertThrows(
                HttpAssessmentGateway.AssessmentValidationException.class,
                () -> httpGateway(props, rt).fetch("7701", "1", at));
        assertTrue(ex.getMessage().contains("归属校验失败"));
        assertFalse(ex.getMessage().contains("2"));
    }

    @Test
    void httpGatewayRejectsPagedGradeVersionMismatch() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"gradeVersion":"v9","nextCursor":"p2","results":[
                  {"taskNo":"501","submissionId":"81","attemptNo":1,"revision":1,"status":"graded","published":true,"score":16,"maxScore":20}
                ]}""");
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1&cursor=p2", """
                {"gradeVersion":"v10","nextCursor":null,"results":[
                  {"taskNo":"502","submissionId":"82","attemptNo":1,"revision":1,"status":"graded","published":true,"score":18,"maxScore":20}
                ]}""");
        HttpAssessmentGateway.AssessmentValidationException ex = assertThrows(
                HttpAssessmentGateway.AssessmentValidationException.class,
                () -> httpGateway(props, rt).fetch("7701", "1", at));
        assertTrue(ex.getMessage().contains("gradeVersion"));
    }

    @Test
    void httpGatewayRejectsStudentOwnershipMismatch() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"courseCode":"1","studentNo":"7799","gradeVersion":"v9","results":[]}""");
        HttpAssessmentGateway.AssessmentValidationException ex = assertThrows(
                HttpAssessmentGateway.AssessmentValidationException.class,
                () -> httpGateway(props, rt).fetch("7701", "1", at));
        assertTrue(ex.getMessage().contains("归属校验失败"));
        assertFalse(ex.getMessage().contains("7799"));
    }

    @Test
    void httpGatewayRejectsItemStudentIdOwnershipMismatch() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"gradeVersion":"v9","nextCursor":"p2","results":[
                  {"taskNo":"501","submissionId":"81","attemptNo":1,"revision":1,"status":"graded","published":true,"score":16,"maxScore":20}
                ]}""");
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1&cursor=p2", """
                {"nextCursor":null,"results":[
                  {"taskNo":"502","studentId":"7799","submissionId":"82","attemptNo":1,"revision":1,"status":"graded","published":true,"score":18,"maxScore":20}
                ]}""");
        HttpAssessmentGateway.AssessmentValidationException ex = assertThrows(
                HttpAssessmentGateway.AssessmentValidationException.class,
                () -> httpGateway(props, rt).fetch("7701", "1", at));
        assertTrue(ex.getMessage().contains("归属校验失败"));
        assertFalse(ex.getMessage().contains("7799"));
    }

    @Test
    void httpGatewayRejectsKnowledgeScoresCourseOwnershipMismatch() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"gradeVersion":"v9","results":[
                  {"taskNo":"501","submissionId":"81","attemptNo":1,"revision":1,"status":"graded","published":true,"score":16,"maxScore":20}
                ]}""");
        expectGetJson(server, "http://external.example/api/v1/students/7701/knowledge-scores?courseCode=1", """
                {"courseCode":"2","gradeVersion":"v9","kpScores":[{"kpId":"102","scorePct":40}]}""");
        HttpAssessmentGateway.AssessmentValidationException ex = assertThrows(
                HttpAssessmentGateway.AssessmentValidationException.class,
                () -> httpGateway(props, rt).fetch("7701", "1", at));
        assertTrue(ex.getMessage().contains("归属校验失败"));
        assertFalse(ex.getMessage().contains("2"));
    }

    @Test
    void httpGatewayRejectsKnowledgeScoresStudentOwnershipMismatch() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"gradeVersion":"v9","results":[
                  {"taskNo":"501","submissionId":"81","attemptNo":1,"revision":1,"status":"graded","published":true,"score":16,"maxScore":20}
                ]}""");
        expectGetJson(server, "http://external.example/api/v1/students/7701/knowledge-scores?courseCode=1", """
                {"studentNo":"7799","gradeVersion":"v9","kpScores":[{"kpId":"102","scorePct":40}]}""");
        HttpAssessmentGateway.AssessmentValidationException ex = assertThrows(
                HttpAssessmentGateway.AssessmentValidationException.class,
                () -> httpGateway(props, rt).fetch("7701", "1", at));
        assertTrue(ex.getMessage().contains("归属校验失败"));
        assertFalse(ex.getMessage().contains("7799"));
    }

    @Test
    void compositeKeepsLastSuccessfulSnapshotOnValidationException() {
        LocalAssessmentGateway local = mock(LocalAssessmentGateway.class);
        HttpAssessmentGateway http = mock(HttpAssessmentGateway.class);
        GuideProperties props = new GuideProperties();
        props.setAssessmentMode("auto");
        props.setAssessmentBaseUrl("http://external.example");

        GuideModels.GradeRecord grade = new GuideModels.GradeRecord("81", "501", "任务501", 1, 1, "graded", true,
                16, 20, 80.0, "2026-12-15T16:00:00+08:00", "good", List.of("102"), "external_formal");
        GuideModels.KpScoreRecord kpScore = new GuideModels.KpScoreRecord("102", "列表切片", 80.0, 5, 1,
                "2026-12-15T16:00:00+08:00", "external");
        GuideModels.AssessmentSnapshot fresh = new GuideModels.AssessmentSnapshot("1", "v9", List.of(grade),
                List.of(), List.of(kpScore), "external", "ok", "2026-12-18T12:00:00+08:00", null);
        when(http.fetch("7701", "1", at)).thenReturn(fresh);
        CompositeAssessmentGateway composite = new CompositeAssessmentGateway(local, http, props);
        GuideModels.AssessmentSnapshot first = composite.fetch("7701", "1", at);
        assertEquals("external", first.source());

        when(http.fetch("7701", "1", at)).thenThrow(
                new HttpAssessmentGateway.AssessmentValidationException("分页 gradeVersion 不一致：v9 != v10"));
        GuideModels.AssessmentSnapshot stale = composite.fetch("7701", "1", at);
        assertEquals("cache", stale.source());
        assertEquals("stale", stale.sourceStatus());
        assertEquals(first.results(), stale.results());
        assertEquals(first.kpScores(), stale.kpScores());
        assertEquals(first.gradeVersion(), stale.gradeVersion());
        assertEquals(first.updatedAt(), stale.updatedAt());
        assertEquals("2026-12-18T12:00:00+08:00", stale.updatedAt());
    }

    @Test
    void httpGatewaySuppressesPublishedRevisionOnceHigherRevisionWithdrawn() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"gradeVersion":"v9","results":[
                  {"taskNo":"601","submissionId":"s1","attemptNo":1,"revision":1,"status":"graded","published":true,"score":18,"maxScore":20,"gradedAt":"2026-12-17T16:00:00+08:00"},
                  {"taskNo":"601","submissionId":"s1","attemptNo":1,"revision":2,"status":"withdrawn","published":false}
                ]}""");
        expectGetJson(server, "http://external.example/api/v1/students/7701/knowledge-scores?courseCode=1",
                "{\"gradeVersion\":\"v9\",\"kpScores\":[]}");
        GuideModels.AssessmentSnapshot snap = httpGateway(props, rt).fetch("7701", "1", at);
        assertTrue(snap.results().isEmpty(), "撤回最高修订号抑制历史已发布版本");
        assertTrue(snap.pending().isEmpty());
    }

    @Test
    void httpGatewayPicksLatestRevisionForSameSubmission() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"gradeVersion":"v9","results":[
                  {"taskNo":"601","submissionId":"s1","attemptNo":1,"revision":1,"status":"graded","published":true,"score":10,"maxScore":20,"gradedAt":"2026-12-17T16:00:00+08:00"},
                  {"taskNo":"601","submissionId":"s1","attemptNo":1,"revision":2,"status":"graded","published":true,"score":18,"maxScore":20,"gradedAt":"2026-12-18T10:00:00+08:00"}
                ]}""");
        expectGetJson(server, "http://external.example/api/v1/students/7701/knowledge-scores?courseCode=1",
                "{\"gradeVersion\":\"v9\",\"kpScores\":[]}");
        GuideModels.AssessmentSnapshot snap = httpGateway(props, rt).fetch("7701", "1", at);
        assertEquals(1, snap.results().size());
        assertEquals(2, snap.results().get(0).revision());
        assertEquals(18, snap.results().get(0).score());
    }

    @Test
    void httpGatewayKeepsOtherSubmissionWhenOneSubmissionWithdrawn() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"gradeVersion":"v9","results":[
                  {"taskNo":"602","submissionId":"sa","attemptNo":1,"revision":1,"status":"graded","published":true,"score":20,"maxScore":20,"gradedAt":"2026-12-17T10:00:00+08:00"},
                  {"taskNo":"602","submissionId":"sa","attemptNo":1,"revision":2,"status":"withdrawn","published":false},
                  {"taskNo":"602","submissionId":"sb","attemptNo":2,"revision":1,"status":"graded","published":true,"score":16,"maxScore":20,"gradedAt":"2026-12-17T12:00:00+08:00"}
                ]}""");
        expectGetJson(server, "http://external.example/api/v1/students/7701/knowledge-scores?courseCode=1",
                "{\"gradeVersion\":\"v9\",\"kpScores\":[]}");
        GuideModels.AssessmentSnapshot snap = httpGateway(props, rt).fetch("7701", "1", at);
        assertEquals(1, snap.results().size());
        assertEquals("sb", snap.results().get(0).submissionId());
        assertEquals(16, snap.results().get(0).score());
    }

    @Test
    void httpGatewayTreatsWithdrawnFlagAsWithdrawalEvenWhenStatusGraded() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"gradeVersion":"v9","results":[
                  {"taskNo":"603","submissionId":"s1","attemptNo":1,"revision":1,"status":"graded","published":true,"score":18,"maxScore":20,"gradedAt":"2026-12-17T16:00:00+08:00"},
                  {"taskNo":"603","submissionId":"s1","attemptNo":1,"revision":2,"status":"graded","published":true,"withdrawn":true,"score":0,"maxScore":20,"gradedAt":"2026-12-18T10:00:00+08:00"}
                ]}""");
        expectGetJson(server, "http://external.example/api/v1/students/7701/knowledge-scores?courseCode=1",
                "{\"gradeVersion\":\"v9\",\"kpScores\":[]}");
        GuideModels.AssessmentSnapshot snap = httpGateway(props, rt).fetch("7701", "1", at);
        assertTrue(snap.results().isEmpty());
        assertTrue(snap.pending().isEmpty());
    }

    private static final String RESULTS = "http://external.example/api/v1/students/7701/results?courseCode=1";
    private static final String POINTS = "http://external.example/api/v1/students/7701/knowledge-scores?courseCode=1";

    @Test void rejectsErrorEnvelopesAndBrokenPagesRatherThanCachingAnEmptyReport() {
        for (String body : List.of("{}", "null", "{\"results\":{}}", "{\"code\":403,\"data\":{\"results\":[]}}",
                "{\"success\":false,\"results\":[]}", "{\"nextCursor\":{},\"results\":[]}",
                "{\"studentNo\":\"other\",\"data\":{\"results\":[]}}")) {
            var http = new RestTemplate();
            var server = MockRestServiceServer.bindTo(http).build();
            expectGetJson(server, RESULTS, body);
            assertThrows(HttpAssessmentGateway.AssessmentFetchException.class,
                    () -> httpGateway(httpProps(),http).fetch("7701","1",at));
            server.verify();
        }
    }

    @Test void repeatedCursorAndPageLimitNeverProducePartialSuccess() {
        for (int limit : List.of(2,50)) {
            var http = new RestTemplate();
            var server = MockRestServiceServer.bindTo(http).build();
            for (int i=1; i<=limit; i++) {
                String suffix = i == 1 ? "" : "&cursor=p" + (i-1);
                expectGetJson(server, RESULTS+suffix, "{\"results\":[],\"nextCursor\":\"p" + (limit == 2 ? 1 : i) + "\"}");
            }
            assertThrows(HttpAssessmentGateway.AssessmentFetchException.class,
                    () -> httpGateway(httpProps(),http).fetch("7701","1",at));
            server.verify();
        }
    }

    @Test void acceptsWrappedResultsAndOpaqueCursorWithoutLeakingDraftGrades() {
        var http = new RestTemplate();
        var server = MockRestServiceServer.bindTo(http).build();
        expectGetJson(server, RESULTS, """
            {"code":200,"data":{"nextCursor":"a+b/=","results":[
              {"taskNo":"a","status":"graded","score":90,"feedback":"private"},
              {"taskNo":"b","status":"unknown","published":true,"score":75},
              {"taskNo":"c","status":"graded","published":"true","score":80},
              {"taskNo":"d","status":"graded","published":true,"scorePct":999,"kpIds":[102,"102"]}
            ]}}""");
        expectGetJson(server, RESULTS+"&cursor=a%2Bb%2F%3D", "{\"results\":[]}");
        expectGetJson(server, POINTS, """
            {"code":200,"data":{"knowledgeScores":[{"kpId":"1","scorePct":"bad"},
            {"kpId":"2","scorePct":-5},{"kpId":"3","scorePct":102},{"kpId":"4","scorePct":0}]}}""");
        var snap = httpGateway(httpProps(),http).fetch("7701","1",at);
        assertEquals(3,snap.pending().size());
        assertEquals(1,snap.results().size());
        assertNull(snap.results().get(0).scorePct());
        assertEquals(List.of("102"),snap.results().get(0).kpIds());
        assertFalse(snap.toString().contains("private"));
        assertEquals(1,snap.kpScores().size());
        assertEquals(0.0,snap.kpScores().get(0).scorePct());
        server.verify();
    }

    @Test void brokenPointResponseRejectsFetchWithoutServiceDetails() {
        var http = new RestTemplate();
        var server = MockRestServiceServer.bindTo(http).build();
        expectGetJson(server, RESULTS,"{\"results\":[{\"taskNo\":1,\"status\":\"graded\",\"published\":true,\"scorePct\":0}]}");
        expectGetJson(server, POINTS,"{\"code\":503,\"message\":\"private\"}");
        var ex = assertThrows(HttpAssessmentGateway.AssessmentValidationException.class,
                () -> httpGateway(httpProps(), http).fetch("7701", "1", at));
        assertFalse(ex.getMessage().contains("private"));
        server.verify();
    }

    @Test
    void httpGatewayFailsWholeFetchWhenKnowledgeScoresBusinessCodeFails() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"gradeVersion":"v9","results":[
                  {"taskNo":"501","submissionId":"81","attemptNo":1,"revision":1,"status":"graded","published":true,"score":16,"maxScore":20}
                ]}""");
        expectGetJson(server, "http://external.example/api/v1/students/7701/knowledge-scores?courseCode=1", """
                {"code":500,"msg":"down","data":null}""");
        assertThrows(HttpAssessmentGateway.AssessmentValidationException.class,
                () -> httpGateway(props, rt).fetch("7701", "1", at));
    }

    @Test
    void httpGatewayFailsWholeFetchWhenKnowledgeScoresJsonMalformed() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"gradeVersion":"v9","results":[
                  {"taskNo":"501","submissionId":"81","attemptNo":1,"revision":1,"status":"graded","published":true,"score":16,"maxScore":20}
                ]}""");
        expectGetJson(server, "http://external.example/api/v1/students/7701/knowledge-scores?courseCode=1", "{not-json");
        assertThrows(HttpAssessmentGateway.AssessmentValidationException.class,
                () -> httpGateway(props, rt).fetch("7701", "1", at));
    }

    @Test
    void httpGatewayFailsWholeFetchWhenKnowledgeScoresJsonHasTrailingValue() {
        GuideProperties props = httpProps();
        RestTemplate rt = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rt).build();
        expectGetJson(server, "http://external.example/api/v1/students/7701/results?courseCode=1", """
                {"gradeVersion":"v9","results":[
                  {"taskNo":"501","submissionId":"81","attemptNo":1,"revision":1,"status":"graded","published":true,"score":16,"maxScore":20}
                ]}""");
        expectGetJson(server, "http://external.example/api/v1/students/7701/knowledge-scores?courseCode=1", """
                {"gradeVersion":"v9","kpScores":[]} {"extra":1}""");
        assertThrows(HttpAssessmentGateway.AssessmentValidationException.class,
                () -> httpGateway(props, rt).fetch("7701", "1", at));
    }
}
