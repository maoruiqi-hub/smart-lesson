package com.smartcourse.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Internal use only. Never serialize the solution-bearing snapshot to a student. */
@Entity
@Table(name="exam_publication", uniqueConstraints = @UniqueConstraint(name="uk_exam_publish_request",
        columnNames={"teacher_id","request_id","class_id"}))
public class ExamPublication {
    @Id @Column(name="task_id") private Long taskId;
    @Column(name="teacher_id",nullable=false) private Long teacherId;
    @Column(name="class_id",nullable=false) private Long classId;
    @Column(name="paper_id",nullable=false) private Long paperId;
    @Column(name="request_id",nullable=false,length=80) private String requestId;
    @Column(name="revision",nullable=false) private Integer revision;
    @Column(name="duration_minutes",nullable=false) private Integer durationMinutes;
    @Column(name="question_count",nullable=false) private Integer questionCount;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name="snapshot_json",nullable=false,columnDefinition="json")
    private String snapshotJson;

    protected ExamPublication() {}
    public ExamPublication(LearningTask task, String requestId, int revision, int durationMinutes,
                           int questionCount, String snapshotJson) {
        this.taskId = task.getId();
        this.teacherId = task.getCreatorId();
        this.classId = task.getClassId();
        this.paperId = task.getPaperId();
        this.requestId = requestId;
        this.revision = revision;
        this.durationMinutes = durationMinutes;
        this.questionCount = questionCount;
        this.snapshotJson = snapshotJson;
    }

    public Long getTaskId() { return taskId; }
    public Long getClassId() { return classId; }
    public Long getPaperId() { return paperId; }
    public Integer getRevision() { return revision; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public Integer getQuestionCount() { return questionCount; }
    public String snapshot() { return snapshotJson; }
}
