package com.neu.CoursePlatform.student.guide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.agentic.AgenticClient;
import com.neu.CoursePlatform.entity.KnowledgeMasteryHistory;
import com.neu.CoursePlatform.mapper.KnowledgeMasteryHistoryMapper;
import com.neu.CoursePlatform.student.guide.GuideApiException;
import com.neu.CoursePlatform.student.guide.GuideModels;
import com.neu.CoursePlatform.student.guide.config.GuideProperties;
import com.neu.CoursePlatform.student.guide.entity.GuideRecommendation;
import com.neu.CoursePlatform.student.guide.entity.GuideRecommendationFeedback;
import com.neu.CoursePlatform.student.guide.mapper.GuideRecommendationFeedbackMapper;
import com.neu.CoursePlatform.student.guide.mapper.GuideRecommendationMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * C 模块编排：证据 -> 规则推荐（同步返回）-> 异步模型补全（6 秒预算，版本失效保护，每版本最多一次，手动重试）。
 */
@Service
public class GuideRecommendationService {

    private static final Logger log = LoggerFactory.getLogger(GuideRecommendationService.class);
    private static final Set<String> FEEDBACK_EVENTS = Set.of("open", "skip", "helpful", "unhelpful");
    private static final String RULE_VERSION = GuideEvidenceAssembler.RULE_VERSION;
    private static final ZoneId CN_ZONE = ZoneId.of("Asia/Shanghai");

    private final GuideStudyReader studyReader;
    private final AssessmentGateway assessmentGateway;
    private final GuideEvidenceAssembler evidenceAssembler;
    private final GuideCandidateRanker candidateRanker;
    private final GuideActionResolver actionResolver;
    private final GuideModelClient modelClient;
    private final AgenticClient agenticClient;
    private final GuideRecommendationMapper recommendationMapper;
    private final GuideRecommendationFeedbackMapper feedbackMapper;
    private final KnowledgeMasteryHistoryMapper historyMapper;
    private final ObjectMapper objectMapper;
    private final Executor executor;
    private final GuideProperties properties;
    private Clock clock = Clock.system(CN_ZONE);

    public GuideRecommendationService(GuideStudyReader studyReader,
                                      AssessmentGateway assessmentGateway,
                                      GuideEvidenceAssembler evidenceAssembler,
                                      GuideCandidateRanker candidateRanker,
                                      GuideActionResolver actionResolver,
                                      GuideModelClient modelClient,
                                      AgenticClient agenticClient,
                                      GuideRecommendationMapper recommendationMapper,
                                      GuideRecommendationFeedbackMapper feedbackMapper,
                                      KnowledgeMasteryHistoryMapper historyMapper,
                                      ObjectMapper objectMapper,
                                      @Qualifier("guideModelExecutor") Executor executor,
                                      GuideProperties properties) {
        this.studyReader = studyReader;
        this.assessmentGateway = assessmentGateway;
        this.evidenceAssembler = evidenceAssembler;
        this.candidateRanker = candidateRanker;
        this.actionResolver = actionResolver;
        this.modelClient = modelClient;
        this.agenticClient = agenticClient;
        this.recommendationMapper = recommendationMapper;
        this.feedbackMapper = feedbackMapper;
        this.historyMapper = historyMapper;
        this.objectMapper = objectMapper;
        this.executor = executor;
        this.properties = properties;
    }

    /** 主要测试可注入固定时钟。 */
    public void setClock(Clock clock) {
        this.clock = clock == null ? Clock.system(CN_ZONE) : clock;
    }

    private record LoadedContext(String studentNo, String courseCode, OffsetDateTime asOf,
                                 GuideStudyReader.ReadResult studyRead, GuideModels.AssessmentSnapshot assessment,
                                 List<GuideModels.KpEvidence> evidences, GuideModels.RankingResult ranking,
                                 GuideModels.VersionInfo version) {}

    public GuideModels.HomeResponse home(String studentNo, String courseCode) {
        LoadedContext ctx = loadContext(studentNo, courseCode);
        return buildHome(ctx);
    }

    public GuideModels.GradeResponse grades(String studentNo, String courseCode, String taskNo) {
        OffsetDateTime asOf = now();
        GuideModels.AssessmentSnapshot assessment = assessmentGateway.fetch(studentNo, courseCode, asOf);
        List<GuideModels.GradeRecord> results = new ArrayList<>(assessment.results());
        List<GuideModels.PendingRecord> pending = new ArrayList<>(assessment.pending());
        if (taskNo != null && !taskNo.isBlank()) {
            results.removeIf(r -> !taskNo.equals(r.taskNo()));
            pending.removeIf(p -> !taskNo.equals(p.taskNo()));
            if (results.isEmpty() && pending.isEmpty()) {
                throw new GuideApiException(404, "成绩不存在或尚未发布");
            }
        }
        List<GuideModels.SourceStatus> status = List.of(new GuideModels.SourceStatus(
                assessment.source(), assessment.sourceStatus(), assessment.updatedAt(), assessment.message()));
        return new GuideModels.GradeResponse(courseCode, assessment.gradeVersion(),
                GuideSupport.formatTime(asOf), status, results, pending, assessment.kpScores());
    }

    public GuideModels.RecommendationView getRecommendation(String studentNo, String recId) {
        GuideRecommendation rec = findRecById(recId);
        if (rec == null) {
            throw new GuideApiException(404, "推荐不存在");
        }
        if (!Objects.equals(studentNo, rec.getStudentNo())) {
            throw new GuideApiException(403, "无权访问该推荐");
        }
        GuideModels.FocusRecommendation focus = focusFromRec(rec, resolveKpName(studentNo, rec.getCourseCode(), rec.getKpId()));
        GuideModels.VersionInfo version = new GuideModels.VersionInfo(rec.getEvidenceVersion(), rec.getGradeVersion(),
                rec.getRuleVersion(), rec.getFeedbackVersion(),
                rec.getCompositeVersion() != null ? rec.getCompositeVersion()
                        : joinVersion(rec.getEvidenceVersion(), rec.getGradeVersion(), rec.getRuleVersion(), rec.getFeedbackVersion()));
        return new GuideModels.RecommendationView(rec.getRecId(), rec.getStatus(), focus, version,
                rec.getSource(), rec.getModelStatus(), rec.getFailureCategory(),
                rec.getUpdatedAt() == null ? null : rec.getUpdatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                rec.getCourseCode());
    }

    public GuideModels.RefreshResponse refresh(String studentNo, String courseCode,
                                               GuideModels.RefreshRequest request) {
        if (courseCode == null || courseCode.isBlank()) {
            courseCode = request == null ? null : request.courseCode();
        }
        if (courseCode == null || courseCode.isBlank()) {
            throw new GuideApiException(400, "courseCode 不能为空");
        }
        LoadedContext ctx = loadContext(studentNo, courseCode);
        if (request != null && request.version() != null && !request.version().isBlank()
                && !request.version().equals(ctx.version.key())) {
            throw new GuideApiException(409, "数据版本已更新，请刷新页面后再试");
        }
        GuideModels.HomeResponse home = buildHome(ctx);
        GuideModels.FocusRecommendation focus = home.focus();
        if (focus == null) {
            return new GuideModels.RefreshResponse("ready", null, home.version(), null);
        }
        GuideRecommendation rec = findRecById(focus.recId());
        if (rec == null) {
            return new GuideModels.RefreshResponse("ready", null, home.version(), focus);
        }
        if ("pending".equals(rec.getStatus()) || "pending".equals(rec.getModelStatus())) {
            return new GuideModels.RefreshResponse("pending", rec.getRecId(), home.version(), focus);
        }
        boolean realModel = agenticClient != null && !agenticClient.isMockMode() && agenticClient.isConfiguredForRealAi();
        if ("failed".equals(rec.getModelStatus()) && realModel) {
            // 手动重试：同一 recId 重置失败状态，重新生成一次
            List<GuideModels.FocusRecommendation> candidateFocuses = ruleFocusesFor(ctx, rec.getRecId());
            if (!candidateFocuses.isEmpty()) {
                GuideModels.FocusRecommendation ruleFocus = candidateFocuses.get(0);
                rec.setSource("rule");
                rec.setStatus("pending");
                rec.setModelStatus("pending");
                rec.setFailureCategory(null);
                rec.setKpId(ruleFocus.kpId());
                rec.setReason(ruleFocus.reason());
                rec.setCheckText(ruleFocus.check());
                rec.setPriority(ruleFocus.priority() == null ? null : BigDecimal.valueOf(ruleFocus.priority()));
                rec.setEvidenceIdsJson(toJson(ruleFocus.evidenceIds()));
                rec.setStepsJson(toJson(ruleFocus.steps()));
                rec.setAlternativeJson(toJson(ruleFocus.alternative()));
                rec.setUpdatedAt(LocalDateTime.now(clock));
                recommendationMapper.updateById(rec);
                startModelAsync(rec.getRecId(), rec.getCompositeVersion(), candidateFocuses,
                        sanitizedInput(ctx, candidateFocuses));
                GuideModels.FocusRecommendation pendingFocus = withStatus(ruleFocus, "rule", "pending", null, null);
                return new GuideModels.RefreshResponse("pending", rec.getRecId(), home.version(), pendingFocus);
            }
        }
        return new GuideModels.RefreshResponse("ready", rec.getRecId(), home.version(), focus);
    }

    public GuideModels.FeedbackResponse feedback(String studentNo, String recId,
                                                 GuideModels.FeedbackRequest request) {
        if (request == null) {
            throw new GuideApiException(400, "反馈内容不能为空");
        }
        String actionId = request.actionId();
        String event = request.event();
        if (actionId == null || actionId.isBlank()) {
            throw new GuideApiException(400, "actionId 不能为空");
        }
        if (event == null || !FEEDBACK_EVENTS.contains(event)) {
            throw new GuideApiException(400, "event 仅支持 open/skip/helpful/unhelpful");
        }
        GuideRecommendation rec = findRecById(recId);
        if (rec == null) {
            throw new GuideApiException(404, "推荐不存在");
        }
        if (!Objects.equals(studentNo, rec.getStudentNo())) {
            throw new GuideApiException(403, "无权操作该推荐");
        }
        Set<String> allowedActions = allowedActionIds(rec);
        if (!allowedActions.contains(actionId)) {
            throw new GuideApiException(400, "actionId 不属于该推荐");
        }
        if (request.stepId() != null && !request.stepId().isBlank() && !allowedActions.contains(request.stepId())) {
            throw new GuideApiException(400, "stepId 不属于该推荐");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        GuideRecommendationFeedback existing = feedbackMapper.selectOne(
                new LambdaQueryWrapper<GuideRecommendationFeedback>()
                        .eq(GuideRecommendationFeedback::getRecId, recId)
                        .eq(GuideRecommendationFeedback::getActionId, actionId)
                        .last("LIMIT 1"));
        if (existing != null) {
            boolean sameEvent = Objects.equals(existing.getEvent(), event);
            boolean sameStep = Objects.equals(existing.getStepId(), request.stepId());
            // 打开同一条建议是浏览行为，不能覆盖已保存的评价或跳过记录。
            if ((!sameEvent || !sameStep) && !("open".equals(event) && !"open".equals(existing.getEvent()))) {
                existing.setEvent(event);
                existing.setStepId(request.stepId());
                existing.setUpdatedAt(now);
                feedbackMapper.updateById(existing);
            }
        } else {
            GuideRecommendationFeedback fb = new GuideRecommendationFeedback();
            fb.setId("fb-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
            fb.setRecId(recId);
            fb.setStudentNo(studentNo);
            fb.setCourseCode(rec.getCourseCode());
            fb.setActionId(actionId);
            fb.setStepId(request.stepId());
            fb.setEvent(event);
            fb.setCreatedAt(now);
            fb.setUpdatedAt(now);
            feedbackMapper.insert(fb);
            existing = fb;
        }
        String fbVersion = feedbackVersion(studentNo, rec.getCourseCode());
        String versionKey = joinVersion(rec.getEvidenceVersion(), rec.getGradeVersion(), RULE_VERSION, fbVersion);
        return new GuideModels.FeedbackResponse(recId, actionId, event,
                existing.getUpdatedAt() == null ? null : existing.getUpdatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                versionKey);
    }

    private LoadedContext loadContext(String studentNo, String courseCode) {
        OffsetDateTime asOf = now();
        GuideStudyReader.ReadResult studyRead = studyReader.read(studentNo, courseCode);
        GuideModels.AssessmentSnapshot assessment = assessmentGateway.fetch(studentNo, courseCode, asOf);
        List<GuideModels.KpEvidence> evidences = List.of();
        GuideModels.RankingResult ranking = new GuideModels.RankingResult(List.of(), null, "unavailable");
        if (studyRead.available() && studyRead.snapshot() != null) {
            evidences = evidenceAssembler.assemble(studyRead.snapshot(), assessment, asOf);

        }
        String feedbackVersion = feedbackVersion(studentNo, courseCode);
        GuideModels.VersionInfo version = buildVersion(studyRead, assessment, feedbackVersion);
        if (studyRead.available() && studyRead.snapshot() != null) {
            // 跳过某个主题后重新排名，允许从薄弱项转到可学新点或复习项。
            Set<String> skipped = skippedKpIds(studentNo, courseCode, version, asOf);
            var remaining = evidences.stream().filter(e -> !skipped.contains(e.kpId())).toList();
            ranking = candidateRanker.rank(remaining, studyRead.snapshot(), asOf);
        }
        return new LoadedContext(studentNo, courseCode, asOf, studyRead, assessment, evidences, ranking, version);
    }

    private GuideModels.HomeResponse buildHome(LoadedContext ctx) {
        List<GuideModels.SourceStatus> sourceStatus = new ArrayList<>();
        if (!ctx.studyRead().available()) {
            sourceStatus.add(new GuideModels.SourceStatus("study", "unavailable", null, ctx.studyRead().message()));
        } else {
            sourceStatus.add(new GuideModels.SourceStatus("study", "ok", null, null));
        }
        GuideModels.AssessmentSnapshot assessment = ctx.assessment();
        sourceStatus.add(new GuideModels.SourceStatus(assessment.source(), assessment.sourceStatus(),
                assessment.updatedAt(), assessment.message()));
        List<GuideModels.TrendPoint> trend = buildTrend(assessment);
        if (!ctx.studyRead().available()) {
            sourceStatus.add(modelStatusSource(null));
            GuideModels.StudySnapshot partial = ctx.studyRead().snapshot();
            return new GuideModels.HomeResponse(null, trend, partial == null ? null : buildTaskCounts(partial),
                    partial == null ? List.of() : buildUrgentTasks(partial, ctx.asOf()), null, null,
                    sourceStatus, GuideSupport.formatTime(ctx.asOf()), ctx.version());
        }
        GuideModels.StudySnapshot study = ctx.studyRead().snapshot();
        GuideModels.ProgressSummary progress = buildProgress(study);
        GuideModels.TaskCounts taskCounts = buildTaskCounts(study);
        List<GuideModels.UrgentTask> urgent = buildUrgentTasks(study, ctx.asOf());
        GuideModels.RecentChange recentChange = buildRecentChange(ctx.studentNo(), ctx.courseCode(), study, ctx.asOf());

        var selectedCandidates = ctx.ranking().candidates();
        GuideModels.Candidate focusCandidate = selectedCandidates.isEmpty() ? null : selectedCandidates.get(0);

        if (focusCandidate == null) {
            sourceStatus.add(modelStatusSource(null));
            return new GuideModels.HomeResponse(progress, trend, taskCounts, urgent, null, recentChange,
                    sourceStatus, GuideSupport.formatTime(ctx.asOf()), ctx.version());
        }

        GuideRecommendation existing = findRecByComposite(ctx.studentNo(), ctx.courseCode(), ctx.version().key());
        String recId = existing != null ? existing.getRecId()
                : "rec-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        List<GuideModels.FocusRecommendation> candidateFocuses = new ArrayList<>();
        for (GuideModels.Candidate c : selectedCandidates) {
            if (candidateFocuses.size() >= 3) {
                break;
            }
            candidateFocuses.add(actionResolver.resolve(recId, c, study, ctx.asOf(), "rule", "pending"));
        }
        GuideModels.FocusRecommendation ruleFocus = candidateFocuses.get(0);
        boolean realModel = agenticClient != null && !agenticClient.isMockMode() && agenticClient.isConfiguredForRealAi();

        GuideModels.FocusRecommendation responseFocus;
        if (existing != null) {
            if ("llm".equals(existing.getSource()) && "ready".equals(existing.getStatus())) {
                String existingName = findNodeName(ctx.studyRead().snapshot(), existing.getKpId());
                GuideModels.FocusRecommendation stored = focusFromRec(existing,
                        existingName != null ? existingName : ruleFocus.kpName());
                responseFocus = stored != null ? stored : withRecState(ruleFocus, existing);
            } else {
                responseFocus = withRecState(ruleFocus, existing);
            }
        } else {
            boolean shouldStart = realModel;
            String modelStatus = !realModel ? (agenticClient != null && agenticClient.isMockMode() ? "mock" : "disabled")
                    : (shouldStart ? "pending" : "disabled");
            responseFocus = withStatus(ruleFocus, "rule", modelStatus, null, null);
            GuideRecommendation rec = new GuideRecommendation();
            rec.setRecId(recId);
            rec.setStudentNo(ctx.studentNo());
            rec.setCourseCode(ctx.courseCode());
            rec.setKpId(ruleFocus.kpId());
            rec.setSource("rule");
            rec.setStatus(shouldStart ? "pending" : "ready");
            rec.setModelStatus(modelStatus);
            rec.setPriority(ruleFocus.priority() == null ? null : BigDecimal.valueOf(ruleFocus.priority()));
            fillVersionFields(rec, ctx.version());
            fillFocusFields(rec, ruleFocus);
            rec.setCreatedAt(LocalDateTime.now(clock));
            rec.setUpdatedAt(LocalDateTime.now(clock));
            recommendationMapper.insert(rec);
            existing = rec;
            if (shouldStart) {
                startModelAsync(recId, ctx.version().key(), candidateFocuses, sanitizedInput(ctx, candidateFocuses));
            }
        }
        sourceStatus.add(modelStatusSource(existing));
        return new GuideModels.HomeResponse(progress, trend, taskCounts, urgent, responseFocus, recentChange,
                sourceStatus, GuideSupport.formatTime(ctx.asOf()), ctx.version());
    }

    private void startModelAsync(String recId, String compositeKey,
                                 List<GuideModels.FocusRecommendation> candidateFocuses,
                                 Map<String, Object> sanitizedInput) {
        CompletableFuture<GuideModels.ModelOutcome> future = CompletableFuture.supplyAsync(
                () -> modelClient.analyze(candidateFocuses, sanitizedInput), executor);
        future.orTimeout(Math.max(properties.getModelTimeoutMs(), 100), TimeUnit.MILLISECONDS)
                .exceptionally(ex -> {
                    Throwable cause = unwrap(ex);
                    String cat = cause instanceof TimeoutException ? "timeout" : "other";
                    return GuideModels.ModelOutcome.failure(cat);
                })
                .thenAccept(outcome -> applyModelOutcome(recId, compositeKey, outcome));
    }

    private void applyModelOutcome(String recId, String compositeKey, GuideModels.ModelOutcome outcome) {
        try {
            GuideRecommendation rec = findRecById(recId);
            if (rec == null || !Objects.equals(compositeKey, rec.getCompositeVersion())) {
                // 旧异步结果不得覆盖新版本
                log.info("Ignore stale guide model result recId={} composite={}", recId, compositeKey);
                return;
            }
            LocalDateTime now = LocalDateTime.now(clock);
            if (outcome != null && outcome.success() && outcome.focus() != null) {
                GuideModels.FocusRecommendation f = outcome.focus();
                rec.setKpId(f.kpId());
                rec.setSource("llm");
                rec.setStatus("ready");
                rec.setModelStatus("succeeded");
                rec.setFailureCategory(null);
                rec.setModelHypothesis(outcome.hypothesis());
                rec.setPriority(f.priority() == null ? null : BigDecimal.valueOf(f.priority()));
                rec.setReason(f.reason());
                rec.setCheckText(f.check());
                rec.setEvidenceIdsJson(toJson(f.evidenceIds()));
                rec.setStepsJson(toJson(f.steps()));
                rec.setAlternativeJson(toJson(f.alternative()));
                rec.setUpdatedAt(now);
                rec.setGeneratedAt(now);
                recommendationMapper.updateById(rec);
            } else {
                String category = outcome == null || outcome.failureCategory() == null ? "other"
                        : outcome.failureCategory();
                rec.setSource("fallback");
                rec.setStatus("ready");
                rec.setModelStatus("failed");
                rec.setFailureCategory(category);
                rec.setUpdatedAt(now);
                rec.setGeneratedAt(now);
                recommendationMapper.updateById(rec);
                log.info("Guide model fallback recId={} category={}", recId, category);
            }
        } catch (Exception e) {
            log.warn("Apply guide model outcome failed recId={}: {}", recId, e.getMessage());
        }
    }

    private GuideModels.VersionInfo buildVersion(GuideStudyReader.ReadResult studyRead,
                                                 GuideModels.AssessmentSnapshot assessment,
                                                 String feedbackVersion) {
        String evidenceVersion = studyRead.available() && studyRead.snapshot() != null
                && studyRead.snapshot().evidenceVersion() != null ? studyRead.snapshot().evidenceVersion() : "unavailable";
        String gradeVersion = assessment == null || assessment.gradeVersion() == null ? "unavailable" : assessment.gradeVersion();
        return new GuideModels.VersionInfo(evidenceVersion, gradeVersion, RULE_VERSION, feedbackVersion,
                joinVersion(evidenceVersion, gradeVersion, RULE_VERSION, feedbackVersion));
    }

    private String joinVersion(String evidence, String grade, String rule, String feedback) {
        return safeVersion(evidence) + "|" + safeVersion(grade) + "|" + safeVersion(rule) + "|" + safeVersion(feedback);
    }

    private String safeVersion(String s) {
        return s == null || s.isBlank() ? "unavailable" : s;
    }

    private String feedbackVersion(String studentNo, String courseCode) {
        List<GuideRecommendationFeedback> rows;
        try {
            rows = feedbackMapper.selectList(new LambdaQueryWrapper<GuideRecommendationFeedback>()
                    .eq(GuideRecommendationFeedback::getStudentNo, studentNo)
                    .eq(GuideRecommendationFeedback::getCourseCode, courseCode)
                    .orderByDesc(GuideRecommendationFeedback::getUpdatedAt));
        } catch (Exception e) {
            return "f0";
        }
        List<GuideRecommendationFeedback> versioned = new ArrayList<>();
        if (rows != null) {
            for (GuideRecommendationFeedback r : rows) {
                if (r == null || "open".equalsIgnoreCase(r.getEvent())) {
                    continue;
                }
                versioned.add(r);
            }
        }
        if (versioned.isEmpty()) {
            return "f0";
        }
        StringBuilder sb = new StringBuilder();
        for (GuideRecommendationFeedback r : versioned) {
            sb.append(r.getRecId()).append('|').append(r.getActionId()).append('|').append(r.getEvent()).append('|')
                    .append(r.getStepId()).append('|')
                    .append(r.getUpdatedAt() == null ? "" : r.getUpdatedAt().toString()).append(';');
        }
        return "f" + versioned.size() + "-" + GuideSupport.shortHash(sb.toString(), 10);
    }

    private Set<String> skippedKpIds(String studentNo, String courseCode, GuideModels.VersionInfo version,
                                     OffsetDateTime asOf) {
        Set<String> out = new HashSet<>();
        try {
            LocalDateTime since = asOf.minusHours(24).atZoneSameInstant(CN_ZONE).toLocalDateTime();
            List<GuideRecommendationFeedback> rows = feedbackMapper.selectList(
                    new LambdaQueryWrapper<GuideRecommendationFeedback>()
                            .eq(GuideRecommendationFeedback::getStudentNo, studentNo)
                            .eq(GuideRecommendationFeedback::getCourseCode, courseCode)
                            .eq(GuideRecommendationFeedback::getEvent, "skip")
                            .ge(GuideRecommendationFeedback::getUpdatedAt, since));
            if (rows == null) {
                return out;
            }
            for (GuideRecommendationFeedback fb : rows) {
                if (fb == null || fb.getRecId() == null || !"skip".equalsIgnoreCase(fb.getEvent())) {
                    continue;
                }
                GuideRecommendation rec = findRecById(fb.getRecId());
                if (rec == null || !Objects.equals(studentNo, rec.getStudentNo())
                        || !Objects.equals(courseCode, rec.getCourseCode())) {
                    continue;
                }
                if (Objects.equals(rec.getEvidenceVersion(), version.evidenceVersion())
                        && Objects.equals(rec.getGradeVersion(), version.gradeVersion())
                        && Objects.equals(rec.getRuleVersion(), RULE_VERSION)) {
                    if (rec.getKpId() != null) {
                        out.add(rec.getKpId());
                    }
                }
            }
        } catch (Exception e) {
            log.debug("Skip lookup ignored: {}", e.getMessage());
        }
        return out;
    }

    private GuideRecommendation findRecByComposite(String studentNo, String courseCode, String compositeVersion) {
        try {
            List<GuideRecommendation> list = recommendationMapper.selectList(
                    new LambdaQueryWrapper<GuideRecommendation>()
                            .eq(GuideRecommendation::getStudentNo, studentNo)
                            .eq(GuideRecommendation::getCourseCode, courseCode)
                            .eq(GuideRecommendation::getCompositeVersion, compositeVersion)
                            .orderByDesc(GuideRecommendation::getUpdatedAt)
                            .last("LIMIT 1"));
            return list == null || list.isEmpty() ? null : list.get(0);
        } catch (Exception e) {
            return null;
        }
    }

    private GuideRecommendation findRecById(String recId) {
        if (recId == null || recId.isBlank()) {
            return null;
        }
        return recommendationMapper.selectById(recId);
    }

    private List<GuideModels.FocusRecommendation> ruleFocusesFor(LoadedContext ctx, String recId) {
        List<GuideModels.FocusRecommendation> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (GuideModels.Candidate c : ctx.ranking().candidates()) {
            if (c == null || c.evidence() == null || !seen.add(c.evidence().kpId())) {
                continue;
            }
            out.add(actionResolver.resolve(recId, c, ctx.studyRead().snapshot(), ctx.asOf(), "rule", "pending"));
            if (out.size() >= 3) {
                break;
            }
        }
        return out;
    }

    private GuideModels.FocusRecommendation withRecState(GuideModels.FocusRecommendation ruleFocus,
                                                         GuideRecommendation rec) {
        String source = rec.getSource() == null ? "rule" : rec.getSource();
        if ("failed".equals(rec.getModelStatus()) && !"fallback".equals(source)) {
            source = "fallback";
        }
        return withStatus(ruleFocus, source, rec.getModelStatus(), rec.getModelHypothesis(), rec.getFailureCategory());
    }

    private String findNodeName(GuideModels.StudySnapshot study, String kpId) {
        if (study == null || kpId == null) {
            return null;
        }
        for (GuideModels.StudyNode n : study.nodes()) {
            if (n != null && kpId.equals(n.kpId())) {
                return n.name();
            }
        }
        return null;
    }

    private GuideModels.FocusRecommendation withStatus(GuideModels.FocusRecommendation base, String source,
                                                       String modelStatus, String hypothesis, String failureCategory) {
        return new GuideModels.FocusRecommendation(base.recId(), base.kpId(), base.kpName(), source, base.priority(),
                base.reason(), base.evidenceIds(), base.steps(), base.alternative(), base.check(), modelStatus,
                hypothesis, failureCategory);
    }

    private GuideModels.FocusRecommendation focusFromRec(GuideRecommendation rec, String kpName) {
        if (rec == null || rec.getStepsJson() == null || rec.getStepsJson().isBlank()) {
            return null;
        }
        try {
            List<GuideModels.ActionStep> steps = objectMapper.readValue(rec.getStepsJson(),
                    new TypeReference<List<GuideModels.ActionStep>>() {});
            GuideModels.AlternativeAction alt = rec.getAlternativeJson() == null || rec.getAlternativeJson().isBlank()
                    ? null : objectMapper.readValue(rec.getAlternativeJson(), GuideModels.AlternativeAction.class);
            List<String> evidenceIds = rec.getEvidenceIdsJson() == null || rec.getEvidenceIdsJson().isBlank()
                    ? List.of() : objectMapper.readValue(rec.getEvidenceIdsJson(), new TypeReference<List<String>>() {});
            return new GuideModels.FocusRecommendation(rec.getRecId(), rec.getKpId(),
                    kpName == null || kpName.isBlank() ? "知识点 " + rec.getKpId() : kpName,
                    rec.getSource() == null ? "rule" : rec.getSource(),
                    rec.getPriority() == null ? null : rec.getPriority().doubleValue(),
                    rec.getReason(), evidenceIds, steps, alt, rec.getCheckText(), rec.getModelStatus(),
                    rec.getModelHypothesis(), rec.getFailureCategory());
        } catch (Exception e) {
            return null;
        }
    }

    private String resolveKpName(String studentNo, String courseCode, String kpId) {
        if (kpId == null) {
            return null;
        }
        try {
            GuideStudyReader.ReadResult read = studyReader.read(studentNo, courseCode);
            if (read.available() && read.snapshot() != null) {
                for (GuideModels.StudyNode n : read.snapshot().nodes()) {
                    if (n != null && kpId.equals(n.kpId())) {
                        return n.name();
                    }
                }
            }
        } catch (Exception ignored) {
            // ignore
        }
        return null;
    }

    private void fillVersionFields(GuideRecommendation rec, GuideModels.VersionInfo version) {
        rec.setEvidenceVersion(version.evidenceVersion());
        rec.setGradeVersion(version.gradeVersion());
        rec.setRuleVersion(version.ruleVersion());
        rec.setFeedbackVersion(version.feedbackVersion());
        rec.setCompositeVersion(version.key());
    }

    private void fillFocusFields(GuideRecommendation rec, GuideModels.FocusRecommendation focus) {
        rec.setKpId(focus.kpId());
        rec.setReason(focus.reason());
        rec.setCheckText(focus.check());
        rec.setPriority(focus.priority() == null ? null : BigDecimal.valueOf(focus.priority()));
        rec.setEvidenceIdsJson(toJson(focus.evidenceIds()));
        rec.setStepsJson(toJson(focus.steps()));
        rec.setAlternativeJson(toJson(focus.alternative()));
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return null;
        }
    }

    private Set<String> allowedActionIds(GuideRecommendation rec) {
        Set<String> allowed = new LinkedHashSet<>();
        try {
            if (rec.getStepsJson() != null && !rec.getStepsJson().isBlank()) {
                List<GuideModels.ActionStep> steps = objectMapper.readValue(rec.getStepsJson(),
                        new TypeReference<List<GuideModels.ActionStep>>() {});
                for (GuideModels.ActionStep s : steps) {
                    if (s != null && s.stepId() != null) {
                        allowed.add(s.stepId());
                    }
                }
            }
        } catch (Exception ignored) {
            // ignore
        }
        if (rec.getAlternativeJson() != null && !rec.getAlternativeJson().isBlank()) {
            allowed.add("alt");
        }
        return allowed;
    }

    private Map<String, Object> sanitizedInput(LoadedContext ctx, List<GuideModels.FocusRecommendation> focuses) {
        GuideModels.FocusRecommendation focus = focuses.get(0);
        Set<String> allowed = new HashSet<>();
        for (var f : focuses) allowed.add(f.kpId());
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("courseCode", ctx.courseCode());
        input.put("targetKpId", focus.kpId());
        if (agenticClient.isLocalStudentMode()) {
            // 仅本机推理补充课程笔记，远端推荐只发送匿名统计量。
            ctx.studyRead().snapshot().nodes().stream().filter(n -> n != null && focus.kpId().equals(n.kpId()))
                    .map(GuideModels.StudyNode::description).filter(s -> s != null && !s.isBlank()).findFirst()
                    .ifPresent(s -> input.put("localNote", s.substring(0, Math.min(500, s.length()))));
        }
        Map<String, List<String>> prereqs = new LinkedHashMap<>();
        if (ctx.studyRead().snapshot() != null && ctx.studyRead().snapshot().edges() != null) {
            for (GuideModels.StudyEdge e : ctx.studyRead().snapshot().edges()) {
                if (e != null && e.from() != null && e.to() != null) {
                    String type = e.type() == null ? "prerequisite" : e.type().toLowerCase(Locale.ROOT);
                    if ("prerequisite".equals(type) || "prereq".equals(type)) {
                        prereqs.computeIfAbsent(e.from(), k -> new ArrayList<>()).add(e.to());
                    }
                }
            }
        }
        List<GuideModels.Candidate> candidates = ctx.ranking().candidates();
        List<Map<String, Object>> candidateList = new ArrayList<>();
        List<Map<String, Object>> actions = new ArrayList<>();
        for (GuideModels.Candidate c : candidates) {
            if (c == null || c.evidence() == null) {
                continue;
            }
            GuideModels.KpEvidence ev = c.evidence();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("kpId", ev.kpId());
            if (!allowed.contains(ev.kpId())) continue;
            item.put("scoreBasis", ev.scoreBasis());
            // 正式任务的得分和练习正确率分开，绝不以练习分覆盖教师发布的成绩。
            var published = ctx.assessment().results().stream().filter(r -> r != null && r.scorePct() != null
                    && r.kpIds() != null && r.kpIds().size() == 1 && r.kpIds().contains(ev.kpId())).toList();
            if (!published.isEmpty()) {
                item.put("courseScorePct", GuideSupport.round1(published.stream()
                        .mapToDouble(GuideModels.GradeRecord::scorePct).average().orElseThrow()));
            }
            item.put("resourceVisits", ev.kpBehaviors().stream().filter(b -> b.visits() != null)
                    .mapToInt(GuideModels.StudyBehavior::visits).sum());
            item.put("taskCount", ev.taskDenominator());
            item.put("category", c.category());
            item.put("priority", ev.priority());
            item.put("scorePct", ev.scorePct());
            item.put("sampleCount", ev.sampleCount());
            item.put("mastery", ev.mastery());
            item.put("importance", ev.importance());
            item.put("replayCount", ev.replayCount());
            item.put("backlogCount", ev.backlogCount());
            item.put("canDrill", ev.canDrill());
            item.put("evidenceIds", ev.evidenceIds());
            item.put("prerequisites", findPrereqs(ev.kpId(), prereqs));
            List<String> errorTags = new ArrayList<>();
            if (ev.scorePct() != null && ev.scorePct() < 60) {
                errorTags.add("score_low");
            }
            if (ev.mastery() != null && ev.mastery() < 60) {
                errorTags.add("mastery_low");
            }
            if (ev.replayCount() != null && ev.replayCount() > 0) {
                errorTags.add("video_replayed");
            }
            if (ev.backlogCount() != null && ev.backlogCount() > 0) {
                errorTags.add("task_backlog");
            }
            item.put("errorTags", errorTags);
            candidateList.add(item);
        }
        // 和实际送审的候选共用一份行动列表，排除学生刚跳过的点。
        for (GuideModels.FocusRecommendation f : focuses) {
            for (GuideModels.ActionStep s : f.steps()) {
                Map<String, Object> a = new LinkedHashMap<>();
                a.put("kpId", f.kpId());
                a.put("stepId", s.stepId());
                a.put("type", s.type());
                a.put("kind", s.kind());
                a.put("id", s.id());
                a.put("startSec", s.startSec());
                a.put("endSec", s.endSec());
                a.put("taskNo", s.taskNo());
                actions.add(a);
            }
            if (f.alternative() != null) {
                Map<String, Object> a = new LinkedHashMap<>();
                a.put("kpId", f.kpId());
                a.put("stepId", "alt");
                a.put("type", f.alternative().type());
                a.put("kind", f.alternative().kind());
                a.put("id", f.alternative().id());
                a.put("startSec", f.alternative().startSec());
                a.put("endSec", f.alternative().endSec());
                a.put("taskNo", f.alternative().taskNo());
                actions.add(a);
            }
        }
        input.put("candidates", candidateList);
        input.put("prerequisites", prereqs);
        input.put("actions", actions);
        return input;
    }

    private List<String> findPrereqs(String kpId, Map<String, List<String>> prereqsBySource) {
        List<String> out = new ArrayList<>();
        if (prereqsBySource != null) {
            prereqsBySource.forEach((from, tos) -> {
                if (tos != null && tos.contains(kpId)) {
                    out.add(from);
                }
            });
        }
        return out;
    }

    private GuideModels.ProgressSummary buildProgress(GuideModels.StudySnapshot study) {
        int total = 0;
        int mastered = 0;
        int evidenced = 0;
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("unknown", 0);
        counts.put("weak", 0);
        counts.put("learning", 0);
        counts.put("mastered", 0);
        Set<String> ids = new HashSet<>();
        for (GuideModels.StudyNode n : study.nodes()) {
            if (n == null || n.kpId() == null || !ids.add(n.kpId())) {
                continue;
            }
            total++;
            String state = GuideEvidenceAssembler.stateFromMastery(n.mastery());
            counts.merge(state, 1, Integer::sum);
            if (n.mastery() != null) {
                evidenced++;
            }
            if ("mastered".equals(state)) {
                mastered++;
            }
        }
        return new GuideModels.ProgressSummary(mastered, total, evidenced, true, null, null, counts);
    }

    private GuideModels.TaskCounts buildTaskCounts(GuideModels.StudySnapshot study) {
        List<GuideModels.StudyTask> tasks = validStudyTasks(study);
        int total = tasks.size();
        int done = 0;
        int pending = 0;
        int awaiting = 0;
        int returned = 0;
        int overdue = 0;
        for (GuideModels.StudyTask t : tasks) {
            String state = stateOfTask(t);
            switch (state) {
                case "completed", "done", "graded", "passed", "submitted" -> done++;
                default -> {
                }
            }
            switch (state) {
                case "submitted" -> awaiting++;
                case "pending" -> {
                    if (GuideEvidenceAssembler.isBacklog(t)) {
                        pending++;
                    }
                }
                case "returned" -> returned++;
                case "overdue" -> overdue++;
                default -> {
                }
            }
        }
        return new GuideModels.TaskCounts(total, done, pending, awaiting, returned, overdue);
    }

    private List<GuideModels.UrgentTask> buildUrgentTasks(GuideModels.StudySnapshot study, OffsetDateTime asOf) {
        List<GuideModels.StudyTask> tasks = validStudyTasks(study);
        List<GuideModels.StudyTask> urgent = tasks.stream()
                .filter(t -> Boolean.TRUE.equals(t.canSubmit()))
                .filter(t -> {
                    String s = stateOfTask(t);
                    return "pending".equals(s) || "returned".equals(s) || "overdue".equals(s);
                })
                .sorted(Comparator.comparing((GuideModels.StudyTask t) -> {
                    OffsetDateTime d = GuideSupport.parseOffset(t.deadline());
                    return d == null ? OffsetDateTime.MAX : d;
                }).thenComparing(t -> t.taskNo() == null ? "" : t.taskNo()))
                .limit(3)
                .toList();
        List<GuideModels.UrgentTask> out = new ArrayList<>();
        for (GuideModels.StudyTask t : urgent) {
            out.add(new GuideModels.UrgentTask(t.taskNo(), t.taskName(), stateOfTask(t), t.canSubmit(), t.deadline(),
                    t.kpIds()));
        }
        return out;
    }

    private List<GuideModels.StudyTask> validStudyTasks(GuideModels.StudySnapshot study) {
        Map<String, GuideModels.StudyTask> unique = new LinkedHashMap<>();
        if (study == null || study.tasks() == null) {
            return List.of();
        }
        for (GuideModels.StudyTask t : study.tasks()) {
            if (t == null || t.taskNo() == null) {
                continue;
            }
            String status = t.status() == null ? "" : t.status().toLowerCase(Locale.ROOT);
            if ("draft".equals(status) || "cancelled".equals(status)) {
                continue;
            }
            unique.putIfAbsent(t.taskNo(), t);
        }
        return new ArrayList<>(unique.values());
    }

    private String stateOfTask(GuideModels.StudyTask t) {
        return t == null || t.state() == null ? "" : t.state().toLowerCase(Locale.ROOT);
    }

    private List<GuideModels.TrendPoint> buildTrend(GuideModels.AssessmentSnapshot assessment) {
        if (assessment == null || assessment.results() == null) {
            return List.of();
        }
        List<GuideModels.GradeRecord> sorted = new ArrayList<>(assessment.results());
        sorted.sort(Comparator
                .comparing((GuideModels.GradeRecord r) -> GuideSupport.parseOffset(r.gradedAt()),
                        Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(r -> r.taskNo() == null ? "" : r.taskNo(), Comparator.naturalOrder()));
        if (sorted.size() > 7) {
            sorted = new ArrayList<>(sorted.subList(sorted.size() - 7, sorted.size()));
        }
        List<GuideModels.TrendPoint> out = new ArrayList<>();
        for (GuideModels.GradeRecord r : sorted) {
            Double pct = r.scorePct();
            if (pct == null && r.score() != null && r.maxScore() != null && r.maxScore() > 0) {
                pct = GuideSupport.round1(r.score() * 100.0 / r.maxScore());
            }
            out.add(new GuideModels.TrendPoint(r.taskNo(), r.taskName(), r.submissionId(), r.attemptNo(),
                    r.revision(), r.score(), r.maxScore(), pct, r.gradedAt(), r.kpIds(), r.feedback()));
        }
        return out;
    }

    private GuideModels.RecentChange buildRecentChange(String studentNo, String courseCode,
                                                       GuideModels.StudySnapshot study, OffsetDateTime asOf) {
        if (study != null && study.recentDrills() != null) {
            GuideModels.StudyDrill latest = study.recentDrills().stream()
                    .filter(d -> d != null && d.finishedAt() != null)
                    .max(Comparator.comparing(d -> {
                        OffsetDateTime t = GuideSupport.parseOffset(d.finishedAt());
                        return t == null ? OffsetDateTime.MIN : t;
                    }))
                    .orElse(study.recentDrills().isEmpty() ? null : study.recentDrills().get(0));
            if (latest != null) {
                String name = null;
                for (GuideModels.StudyNode n : study.nodes()) {
                    if (n != null && Objects.equals(n.kpId(), latest.kpId())) {
                        name = n.name();
                        break;
                    }
                }
                return new GuideModels.RecentChange(latest.attemptId(), latest.kpId(), name,
                        latest.correctCount(), latest.total(), latest.masteryBefore(), latest.masteryAfter(),
                        latest.finishedAt(), "drill");
            }
        }
        try {
            List<KnowledgeMasteryHistory> histories = historyMapper.selectList(
                    new LambdaQueryWrapper<KnowledgeMasteryHistory>()
                            .eq(KnowledgeMasteryHistory::getStudentNo, studentNo)
                            .eq(KnowledgeMasteryHistory::getCourseCode, courseCode)
                            .orderByDesc(KnowledgeMasteryHistory::getCreatedAt)
                            .last("LIMIT 1"));
            if (histories != null && !histories.isEmpty()) {
                KnowledgeMasteryHistory h = histories.get(0);
                String name = resolveKpName(studentNo, courseCode, h.getKnowledgePointId());
                return new GuideModels.RecentChange(h.getEvidenceId(), h.getKnowledgePointId(), name,
                        null, null, h.getBeforeScore(), h.getAfterScore(),
                        GuideSupport.formatTime(h.getCreatedAt()), "history");
            }
        } catch (Exception ignored) {
            // ignore
        }
        return null;
    }

    private GuideModels.SourceStatus modelStatusSource(GuideRecommendation rec) {
        if (agenticClient == null) {
            return new GuideModels.SourceStatus("model", "disabled", null, "模型客户端不可用");
        }
        if (agenticClient.isMockMode()) {
            return new GuideModels.SourceStatus("model", "mock", null, "mock 模式仅用于联调，不计为 AI 分析");
        }
        if (!agenticClient.isConfiguredForRealAi()) {
            return new GuideModels.SourceStatus("model", "disabled", null, "未配置真实模型");
        }
        if (rec == null) {
            return new GuideModels.SourceStatus("model", "ready", null, null);
        }
        return new GuideModels.SourceStatus("model", rec.getModelStatus() == null ? "ready" : rec.getModelStatus(),
                rec.getUpdatedAt() == null ? null : rec.getUpdatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                "failed".equals(rec.getModelStatus()) ? "模型生成失败，已保留规则建议" : null);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    private static Throwable unwrap(Throwable ex) {
        Throwable cur = ex;
        while (cur instanceof CompletionException && cur.getCause() != null) {
            cur = cur.getCause();
        }
        return cur;
    }
}
