package com.smartcourse.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name="video_span",uniqueConstraints=@UniqueConstraint(name="uq_study_event",columnNames={"session_id","event_key"}),
    indexes={@Index(name="ix_span_scope",columnList="class_id,asset,revision,student_id,began"),
             @Index(name="ix_span_time",columnList="student_id,ended")})
public class VideoSpan {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="id") public Long id;
    @Column(name="class_id") public Long classId;
    @Column(name="student_id") public Long studentId;
    @Column(name="asset",length=48) public String asset;
    @Column(name="revision",length=36) public String revision;
    @Column(name="session_id",length=36) public String sessionId;
    @Column(name="event_key",length=80) public String eventKey;
    @Column(name="from_ms") public long fromMs;
    @Column(name="to_ms") public long toMs;
    @Column(name="began") public long began;
    @Column(name="ended") public long ended;
    @Column(name="speed") public double speed;
}
