package com.neu.CoursePlatform.student.guide.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t62_recommendation_feedback")
public class GuideRecommendationFeedback {
    @TableId(value = "id", type = IdType.INPUT)
    private String id;
    private String recId;
    private String studentNo;
    private String courseCode;
    private String actionId;
    private String stepId;
    private String event;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
