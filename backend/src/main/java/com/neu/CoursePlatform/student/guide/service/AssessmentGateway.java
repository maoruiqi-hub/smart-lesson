package com.neu.CoursePlatform.student.guide.service;

import com.neu.CoursePlatform.student.guide.GuideModels;

import java.time.OffsetDateTime;

public interface AssessmentGateway {
    /**
     * 读取某学生某课程的成绩与知识点分数快照。实现必须总是返回可渲染快照；
     * 外组不可用时按 auto 策略回退，不抛异常给页面。
     */
    GuideModels.AssessmentSnapshot fetch(String studentNo, String courseCode, OffsetDateTime asOf);
}
