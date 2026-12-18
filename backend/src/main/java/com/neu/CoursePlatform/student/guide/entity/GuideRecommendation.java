package com.neu.CoursePlatform.student.guide.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("t62_recommendation")
public class GuideRecommendation {
    @TableId(value = "rec_id", type = IdType.INPUT)
    private String recId;
    private String studentNo;
    private String courseCode;
    private String kpId;
    private String source;
    private String status;
    private String modelStatus;
    private BigDecimal priority;
    private String evidenceVersion;
    private String gradeVersion;
    private String ruleVersion;
    private String feedbackVersion;
    private String compositeVersion;
    private String reason;
    private String checkText;
    private String evidenceIdsJson;
    private String stepsJson;
    private String alternativeJson;
    private String modelHypothesis;
    private String failureCategory;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime generatedAt;
    private String replacedBy;
}
