package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Publication is an explicit transaction. Preview never settles attempts or changes task status. */
@Service
public class GradePublicationService {
    private final LearningTaskRepository tasks;
    private final ClassStudentRepository members;
    private final TaskSubmissionRepository submissions;
    private final ExamAttemptRepository attempts;
    private final GradeItemRepository grades;
    private final UserRepository users;
    private final ExamSessionService sessions;
    private final ExamPublicationService exams;
    private final TeachingScope scope;
    private final ClassAccess access;

    public GradePublicationService(LearningTaskRepository tasks, ClassStudentRepository members,
            TaskSubmissionRepository submissions, ExamAttemptRepository attempts, GradeItemRepository grades,
            UserRepository users, ExamSessionService sessions, TeachingScope scope, ClassAccess access, ExamPublicationService exams) {
        this.tasks=tasks;
        this.members=members;
        this.submissions=submissions;
        this.attempts=attempts;
        this.grades=grades;
        this.users=users;
        this.sessions=sessions;
        this.exams=exams;
        this.scope=scope;
        this.access=access;
    }

    public record Request(List<Long> taskIds, String missingPolicy) {}
    public record Missing(Long studentId, String name, String studentNo, BigDecimal assignedScore) {}
    public record Preview(Long taskId, Long classId, String taskTitle, int expected, int submitted, int graded,
                          int pending, int missing, int publishable, List<String> problems, boolean published,
                          List<Missing> missingStudents) {}
    private record Score(Long source, BigDecimal score, LocalDateTime gradedAt, String outcome) {}
    private record Plan(LearningTask task, Preview preview, Map<Long,Score> scores, Map<Long,GradeItem> existing) {}

    public static void validateMark(BigDecimal score, BigDecimal max) {
        if (max==null || max.signum()<=0 || max.compareTo(new BigDecimal("9999.99"))>0 ||
                score==null || score.signum()<0 || score.compareTo(max)>0 || score.stripTrailingZeros().scale()>2)
            throw new BusinessException(400,"请核对满分和得分。得分应在 0 至满分之间，最多两位小数");
    }

    private static List<Long> validate(List<Long> ids) {
        if (ids==null || ids.isEmpty() || ids.size()>100 || ids.stream().anyMatch(id -> id==null || id<1))
            throw new BusinessException(400,"请选择 1 至 100 个任务");
        return ids.stream().distinct().sorted().toList();
    }

    @Transactional(readOnly=true)
    public List<Preview> preview(List<Long> ids) {
        access.teacherId();
        return validate(ids).stream().map(scope::manage).map(this::plan).map(Plan::preview).toList();
    }

    /** All callers lock in increasing id order. New submissions and manual scoring use this same row lock. */
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public List<Preview> publish(Request request) {
        access.teacherId();
        if (request.missingPolicy()!=null && !Set.of("ZERO","EXEMPT").contains(request.missingPolicy()))
            throw new BusinessException(400,"缺交处理方式无效");
        List<Plan> plans = new ArrayList<>();
        for (var id:validate(request.taskIds())) {
            tasks.lockTask(id).orElseThrow(ClassAccess::denied);
            LearningTask task=scope.manage(id);
            if ("EXAM".equals(task.getTaskType()) && "PUBLISHED".equals(task.getStatus()))
                sessions.expire(id);
            Plan plan=plan(task);
            Preview preview=plan.preview();
            if (!preview.published()) {
                if (!preview.problems().isEmpty())
                    throw new BusinessException(409,task.getTaskTitle()+"，"+String.join("。",preview.problems()));
                if (preview.missing()>0 && request.missingPolicy()==null)
                    throw new BusinessException(409,task.getTaskTitle()+" 有 "+preview.missing()+" 人未提交，请明确选择按零分处理或免计入");
            }
            plans.add(plan);
        }
        var now=ExamClock.now();
        for (var plan:plans) if (!plan.preview().published()) persist(plan,request.missingPolicy(),now);
        return plans.stream().map(p->{
            Preview v=p.preview();
            return new Preview(v.taskId(),v.classId(),v.taskTitle(),v.expected(),v.submitted(),v.graded(),
                    v.pending(),v.missing(),0,List.of(),true,v.missingStudents());
        }).toList();
    }

    private Plan plan(LearningTask task) {
        Long id=task.getId();
        boolean published="GRADED".equals(task.getStatus());
        boolean exam="EXAM".equals(task.getTaskType());
        LocalDateTime now=ExamClock.now();
        LinkedHashSet<String> errors=new LinkedHashSet<>();
        if ("DRAFT".equals(task.getStatus()) || task.getStartAt()!=null && now.isBefore(task.getStartAt()))
            errors.add("任务尚未开始");
        if (task.getTotalScore()==null || task.getTotalScore().signum()<=0) errors.add("任务满分无效");
        var roster=new LinkedHashSet<Long>();
        for (var m:members.findByClassIdAndDeletedFalse(task.getClassId()))
            if ("ACTIVE".equals(m.getStatus()) && m.getStudentId()!=null) roster.add(m.getStudentId());
        if (roster.isEmpty()) errors.add("当前教学班没有有效学生");

        Map<Long,GradeItem> existing=new HashMap<>();
        for (var item:grades.findByTaskId(id)) {
            if (!task.getClassId().equals(item.getClassId()) || existing.put(item.getStudentId(),item)!=null)
                errors.add("存在重复或跨班的历史成绩，请先核对");
        }

        Map<Long,Score> scores=new LinkedHashMap<>();
        Set<Long> submitted=new HashSet<>(), seen=new HashSet<>();
        if (exam) {
            var paper=exams.frozen(task);
            if (paper.isPresent() && (paper.get().totalScore()==null || task.getTotalScore()==null ||
                    paper.get().totalScore().compareTo(task.getTotalScore())!=0))
                errors.add("试卷快照与任务满分不一致");
            for (var a:attempts.findByTaskIdOrderBySubmittedAtDesc(id)) {
                if (!roster.contains(a.getStudentId()) ||
                        Set.of("VOID","REPLACED","PRACTICE","CANCELLED").contains(Objects.toString(a.getStatus(),""))) continue;
                if (!seen.add(a.getStudentId()) || !Objects.equals(task.getPaperId(),a.getPaperId())) {
                    errors.add("答卷重复或与试卷不符，请先核对");
                    continue;
                }
                if (a.getSubmittedAt()==null || "IN_PROGRESS".equals(a.getStatus())) {
                    errors.add("仍有作答中的学生，请等待交卷或到期结算");
                    continue;
                }
                submitted.add(a.getStudentId());
                if ("GRADED".equals(a.getStatus())) {
                    if (a.getTotalScore()==null || a.getObjectiveScore()!=null && a.getSubjectiveScore()!=null &&
                            a.getObjectiveScore().add(a.getSubjectiveScore()).compareTo(a.getTotalScore())!=0)
                        errors.add("存在考试合分异常");
                    if (paper.isPresent()) {
                        try { GradeReviewService.verified(a,paper.get()); }
                        catch (BusinessException invalid) { errors.add("答卷逐题得分或版本不一致"); }
                    }
                    scores.put(a.getStudentId(),new Score(a.getId(),a.getTotalScore(),null,"SCORED"));
                }
            }
        } else {
            for (var s:submissions.findByTaskIdAndDeletedFalse(id)) {
                if (!roster.contains(s.getStudentId())) continue;
                if (!seen.add(s.getStudentId())) errors.add("存在重复提交记录，请先核对");
                if (s.getSubmitAt()==null) {
                    if ("GRADED".equals(s.getStatus()) && s.getGradedBy()!=null)
                        scores.put(s.getStudentId(),new Score(s.getId(),s.getScore(),s.getGradedAt(),"MISSING"));
                    continue;
                }
                submitted.add(s.getStudentId());
                if ("GRADED".equals(s.getStatus()))
                    scores.put(s.getStudentId(),new Score(s.getId(),s.getScore(),s.getGradedAt(),"SCORED"));
                else if (completion(task))
                    scores.put(s.getStudentId(),new Score(s.getId(),task.getTotalScore(),null,"SCORED"));
            }
        }
        for (var v:scores.values()) {
            try { validateMark(v.score(),task.getTotalScore()); }
            catch (BusinessException ex) { errors.add("存在空分、负分或超过满分的成绩"); }
        }
        Set<Long> missingIds=new LinkedHashSet<>(roster);
        missingIds.removeAll(submitted);
        int graded=(int)submitted.stream().filter(scores::containsKey).count();
        int pending=submitted.size()-graded;
        if (pending>0) errors.add("仍有 "+pending+(exam ? " 份答卷待批改，请完成主观题评分并确认阅卷" : " 份提交待批改"));
        if (!missingIds.isEmpty() && (task.getDeadlineAt()==null || now.isBefore(task.getDeadlineAt())))
            errors.add("尚未截止，请等待全员提交或截止后再发布");
        Map<Long,User> names=new HashMap<>();
        if (!missingIds.isEmpty()) users.findAllById(missingIds).forEach(u -> names.put(u.getId(),u));
        var missing=missingIds.stream().map(student -> {
            User user=names.get(student);
            return new Missing(student,user==null ? "学生 "+student : user.getRealName(),user==null ? "" : user.getUsername(),
                    scores.containsKey(student) ? scores.get(student).score() : null);
        }).toList();
        var preview=new Preview(id,task.getClassId(),task.getTaskTitle(),roster.size(),submitted.size(),graded,pending,
                missing.size(),published || !errors.isEmpty() ? 0 : roster.size(),published ? List.of() : List.copyOf(errors),
                published,missing);
        return new Plan(task,preview,scores,existing);
    }

    private static boolean completion(LearningTask task) {
        return Set.of("VIDEO","READING","CHECKIN").contains(task.getTaskType());
    }

    private void persist(Plan plan,String policy,LocalDateTime now) {
        var task=plan.task();
        var rows=plan.scores();
        for (var missing:plan.preview().missingStudents()) {
            Long id=missing.studentId();
            String outcome="EXEMPT".equals(policy) ? "EXEMPT" : "EXAM".equals(task.getTaskType()) ? "ABSENT" : "MISSING";
            rows.putIfAbsent(id,new Score(null,BigDecimal.ZERO,now,outcome));
        }
        if (completion(task)) {
            for (var sub:submissions.findByTaskIdAndDeletedFalse(task.getId())) {
                Score row=rows.get(sub.getStudentId());
                if (row==null || row.source()==null || "GRADED".equals(sub.getStatus())) continue;
                sub.setScore(row.score());
                sub.setStatus("GRADED");
                sub.setGradedAt(now);
                sub.setTeacherComment("系统按完成情况自动给满分");
            }
        }
        rows.forEach((student,value)->{
            GradeItem item=plan.existing().getOrDefault(student,new GradeItem());
            item.setClassId(task.getClassId());
            item.setStudentId(student);
            item.setTaskId(task.getId());
            item.setSourceType(task.getTaskType());
            item.setSourceId(value.source());
            item.setScore(value.score());
            item.setTotalScore(task.getTotalScore());
            item.setWeight(BigDecimal.ONE);
            item.setGradedAt(value.gradedAt()==null ? now : value.gradedAt());
            item.setPublishedAt(now);
            item.setOutcome(value.outcome());
            grades.save(item);
        });
        task.setStatus("GRADED");
        tasks.save(task);
    }
}
