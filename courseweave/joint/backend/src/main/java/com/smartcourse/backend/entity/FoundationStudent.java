package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "foundation_student")
public class FoundationStudent extends BaseEntity {

    @Column(name = "school", nullable = false, length = 128)
    private String school;

    @Column(name = "student_no", nullable = false, unique = true, length = 64)
    private String studentNo;

    @Column(name = "real_name", nullable = false, length = 64)
    private String realName;

    @Column(name = "email", length = 128)
    private String email;

    @Column(name = "college", length = 128)
    private String college;

    @Column(name = "major", length = 128)
    private String major;

    @Column(name = "grade", length = 64)
    private String grade;

    @Column(name = "admin_class_name", length = 128)
    private String adminClassName;

    @Column(name = "bound_user_id")
    private Long boundUserId;

    @Column(name = "status", nullable = false, length = 32)
    private String status = "ACTIVE";

    public String getSchool() { return school; }
    public void setSchool(String school) { this.school = school; }
    public String getStudentNo() { return studentNo; }
    public void setStudentNo(String studentNo) { this.studentNo = studentNo; }
    public String getRealName() { return realName; }
    public void setRealName(String realName) { this.realName = realName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getCollege() { return college; }
    public void setCollege(String college) { this.college = college; }
    public String getMajor() { return major; }
    public void setMajor(String major) { this.major = major; }
    public String getGrade() { return grade; }
    public void setGrade(String grade) { this.grade = grade; }
    public String getAdminClassName() { return adminClassName; }
    public void setAdminClassName(String adminClassName) { this.adminClassName = adminClassName; }
    public Long getBoundUserId() { return boundUserId; }
    public void setBoundUserId(Long boundUserId) { this.boundUserId = boundUserId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}