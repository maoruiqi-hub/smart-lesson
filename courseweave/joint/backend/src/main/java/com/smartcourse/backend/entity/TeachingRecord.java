package com.smartcourse.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="teaching_record", uniqueConstraints=@UniqueConstraint(columnNames={"teacher_id","course_id","kind","record_key"}))
public class TeachingRecord extends BaseEntity {
    @Column(name="teacher_id",nullable=false) public Long teacher;
    @Column(name="course_id",nullable=false) public Long course;
    @Column(length=32,nullable=false) public String kind;
    @Column(name="record_key",length=128,nullable=false) public String recordKey;
    @Column(columnDefinition="LONGTEXT",nullable=false) public String payload;
    @Column(name="expires_at") public LocalDateTime expires;
}
