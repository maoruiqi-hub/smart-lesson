package com.smartcourse.backend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.SubmitExamRequest;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.ExamMarking.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class ExamSessionService {
    @org.springframework.beans.factory.annotation.Autowired private GradeCorrectionRepository corrections;
    private final ClassAccess access;
    private final TeachingScope scope;
    private final LearningTaskRepository tasks;
    private final ExamAttemptRepository attempts;
    private final ExamPublicationService publications;
    private final ClassStudentRepository members;

    public ExamSessionService(ClassAccess access, TeachingScope scope, LearningTaskRepository tasks,
            ExamAttemptRepository attempts, ExamPublicationService publications, ClassStudentRepository members) {
        this.access = access;
        this.scope = scope;
        this.tasks = tasks;
        this.attempts = attempts;
        this.publications = publications;
        this.members = members;
    }

    /** Student projection explicitly whitelists fields. In particular a paper version is never a response here. */
    public record Prompt(Long id,String questionType,String stem,String optionsJson,String difficulty,
                         BigDecimal questionScore,Integer sortOrder,int blankCount) {}
    public record Session(Long taskId,Long paperId,String title,String instructions,BigDecimal totalScore,
                          int durationMinutes,Long attemptId,int revision,String status,
                          LocalDateTime startedAt, LocalDateTime expiresAt,long remainingSeconds,
                          List<Prompt> questions,List<Answer> answers) {}
    public record Save(Long attemptId, Integer revision,List<Answer> answers) {}

    public static LocalDateTime expiresAt(LearningTask task, LocalDateTime started, int minutes) {
        LocalDateTime personal = started.plusMinutes(minutes);
        return task.getDeadlineAt() != null && task.getDeadlineAt().isBefore(personal)
                ? task.getDeadlineAt() : personal;
    }

    private static Prompt prompt(Item q) {
        List<String> options = new ArrayList<>();
        if (q.optionsJson() != null && ("SINGLE".equals(q.questionType()) || "MULTIPLE".equals(q.questionType()))) {
            try {
                var array = ExamMarking.JSON.readTree(q.optionsJson());
                if (array.isTextual()) array = ExamMarking.JSON.readTree(array.asText());
                if (array.isArray()) for (var opt : array) {
                    if (opt.isTextual()) options.add(opt.asText());
                    else if (opt.path("text").isTextual()) options.add(opt.path("text").asText());
                }
            } catch (java.io.IOException invalid) { throw new BusinessException(409,"试题选项格式异常，请联系教师"); }
        }
        return new Prompt(q.id(),q.questionType(),q.stem(),ExamMarking.encode(options),q.difficulty(),
                q.questionScore(),q.sortOrder(),q.blankCount());
    }

    private LearningTask locked(Long taskId) {
        LearningTask task = tasks.lockTask(taskId)
                .filter(t -> !Boolean.TRUE.equals(t.getDeleted()) && "EXAM".equals(t.getTaskType()) && t.getPaperId() != null)
                .orElseThrow(() -> new BusinessException(404,"考试不存在或尚未关联试卷"));
        return task;
    }

    private LearningTask forStudent(Long taskId) {
        LearningTask task = locked(taskId);
        access.read(task.getClassId());
        if ("DRAFT".equals(task.getStatus())) throw ClassAccess.denied();
        if (task.getStartAt() != null && ExamClock.now().isBefore(task.getStartAt()))
            throw new BusinessException(409,"考试尚未开始");
        return scope.read(taskId);
    }

    private static boolean open(LearningTask t, LocalDateTime now) {
        return "PUBLISHED".equals(t.getStatus()) && (t.getStartAt() == null || !now.isBefore(t.getStartAt()))
                && (t.getDeadlineAt() == null || now.isBefore(t.getDeadlineAt()));
    }

    private static List<Answer> draft(ExamAttempt attempt) {
        return ExamMarking.decode(attempt.getAnswerJson(), new TypeReference<>() {});
    }

    private Session session(LearningTask task, Paper p, ExamAttempt a, LocalDateTime now) {
        var end = expiresAt(task,a.getStartedAt(),p.durationMinutes());
        boolean active = "IN_PROGRESS".equals(a.getStatus());
        return new Session(task.getId(),p.id(),task.getTaskTitle(),task.getDescription(),p.totalScore(),p.durationMinutes(),
                a.getId(),a.getSaveRevision(),a.getStatus(),a.getStartedAt(),end,
                active ? Math.max(0,(Duration.between(now,end).toMillis()+999)/1000) : 0,
                active ? p.questions().stream().map(ExamSessionService::prompt).toList() : List.of(),
                active ? draft(a) : List.of());
    }

    public Session start(Long taskId) {
        Long student = access.studentId();
        LearningTask t = forStudent(taskId);
        var p = publications.version(t);
        LocalDateTime now = ExamClock.now();
        ExamAttempt a = attempts.findByTaskIdAndStudentId(taskId,student).orElse(null);
        if (a == null) {
            if (!open(t,now)) throw new BusinessException(409,"考试已截止或不允许作答");
            a = new ExamAttempt();
            a.setTaskId(taskId);
            a.setPaperId(p.id());
            a.setStudentId(student);
            a.setAnswerJson("[]");
            a.setStartedAt(now);
            a.setStatus("IN_PROGRESS");
            a = attempts.save(a);
        } else if (!a.getPaperId().equals(p.id())) {
            throw new BusinessException(409,"试卷已变更，请联系教师");
        } else if (!"IN_PROGRESS".equals(a.getStatus())) {
            throw new BusinessException(409,"该考试已经交卷");
        } else if (timeout(t,p,a,now)) {
            attempts.save(a);
        } else if (!open(t,now)) throw new BusinessException(409,"当前考试已关闭");
        return session(t,p,a,now);
    }

    public Session save(Long taskId, Save input, boolean submit) {
        Long student = access.studentId();
        var task = forStudent(taskId);
        var attempt = attempts.findByTaskIdAndStudentId(taskId,student)
                .orElseThrow(() -> new BusinessException(409, "请先开始考试"));
        if (!attempt.getId().equals(input.attemptId()) || !task.getPaperId().equals(attempt.getPaperId()))
            throw ClassAccess.denied();
        Paper paper = publications.version(task);
        LocalDateTime now = ExamClock.now();
        if (!"IN_PROGRESS".equals(attempt.getStatus())) {
            if (submit) return session(task,paper,attempt,now);
            throw new BusinessException(409,"已经交卷，请勿继续作答");
        }
        // Arriving late can only finalize the server's prior autosave. Never accept a late payload.
        if (timeout(task,paper,attempt,now)) return session(task,paper,attempt,now);
        if (!open(task,now)) throw new BusinessException(409, "当前考试已关闭");
        if (!Objects.equals(input.revision(),attempt.getSaveRevision())) throw new BusinessException(409,"答卷已在其他页面更新，请刷新后再作答");
        if (submit) ExamMarking.submit(attempt,paper,input.answers(),now);
        else {
            ExamMarking.checked(paper,input.answers());
            attempt.setAnswerJson(ExamMarking.encode(input.answers()));
            attempt.advanceRevision();
        }
        return session(task,paper,attempt,now);
    }

    public ExamAttempt submitLegacy(Long paperId, SubmitExamRequest request) {
        Long studentId = access.self(request.studentId());
        if (request.taskId() == null) throw new BusinessException(400,"缺少任务编号");
        LearningTask task = forStudent(request.taskId());
        if (!paperId.equals(task.getPaperId())) throw new BusinessException(400, "试卷与任务不匹配");
        ExamAttempt current = attempts.findByTaskIdAndStudentId(task.getId(),studentId).orElse(null);
        if (current == null) {
            if (publications.frozen(task).isPresent()) throw new BusinessException(409,"请先从考试任务开始考试");
            start(task.getId());
            current = attempts.findByTaskIdAndStudentId(task.getId(),studentId).orElseThrow();
        }
        if (!"IN_PROGRESS".equals(current.getStatus())) throw new BusinessException(409,"已提交答卷");
        var answers = request.answers() == null ? List.<Answer>of() :
                request.answers().stream().map(a -> new Answer(a.questionId(),a.answer(),false)).toList();
        save(task.getId(),new Save(current.getId(),current.getSaveRevision(),answers),true);
        return current;
    }

    private boolean timeout(LearningTask task, Paper paper, ExamAttempt attempt, LocalDateTime now) {
        if (!"IN_PROGRESS".equals(attempt.getStatus())) return false;
        var end = expiresAt(task,attempt.getStartedAt(),paper.durationMinutes());
        if (now.isBefore(end)) return false;
        ExamMarking.submit(attempt,paper,draft(attempt),end);
        return true;
    }

    public void expire(Long taskId) {
        LearningTask task = locked(taskId);
        Paper p = publications.version(task);
        var now = ExamClock.now();
        for (var attempt : attempts.findByTaskIdOrderBySubmittedAtDesc(taskId)) timeout(task,p,attempt,now);
    }

    public ExamAttempt grade(Long attemptId, Grade grade) {
        access.teacherId();
        LearningTask task = locked(attempts.taskForAttempt(attemptId)
                .orElseThrow(() -> new BusinessException(404,"答卷不存在")));
        var first = attempts.findById(attemptId).orElseThrow(() -> new BusinessException(404,"答卷不存在"));
        scope.manage(task.getId());
        access.studentIn(task.getClassId(),first.getStudentId());
        if ("GRADED".equals(task.getStatus())) throw new BusinessException(409,"成绩已发布，无法再次批改");
        if (!first.getPaperId().equals(task.getPaperId()) || first.getSubmittedAt() == null)
            throw new BusinessException(409,"未提交或与本场考试不匹配");
        var before=first.getTotalScore();
        var previous=first.getAnswerJson();
        ExamMarking.grade(first,publications.version(task),grade);
        if (before!=null && first.getTotalScore()!=null) {
            List<Result> old=ExamMarking.decode(previous,new TypeReference<>() {});
            Map<Long,Result> original=old.stream().collect(Collectors.toMap(Result::questionId, row->row));
            List<Result> updated=ExamMarking.decode(first.getAnswerJson(),new TypeReference<>() {});
            for (Result row:updated) {
                var prior=original.get(row.questionId());
                if (prior!=null && prior.score()!=null && (prior.score().compareTo(row.score())!=0 ||
                        !Objects.equals(prior.comment(),row.comment())))
                    corrections.save(new GradeCorrection(task.getId(),first.getStudentId(),access.teacherId(),
                            row.questionId(),prior.score(),row.score(),before,first.getTotalScore(),
                            prior.comment(),row.comment(),ExamClock.now()));
            }
        }
        return attempts.save(first);
    }

    /** Caller holds the task write lock until all grade items have been upserted. */
    public LearningTask checkPublishGrades(Long taskId) {
        LearningTask t = locked(taskId);
        scope.manage(taskId);
        if ("GRADED".equals(t.getStatus())) return t;
        if ("DRAFT".equals(t.getStatus()) || t.getStartAt() != null && ExamClock.now().isBefore(t.getStartAt()))
            throw new BusinessException(409,"当前考试尚未开始");
        expire(taskId);
        var all = attempts.findByTaskIdOrderBySubmittedAtDesc(taskId);
        if (all.stream().anyMatch(a -> !"GRADED".equals(a.getStatus()) || a.getTotalScore() == null))
            throw new BusinessException(409,"仍有作答中或待批改的答卷");
        if (t.getDeadlineAt() == null || ExamClock.now().isBefore(t.getDeadlineAt())) {
            Set<Long> done = all.stream().map(ExamAttempt::getStudentId).collect(Collectors.toSet());
            if (members.findByClassIdAndDeletedFalse(t.getClassId()).stream()
                    .anyMatch(m -> "ACTIVE".equals(m.getStatus()) && !done.contains(m.getStudentId())))
                throw new BusinessException(409,"请等待考试截止或全员交卷后再发布成绩");
        }
        return t;
    }

    public Map<String,Object> details(LearningTask task, Paper paper) {
        Map<String,Object> data = new LinkedHashMap<>();
        data.put("id",paper.id());
        data.put("classId",task.getClassId());
        data.put("taskId",task.getId());
        data.put("taskTitle",task.getTaskTitle());
        data.put("paperTitle",paper.paperTitle());
        data.put("durationMinutes",paper.durationMinutes());
        data.put("totalScore",paper.totalScore());
        data.put("revision",paper.revision());
        if (access.isTeacher()) {
            data.put("questions",paper.questions());
            data.put("instructions",paper.instructions());
        } else {
            var attempt = attempts.findByTaskIdAndStudentId(task.getId(),access.studentId())
                    .orElseThrow(() -> new BusinessException(409,"请先开始考试"));
            if ("IN_PROGRESS".equals(attempt.getStatus())) {
                if (!open(task,ExamClock.now()) || !ExamClock.now().isBefore(expiresAt(task,attempt.getStartedAt(),paper.durationMinutes())))
                    throw new BusinessException(409,"考试已经截止");
            } else if (!"GRADED".equals(task.getStatus())) throw new BusinessException(409,"已交卷，请等待发布成绩");
            data.put("questions",paper.questions().stream().map(ExamSessionService::prompt).toList());
        }
        return data;
    }
}
