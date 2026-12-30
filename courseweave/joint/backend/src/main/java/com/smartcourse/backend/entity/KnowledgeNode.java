package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "knowledge_node")
public class KnowledgeNode extends BaseEntity {

    @Column(name = "formal_course_id")
    private Long courseId;

    @Column(name = "catalog_node_id")
    private Long catalogNodeId;

    @Column(name = "node_name", nullable = false, length = 128)
    private String nodeName;

    @Column(name = "node_code", length = 64)
    private String nodeCode;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "difficulty", length = 32)
    private String difficulty;

    @Column(name = "level", nullable = false)
    private Integer level;

    @Column(name = "parent_id")
    private Long parentId;

    @Column(name = "source_type", nullable = false, length = 32)
    private String sourceType;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    public Long getCourseId() {
        return courseId;
    }

    public void setCourseId(Long courseId) {
        this.courseId = courseId;
    }

    public Long getCatalogNodeId() {
        return catalogNodeId;
    }

    public void setCatalogNodeId(Long catalogNodeId) {
        this.catalogNodeId = catalogNodeId;
    }

    public String getNodeName() {
        return nodeName;
    }

    public void setNodeName(String nodeName) {
        this.nodeName = nodeName;
    }

    public String getNodeCode() {
        return nodeCode;
    }

    public void setNodeCode(String nodeCode) {
        this.nodeCode = nodeCode;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(String difficulty) {
        this.difficulty = difficulty;
    }

    public Integer getLevel() {
        return level;
    }

    public void setLevel(Integer level) {
        this.level = level;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public String getSourceType() {
        return sourceType;
    }

    public void setSourceType(String sourceType) {
        this.sourceType = sourceType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
