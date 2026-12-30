package com.smartcourse.backend.kingbase.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "kb_student_profile")
public class KbStudentProfile extends KbBaseEntity {

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "school", length = 128)
    private String school;

    @Column(name = "student_no", length = 64)
    private String studentNo;

    @Column(name = "department", length = 128)
    private String department;

    @Column(name = "grade", length = 64)
    private String grade;

    @Column(name = "major", length = 128)
    private String major;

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

    public String getStudentNo() {
        return studentNo;
    }

    public void setStudentNo(String studentNo) {
        this.studentNo = studentNo;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public String getGrade() {
        return grade;
    }

    public void setGrade(String grade) {
        this.grade = grade;
    }

    public String getMajor() {
        return major;
    }

    public void setMajor(String major) {
        this.major = major;
    }
}
