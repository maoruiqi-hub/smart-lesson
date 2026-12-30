package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "foundation_teacher")
public class FoundationTeacher extends BaseEntity {

    @Column(name = "school", nullable = false, length = 128)
    private String school;

    @Column(name = "teacher_no", nullable = false, unique = true, length = 64)
    private String teacherNo;

    @Column(name = "real_name", nullable = false, length = 64)
    private String realName;

    @Column(name = "email", length = 128)
    private String email;

    @Column(name = "department", length = 128)
    private String department;

    @Column(name = "title", length = 64)
    private String title;

    @Column(name = "bound_user_id")
    private Long boundUserId;

    @Column(name = "status", nullable = false, length = 32)
    private String status = "ACTIVE";

    public String getSchool() { return school; }
    public void setSchool(String school) { this.school = school; }
    public String getTeacherNo() { return teacherNo; }
    public void setTeacherNo(String teacherNo) { this.teacherNo = teacherNo; }
    public String getRealName() { return realName; }
    public void setRealName(String realName) { this.realName = realName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Long getBoundUserId() { return boundUserId; }
    public void setBoundUserId(Long boundUserId) { this.boundUserId = boundUserId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}