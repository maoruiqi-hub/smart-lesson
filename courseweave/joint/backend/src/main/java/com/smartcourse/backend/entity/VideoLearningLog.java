package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "video_learning_log")
public class VideoLearningLog extends BaseEntity {

    @Column(name = "video_id", nullable = false)
    private Long videoId;

    @Column(name = "resource_id")
    private Long resourceId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "play_start_second", nullable = false)
    private Integer playStartSecond;

    @Column(name = "play_end_second", nullable = false)
    private Integer playEndSecond;

    @Column(name = "watched_seconds", nullable = false)
    private Integer watchedSeconds;

    @Column(name = "action_type", nullable = false, length = 32)
    private String actionType;

    @Column(name = "event_at", nullable = false)
    private LocalDateTime eventAt;

    @Column(name = "client_session_id", length = 128)
    private String clientSessionId;

    public Long getVideoId() {
        return videoId;
    }

    public void setVideoId(Long videoId) {
        this.videoId = videoId;
    }

    public Long getResourceId() {
        return resourceId;
    }

    public void setResourceId(Long resourceId) {
        this.resourceId = resourceId;
    }

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public Integer getPlayStartSecond() {
        return playStartSecond;
    }

    public void setPlayStartSecond(Integer playStartSecond) {
        this.playStartSecond = playStartSecond;
    }

    public Integer getPlayEndSecond() {
        return playEndSecond;
    }

    public void setPlayEndSecond(Integer playEndSecond) {
        this.playEndSecond = playEndSecond;
    }

    public Integer getWatchedSeconds() {
        return watchedSeconds;
    }

    public void setWatchedSeconds(Integer watchedSeconds) {
        this.watchedSeconds = watchedSeconds;
    }

    public String getActionType() {
        return actionType;
    }

    public void setActionType(String actionType) {
        this.actionType = actionType;
    }

    public LocalDateTime getEventAt() {
        return eventAt;
    }

    public void setEventAt(LocalDateTime eventAt) {
        this.eventAt = eventAt;
    }

    public String getClientSessionId() {
        return clientSessionId;
    }

    public void setClientSessionId(String clientSessionId) {
        this.clientSessionId = clientSessionId;
    }
}

