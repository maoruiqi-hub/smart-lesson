package com.smartcourse.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "course_chapter")
public class CourseChapter extends BaseEntity {
    @Column(name = "course_id", nullable = false)
    private Long courseId;

    @Column(name = "parent_id")
    private Long parentId;

    @Column(name = "code", length = 80)
    private String code;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "node_type", nullable = false, length = 8)
    private String nodeType;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Column(name = "published", nullable = false)
    private Boolean published;

    public Long getCourseId() { return courseId; }
    public void setCourseId(Long courseId) { this.courseId = courseId; }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getNodeType() { return nodeType; }
    public void setNodeType(String nodeType) { this.nodeType = nodeType; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public Boolean getPublished() { return published; }
    public void setPublished(Boolean published) { this.published = published; }
}
