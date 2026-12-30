package com.smartcourse.backend.kingbase.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "kb_teacher_profile")
public class KbTeacherProfile extends KbBaseEntity {

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "school", length = 128)
    private String school;

    @Column(name = "teacher_no", length = 64)
    private String teacherNo;

    @Column(name = "department", length = 128)
    private String department;

    @Column(name = "title", length = 64)
    private String title;

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getSchool() {
        return school;
    }

    public void setSchool(String school) {
        this.school = school;
    }

    public String getTeacherNo() {
        return teacherNo;
    }

    public void setTeacherNo(String teacherNo) {
        this.teacherNo = teacherNo;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }
}
