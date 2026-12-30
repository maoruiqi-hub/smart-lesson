package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "exam_paper_question")
public class ExamPaperQuestion {
    @com.fasterxml.jackson.annotation.JsonIgnore
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "question_snapshot_json", columnDefinition = "json")
    private String questionSnapshotJson;

    public String getQuestionSnapshotJson() { return questionSnapshotJson; }

    public void setQuestionSnapshotJson(String questionSnapshotJson) {
        this.questionSnapshotJson = questionSnapshotJson;
    }

    @jakarta.persistence.Id
    @jakarta.persistence.GeneratedValue(strategy = jakarta.persistence.GenerationType.IDENTITY)
    private Long id;

    @Column(name = "paper_id", nullable = false)
    private Long paperId;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "question_score", nullable = false, precision = 6, scale = 2)
    private BigDecimal questionScore;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    /** SQL NULL denotes a legacy paper. Its historical knowledge coverage is unknown. */
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "knowledge_node_ids_json", columnDefinition = "json")
    private String knowledgeNodeIdsJson;

    public String getKnowledgeNodeIdsJson() {
        return knowledgeNodeIdsJson;
    }

    public void setKnowledgeNodeIdsJson(String knowledgeNodeIdsJson) {
        this.knowledgeNodeIdsJson = knowledgeNodeIdsJson;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getPaperId() {
        return paperId;
    }

    public void setPaperId(Long paperId) {
        this.paperId = paperId;
    }

    public Long getQuestionId() {
        return questionId;
    }

    public void setQuestionId(Long questionId) {
        this.questionId = questionId;
    }

    public BigDecimal getQuestionScore() {
        return questionScore;
    }

    public void setQuestionScore(BigDecimal questionScore) {
        this.questionScore = questionScore;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }
}
