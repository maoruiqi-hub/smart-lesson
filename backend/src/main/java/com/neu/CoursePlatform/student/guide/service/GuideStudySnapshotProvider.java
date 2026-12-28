package com.neu.CoursePlatform.student.guide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.entity.AbilityKnowledgePoint;
import com.neu.CoursePlatform.entity.AbilityPoint;
import com.neu.CoursePlatform.entity.CourseResource;
import com.neu.CoursePlatform.entity.KnowledgeMastery;
import com.neu.CoursePlatform.entity.KnowledgePoint;
import com.neu.CoursePlatform.entity.KnowledgeRelation;
import com.neu.CoursePlatform.entity.LearningTask;
import com.neu.CoursePlatform.entity.TaskAssignment;
import com.neu.CoursePlatform.entity.TaskSubmission;
import com.neu.CoursePlatform.mapper.AbilityKnowledgePointMapper;
import com.neu.CoursePlatform.mapper.AbilityPointMapper;
import com.neu.CoursePlatform.mapper.CourseResourceMapper;
import com.neu.CoursePlatform.mapper.KnowledgeMasteryMapper;
import com.neu.CoursePlatform.mapper.KnowledgePointMapper;
import com.neu.CoursePlatform.mapper.KnowledgeRelationMapper;
import com.neu.CoursePlatform.mapper.TaskAssignmentMapper;
import com.neu.CoursePlatform.service.LearningTaskService;
import com.neu.CoursePlatform.service.TaskSubmissionService;
import com.neu.CoursePlatform.student.guide.GuideModels;
import org.springframework.stereotype.Component;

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
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 当前分支的 t62StudyV1 默认快照生产者（只读聚合既有表），供 GuideStudyReader 在 A/B 快照 Bean 缺失时兜底。
 * 若部署环境存在 @Qualifier("t62StudyV1") Bean，GuideStudyReader 优先使用该 Bean。
 * 不伪造行为采集：behavior 固定为 null（未采集），recentDrills 为空数组。
 */
@Component
public class GuideStudySnapshotProvider {

    private static final ZoneId CN_ZONE = ZoneId.of("Asia/Shanghai");

    private final KnowledgePointMapper knowledgePointMapper;
    private final KnowledgeRelationMapper knowledgeRelationMapper;
    private final KnowledgeMasteryMapper masteryMapper;
    private final AbilityPointMapper abilityPointMapper;
    private final AbilityKnowledgePointMapper abilityKnowledgePointMapper;
    private final CourseResourceMapper courseResourceMapper;
    private final TaskAssignmentMapper taskAssignmentMapper;
    private final LearningTaskService learningTaskService;
    private final TaskSubmissionService submissionService;
    private final ObjectMapper objectMapper;
    private Clock clock = Clock.system(CN_ZONE);

    public GuideStudySnapshotProvider(KnowledgePointMapper knowledgePointMapper,
                                      KnowledgeRelationMapper knowledgeRelationMapper,
                                      KnowledgeMasteryMapper masteryMapper,
                                      AbilityPointMapper abilityPointMapper,
                                      AbilityKnowledgePointMapper abilityKnowledgePointMapper,
                                      CourseResourceMapper courseResourceMapper,
                                      TaskAssignmentMapper taskAssignmentMapper,
                                      LearningTaskService learningTaskService,
                                      TaskSubmissionService submissionService,
                                      ObjectMapper objectMapper) {
        this.knowledgePointMapper = knowledgePointMapper;
        this.knowledgeRelationMapper = knowledgeRelationMapper;
        this.masteryMapper = masteryMapper;
        this.abilityPointMapper = abilityPointMapper;
        this.abilityKnowledgePointMapper = abilityKnowledgePointMapper;
        this.courseResourceMapper = courseResourceMapper;
        this.taskAssignmentMapper = taskAssignmentMapper;
        this.learningTaskService = learningTaskService;
        this.submissionService = submissionService;
        this.objectMapper = objectMapper;
    }

    public void setClock(Clock clock) {
        this.clock = clock == null ? Clock.system(CN_ZONE) : clock;
    }

    public JsonNode snapshotJson(String studentNo, String courseCode) {
        LocalDateTime nowLocal = LocalDateTime.now(clock);
        List<KnowledgePoint> points = safe(() -> knowledgePointMapper.selectList(
                new LambdaQueryWrapper<KnowledgePoint>().eq(KnowledgePoint::getCourseCode, courseCode)));
        List<KnowledgeRelation> relations = safe(() -> knowledgeRelationMapper.selectList(
                new LambdaQueryWrapper<KnowledgeRelation>().eq(KnowledgeRelation::getCourseCode, courseCode)));
        List<KnowledgeMastery> masteries = safe(() -> masteryMapper.selectList(
                new LambdaQueryWrapper<KnowledgeMastery>()
                        .eq(KnowledgeMastery::getStudentNo, studentNo)
                        .eq(KnowledgeMastery::getCourseCode, courseCode)));
        Map<String, Integer> masteryByKp = new HashMap<>();
        for (KnowledgeMastery m : masteries) {
            if (m != null && m.getKnowledgePointId() != null) {
                masteryByKp.putIfAbsent(m.getKnowledgePointId(), m.getMasteryScore());
            }
        }

        List<GuideModels.StudyNode> nodes = new ArrayList<>();
        StringBuilder graphDigest = new StringBuilder("nodes:");
        for (KnowledgePoint kp : points) {
            if (kp == null || kp.getKnowledgePointId() == null) continue;
            String id = kp.getKnowledgePointId();
            nodes.add(new GuideModels.StudyNode(id, kp.getName(), masteryByKp.get(id), kp.getImportance(), true));
            graphDigest.append(id).append('|').append(kp.getName()).append('|').append(kp.getImportance()).append(';');
        }
        List<GuideModels.StudyEdge> edges = new ArrayList<>();
        graphDigest.append("edges:");
        for (KnowledgeRelation r : relations) {
            if (r == null || r.getFromKnowledgePointId() == null || r.getToKnowledgePointId() == null) continue;
            String type = r.getRelationType() == null || r.getRelationType().isBlank()
                    ? "prerequisite" : r.getRelationType();
            edges.add(new GuideModels.StudyEdge(r.getFromKnowledgePointId(), r.getToKnowledgePointId(), type));
            graphDigest.append(r.getFromKnowledgePointId()).append('>').append(r.getToKnowledgePointId())
                    .append(':').append(type).append(';');
        }

        List<AbilityPoint> abilityPoints = safe(() -> abilityPointMapper.selectList(
                new LambdaQueryWrapper<AbilityPoint>().eq(AbilityPoint::getCourseCode, courseCode)));
        List<AbilityKnowledgePoint> abilityLinks = new ArrayList<>();
        if (!abilityPoints.isEmpty()) {
            Set<String> abilityIds = new HashSet<>();
            for (AbilityPoint ap : abilityPoints) {
                if (ap != null && ap.getAbilityPointId() != null) abilityIds.add(ap.getAbilityPointId());
            }
            if (!abilityIds.isEmpty()) {
                abilityLinks = safe(() -> abilityKnowledgePointMapper.selectList(
                        new LambdaQueryWrapper<AbilityKnowledgePoint>()
                                .in(AbilityKnowledgePoint::getAbilityPointId, abilityIds)));
            }
        }
        Map<String, List<String>> kpByAbility = new HashMap<>();
        for (AbilityKnowledgePoint link : abilityLinks) {
            if (link == null || link.getAbilityPointId() == null || link.getKnowledgePointId() == null) continue;
            kpByAbility.computeIfAbsent(link.getAbilityPointId(), k -> new ArrayList<>())
                    .add(link.getKnowledgePointId());
        }
        List<GuideModels.StudyAbility> abilities = new ArrayList<>();
        for (AbilityPoint ap : abilityPoints) {
            if (ap == null || ap.getAbilityPointId() == null) continue;
            abilities.add(new GuideModels.StudyAbility(ap.getAbilityPointId(), ap.getName(),
                    kpByAbility.getOrDefault(ap.getAbilityPointId(), List.of())));
        }

        List<CourseResource> resources = safe(() -> courseResourceMapper.selectList(
                new LambdaQueryWrapper<CourseResource>().eq(CourseResource::getCourseCode, courseCode)));
        List<GuideModels.StudyResource> studyResources = new ArrayList<>();
        graphDigest.append("resources:");
        for (CourseResource r : resources) {
            if (r == null || r.getResourceId() == null) continue;
            String media = mediaOf(r.getResourceType());
            boolean openable = (r.getFileUrl() != null && !r.getFileUrl().isBlank())
                    || (r.getPreviewFileUrl() != null && !r.getPreviewFileUrl().isBlank());
            List<String> kpIds = r.getKnowledgePointId() == null || r.getKnowledgePointId().isBlank()
                    ? List.of() : List.of(r.getKnowledgePointId());
            studyResources.add(new GuideModels.StudyResource("upload", r.getResourceId(), r.getTitle(), media,
                    kpIds, null, null, null, openable));
            graphDigest.append(r.getResourceId()).append('|').append(r.getTitle()).append(';');
        }

        // ---- 任务 ----
        List<TaskAssignment> assignments = safe(() -> taskAssignmentMapper.selectList(
                new LambdaQueryWrapper<TaskAssignment>()
                        .eq(TaskAssignment::getStudentNo, studentNo)
                        .eq(TaskAssignment::getCourseCode, courseCode)));
        Set<String> assignedTaskNos = new HashSet<>();
        for (TaskAssignment a : assignments) {
            if (a == null || a.getTaskNo() == null) continue;
            if ("cancelled".equalsIgnoreCase(a.getStatus())) continue;
            assignedTaskNos.add(a.getTaskNo());
        }
        List<LearningTask> allTasks = safe(() -> learningTaskService.listByCourseCode(courseCode));
        List<TaskSubmission> submissions = safe(() -> submissionService.listByStudentNoAndCourse(studentNo, courseCode));
        Map<String, TaskSubmission> latestSubmission = new LinkedHashMap<>();
        Map<String, Integer> attemptCount = new HashMap<>();
        for (TaskSubmission s : submissions) {
            if (s == null || s.getTaskNo() == null) continue;
            // 提交次数上限按全部历史尝试计入（与 TaskSubmissionService.countByStudentAndTask 一致），再过滤旧记录推导最新状态
            attemptCount.merge(s.getTaskNo(), 1, Integer::sum);
            if ("superseded".equalsIgnoreCase(s.getStatus())) continue;
            TaskSubmission old = latestSubmission.get(s.getTaskNo());
            if (old == null || compareSubmission(s, old) > 0) {
                latestSubmission.put(s.getTaskNo(), s);
            }
        }
        List<GuideModels.StudyTask> studyTasks = new ArrayList<>();
        StringBuilder evidenceDigest = new StringBuilder();
        for (KnowledgeMastery m : masteries) {
            if (m == null || m.getKnowledgePointId() == null) continue;
            evidenceDigest.append("m:").append(m.getKnowledgePointId()).append('=')
                    .append(m.getMasteryScore()).append('@').append(m.getUpdatedAt()).append(';');
        }
        List<LearningTask> orderedTasks = new ArrayList<>(allTasks);
        orderedTasks.sort(Comparator.comparing((LearningTask t) -> t.getTaskNo() == null ? "" : t.getTaskNo()));
        for (LearningTask task : orderedTasks) {
            if (task == null || task.getTaskNo() == null) continue;
            String taskStatus = task.getStatus() == null ? "" : task.getStatus().toLowerCase(Locale.ROOT);
            if ("draft".equals(taskStatus) || "cancelled".equals(taskStatus)) continue;
            // 仅纳入本人有效分配的任务，与任务详情/提交入口“未分配不可见不可交”一致
            if (!assignedTaskNos.contains(task.getTaskNo())) continue;
            TaskSubmission latest = latestSubmission.get(task.getTaskNo());
            String subStatus = latest == null || latest.getStatus() == null ? ""
                    : latest.getStatus().toLowerCase(Locale.ROOT);
            boolean done = "graded".equals(subStatus) || "submitted".equals(subStatus);
            if ("closed".equals(taskStatus) && !done) continue;
            String state;
            if ("graded".equals(subStatus)) {
                state = "graded";
            } else if ("submitted".equals(subStatus)) {
                state = "submitted";
            } else if ("returned".equals(subStatus)) {
                state = "returned";
            } else if (task.getDeadline() != null && task.getDeadline().isBefore(nowLocal)) {
                state = "overdue";
            } else {
                state = "pending";
            }
            String taskType = task.getTaskType() == null ? "" : task.getTaskType().trim().toLowerCase(Locale.ROOT);
            boolean manualSubmitType = "video".equals(taskType) || "reading".equals(taskType);
            int maxAttempts = task.getMaxAttempts() != null && task.getMaxAttempts() > 0 ? task.getMaxAttempts() : 3;
            boolean maxReached = attemptCount.getOrDefault(task.getTaskNo(), 0) >= maxAttempts;
            boolean overdue = task.getDeadline() != null && nowLocal.isAfter(task.getDeadline());
            boolean allowLate = Integer.valueOf(1).equals(task.getAllowLate());
            boolean canSubmit = "published".equals(taskStatus) && !done && !manualSubmitType && !maxReached
                    && (!overdue || allowLate);
            studyTasks.add(new GuideModels.StudyTask(task.getTaskNo(),
                    GuideSupport.parseKpIds(task.getKnowledgePoints()), state, canSubmit,
                    GuideSupport.formatTime(task.getDeadline()), task.getTaskType(), task.getTaskName(),
                    task.getStatus()));
            evidenceDigest.append("t:").append(task.getTaskNo()).append('=').append(state).append(':')
                    .append(taskStatus).append('@').append(task.getDeadline()).append(';');
            if (latest != null) {
                evidenceDigest.append("s:").append(task.getTaskNo()).append('=')
                        .append(latest.getStatus()).append(':').append(latest.getAttemptNumber())
                        .append('@').append(latest.getSubmitTime()).append(';');
            }
        }

        String graphVersion = "g-" + GuideSupport.shortHash(graphDigest.toString(), 10);
        String evidenceVersion = "e-" + GuideSupport.shortHash(evidenceDigest.toString(), 10);
        GuideModels.StudySnapshot snapshot = new GuideModels.StudySnapshot(courseCode, graphVersion,
                evidenceVersion, nodes, edges, abilities, studyResources, studyTasks, null, List.of());
        return objectMapper.valueToTree(snapshot);
    }

    private static int compareSubmission(TaskSubmission a, TaskSubmission b) {
        int c = Integer.compare(a.getAttemptNumber() == null ? 0 : a.getAttemptNumber(),
                b.getAttemptNumber() == null ? 0 : b.getAttemptNumber());
        if (c != 0) return c;
        LocalDateTime ta = a.getSubmitTime();
        LocalDateTime tb = b.getSubmitTime();
        if (ta != null && tb != null) {
            c = ta.compareTo(tb);
            if (c != 0) return c;
        }
        return String.valueOf(a.getSubmissionId()).compareTo(String.valueOf(b.getSubmissionId()));
    }

    private static String mediaOf(String resourceType) {
        if (resourceType == null || resourceType.isBlank()) return "doc";
        String t = resourceType.toLowerCase(Locale.ROOT);
        if (t.contains("video")) return "video";
        return t;
    }

    private <T> List<T> safe(java.util.function.Supplier<List<T>> supplier) {
        try {
            List<T> rows = supplier.get();
            return rows == null ? List.of() : rows;
        } catch (Exception e) {
            return List.of();
        }
    }
}
