package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.List;
import jakarta.persistence.Transient;

@Entity
@Table(name = "question", uniqueConstraints = @jakarta.persistence.UniqueConstraint(
        name = "uk_question_bank", columnNames = {"course_id","bank_code"}))
public class Question extends BaseEntity {
    @Transient private List<Long> knowledgeNodeIds = List.of();
    @Transient private List<String> knowledgeNodeNames = List.of();
    @Transient private List<Long> validKnowledgeNodeIds = List.of();
    @Transient private List<Long> invalidKnowledgeNodeIds = List.of();

    public List<Long> getKnowledgeNodeIds() { return knowledgeNodeIds; }
    public List<String> getKnowledgeNodeNames() { return knowledgeNodeNames; }
    public List<Long> getValidKnowledgeNodeIds() { return validKnowledgeNodeIds; }
    public List<Long> getInvalidKnowledgeNodeIds() { return invalidKnowledgeNodeIds; }

    public void displayKnowledge(List<Long> ids, List<String> names, List<Long> validIds, List<Long> invalidIds) {
        knowledgeNodeIds = ids;
        knowledgeNodeNames = names;
        validKnowledgeNodeIds = validIds;
        invalidKnowledgeNodeIds = invalidIds;
    }

    @Column(name = "course_id")
    private Long courseId;

    public Long getCourseId() { return courseId; }
    public void setCourseId(Long courseId) { this.courseId = courseId; }


    @Column(name = "class_id")
    private Long classId;

    @Column(name = "catalog_node_id")
    private Long catalogNodeId;

    @Column(name = "question_type", nullable = false, length = 32)
    private String questionType;

    @Column(name = "stem", nullable = false, columnDefinition = "text")
    private String stem;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "options_json", columnDefinition = "json")
    private String optionsJson;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "answer_json", columnDefinition = "json")
    private String answerJson;

    @Column(name = "analysis", columnDefinition = "text")
    private String analysis;

    @Column(name = "difficulty", nullable = false, length = 32)
    private String difficulty;

    @Column(name = "score", nullable = false, precision = 6, scale = 2)
    private BigDecimal score;

    @Column(name = "coding_language", length = 32)
    private String codingLanguage;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "judge_config_json", columnDefinition = "json")
    private String judgeConfigJson;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "bank_code", length = 48)
    private String bankCode;

    public String getBankCode() { return bankCode; }
    public void setBankCode(String bankCode) { this.bankCode = bankCode; }

    @Column(name = "created_by")
    private Long createdBy;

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

    public String getQuestionType() {
        return questionType;
    }

    public void setQuestionType(String questionType) {
        this.questionType = questionType;
    }

    public String getStem() {
        return stem;
    }

    public void setStem(String stem) {
        this.stem = stem;
    }

    public String getOptionsJson() {
        return optionsJson;
    }

    public void setOptionsJson(String optionsJson) {
        this.optionsJson = optionsJson;
    }

    public String getAnswerJson() {
        return answerJson;
    }

    public void setAnswerJson(String answerJson) {
        this.answerJson = answerJson;
    }

    public String getAnalysis() {
        return analysis;
    }

    public void setAnalysis(String analysis) {
        this.analysis = analysis;
    }

    public String getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(String difficulty) {
        this.difficulty = difficulty;
    }

    public BigDecimal getScore() {
        return score;
    }

    public void setScore(BigDecimal score) {
        this.score = score;
    }

    public String getCodingLanguage() {
        return codingLanguage;
    }

    public void setCodingLanguage(String codingLanguage) {
        this.codingLanguage = codingLanguage;
    }

    public String getJudgeConfigJson() {
        return judgeConfigJson;
    }

    public void setJudgeConfigJson(String judgeConfigJson) {
        this.judgeConfigJson = judgeConfigJson;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }
}
