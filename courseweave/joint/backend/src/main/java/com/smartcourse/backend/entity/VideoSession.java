package com.smartcourse.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name="video_study_session",indexes=@Index(name="ix_study_resume",columnList="class_id,student_id,asset,revision,last_at"))
public class VideoSession {
    @Id @Column(name="id",length=36) public String id;
    @Column(name="class_id") public Long classId;
    @Column(name="student_id") public Long studentId;
    @Column(name="task_id") public Long taskId;
    @Column(name="asset",length=48) public String asset;
    @Column(name="revision",length=36) public String revision;
    @Column(name="opened_at") public long openedAt;
    @Column(name="last_at") public long lastAt;
    @Column(name="position_ms") public long positionMs;
    @Column(name="closed") public boolean closed;
}
