package com.smartcourse.backend.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Insert-only audit. An exam correction has both per-question and overall before/after values. */
@Entity
@Table(name="grade_correction",indexes=@Index(name="ix_correction_task_student",columnList="task_id,student_id,id"))
public class GradeCorrection {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @Column(name="task_id",nullable=false)
    private Long taskId;
    @Column(name="student_id",nullable=false)
    private Long studentId;
    @Column(name="grade_id")
    private Long gradeId;
    @Column(name="teacher_id",nullable=false)
    private Long teacherId;
    @Column(name="question_id")
    private Long questionId;
    @Column(name="old_score",nullable=false,precision=6,scale=2)
    private BigDecimal oldScore;
    @Column(name="new_score",nullable=false,precision=6,scale=2)
    private BigDecimal newScore;
    @Column(name="old_total",nullable=false,precision=6,scale=2)
    private BigDecimal oldTotal;
    @Column(name="new_total",nullable=false,precision=6,scale=2)
    private BigDecimal newTotal;
    @Column(name="old_comment",columnDefinition="text")
    private String oldComment;
    @Column(name="comment_text",columnDefinition="text")
    private String comment;
    @Column(name="reason",nullable=false,length=500)
    private String reason;
    @Column(name="changed_at",nullable=false)
    private LocalDateTime changedAt;

    protected GradeCorrection() {}

    public GradeCorrection(GradeItem grade, Long teacherId, Long questionId, BigDecimal oldScore,
            BigDecimal newScore, BigDecimal oldTotal, String oldComment, String comment, String reason) {
        this.gradeId=grade.getId();
        this.taskId=grade.getTaskId();
        this.studentId=grade.getStudentId();
        this.teacherId=teacherId;
        this.questionId=questionId;
        this.oldScore=oldScore;
        this.newScore=newScore;
        this.oldTotal=oldTotal;
        this.newTotal=grade.getScore();
        this.oldComment=oldComment;
        this.comment=comment;
        this.reason=reason;
        this.changedAt=grade.getCorrectedAt();
    }

    public GradeCorrection(Long task, Long student, Long teacher, Long question, BigDecimal oldScore,
            BigDecimal newScore, BigDecimal oldTotal, BigDecimal newTotal, String oldComment, String comment,
            LocalDateTime changedAt) {
        this.taskId=task;
        this.studentId=student;
        this.teacherId=teacher;
        this.questionId=question;
        this.oldScore=oldScore;
        this.newScore=newScore;
        this.oldTotal=oldTotal;
        this.newTotal=newTotal;
        this.oldComment=oldComment;
        this.comment=comment;
        this.reason="发布前复核";
        this.changedAt=changedAt;
    }

    public Long getId() { return id; }
    public Long getGradeId() { return gradeId; }
    public Long getTeacherId() { return teacherId; }
    public Long getQuestionId() { return questionId; }
    public BigDecimal getOldScore() { return oldScore; }
    public BigDecimal getNewScore() { return newScore; }
    public BigDecimal getOldTotal() { return oldTotal; }
    public BigDecimal getNewTotal() { return newTotal; }
    public String getOldComment() { return oldComment; }
    public String getComment() { return comment; }
    public String getReason() { return reason; }
    public LocalDateTime getChangedAt() { return changedAt; }
}
