package com.smartcourse.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name="video_marker",uniqueConstraints=@UniqueConstraint(name="uq_study_marker",
    columnNames={"class_id","asset","revision","node_id","from_ms","to_ms"}))
public class VideoMarker {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="id") public Long id;
    @Column(name="class_id") public Long classId;
    @Column(name="node_id") public Long nodeId;
    @Column(name="asset",length=48) public String asset;
    @Column(name="revision",length=36) public String revision;
    @Column(name="from_ms") public long fromMs;
    @Column(name="to_ms") public long toMs;
}
