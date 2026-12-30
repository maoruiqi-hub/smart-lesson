package com.smartcourse.backend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.ExamMarking.Item;
import com.smartcourse.backend.service.ExamMarking.Paper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ExamPublicationService {
    private final LearningTaskRepository tasks;
    private final ExamPublicationRepository publications;
    private final ExamPaperRepository papers;
    private final ExamPaperQuestionRepository items;
    private final QuestionRepository questions;
    private final KnowledgeBindingService bindings;
    private final PaperKnowledgeService knowledge;
    private final TeachingScope scope;
    private final ClassAccess access;
    private final ApplicationEventPublisher events;
    private final ExamAttemptRepository attempts;

    public ExamPublicationService(LearningTaskRepository tasks, ExamPublicationRepository publications,
                                  ExamPaperRepository papers, ExamPaperQuestionRepository items,
                                  QuestionRepository questions, KnowledgeBindingService bindings,
                                  PaperKnowledgeService knowledge, TeachingScope scope, ClassAccess access,
                                  ApplicationEventPublisher events, ExamAttemptRepository attempts) {
        this.tasks = tasks;
        this.publications = publications;
        this.papers = papers;
        this.items = items;
        this.questions = questions;
        this.bindings = bindings;
        this.knowledge = knowledge;
        this.scope = scope;
        this.access = access;
        this.events = events;
        this.attempts = attempts;
    }

    public record Target(Long classId, LocalDateTime startAt, LocalDateTime deadlineAt) {}
    public record Publish(Integer revision, String requestId, String taskTitle, String description, Integer durationMinutes,
                          Boolean counted, String scoreComponent, List<Target> targets, Long catalogNodeId, List<Long> knowledgeNodeIds) {}
    public record Published(Long taskId,Long classId,String title,LocalDateTime startAt) {}
    public record History(Long taskId, Long classId, String taskTitle, LocalDateTime startAt, LocalDateTime deadlineAt,
                          Integer durationMinutes, Integer revision, String state, long submitted, long pending) {}

    @Transactional
    public List<Long> publish(Long paperId, Publish input) {
        Long teacher = access.teacherId();
        bindings.lock();
        if (input.targets() == null || input.targets().isEmpty()) throw bad("请选择教学班");
        if (input.requestId() == null || !input.requestId().matches("[A-Za-z0-9_.-]{8,80}")) throw bad("发布请求标识无效");
        if (input.taskTitle() == null || input.taskTitle().isBlank() || input.taskTitle().length() > 160) throw bad("请填写考试名称，最多 160 字");
        boolean counted = !Boolean.FALSE.equals(input.counted());
        if (counted && (input.scoreComponent() == null || input.scoreComponent().isBlank() || input.scoreComponent().length() > 80))
            throw bad("请指定计入成绩的构成");
        Set<Long> unique = new HashSet<>();
        for (Target target : input.targets()) {
            if (target == null || !unique.add(target.classId())) throw bad("教学班不能为空或重复");
            if (!"OPEN".equals(access.manage(target.classId()).getStatus())) throw bad("请选择开放的教学班");
            if (target.startAt() == null || target.deadlineAt() == null || !target.startAt().isBefore(target.deadlineAt()))
                throw bad("开始时间必须早于截止时间");
        }
        List<ExamPublication> prior = publications.findByTeacherIdAndRequestId(teacher, input.requestId());
        if (!prior.isEmpty()) {
            if (prior.size() != unique.size() || prior.stream().anyMatch(row -> !paperId.equals(row.getPaperId())
                    || !Objects.equals(input.revision(),row.getRevision()) || !unique.contains(row.getClassId())))
                throw new BusinessException(409,"该请求标识已用于另一场考试，请刷新后重新发布");
            for (var row : prior) {
                var existing = scope.manage(row.getTaskId());
                var slot = input.targets().stream().filter(t -> t.classId().equals(row.getClassId())).findFirst().orElseThrow();
                if (!existing.getTaskTitle().equals(input.taskTitle().trim()) || !Objects.equals(input.durationMinutes(),row.getDurationMinutes())
                        || !slot.startAt().equals(existing.getStartAt()) || !slot.deadlineAt().equals(existing.getDeadlineAt())
                        || !Objects.equals(existing.getDescription(),input.description())
                        || !Objects.equals(existing.getCatalogNodeId(),input.catalogNodeId())
                        || input.knowledgeNodeIds() != null && !Objects.equals(input.knowledgeNodeIds(),
                                KnowledgeBindingService.parse(existing.getKnowledgeNodeIdsJson()))
                        || !Objects.equals(existing.getScoreComponent(),counted ? input.scoreComponent().trim() : ""))
                    throw new BusinessException(409, "同一发布请求的参数已改变，请先查看已有发布记录");
            }
            var ids = prior.stream().collect(Collectors.toMap(ExamPublication::getClassId,ExamPublication::getTaskId));
            return input.targets().stream().map(slot -> ids.get(slot.classId())).toList();
        }
        ExamPaper paper = ready(paperId);
        if (!Objects.equals(input.revision(),paper.getRevision())) throw new BusinessException(409,"试卷已更新，请重新预览");
        if (input.durationMinutes() == null) throw bad("请填写考试时长");
        List<Long> coverage = knowledge.publishing(paperId);
        access.chapter(input.catalogNodeId());
        var manual = bindings.forTask(input.knowledgeNodeIds() == null ? coverage : input.knowledgeNodeIds(), null, "PUBLISHED");
        Paper version = snapshot(paper, input.durationMinutes(), true);
        List<LearningTask> existing = tasks.findByPaperIdAndDeletedFalse(paperId);
        List<LearningTask> assignments = new ArrayList<>();
        for (Target target : input.targets()) {
            if (!target.deadlineAt().isAfter(ExamClock.now())) throw bad("截止时间必须晚于当前时间");
            if (existing.stream().anyMatch(t -> target.classId().equals(t.getClassId()) && !"DRAFT".equals(t.getStatus())
                    && target.startAt().equals(t.getStartAt()) && target.deadlineAt().equals(t.getDeadlineAt())))
                throw new BusinessException(409,"该教学班相同时段已发布此试卷");
            LearningTask task = new LearningTask();
            task.setTaskType("EXAM");
            task.setClassId(target.classId());
            task.setTaskTitle(input.taskTitle().trim());
            task.setCreatorId(teacher);
            task.setPaperId(paperId);
            task.setTotalScore(version.totalScore());
            task.setCatalogNodeId(input.catalogNodeId());
            task.setKnowledgeNodeIdsJson(ExamMarking.encode(manual));
            task.setDescription(input.description());
            task.setStartAt(target.startAt());
            task.setDeadlineAt(target.deadlineAt());
            task.setSubmitMethod("ONLINE");
            task.setStatus("PUBLISHED");
            task.setScoreComponent(counted ? input.scoreComponent().trim() : "");
            task.setAllowLateSubmit(false);
            assignments.add(task);
        }
        for (LearningTask task : assignments) persist(tasks.save(task), version, input.requestId());
        return assignments.stream().map(LearningTask::getId).toList();
    }

    private ExamPaper ready(Long id) {
        scope.validateLinks("EXAM",id,null,null);
        return papers.findById(id).filter(p -> "READY".equals(p.getStatus()))
                .orElseThrow(() -> bad("试卷尚不可发布"));
    }

    private void persist(LearningTask task, Paper paper, String requestId) {
        publications.save(new ExamPublication(task,requestId,paper.revision(),paper.durationMinutes(),
                paper.questions().size(),ExamMarking.encode(paper)));
        events.publishEvent(new Published(task.getId(),task.getClassId(),task.getTaskTitle(),task.getStartAt()));
    }

    /** Compatibility for the original task creation endpoint after its regular authorization checks. */
    public void attach(LearningTask task) {
        if (!"EXAM".equals(task.getTaskType()) || "DRAFT".equals(task.getStatus())) return;
        if (!"PUBLISHED".equals(task.getStatus()) || !"OPEN".equals(access.manage(task.getClassId()).getStatus()))
            throw bad("只能在开放教学班发布考试");
        ExamPaper source = ready(task.getPaperId());
        Paper version = snapshot(source, source.getDurationMinutes() == null ? 90 : source.getDurationMinutes(),true);
        if (task.getStartAt() == null) task.setStartAt(ExamClock.now().withNano(0));
        if (task.getDeadlineAt() == null) task.setDeadlineAt(task.getStartAt().plusMinutes(version.durationMinutes()));
        if (!task.getStartAt().isBefore(task.getDeadlineAt()) || !task.getDeadlineAt().isAfter(ExamClock.now()))
            throw bad("考试时间设置无效");
        if (tasks.findByPaperIdAndDeletedFalse(task.getPaperId()).stream().anyMatch(t -> !task.getId().equals(t.getId())
                && t.getClassId().equals(task.getClassId()) && !"DRAFT".equals(t.getStatus())
                && task.getStartAt().equals(t.getStartAt()) && task.getDeadlineAt().equals(t.getDeadlineAt())))
            throw new BusinessException(409,"该教学班相同时段已发布此试卷");
        task.setTotalScore(version.totalScore());
        task.setAllowLateSubmit(false);
        persist(task,version,"task-" + task.getId());
    }

    @Transactional(readOnly=true)
    public List<History> history(Long id) {
        Long teacherId = access.teacherId();
        if (papers.findById(id).filter(p -> teacherId.equals(p.getCreatedBy()) && !Boolean.TRUE.equals(p.getDeleted())).isEmpty())
            throw ClassAccess.denied();
        Set<Long> allowed = access.classIds();
        var rows = tasks.findByPaperIdAndDeletedFalse(id).stream().filter(t -> teacherId.equals(t.getCreatorId())
                && allowed.contains(t.getClassId()) && !"DRAFT".equals(t.getStatus())).toList();
        var taskIds = rows.stream().map(LearningTask::getId).toList();
        var meta = summaries(taskIds);
        Map<Long,List<ExamAttempt>> grouped = attempts.findByTaskIdIn(taskIds).stream()
                .collect(Collectors.groupingBy(ExamAttempt::getTaskId));
        var now = ExamClock.now();
        return rows.stream().map(t -> {
            var data = meta.get(t.getId());
            var submitted = grouped.getOrDefault(t.getId(),List.of()).stream().filter(a -> a.getSubmittedAt() != null).toList();
            long pending = submitted.stream().filter(a -> !"GRADED".equals(a.getStatus())).count();
            String state = "GRADED".equals(t.getStatus()) ? "成绩已发布" : t.getStartAt() != null && now.isBefore(t.getStartAt())
                    ? "未开始" : t.getDeadlineAt() == null || now.isBefore(t.getDeadlineAt()) ? "进行中"
                    : pending > 0 ? "待批改" : submitted.isEmpty() ? "已截止" : "已完成";
            return new History(t.getId(),t.getClassId(),t.getTaskTitle(),t.getStartAt(),t.getDeadlineAt(),
                    data == null ? null : data.getDurationMinutes(), data == null ? null : data.getRevision(),state,submitted.size(),pending);
        }).toList();
    }

    public Map<Long, ExamPublicationRepository.Summary> summaries(Collection<Long> ids) {
        return ids.isEmpty() ? Map.of() : publications.findByTaskIdIn(ids).stream()
                .collect(Collectors.toMap(ExamPublicationRepository.Summary::getTaskId, row -> row));
    }

    public Optional<Paper> frozen(LearningTask task) {
        return publications.findById(task.getId()).map(row -> {
            if (!row.getClassId().equals(task.getClassId()) || !row.getPaperId().equals(task.getPaperId()))
                throw new BusinessException(409, "考试版本与任务不一致");
            return ExamMarking.decode(row.snapshot(), new TypeReference<Paper>() {});
        });
    }

    Paper version(LearningTask task) {
        return frozen(task).orElseGet(() -> {
            // Preserve existing unversioned exams. Never write a historical snapshot inferred from today's bank.
            ExamPaper source = papers.findById(task.getPaperId())
                    .filter(p -> Objects.equals(p.getCreatedBy(),task.getCreatorId()))
                    .orElseThrow(() -> new BusinessException(409,"无法核实历史试卷归属"));
            return snapshot(source, source.getDurationMinutes() == null ? 90 : source.getDurationMinutes(),false);
        });
    }

    private Paper snapshot(ExamPaper paper, int duration, boolean publishing) {
        if (duration < 1 || duration > 1440) throw bad("考试时长应在 1 到 1440 分钟之间");
        var links = items.findByPaperIdOrderBySortOrderAsc(paper.getId());
        Map<Long, Question> current = questions.findAllById(links.stream().map(ExamPaperQuestion::getQuestionId).toList())
                .stream().collect(Collectors.toMap(Question::getId,q -> q));
        BigDecimal sum = BigDecimal.ZERO;
        List<Item> frozen = new ArrayList<>();
        Set<Long> ids = new HashSet<>();
        for (var link : links) {
            if (!ids.add(link.getQuestionId()) || link.getQuestionScore() == null || link.getQuestionScore().signum() <= 0)
                throw bad("试卷包含重复题目或非法分值");
            var q = knowledge.freeze(link,current.get(link.getQuestionId()));
            if (q == null || !link.getQuestionId().equals(q.getId())) throw bad("试卷题目无效");
            frozen.add(new Item(q.getId(),q.getQuestionType(),q.getStem(),q.getOptionsJson(),q.getAnswerJson(),q.getAnalysis(),
                    q.getDifficulty(),link.getQuestionScore(),link.getSortOrder(),
                    KnowledgeBindingService.parse(link.getKnowledgeNodeIdsJson()),q.getKnowledgeNodeNames()));
            sum = sum.add(link.getQuestionScore());
        }
        if (frozen.isEmpty() || sum.signum() <= 0 || sum.compareTo(new BigDecimal("9999.99")) > 0
                || publishing && sum.compareTo(paper.getTotalScore()) != 0) throw bad("请核对题目分值与试卷总分");
        return new Paper(paper.getId(), paper.getPaperTitle(), paper.getInstructions(), publishing ? paper.getRevision() : 0,
                duration, sum, frozen);
    }

    private static BusinessException bad(String message) { return new BusinessException(400,message); }
}
