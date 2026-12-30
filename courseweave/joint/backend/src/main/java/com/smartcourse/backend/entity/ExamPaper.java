package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "exam_paper")
public class ExamPaper extends BaseEntity {
    @Column(name = "paper_status", length = 16)
    private String status = "READY";

    @Column(name = "paper_revision")
    private Integer revision = 1;

    @Column(name = "instructions", columnDefinition = "text")
    private String instructions;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "summary_json", columnDefinition = "json")
    private String summaryJson;

    public String getStatus() {
        return status == null ? ("DRAFT".equals(generateType) ? "DRAFT" : "READY") : status;
    }
    public void setStatus(String status) { this.status = status; }
    public Integer getRevision() { return revision == null ? 1 : revision; }
    public void setRevision(Integer revision) { this.revision = revision; }
    public String getInstructions() { return instructions; }
    public void setInstructions(String instructions) { this.instructions = instructions; }
    public String getSummaryJson() { return summaryJson; }
    public void setSummaryJson(String summaryJson) { this.summaryJson = summaryJson; }
    @Column(name = "course_id")
    private Long courseId;

    public Long getCourseId() { return courseId; }
    public void setCourseId(Long courseId) { this.courseId = courseId; }


    @Column(name = "class_id")
    private Long classId;

    @Column(name = "paper_title", nullable = false, length = 160)
    private String paperTitle;

    @Column(name = "generate_type", nullable = false, length = 32)
    private String generateType;

    @Column(name = "total_score", nullable = false, precision = 6, scale = 2)
    private BigDecimal totalScore;

    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "rule_json", columnDefinition = "json")
    private String ruleJson;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    public Long getClassId() {
        return classId;
    }

    public void setClassId(Long classId) {
        this.classId = classId;
    }

    public String getPaperTitle() {
        return paperTitle;
    }

    public void setPaperTitle(String paperTitle) {
        this.paperTitle = paperTitle;
    }

    public String getGenerateType() {
        return generateType;
    }

    public void setGenerateType(String generateType) {
        this.generateType = generateType;
    }

    public BigDecimal getTotalScore() {
        return totalScore;
    }

    public void setTotalScore(BigDecimal totalScore) {
        this.totalScore = totalScore;
    }

    public Integer getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(Integer durationMinutes) {
        this.durationMinutes = durationMinutes;
    }

    public String getRuleJson() {
        return ruleJson;
    }

    public void setRuleJson(String ruleJson) {
        this.ruleJson = ruleJson;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }
}
