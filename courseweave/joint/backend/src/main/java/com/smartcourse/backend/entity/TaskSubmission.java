package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "task_submission")
public class TaskSubmission extends BaseEntity {

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "submit_text", columnDefinition = "longtext")
    private String submitText;

    @Column(name = "submit_file_url", length = 500)
    private String submitFileUrl;

    @Column(name = "submit_file_name")
    private String submitFileName;

    @Column(name = "submit_extra_json", columnDefinition = "json")
    private String submitExtraJson;

    @Column(name = "submit_at")
    private LocalDateTime submitAt;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "score", precision = 6, scale = 2)
    private BigDecimal score;

    @Column(name = "teacher_comment", columnDefinition = "text")
    private String teacherComment;

    @Column(name = "graded_by")
    private Long gradedBy;

    @Column(name = "graded_at")
    private LocalDateTime gradedAt;

    @Column(name = "ai_result_id")
    private Long aiResultId;

    public Long getTaskId() {
        return taskId;
    }

    public void setTaskId(Long taskId) {
        this.taskId = taskId;
    }

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public String getSubmitText() {
        return submitText;
    }

    public void setSubmitText(String submitText) {
        this.submitText = submitText;
    }

    public String getSubmitFileUrl() {
        return submitFileUrl;
    }

    public void setSubmitFileUrl(String submitFileUrl) {
        this.submitFileUrl = submitFileUrl;
    }

    public String getSubmitFileName() {
        return submitFileName;
    }

    public void setSubmitFileName(String submitFileName) {
        this.submitFileName = submitFileName;
    }

    public String getSubmitExtraJson() {
        return submitExtraJson;
    }

    public void setSubmitExtraJson(String submitExtraJson) {
        this.submitExtraJson = submitExtraJson;
    }

    public LocalDateTime getSubmitAt() {
        return submitAt;
    }

    public void setSubmitAt(LocalDateTime submitAt) {
        this.submitAt = submitAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public BigDecimal getScore() {
        return score;
    }

    public void setScore(BigDecimal score) {
        this.score = score;
    }

    public String getTeacherComment() {
        return teacherComment;
    }

    public void setTeacherComment(String teacherComment) {
        this.teacherComment = teacherComment;
    }

    public Long getGradedBy() {
        return gradedBy;
    }

    public void setGradedBy(Long gradedBy) {
        this.gradedBy = gradedBy;
    }

    public LocalDateTime getGradedAt() {
        return gradedAt;
    }

    public void setGradedAt(LocalDateTime gradedAt) {
        this.gradedAt = gradedAt;
    }

    public Long getAiResultId() {
        return aiResultId;
    }

    public void setAiResultId(Long aiResultId) {
        this.aiResultId = aiResultId;
    }
}
