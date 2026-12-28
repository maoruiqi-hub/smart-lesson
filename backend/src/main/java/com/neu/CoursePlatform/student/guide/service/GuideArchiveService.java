package com.neu.CoursePlatform.student.guide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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
import com.neu.CoursePlatform.student.guide.GuideArchiveModels;
import com.neu.CoursePlatform.student.guide.GuideModels;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 成长档案（角色资料）聚合服务。
 * 只读画像相关表（绝不调用 getOrCreateProfile），不调用模型、不发送任何数据到外部。
 * 数据库 LocalDateTime 统一按 Asia/Shanghai 解释，窗口为半开区间 [asOf-30d, asOf]。
 */
@Service
public class GuideArchiveService {

    private static final Logger log = LoggerFactory.getLogger(GuideArchiveService.class);
    private static final ZoneId CN_ZONE = ZoneId.of("Asia/Shanghai");
    private static final int MAX_EVIDENCE_ROWS = 5000;
    private static final int MAX_LEGACY_ROWS = 50;
    private static final int MAX_TIMELINE = 20;

    private final AssessmentGateway assessmentGateway;
    private final LearningTaskService learningTaskService;
    private final TaskSubmissionService submissionService;
    private final KnowledgePointMapper knowledgePointMapper;
    private final KnowledgeMasteryMapper masteryMapper;
    private final KnowledgeMasteryHistoryMapper masteryHistoryMapper;
    private final LearningAnswerEvidenceMapper answerEvidenceMapper;
    private final TaskAssignmentMapper taskAssignmentMapper;
    private final StudentTowerAttemptMapper towerAttemptMapper;
    private final StudentProfileMapper studentProfileMapper;
    private final AchievementMapper achievementMapper;
    private final GrowthHistoryMapper growthHistoryMapper;
    private final CompetencyScoreHistoryMapper competencyHistoryMapper;
    private final TierTitleEngine titleEngine;
    private Clock clock = Clock.system(CN_ZONE);

    public GuideArchiveService(AssessmentGateway assessmentGateway,
                               LearningTaskService learningTaskService,
                               TaskSubmissionService submissionService,
                               KnowledgePointMapper knowledgePointMapper,
                               KnowledgeMasteryMapper masteryMapper,
                               KnowledgeMasteryHistoryMapper masteryHistoryMapper,
                               LearningAnswerEvidenceMapper answerEvidenceMapper,
                               TaskAssignmentMapper taskAssignmentMapper,
                               StudentTowerAttemptMapper towerAttemptMapper,
                               StudentProfileMapper studentProfileMapper,
                               AchievementMapper achievementMapper,
                               GrowthHistoryMapper growthHistoryMapper,
                               CompetencyScoreHistoryMapper competencyHistoryMapper,
                               TierTitleEngine titleEngine) {
        this.assessmentGateway = assessmentGateway;
        this.learningTaskService = learningTaskService;
        this.submissionService = submissionService;
        this.knowledgePointMapper = knowledgePointMapper;
        this.masteryMapper = masteryMapper;
        this.masteryHistoryMapper = masteryHistoryMapper;
        this.answerEvidenceMapper = answerEvidenceMapper;
        this.taskAssignmentMapper = taskAssignmentMapper;
        this.towerAttemptMapper = towerAttemptMapper;
        this.studentProfileMapper = studentProfileMapper;
        this.achievementMapper = achievementMapper;
        this.growthHistoryMapper = growthHistoryMapper;
        this.competencyHistoryMapper = competencyHistoryMapper;
        this.titleEngine = titleEngine == null ? new TierTitleEngine() : titleEngine;
    }

    public void setClock(Clock clock) {
        this.clock = clock == null ? Clock.system(CN_ZONE) : clock;
    }

    public GuideArchiveModels.ArchiveResponse archive(String studentNo, String courseCode) {
        OffsetDateTime asOf = OffsetDateTime.now(clock);
        OffsetDateTime windowStart = asOf.minusDays(GuideArchiveMetrics.WINDOW_DAYS);
        LocalDateTime windowStartLocal = toLocal(windowStart);
        LocalDateTime asOfLocal = toLocal(asOf);
        List<GuideModels.SourceStatus> sourceStatus = new ArrayList<>();
        List<String> learningUnavailable = new ArrayList<>();
        boolean submissionsAvailable = true;

        // ---- 知识点 ----
        List<KnowledgePoint> points = new ArrayList<>();
        try {
            List<KnowledgePoint> rows = knowledgePointMapper.selectList(
                    new LambdaQueryWrapper<KnowledgePoint>().eq(KnowledgePoint::getCourseCode, courseCode));
            if (rows != null) points.addAll(rows);
        } catch (Exception e) {
            learningUnavailable.add("知识点");
            log.debug("Archive 知识点 read failed: {}", e.getMessage());
        }
        Map<String, String> kpNames = new HashMap<>();
        for (KnowledgePoint kp : points) {
            if (kp != null && kp.getKnowledgePointId() != null) {
                kpNames.put(kp.getKnowledgePointId(), kp.getName());
            }
        }

        // ---- 任务与提交 ----
        Map<String, LearningTask> taskByNo = new HashMap<>();
        try {
            List<LearningTask> tasks = learningTaskService.listByCourseCode(courseCode);
            if (tasks != null) {
                for (LearningTask t : tasks) {
                    if (t != null && t.getTaskNo() != null) taskByNo.put(t.getTaskNo(), t);
                }
            }
        } catch (Exception e) {
            learningUnavailable.add("任务");
            log.debug("Archive 任务 read failed: {}", e.getMessage());
        }
        List<TaskAssignment> assignments = new ArrayList<>();
        try {
            List<TaskAssignment> rows = taskAssignmentMapper.selectList(
                    new LambdaQueryWrapper<TaskAssignment>()
                            .eq(TaskAssignment::getStudentNo, studentNo)
                            .eq(TaskAssignment::getCourseCode, courseCode));
            if (rows != null) assignments.addAll(rows);
        } catch (Exception e) {
            learningUnavailable.add("任务分配");
            log.debug("Archive 任务分配 read failed: {}", e.getMessage());
        }
        List<TaskSubmission> submissions = new ArrayList<>();
        try {
            List<TaskSubmission> rows = submissionService.listByStudentNoAndCourse(studentNo, courseCode);
            if (rows != null) submissions.addAll(rows);
        } catch (Exception e) {
            submissionsAvailable = false;
            learningUnavailable.add("提交记录");
            log.debug("Archive 提交记录 read failed: {}", e.getMessage());
        }

        // ---- 答题证据 ----
        List<LearningAnswerEvidence> answers = new ArrayList<>();
        try {
            List<LearningAnswerEvidence> rows = answerEvidenceMapper.selectList(
                    new LambdaQueryWrapper<LearningAnswerEvidence>()
                            .eq(LearningAnswerEvidence::getStudentNo, studentNo)
                            .eq(LearningAnswerEvidence::getCourseCode, courseCode)
                            .ge(LearningAnswerEvidence::getAnsweredAt, windowStartLocal)
                            .le(LearningAnswerEvidence::getAnsweredAt, asOfLocal)
                            .orderByAsc(LearningAnswerEvidence::getAnsweredAt)
                            .last("LIMIT " + MAX_EVIDENCE_ROWS));
            if (rows != null) answers.addAll(rows);
        } catch (Exception e) {
            learningUnavailable.add("答题证据");
            log.debug("Archive 答题证据 read failed: {}", e.getMessage());
        }
        LocalDateTime earliestAnswerAt = null;
        try {
            List<LearningAnswerEvidence> firstRows = answerEvidenceMapper.selectList(
                    new LambdaQueryWrapper<LearningAnswerEvidence>()
                            .eq(LearningAnswerEvidence::getStudentNo, studentNo)
                            .eq(LearningAnswerEvidence::getCourseCode, courseCode)
                            .isNotNull(LearningAnswerEvidence::getAnsweredAt)
                            .orderByAsc(LearningAnswerEvidence::getAnsweredAt)
                            .last("LIMIT 1"));
            if (firstRows != null && !firstRows.isEmpty() && firstRows.get(0) != null) {
                earliestAnswerAt = firstRows.get(0).getAnsweredAt();
            }
        } catch (Exception e) {
            log.debug("Archive earliest answer read failed: {}", e.getMessage());
        }

        // ---- 掌握度与掌握历史 ----
        List<KnowledgeMastery> masteries = new ArrayList<>();
        try {
            List<KnowledgeMastery> rows = masteryMapper.selectList(
                    new LambdaQueryWrapper<KnowledgeMastery>()
                            .eq(KnowledgeMastery::getStudentNo, studentNo)
                            .eq(KnowledgeMastery::getCourseCode, courseCode));
            if (rows != null) masteries.addAll(rows);
        } catch (Exception e) {
            learningUnavailable.add("掌握度");
            log.debug("Archive 掌握度 read failed: {}", e.getMessage());
        }
        List<KnowledgeMasteryHistory> masteryHistory = new ArrayList<>();
        try {
            List<KnowledgeMasteryHistory> rows = masteryHistoryMapper.selectList(
                    new LambdaQueryWrapper<KnowledgeMasteryHistory>()
                            .eq(KnowledgeMasteryHistory::getStudentNo, studentNo)
                            .eq(KnowledgeMasteryHistory::getCourseCode, courseCode)
                            .ge(KnowledgeMasteryHistory::getCreatedAt, windowStartLocal)
                            .le(KnowledgeMasteryHistory::getCreatedAt, asOfLocal)
                            .orderByAsc(KnowledgeMasteryHistory::getCreatedAt)
                            .last("LIMIT " + MAX_EVIDENCE_ROWS));
            if (rows != null) masteryHistory.addAll(rows);
        } catch (Exception e) {
            learningUnavailable.add("掌握历史");
            log.debug("Archive 掌握历史 read failed: {}", e.getMessage());
        }

        // ---- 塔图通关时间（活跃日与时间线） ----
        List<StudentTowerAttempt> attempts = new ArrayList<>();
        try {
            List<StudentTowerAttempt> rows = towerAttemptMapper.selectList(
                    new LambdaQueryWrapper<StudentTowerAttempt>()
                            .eq(StudentTowerAttempt::getStudentNo, studentNo)
                            .eq(StudentTowerAttempt::getCourseCode, courseCode)
                            .ge(StudentTowerAttempt::getFinishedAt, windowStartLocal)
                            .le(StudentTowerAttempt::getFinishedAt, asOfLocal)
                            .last("LIMIT " + MAX_EVIDENCE_ROWS));
            if (rows != null) attempts.addAll(rows);
        } catch (Exception e) {
            learningUnavailable.add("塔图记录");
            log.debug("Archive 塔图记录 read failed: {}", e.getMessage());
        }

        // ---- 正式成绩 ----
        GuideModels.AssessmentSnapshot assessment = null;
        try {
            assessment = assessmentGateway.fetch(studentNo, courseCode, asOf);
        } catch (Exception e) {
            learningUnavailable.add("成绩");
            log.debug("Archive 成绩 read failed: {}", e.getMessage());
        }
        if (assessment != null) {
            sourceStatus.add(new GuideModels.SourceStatus(assessment.source(), assessment.sourceStatus(),
                    assessment.updatedAt(), assessment.message()));
        } else {
            sourceStatus.add(new GuideModels.SourceStatus("assessment", "unavailable", null, "成绩服务暂不可用"));
        }

        List<GuideArchiveMetrics.GradeFact> gradeFacts = new ArrayList<>();
        if (assessment != null && assessment.results() != null) {
            for (GuideModels.GradeRecord g : assessment.results()) {
                if (g == null || !g.published()) continue;
                Double pct = validPct(g);
                if (pct == null) continue;
                gradeFacts.add(new GuideArchiveMetrics.GradeFact(g.taskNo(), pct,
                        GuideSupport.parseOffset(g.gradedAt()), true));
            }
        }

        LocalDateTime earliestActivityLocal = earliestAnswerAt;
        for (TaskSubmission sub : submissions) {
            if (sub == null || sub.getSubmitTime() == null) continue;
            if (earliestActivityLocal == null || sub.getSubmitTime().isBefore(earliestActivityLocal)) {
                earliestActivityLocal = sub.getSubmitTime();
            }
        }
        OffsetDateTime earliestActivity = toOffset(earliestActivityLocal);
        GuideArchiveMetrics.Facts facts = new GuideArchiveMetrics.Facts(
                taskOpportunities(assignments, taskByNo),
                submissionFacts(submissions),
                answerFacts(answers),
                masteryFacts(masteries),
                masteryHistoryFacts(masteryHistory),
                gradeFacts,
                towerFinishFacts(attempts),
                points.size(),
                submissionsAvailable,
                earliestActivity);

        List<GuideArchiveModels.DimensionView> dimensions = GuideArchiveMetrics.dimensions(facts, asOf);
        GuideArchiveModels.ArchiveSummary summary = GuideArchiveMetrics.summarize(facts, asOf);

        // ---- 旧画像只读区（不创建画像；列类型为 VARCHAR，直接按会话/参数原始字符串绑定，保留前导零身份） ----
        List<Achievement> achievements = new ArrayList<>();
        List<GrowthHistory> growthRows = new ArrayList<>();
        List<CompetencyScoreHistory> competencyRows = new ArrayList<>();
        GuideArchiveModels.RoleView role = null;
        String profileMessage = null;
        String achievementsMessage = null;
        String growthMessage = null;
        String competencyMessage = null;
        boolean profileFailed = false;
        try {
            // 旧画像表 student_no/course_code 为 VARCHAR：只投影业务列，避免实体 Integer 标识列映射字母编号失败
            List<StudentProfile> profiles = studentProfileMapper.selectList(
                    new QueryWrapper<StudentProfile>()
                            .select("level", "exp", "coins", "hp", "atk", "def", "energy", "status")
                            .eq("student_no", studentNo)
                            .eq("course_code", courseCode)
                            .last("LIMIT 1"));
            StudentProfile profile = profiles == null || profiles.isEmpty() ? null : profiles.get(0);
            if (profile != null) {
                role = roleView(profile, achievementsCount(studentNo, courseCode));
            } else {
                profileMessage = "暂无角色档案";
            }
        } catch (Exception e) {
            profileFailed = true;
            profileMessage = "角色档案暂不可用";
            log.debug("Archive profile read failed: {}", e.getMessage());
        }
        try {
            List<Achievement> rows = achievementMapper.selectList(
                    new QueryWrapper<Achievement>()
                            .select("id", "achievement_type", "badge_code", "name", "description", "earned_at")
                            .eq("student_no", studentNo)
                            .eq("course_code", courseCode)
                            .orderByDesc("earned_at")
                            .last("LIMIT " + MAX_LEGACY_ROWS));
            if (rows != null) achievements.addAll(rows);
        } catch (Exception e) {
            achievementsMessage = "成就暂不可用";
            log.debug("Archive achievements read failed: {}", e.getMessage());
        }
        try {
            List<GrowthHistory> rows = growthHistoryMapper.selectList(
                    new QueryWrapper<GrowthHistory>()
                            .select("id", "amount", "type", "source", "source_id", "created_at")
                            .eq("student_no", studentNo)
                            .eq("course_code", courseCode)
                            .orderByDesc("created_at")
                            .last("LIMIT " + MAX_LEGACY_ROWS));
            if (rows != null) growthRows.addAll(rows);
        } catch (Exception e) {
            growthMessage = "成长流水暂不可用";
            log.debug("Archive growth history read failed: {}", e.getMessage());
        }
        try {
            List<CompetencyScoreHistory> rows = competencyHistoryMapper.selectList(
                    new QueryWrapper<CompetencyScoreHistory>()
                            .select("id", "ability_point_id", "old_score", "new_score", "change_reason", "changed_at")
                            .eq("student_no", studentNo)
                            .eq("course_code", courseCode)
                            .orderByDesc("changed_at")
                            .last("LIMIT " + MAX_LEGACY_ROWS));
            if (rows != null) competencyRows.addAll(rows);
        } catch (Exception e) {
            competencyMessage = "能力变化暂不可用";
            log.debug("Archive competency history read failed: {}", e.getMessage());
        }
        sourceStatus.add(new GuideModels.SourceStatus("profile", profileFailed ? "unavailable" : "ok", null,
                profileMessage));
        sourceStatus.add(new GuideModels.SourceStatus("achievements",
                achievementsMessage != null ? "unavailable" : "ok", null, achievementsMessage));
        sourceStatus.add(new GuideModels.SourceStatus("growthHistory",
                growthMessage != null ? "unavailable" : "ok", null, growthMessage));
        sourceStatus.add(new GuideModels.SourceStatus("competencyHistory",
                competencyMessage != null ? "unavailable" : "ok", null, competencyMessage));
        if (!learningUnavailable.isEmpty()) {
            sourceStatus.add(new GuideModels.SourceStatus("learning", "unavailable", null,
                    "部分学习数据暂不可用：" + String.join("、", learningUnavailable)));
        } else {
            sourceStatus.add(new GuideModels.SourceStatus("learning", "ok", null, null));
        }

        List<GuideArchiveModels.AchievementView> achievementViews = achievements.stream()
                .filter(Objects::nonNull)
                .map(a -> new GuideArchiveModels.AchievementView(a.getId(), a.getName(), a.getDescription(),
                        a.getAchievementType(), a.getBadgeCode(), GuideSupport.formatTime(toOffset(a.getEarnedAt()))))
                .toList();
        List<GuideArchiveModels.GrowthRecordView> growthViews = growthRows.stream()
                .filter(Objects::nonNull)
                .map(g -> new GuideArchiveModels.GrowthRecordView(g.getType(), g.getAmount(), g.getSource(),
                        g.getSourceId(), GuideSupport.formatTime(toOffset(g.getCreatedAt()))))
                .toList();
        List<GuideArchiveModels.CompetencyChangeView> competencyViews = competencyRows.stream()
                .filter(Objects::nonNull)
                .map(c -> new GuideArchiveModels.CompetencyChangeView(c.getAbilityPointId(), c.getOldScore(),
                        c.getNewScore(), c.getChangeReason(), GuideSupport.formatTime(toOffset(c.getChangedAt()))))
                .toList();

        List<GuideArchiveModels.TimelineEvent> timeline = buildTimeline(kpNames, taskByNo, submissions,
                masteryHistory, achievements);

        return new GuideArchiveModels.ArchiveResponse(courseCode, GuideSupport.formatTime(asOf),
                GuideArchiveMetrics.WINDOW_DAYS, GuideArchiveMetrics.FORMULA_VERSION, role, summary, dimensions,
                achievementViews, timeline, growthViews, competencyViews, sourceStatus);
    }

    private int achievementsCount(String studentNo, String courseCode) {
        try {
            List<Achievement> rows = achievementMapper.selectList(
                    new QueryWrapper<Achievement>()
                            .select("id")
                            .eq("student_no", studentNo)
                            .eq("course_code", courseCode));
            return rows == null ? 0 : (int) rows.stream().filter(Objects::nonNull).count();
        } catch (Exception e) {
            return 0;
        }
    }

    private GuideArchiveModels.RoleView roleView(StudentProfile p, int badgeCount) {
        int level = p.getLevel() == null ? 1 : p.getLevel();
        int exp = p.getExp() == null ? 0 : p.getExp();
        return new GuideArchiveModels.RoleView(level, levelName(level),
                titleEngine.getTitle(level, 0, badgeCount), exp, nextLevelExp(exp),
                p.getCoins(), p.getHp(), p.getAtk(), p.getDef(), p.getEnergy(), p.getStatus());
    }

    private static String levelName(int level) {
        return switch (level) {
            case 5 -> "精通";
            case 4 -> "熟练";
            case 3 -> "中级";
            case 2 -> "初级";
            default -> "入门";
        };
    }

    private static Integer nextLevelExp(int exp) {
        if (exp >= 2000) return null;
        if (exp >= 1000) return 2000;
        if (exp >= 500) return 1000;
        if (exp >= 200) return 500;
        return 200;
    }

    private List<GuideArchiveMetrics.TaskOpportunity> taskOpportunities(List<TaskAssignment> assignments,
                                                                       Map<String, LearningTask> taskByNo) {
        List<GuideArchiveMetrics.TaskOpportunity> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (TaskAssignment a : assignments) {
            if (a == null || a.getTaskNo() == null || !seen.add(a.getTaskNo())) continue;
            String status = a.getStatus() == null ? "" : a.getStatus().toLowerCase();
            if ("cancelled".equals(status)) continue;
            LearningTask task = taskByNo.get(a.getTaskNo());
            if (task == null) continue;
            String taskStatus = task.getStatus() == null ? "" : task.getStatus().toLowerCase();
            if ("draft".equals(taskStatus) || "cancelled".equals(taskStatus)) continue;
            out.add(new GuideArchiveMetrics.TaskOpportunity(a.getTaskNo(), toOffset(task.getDeadline()),
                    "closed".equals(taskStatus)));
        }
        return out;
    }

    private List<GuideArchiveMetrics.SubmissionFact> submissionFacts(List<TaskSubmission> submissions) {
        List<GuideArchiveMetrics.SubmissionFact> out = new ArrayList<>();
        for (TaskSubmission s : submissions) {
            if (s == null) continue;
            out.add(new GuideArchiveMetrics.SubmissionFact(s.getTaskNo(), toOffset(s.getSubmitTime()),
                    s.getAttemptNumber(), s.getStatus()));
        }
        return out;
    }

    private List<GuideArchiveMetrics.AnswerFact> answerFacts(List<LearningAnswerEvidence> answers) {
        List<GuideArchiveMetrics.AnswerFact> out = new ArrayList<>();
        for (LearningAnswerEvidence a : answers) {
            if (a == null) continue;
            out.add(new GuideArchiveMetrics.AnswerFact(a.getQuestionId(), a.getKnowledgePointId(),
                    toOffset(a.getAnsweredAt()), a.getCorrect(), a.getFirstAttempt()));
        }
        return out;
    }

    private List<GuideArchiveMetrics.MasteryFact> masteryFacts(List<KnowledgeMastery> masteries) {
        List<GuideArchiveMetrics.MasteryFact> out = new ArrayList<>();
        for (KnowledgeMastery m : masteries) {
            if (m == null) continue;
            out.add(new GuideArchiveMetrics.MasteryFact(m.getKnowledgePointId(), m.getMasteryScore()));
        }
        return out;
    }

    private List<GuideArchiveMetrics.MasteryHistoryFact> masteryHistoryFacts(List<KnowledgeMasteryHistory> rows) {
        List<GuideArchiveMetrics.MasteryHistoryFact> out = new ArrayList<>();
        for (KnowledgeMasteryHistory h : rows) {
            if (h == null) continue;
            out.add(new GuideArchiveMetrics.MasteryHistoryFact(h.getKnowledgePointId(), h.getBeforeScore(),
                    h.getAfterScore(), toOffset(h.getCreatedAt())));
        }
        return out;
    }

    private List<OffsetDateTime> towerFinishFacts(List<StudentTowerAttempt> attempts) {
        List<OffsetDateTime> out = new ArrayList<>();
        for (StudentTowerAttempt a : attempts) {
            if (a != null && a.getFinishedAt() != null) out.add(toOffset(a.getFinishedAt()));
        }
        return out;
    }

    private Double validPct(GuideModels.GradeRecord g) {
        if (g.score() != null && g.maxScore() != null && g.maxScore() > 0) {
            double computed = GuideSupport.round1(g.score() * 100.0 / g.maxScore());
            if (computed < 0 || computed > 100) return null;
            if (g.scorePct() != null && Math.abs(computed - g.scorePct()) > 0.5) {
                return computed;
            }
            return computed;
        }
        if (g.scorePct() == null) return null;
        if (g.scorePct() < 0 || g.scorePct() > 100) return null;
        return g.scorePct();
    }

    private List<GuideArchiveModels.TimelineEvent> buildTimeline(Map<String, String> kpNames,
                                                                 Map<String, LearningTask> taskByNo,
                                                                 List<TaskSubmission> submissions,
                                                                 List<KnowledgeMasteryHistory> masteryHistory,
                                                                 List<Achievement> achievements) {
        List<GuideArchiveModels.TimelineEvent> events = new ArrayList<>();
        for (KnowledgeMasteryHistory h : masteryHistory) {
            if (h == null || h.getBeforeScore() == null || h.getAfterScore() == null) continue;
            if (h.getAfterScore() <= h.getBeforeScore()) continue;
            String kpName = kpNames.getOrDefault(h.getKnowledgePointId(),
                    h.getKnowledgePointId() == null ? "知识点" : "知识点 " + h.getKnowledgePointId());
            String key = h.getHistoryId() != null ? "mastery:" + h.getHistoryId()
                    : "mastery:" + h.getKnowledgePointId() + ":" + h.getCreatedAt();
            events.add(new GuideArchiveModels.TimelineEvent("mastery_up",
                    kpName + " 掌握度 " + h.getBeforeScore() + " → " + h.getAfterScore(),
                    "练习后提升", GuideSupport.formatTime(h.getCreatedAt()), h.getKnowledgePointId(), key));
        }
        Set<String> seenSubmissions = new HashSet<>();
        for (TaskSubmission s : submissions) {
            if (s == null || s.getSubmitTime() == null) continue;
            String status = s.getStatus() == null ? "" : s.getStatus().toLowerCase();
            if ("superseded".equals(status)) continue;
            String taskName = taskByNo.get(s.getTaskNo()) != null && taskByNo.get(s.getTaskNo()).getTaskName() != null
                    ? taskByNo.get(s.getTaskNo()).getTaskName() : "任务 " + s.getTaskNo();
            String type;
            String title;
            String detail;
            if ("returned".equals(status)) {
                type = "task_returned";
                title = "任务被退回：" + taskName;
                detail = "按反馈修改后可重新提交";
            } else if ("submitted".equals(status) || "graded".equals(status)) {
                type = "task_submit";
                title = "提交任务：" + taskName;
                detail = "graded".equals(status) ? (s.getScore() == null ? "已批改" : "已批改：" + s.getScore() + " 分") : "待批改";
            } else {
                continue;
            }
            String key = "task:" + (s.getSubmissionId() != null ? s.getSubmissionId()
                    : s.getTaskNo() + ":" + s.getSubmitTime());
            if (!seenSubmissions.add(key)) continue;
            events.add(new GuideArchiveModels.TimelineEvent(type, title, detail,
                    GuideSupport.formatTime(s.getSubmitTime()), null, key));
        }
        for (Achievement a : achievements) {
            if (a == null || a.getEarnedAt() == null) continue;
            String key = "achievement:" + (a.getId() != null ? a.getId() : a.getName() + ":" + a.getEarnedAt());
            events.add(new GuideArchiveModels.TimelineEvent("achievement", "获得成就：" + a.getName(),
                    a.getDescription(), GuideSupport.formatTime(toOffset(a.getEarnedAt())), null, key));
        }
        events.sort(Comparator.comparing((GuideArchiveModels.TimelineEvent e) -> {
            OffsetDateTime t = GuideSupport.parseOffset(e.occurredAt());
            return t == null ? OffsetDateTime.MIN : t;
        }).reversed());
        List<GuideArchiveModels.TimelineEvent> out = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (GuideArchiveModels.TimelineEvent e : events) {
            if (keys.add(e.dedupeKey())) {
                out.add(e);
                if (out.size() >= MAX_TIMELINE) break;
            }
        }
        return out;
    }

    private OffsetDateTime toOffset(LocalDateTime time) {
        return time == null ? null : time.atZone(CN_ZONE).toOffsetDateTime();
    }

    private OffsetDateTime toOffset(java.util.Date date) {
        return date == null ? null : date.toInstant().atZone(CN_ZONE).toOffsetDateTime();
    }

    private LocalDateTime toLocal(OffsetDateTime time) {
        return time.atZoneSameInstant(CN_ZONE).toLocalDateTime();
    }
}
