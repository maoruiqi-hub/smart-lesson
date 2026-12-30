package com.smartcourse.backend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.ExamMarking.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Published corrections are applied atomically to the source, grade row, and immutable history. */
@Service
public class GradeReviewService {
    private final LearningTaskRepository tasks;
    private final TaskSubmissionRepository submissions;
    private final ExamAttemptRepository attempts;
    private final GradeItemRepository grades;
    private final GradeCorrectionRepository corrections;
    private final TeachingScope scope;
    private final ClassAccess access;
    private final ExamPublicationService exams;

    public GradeReviewService(LearningTaskRepository tasks, TaskSubmissionRepository submissions,
            ExamAttemptRepository attempts, GradeItemRepository grades, GradeCorrectionRepository corrections,
            TeachingScope scope, ClassAccess access, ExamPublicationService exams) {
        this.tasks=tasks;
        this.submissions=submissions;
        this.attempts=attempts;
        this.grades=grades;
        this.corrections=corrections;
        this.scope=scope;
        this.access=access;
        this.exams=exams;
    }

    public record Change(Long taskId, Long studentId, Integer version, String reason, Long questionId,
                         BigDecimal score, String comment) {}
    public record QuestionResult(Long questionId, String stem, BigDecimal score, BigDecimal maxScore,
                                 String comment, String answer) {}
    public record Review(Long taskId, Long studentId, String taskTitle, BigDecimal score, BigDecimal totalScore,
                         String comment, int version, List<QuestionResult> questions, List<GradeCorrection> history) {}
    private record Context(LearningTask task, GradeItem item, TaskSubmission submission, ExamAttempt attempt,
                           Paper paper, List<Result> results) {}

    private static BusinessException conflict() {
        return new BusinessException(409,"原始评分、答卷或快照不完整，请核对原始数据");
    }

    private Context read(Long taskId,Long studentId) {
        LearningTask task=scope.manage(taskId);
        access.studentIn(task.getClassId(),studentId);
        if (!"GRADED".equals(task.getStatus())) throw new BusinessException(409,"成绩尚未发布，请从批改页面复核");
        var candidates=grades.findByTaskId(taskId).stream().filter(g -> studentId.equals(g.getStudentId())).toList();
        if (candidates.size()!=1) throw conflict();
        var item=candidates.get(0);
        if (!task.getClassId().equals(item.getClassId()) || item.getSourceId()==null ||
                !GradeSource.valid(item) || task.getTotalScore()==null || item.getTotalScore().compareTo(task.getTotalScore())!=0)
            throw new BusinessException(409,"无法核对原始成绩，请检查来源和满分");
        if (!"EXAM".equals(task.getTaskType())) {
            TaskSubmission sub=submissions.findById(item.getSourceId()).filter(s->!Boolean.TRUE.equals(s.getDeleted())
                    && taskId.equals(s.getTaskId()) && studentId.equals(s.getStudentId()) && "GRADED".equals(s.getStatus())
                    && s.getScore()!=null && s.getScore().compareTo(item.getScore())==0).orElseThrow(GradeReviewService::conflict);
            return new Context(task,item,sub,null,null,List.of());
        }
        Paper paper=exams.frozen(task).orElseThrow(GradeReviewService::conflict);
        if (paper.totalScore()==null || paper.totalScore().compareTo(task.getTotalScore())!=0) throw conflict();
        var attempt=attempts.findById(item.getSourceId()).filter(a->taskId.equals(a.getTaskId())
                && studentId.equals(a.getStudentId()) && paper.id().equals(a.getPaperId()) && "GRADED".equals(a.getStatus())
                && a.getTotalScore()!=null && a.getTotalScore().compareTo(item.getScore())==0)
                .orElseThrow(GradeReviewService::conflict);
        return new Context(task,item,null,attempt,paper,verified(attempt,paper));
    }

    /** Refuse incomplete or duplicate score facts. A mutable question bank cannot repair old snapshots. */
    static List<Result> verified(ExamAttempt attempt, Paper paper) {
        List<Result> rows=ExamMarking.decode(attempt.getAnswerJson(),new TypeReference<>() {});
        if (rows==null || paper.questions()==null || paper.questions().isEmpty() ||
                rows.size()!=paper.questions().size()) throw conflict();
        Map<Long,Result> byId=new HashMap<>();
        for (var r:rows) if (r==null || byId.put(r.questionId(),r)!=null) throw conflict();
        BigDecimal sum=BigDecimal.ZERO;
        List<Result> ordered=new ArrayList<>();
        for (var q:paper.questions()) {
            var row=byId.remove(q.id());
            if (row==null || row.paperRevision()!=paper.revision() || q.objective()!=row.objective()
                    || row.maxScore()==null || row.maxScore().compareTo(q.questionScore())!=0
                    || !"GRADED".equals(row.gradingStatus()) || row.score()==null
                    || row.score().signum()<0 || row.score().compareTo(q.questionScore())>0)
                throw conflict();
            ordered.add(row);
            sum=sum.add(row.score());
        }
        if (!byId.isEmpty() || attempt.getTotalScore()==null || sum.compareTo(attempt.getTotalScore())!=0)
            throw conflict();
        return ordered;
    }

    private Review view(Context c) {
        var item=c.item();
        var questions=new ArrayList<QuestionResult>();
        for (int i=0;i<c.results().size();i++) {
            var r=c.results().get(i);
            questions.add(new QuestionResult(r.questionId(),c.paper().questions().get(i).stem(),r.score(),
                    r.maxScore(),r.comment(),r.answer()));
        }
        return new Review(item.getTaskId(),item.getStudentId(),c.task().getTaskTitle(),item.getScore(),
                item.getTotalScore(),c.submission()==null ? null : c.submission().getTeacherComment(),
                item.getAuditVersion(),questions,
                corrections.findByTaskIdAndStudentIdOrderByIdDesc(item.getTaskId(),item.getStudentId()));
    }

    @Transactional(readOnly=true)
    public Review review(Long taskId,Long studentId) {
        return view(read(taskId,studentId));
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Review correct(Change input) {
        Long teacher=access.teacherId();
        if (input.taskId()==null || input.studentId()==null || input.version()==null || input.reason()==null
                || input.reason().isBlank() || input.reason().length()>500)
            throw new BusinessException(400,"请指定任务、学生、版本和不超过 500 字的更正原因");
        if (input.comment()!=null && input.comment().length()>2000) throw new BusinessException(400,"评语过长");
        tasks.lockTask(input.taskId()).orElseThrow(ClassAccess::denied);
        var c=read(input.taskId(),input.studentId());
        var item=c.item();
        if (item.getAuditVersion()!=input.version()) throw new BusinessException(409,"成绩已更新，请刷新后复核");
        String oldComment;
        BigDecimal oldScore;
        BigDecimal oldTotal=item.getScore();
        var now=ExamClock.now();
        String comment=input.comment();
        if (c.attempt()!=null) {
            var rows=c.results();
            int index=-1;
            for (int i=0;i<rows.size();i++) if (rows.get(i).questionId().equals(input.questionId())) index=i;
            if (index<0) throw new BusinessException(400,"请选择本场考试的具体题目后更正");
            Result previous=rows.get(index);
            GradePublicationService.validateMark(input.score(),previous.maxScore());
            oldComment=previous.comment();
            oldScore=previous.score();
            if (comment==null) comment=oldComment;
            Boolean correct=previous.objective() ? Boolean.valueOf(previous.maxScore().compareTo(input.score())==0) : null;
            rows.set(index,new Result(previous.questionId(),previous.questionType(),previous.answer(),previous.maxScore(),
                    previous.objective(),correct,input.score(),comment,"GRADED",previous.paperRevision(),
                    previous.knowledgeNodeIds(),previous.knowledgeNodeNames()));
            ExamMarking.record(c.attempt(),c.paper(),rows,true);
            item.setScore(c.attempt().getTotalScore());
        } else {
            if (input.questionId()!=null) throw new BusinessException(400,"作业成绩请按任务更正");
            GradePublicationService.validateMark(input.score(),item.getTotalScore());
            oldScore=oldTotal;
            oldComment=c.submission().getTeacherComment();
            if (comment==null) comment=oldComment;
            c.submission().setScore(input.score());
            c.submission().setTeacherComment(comment);
            c.submission().setGradedAt(now);
            c.submission().setGradedBy(teacher);
            item.setScore(input.score());
        }
        item.setCorrectedAt(now);
        item.setGradedAt(now);
        item.advanceAuditVersion();
        corrections.save(new GradeCorrection(item,teacher,input.questionId(),oldScore,input.score(),oldTotal,
                oldComment,comment,input.reason().strip()));
        return view(c);
    }
}
