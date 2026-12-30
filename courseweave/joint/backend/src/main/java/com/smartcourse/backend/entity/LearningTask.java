package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "learning_task")
public class LearningTask extends BaseEntity {

    @Column(name = "class_id", nullable = false)
    private Long classId;

    @Column(name = "catalog_node_id")
    private Long catalogNodeId;

    @Column(name = "paper_id")
    private Long paperId;

    @Column(name = "creator_id", nullable = false)
    private Long creatorId;

    @Column(name = "task_title", nullable = false, length = 160)
    private String taskTitle;

    @Column(name = "task_type", nullable = false, length = 32)
    private String taskType;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "resource_ids_json", columnDefinition = "json")
    private String resourceIdsJson;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "knowledge_node_ids_json", columnDefinition = "json")
    private String knowledgeNodeIdsJson;

    @Column(name = "start_at")
    private LocalDateTime startAt;

    @Column(name = "deadline_at")
    private LocalDateTime deadlineAt;

    @Column(name = "score_component", length = 80)
    private String scoreComponent;

    @Column(name = "submit_method", nullable = false, length = 32)
    private String submitMethod;

    @Column(name = "total_score", nullable = false, precision = 6, scale = 2)
    private BigDecimal totalScore;

    @Column(name = "allow_late_submit", nullable = false)
    private Boolean allowLateSubmit;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    public Long getClassId() {
        return classId;
    }

    public void setClassId(Long classId) {
        this.classId = classId;
    }

    public Long getCatalogNodeId() {
        return catalogNodeId;
    }

    public void setCatalogNodeId(Long catalogNodeId) {
        this.catalogNodeId = catalogNodeId;
    }

    public Long getPaperId() {
        return paperId;
    }

    public void setPaperId(Long paperId) {
        this.paperId = paperId;
    }

    public Long getCreatorId() {
        return creatorId;
    }

    public void setCreatorId(Long creatorId) {
        this.creatorId = creatorId;
    }

    public String getTaskTitle() {
        return taskTitle;
    }

    public void setTaskTitle(String taskTitle) {
        this.taskTitle = taskTitle;
    }

    public String getTaskType() {
        return taskType;
    }

    public void setTaskType(String taskType) {
        this.taskType = taskType;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getResourceIdsJson() {
        return resourceIdsJson;
    }

    public void setResourceIdsJson(String resourceIdsJson) {
        this.resourceIdsJson = resourceIdsJson;
    }

    public String getKnowledgeNodeIdsJson() {
        return knowledgeNodeIdsJson;
    }

    public void setKnowledgeNodeIdsJson(String knowledgeNodeIdsJson) {
        this.knowledgeNodeIdsJson = knowledgeNodeIdsJson;
    }

    public LocalDateTime getStartAt() {
        return startAt;
    }

    public void setStartAt(LocalDateTime startAt) {
        this.startAt = startAt;
    }

    public LocalDateTime getDeadlineAt() {
        return deadlineAt;
    }

    public void setDeadlineAt(LocalDateTime deadlineAt) {
        this.deadlineAt = deadlineAt;
    }

    public String getScoreComponent() {
        return scoreComponent;
    }

    public void setScoreComponent(String scoreComponent) {
        this.scoreComponent = scoreComponent;
    }

    public String getSubmitMethod() {
        return submitMethod;
    }

    public void setSubmitMethod(String submitMethod) {
        this.submitMethod = submitMethod;
    }

    public BigDecimal getTotalScore() {
        return totalScore;
    }

    public void setTotalScore(BigDecimal totalScore) {
        this.totalScore = totalScore;
    }

    public Boolean getAllowLateSubmit() {
        return allowLateSubmit;
    }

    public void setAllowLateSubmit(Boolean allowLateSubmit) {
        this.allowLateSubmit = allowLateSubmit;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    @jakarta.persistence.Column(name="video_threshold")
    private Integer videoThreshold;
    public Integer getVideoThreshold(){return videoThreshold;}
    public void setVideoThreshold(Integer threshold){this.videoThreshold=threshold;}
}
