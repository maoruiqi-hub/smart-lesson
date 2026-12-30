package com.smartcourse.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "course")
public class Course extends BaseEntity {
    @Column(name = "knowledge_version")
    private Integer knowledgeVersion;

    public Integer getKnowledgeVersion() { return knowledgeVersion; }
    public void setKnowledgeVersion(Integer version) { this.knowledgeVersion = version; }

    @Column(name = "course_code", nullable = false, unique = true, length = 40)
    private String courseCode;

    @Column(name = "course_name", nullable = false)
    private String courseName;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "details_json", columnDefinition = "text")
    private String detailsJson;

    @Column(name = "revision", nullable = false)
    private Long revision;

    public String getCourseCode() { return courseCode; }
    public void setCourseCode(String courseCode) { this.courseCode = courseCode; }
    public String getCourseName() { return courseName; }
    public void setCourseName(String courseName) { this.courseName = courseName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getDetailsJson() { return detailsJson; }
    public void setDetailsJson(String detailsJson) { this.detailsJson = detailsJson; }
    public Long getRevision() { return revision; }
    public void setRevision(Long revision) { this.revision = revision; }
}
