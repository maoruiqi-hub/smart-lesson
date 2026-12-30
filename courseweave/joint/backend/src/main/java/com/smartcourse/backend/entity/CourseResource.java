package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

@Entity
@Table(name = "course_resource")
public class CourseResource extends BaseEntity {

    @Column(name = "class_id")
    private Long classId;

    @Column(name = "catalog_node_id")
    private Long catalogNodeId;

    @Column(name = "uploader_id", nullable = false)
    private Long uploaderId;

    @Column(name = "resource_title", nullable = false, length = 160)
    private String resourceTitle;

    @Column(name = "resource_type", nullable = false, length = 32)
    private String resourceType;

    @Column(name = "file_url", length = 500)
    private String fileUrl;

    @Column(name = "file_name")
    private String fileName;

    @Column(name = "file_size")
    private Long fileSize;

    @Column(name = "mime_type", length = 128)
    private String mimeType;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "knowledge_node_ids_json", columnDefinition = "json")
    private String knowledgeNodeIdsJson;

    @Column(name = "preview_status", nullable = false, length = 32)
    private String previewStatus;

    @Column(name = "download_enabled", nullable = false)
    private Boolean downloadEnabled;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Transient
    private String className;

    @Transient
    private String uploaderName;

    public Long getClassId() {
        return classId;
    }

    public void setClassId(Long classId) {
        this.classId = classId;
    }

    public Long getCatalogNodeId() {
        return catalogNodeId;
    }

    public void setCatalogNodeId(Long catalogNodeId) {
        this.catalogNodeId = catalogNodeId;
    }

    public Long getUploaderId() {
        return uploaderId;
    }

    public void setUploaderId(Long uploaderId) {
        this.uploaderId = uploaderId;
    }

    public String getResourceTitle() {
        return resourceTitle;
    }

    public void setResourceTitle(String resourceTitle) {
        this.resourceTitle = resourceTitle;
    }

    public String getResourceType() {
        return resourceType;
    }

    public void setResourceType(String resourceType) {
        this.resourceType = resourceType;
    }

    public String getFileUrl() {
        return fileUrl;
    }

    public void setFileUrl(String fileUrl) {
        this.fileUrl = fileUrl;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public void setFileSize(Long fileSize) {
        this.fileSize = fileSize;
    }

    public String getMimeType() {
        return mimeType;
    }

    public void setMimeType(String mimeType) {
        this.mimeType = mimeType;
    }

    public Integer getDurationSeconds() {
        return durationSeconds;
    }

    public void setDurationSeconds(Integer durationSeconds) {
        this.durationSeconds = durationSeconds;
    }

    public String getKnowledgeNodeIdsJson() {
        return knowledgeNodeIdsJson;
    }

    public void setKnowledgeNodeIdsJson(String knowledgeNodeIdsJson) {
        this.knowledgeNodeIdsJson = knowledgeNodeIdsJson;
    }

    public String getPreviewStatus() {
        return previewStatus;
    }

    public void setPreviewStatus(String previewStatus) {
        this.previewStatus = previewStatus;
    }

    public Boolean getDownloadEnabled() {
        return downloadEnabled;
    }

    public void setDownloadEnabled(Boolean downloadEnabled) {
        this.downloadEnabled = downloadEnabled;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public String getUploaderName() {
        return uploaderName;
    }

    public void setUploaderName(String uploaderName) {
        this.uploaderName = uploaderName;
    }
}
