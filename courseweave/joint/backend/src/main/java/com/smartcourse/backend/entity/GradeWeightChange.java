package com.smartcourse.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="grade_weight_change",uniqueConstraints=@UniqueConstraint(name="uk_grade_weight_version",columnNames={"class_id","revision"}))
public class GradeWeightChange {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="class_id",nullable=false) private Long classId;
    @Column(name="teacher_id",nullable=false) private Long teacherId;
    @Column(nullable=false) private Integer revision;
    @Column(name="before_weights",columnDefinition="text") private String beforeWeights;
    @Column(name="after_weights",columnDefinition="text") private String afterWeights;
    @Column(name="changed_at",nullable=false) private LocalDateTime changedAt;

    protected GradeWeightChange() {}
    public GradeWeightChange(Long classId,Long teacherId,int revision,String before,String after) {
        this.classId=classId;
        this.teacherId=teacherId;
        this.revision=revision;
        this.beforeWeights=before;
        this.afterWeights=after;
        this.changedAt=com.smartcourse.backend.service.ExamClock.now();
    }
}
