package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "foundation_class")
public class FoundationClass extends BaseEntity {

    @Column(name = "school", nullable = false, length = 128)
    private String school;

    @Column(name = "class_name", nullable = false, unique = true, length = 128)
    private String className;

    @Column(name = "college", length = 128)
    private String college;

    @Column(name = "major", length = 128)
    private String major;

    @Column(name = "grade", length = 64)
    private String grade;

    @Column(name = "status", nullable = false, length = 32)
    private String status = "ACTIVE";

    public String getSchool() { return school; }
    public void setSchool(String school) { this.school = school; }
    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }
    public String getCollege() { return college; }
    public void setCollege(String college) { this.college = college; }
    public String getMajor() { return major; }
    public void setMajor(String major) { this.major = major; }
    public String getGrade() { return grade; }
    public void setGrade(String grade) { this.grade = grade; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}