package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.dto.ApiRequests.CreateVideoLogRequest;
import com.smartcourse.backend.dto.ApiRequests.FileUploadResponse;
import com.smartcourse.backend.dto.ApiRequests.UpdateResourceRequest;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.service.KnowledgeBindingService;
import org.springframework.transaction.annotation.Transactional;
import com.smartcourse.backend.entity.VideoLearningLog;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.repository.VideoLearningLogRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

@RestController
public class ResourceController {
    @Autowired private KnowledgeBindingService bindings;
    @Autowired private com.smartcourse.backend.service.ClassAccess access;
    @Autowired private com.smartcourse.backend.service.TeachingScope scope;

    private final CourseResourceRepository courseResourceRepository;
    private final VideoLearningLogRepository videoLearningLogRepository;
    private final TeachingClassRepository teachingClassRepository;
    private final UserRepository userRepository;
    private final ClassStudentRepository classStudentRepository;

    @Value("${file.upload-dir:uploads}")
    private String uploadDir;

    public ResourceController(
            CourseResourceRepository courseResourceRepository,
            VideoLearningLogRepository videoLearningLogRepository,
            TeachingClassRepository teachingClassRepository,
            UserRepository userRepository
    ) {
        this(courseResourceRepository, videoLearningLogRepository, teachingClassRepository, userRepository, null);
    }

    @Autowired
    public ResourceController(
            CourseResourceRepository courseResourceRepository,
            VideoLearningLogRepository videoLearningLogRepository,
            TeachingClassRepository teachingClassRepository,
            UserRepository userRepository,
            ClassStudentRepository classStudentRepository
    ) {
        this.courseResourceRepository = courseResourceRepository;
        this.videoLearningLogRepository = videoLearningLogRepository;
        this.teachingClassRepository = teachingClassRepository;
        this.userRepository = userRepository;
        this.classStudentRepository = classStudentRepository;
    }

    public ApiResponse<CourseResource> createResource(
            Long classId,
            Long catalogNodeId,
            Long uploaderId,
            String resourceTitle,
            String resourceType,
            Integer durationSeconds,
            List<Long> knowledgeNodeIds,
            Boolean downloadEnabled,
            MultipartFile file
    ) {
        return saveUploadedResource(classId, catalogNodeId, uploaderId, resourceTitle, resourceType,
                durationSeconds, knowledgeNodeIds, downloadEnabled, file);
    }

    @Operation(summary = "创建课程资源", description = "使用 multipart/form-data 上传资源文件，Swagger UI 会显示文件选择控件。")
    @Transactional
    @PostMapping(value = "/api/resources", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<CourseResource> createResource(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Parameter(description = "班级 ID", required = true) @RequestParam Long classId,
            @Parameter(description = "所属课程目录节点 ID，空表示整门课程共享") @RequestParam(required = false) Long catalogNodeId,
            @Parameter(description = "上传人 ID", required = true) @RequestParam(required = false) Long uploaderId,
            @Parameter(description = "资源标题", required = true) @RequestParam String resourceTitle,
            @Parameter(description = "资源类型：VIDEO、PDF、PPT、DOC、LINK", required = true) @RequestParam String resourceType,
            @Parameter(description = "视频时长，单位秒") @RequestParam(required = false) Integer durationSeconds,
            @Parameter(description = "关联知识点 ID 列表，可重复传参") @RequestParam(required = false) List<Long> knowledgeNodeIds,
            @Parameter(description = "是否允许下载") @RequestParam(required = false) Boolean downloadEnabled,
            @Parameter(description = "资源文件", required = true) @RequestPart("file") MultipartFile file
    ) {
        Long teacherId = parseUserId(authorization);
        bindings.lock();
        access.manage(classId);
        access.chapter(catalogNodeId);
        return saveUploadedResource(classId, catalogNodeId, teacherId, resourceTitle, resourceType,
                durationSeconds, bindings.optional(knowledgeNodeIds, null), downloadEnabled, file);
    }

    private ApiResponse<CourseResource> saveUploadedResource(
            Long classId,
            Long catalogNodeId,
            Long uploaderId,
            String resourceTitle,
            String resourceType,
            Integer durationSeconds,
            List<Long> knowledgeNodeIds,
            Boolean downloadEnabled,
            MultipartFile file
    ) {
        StoredFile storedFile = storeFile(file);
        CourseResource resource = new CourseResource();
        resource.setClassId(classId);
        resource.setCatalogNodeId(catalogNodeId);
        resource.setUploaderId(uploaderId);
        resource.setResourceTitle(resourceTitle);
        resource.setResourceType(resourceType);
        resource.setFileUrl(storedFile.fileUrl());
        resource.setFileName(storedFile.fileName());
        resource.setFileSize(storedFile.fileSize());
        resource.setMimeType(storedFile.mimeType());
        resource.setDurationSeconds(durationSeconds);
        resource.setKnowledgeNodeIdsJson(RequestMaps.json(knowledgeNodeIds));
        resource.setPreviewStatus("READY");
        resource.setDownloadEnabled(!Boolean.FALSE.equals(downloadEnabled));
        resource.setSortOrder(0);
        return ApiResponse.success(courseResourceRepository.save(resource));
    }

    public ApiResponse<PageResult<CourseResource>> listResources(
            Long classId,
            String resourceType,
            String keyword,
            Integer page,
            Integer pageSize
    ) {
        return listResourcesInternal(null, classId, resourceType, keyword, page, pageSize, false, null);
    }

    public ApiResponse<PageResult<CourseResource>> listResources(String authorization, Long classId, String resourceType,
            String keyword, Integer page, Integer pageSize) {
        return listResources(authorization, classId, resourceType, keyword, page, pageSize, null);
    }

    @GetMapping("/api/resources")
    public ApiResponse<PageResult<CourseResource>> listResources(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) String resourceType,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) List<Long> knowledgeNodeIds
    ) {
        if (classId != null) access.read(classId);
        return listResourcesInternal(parseUserId(authorization), classId, resourceType, keyword, page, pageSize, true, knowledgeNodeIds);
    }

    private ApiResponse<PageResult<CourseResource>> listResourcesInternal(
            Long userId,
            Long classId,
            String resourceType,
            String keyword,
            Integer page,
            Integer pageSize,
            boolean filterByUser,
            List<Long> knowledgeNodeIds
    ) {
        Set<Long> classIds = !filterByUser ? Set.of() : classId != null ? Set.of(classId) : access.classIds();
        List<CourseResource> candidates = filterByUser
                ? new java.util.ArrayList<>(courseResourceRepository.findByClassIdInAndDeletedFalse(classIds))
                : courseResourceRepository.findAll();
        if (filterByUser) candidates.removeIf(r -> !classIds.contains(r.getClassId()));
        if (filterByUser && !access.isTeacher()) {
            Set<Long> assigned = scope.assignedResources(classIds);
            if (!assigned.isEmpty()) courseResourceRepository.findAllById(assigned).stream()
                    .filter(resource -> !classIds.contains(resource.getClassId())).forEach(candidates::add);
            candidates.removeIf(resource -> !scope.publishedResource(resource));
        }
        String safeKeyword = keyword == null ? "" : keyword.trim();
        List<CourseResource> records = candidates.stream()
                .filter(resource -> !Boolean.TRUE.equals(resource.getDeleted()))
                .filter(resource -> !filterByUser || !access.isTeacher()
                        || userId.equals(resource.getUploaderId()) && classIds.contains(resource.getClassId()))
                .filter(resource -> filterByUser || classId == null || classId.equals(resource.getClassId()))
                .filter(resource -> KnowledgeBindingService.matches(resource.getKnowledgeNodeIdsJson(), knowledgeNodeIds))
                .filter(resource -> resourceType == null || resourceType.isBlank() || resourceType.equals(resource.getResourceType()))
                .filter(resource -> safeKeyword.isBlank()
                        || resource.getResourceTitle().contains(safeKeyword)
                        || (resource.getFileName() != null && resource.getFileName().contains(safeKeyword)))
                .toList();
        fillDisplayNames(records);
        return ApiResponse.success(new PageResult<>(records, page, pageSize, (long) records.size()));
    }

    public ApiResponse<CourseResource> getResource(Long resourceId) {
        return ApiResponse.success(findActiveResource(resourceId));
    }

    @GetMapping("/api/resources/{resourceId}")
    public ApiResponse<CourseResource> getResource(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long resourceId
    ) {
        scope.readResource(resourceId);
        return ApiResponse.success(findActiveResource(resourceId));
    }


    @GetMapping("/api/resources/{resourceId}/preview")
    public ApiResponse<Map<String, Object>> previewResource(@PathVariable Long resourceId) {
        scope.readResource(resourceId);
        CourseResource resource = findActiveResource(resourceId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("resourceId", resource.getId());
        result.put("title", resource.getResourceTitle());
        result.put("fileName", resource.getFileName());
        result.put("resourceType", resource.getResourceType());

        Path localPath = resolveLocalUploadPath(resource.getFileUrl());
        if (localPath == null || !Files.exists(localPath)) {
            result.put("previewType", "UNAVAILABLE");
            result.put("message", "未找到可预览的本地文件，请下载查看");
            return ApiResponse.success(result);
        }

        String fileName = lowerText(resource.getFileName() + " " + resource.getFileUrl());
        try {
            if (fileName.endsWith(".docx")) {
                result.put("previewType", "DOCX");
                result.put("paragraphs", extractDocxParagraphs(localPath));
            } else if (fileName.endsWith(".pptx")) {
                result.put("previewType", "PPTX");
                result.put("slides", extractPptxSlides(localPath));
            } else if (fileName.endsWith(".doc") || fileName.endsWith(".ppt")) {
                result.put("previewType", "LEGACY_OFFICE");
                result.put("message", "旧版 .doc/.ppt 为二进制格式，当前在线预览支持 .docx/.pptx，请下载或另存为新版格式后上传");
            } else {
                result.put("previewType", "UNSUPPORTED");
                result.put("message", "当前文件类型无需转换预览或暂不支持转换");
            }
        } catch (Exception exception) {
            result.put("previewType", "FAILED");
            result.put("message", "文件预览生成失败，请下载查看");
        }
        return ApiResponse.success(result);
    }
    @PostMapping(value = "/api/files/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<FileUploadResponse> uploadOwnedFile(@RequestParam("file") MultipartFile file) {
        return uploadFile(file, "users/" + access.userId() + "/");
    }

    public ApiResponse<FileUploadResponse> uploadFile(MultipartFile file) {
        return uploadFile(file, "");
    }

    private ApiResponse<FileUploadResponse> uploadFile(MultipartFile file, String folder) {
        StoredFile storedFile = storeFile(file, folder);
        return ApiResponse.success(new FileUploadResponse(
                storedFile.fileUrl(),
                storedFile.fileName(),
                storedFile.fileSize(),
                storedFile.mimeType()
        ));
    }

    @Transactional
    @PostMapping(value = "/api/resources/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<CourseResource> uploadAndCreateResource(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam("file") MultipartFile file,
            @RequestParam Long classId,
            @RequestParam(required = false) Long catalogNodeId,
            @RequestParam(required = false) Long uploaderId,
            @RequestParam String resourceTitle,
            @RequestParam String resourceType,
            @Parameter(description = "视频时长，单位秒") @RequestParam(required = false) Integer durationSeconds,
            @RequestParam(defaultValue = "true") Boolean downloadEnabled,
            @RequestParam(required = false) List<Long> knowledgeNodeIds
    ) {
        return createResource(authorization, classId, catalogNodeId, uploaderId, resourceTitle, resourceType,
                durationSeconds, knowledgeNodeIds, downloadEnabled, file);
    }

    public ApiResponse<CourseResource> uploadAndCreateResource(
            MultipartFile file,
            Long classId,
            Long catalogNodeId,
            Long uploaderId,
            String resourceTitle,
            String resourceType,
            Integer durationSeconds,
            Boolean downloadEnabled
    ) {
        return saveUploadedResource(classId, catalogNodeId, uploaderId, resourceTitle, resourceType,
                durationSeconds, null, Boolean.TRUE.equals(downloadEnabled), file);
    }

    @PostMapping("/api/video-logs")
    public ApiResponse<VideoLearningLog> createResourceVideoLog(@RequestBody CreateVideoLogRequest request) {
        if (request == null || request.resourceId() == null || request.studentId() == null) {
            throw new BusinessException(400, "日志参数不完整");
        }
        access.self(request.studentId());
        scope.readResource(request.resourceId());
        CourseResource resource = findActiveResource(request.resourceId());
        if (!"VIDEO".equalsIgnoreCase(resource.getResourceType())) {
            throw new BusinessException(400, "只有视频资源可以记录学习日志");
        }

        int start = Math.max(0, valueOrZero(request.playStartSecond()));
        int end = Math.max(start, valueOrZero(request.playEndSecond()));
        int watched = Math.max(0, valueOrZero(request.watchedSeconds()));
        if (watched == 0 && end > start) {
            watched = end - start;
        }

        VideoLearningLog log = new VideoLearningLog();
        log.setResourceId(resource.getId());
        log.setVideoId(resourceLogVideoId(resource.getId()));
        log.setStudentId(request.studentId());
        log.setPlayStartSecond(start);
        log.setPlayEndSecond(end);
        log.setWatchedSeconds(watched);
        log.setActionType(normalizeResourceAction(request.actionType()));
        log.setClientSessionId(request.clientSessionId());
        log.setEventAt(LocalDateTime.now());
        return ApiResponse.success(videoLearningLogRepository.save(log));
    }

    @GetMapping("/api/resources/{resourceId}/tracking")
    public ApiResponse<Map<String, Object>> getResourceTracking(@PathVariable Long resourceId) {
        CourseResource resource = findActiveResource(resourceId);
        scope.ownResource(resource);
        List<VideoLearningLog> logs = "VIDEO".equalsIgnoreCase(resource.getResourceType())
                ? videoLearningLogRepository.findByResourceIdOrVideoId(resourceId, resourceLogVideoId(resourceId))
                : List.of();
        return ApiResponse.success(buildResourceTracking(resource, logs));
    }

    private Map<String, Object> buildResourceTracking(CourseResource resource, List<VideoLearningLog> logs) {
        int duration = resolveTrackingDuration(resource, logs);
        int segmentCount = resolveTrackingSegmentCount(duration);
        double segmentLength = duration > 0 ? duration / (double) segmentCount : 30.0;
        List<SegmentStat> segments = new ArrayList<>();
        for (int i = 0; i < segmentCount; i++) {
            int start = (int) Math.round(i * segmentLength);
            int end = i == segmentCount - 1 && duration > 0 ? duration : (int) Math.round((i + 1) * segmentLength);
            segments.add(new SegmentStat(start, Math.max(end, start + 1)));
        }

        Set<Long> learners = new HashSet<>();
        Map<Long, Integer> watchedByStudent = new LinkedHashMap<>();
        for (VideoLearningLog log : logs) {
            Long studentId = log.getStudentId();
            if (studentId != null) learners.add(studentId);
            int start = Math.max(0, valueOrZero(log.getPlayStartSecond()));
            int end = Math.max(start, valueOrZero(log.getPlayEndSecond()));
            int watched = Math.max(0, valueOrZero(log.getWatchedSeconds()));
            if (watched == 0 && end > start && !isSeekLike(log)) watched = end - start;
            String action = log.getActionType() == null ? "" : log.getActionType().toUpperCase();

            if (action.contains("SEEK") || action.contains("SKIP")) {
                if (end > start) markSegmentRange(start, end, studentId, segments, "skip");
                continue;
            }
            if (action.contains("REPLAY") || action.contains("REPEAT")) {
                if (end > start) markSegmentRange(start, end, studentId, segments, "replay");
            }

            if (studentId != null) {
                watchedByStudent.merge(studentId, watched, Integer::sum);
            }
            for (SegmentStat segment : segments) {
                int overlap = Math.max(0, Math.min(end, segment.endSecond()) - Math.max(start, segment.startSecond()));
                if (overlap > 0) {
                    segment.addWatch(studentId, overlap);
                }
            }
        }

        detectReplayAndSkipFromTimeline(logs, segments);

        int learnerCount = learners.size();
        int totalWatchedSeconds = watchedByStudent.values().stream().mapToInt(Integer::intValue).sum();
        int averageWatchedSeconds = learnerCount > 0 ? Math.round(totalWatchedSeconds / (float) learnerCount) : 0;
        int averageCompletionRate = learnerCount > 0 && duration > 0
                ? Math.min(100, Math.round((float) watchedByStudent.values().stream()
                .mapToInt(seconds -> Math.min(seconds, duration))
                .sum() * 100 / (duration * learnerCount)))
                : 0;

        List<Map<String, Object>> heatmap = segments.stream()
                .map(segment -> {
                    int normalWatchSeconds = segment.normalWatchSeconds();
                    int replayBySeconds = percentage(segment.extraWatchSeconds(), Math.max(1, normalWatchSeconds));
                    int replayByStudent = percentage(segment.replayedStudents(), Math.max(1, learnerCount));
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("label", formatRange(segment.startSecond(), segment.endSecond()));
                    item.put("startSecond", segment.startSecond());
                    item.put("endSecond", segment.endSecond());
                    item.put("watchIntensity", percentage(segment.watchedStudents(), learnerCount));
                    item.put("replayIntensity", Math.min(100, Math.max(replayBySeconds, replayByStudent)));
                    item.put("skipIntensity", percentage(segment.skippedStudents(), learnerCount));
                    item.put("watchStudents", segment.watchedStudents());
                    item.put("replayEvents", segment.replayEvents());
                    item.put("skipEvents", segment.skipEvents());
                    return item;
                })
                .toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("resourceId", resource.getId());
        result.put("durationSeconds", duration);
        result.put("learnerCount", learnerCount);
        result.put("totalWatchedSeconds", totalWatchedSeconds);
        result.put("averageWatchedSeconds", averageWatchedSeconds);
        result.put("averageCompletionRate", averageCompletionRate);
        result.put("skippedSegments", topSegments(segments, "skip"));
        result.put("repeatedSegments", topSegments(segments, "replay"));
        result.put("heatmap", heatmap);
        return result;
    }

    private int resolveTrackingSegmentCount(int duration) {
        if (duration <= 0) return 8;
        int targetSegmentSeconds;
        if (duration <= 180) {
            targetSegmentSeconds = 10;
        } else if (duration <= 600) {
            targetSegmentSeconds = 30;
        } else {
            targetSegmentSeconds = 300;
        }
        return Math.max(1, Math.min(24, (int) Math.ceil(duration / (double) targetSegmentSeconds)));
    }

    private boolean isSeekLike(VideoLearningLog log) {
        String action = log.getActionType() == null ? "" : log.getActionType().toUpperCase();
        return action.contains("SEEK") || action.contains("SKIP") || action.contains("REPLAY") || action.contains("REPEAT");
    }

    private void detectReplayAndSkipFromTimeline(List<VideoLearningLog> logs, List<SegmentStat> segments) {
        Map<String, List<VideoLearningLog>> bySession = new LinkedHashMap<>();
        for (VideoLearningLog log : logs) {
            String key = (log.getStudentId() == null ? "0" : log.getStudentId().toString())
                    + ":" + (log.getClientSessionId() == null ? "" : log.getClientSessionId());
            bySession.computeIfAbsent(key, ignored -> new ArrayList<>()).add(log);
        }
        for (List<VideoLearningLog> sessionLogs : bySession.values()) {
            sessionLogs.sort(Comparator.comparing(VideoLearningLog::getEventAt, Comparator.nullsLast(Comparator.naturalOrder())));
            Integer previousEnd = null;
            Long studentId = null;
            for (VideoLearningLog log : sessionLogs) {
                studentId = log.getStudentId();
                if (isSeekLike(log)) {
                    previousEnd = Math.max(previousEnd == null ? 0 : previousEnd, valueOrZero(log.getPlayEndSecond()));
                    continue;
                }
                int start = Math.max(0, valueOrZero(log.getPlayStartSecond()));
                int end = Math.max(start, valueOrZero(log.getPlayEndSecond()));
                if (previousEnd != null) {
                    if (start + 3 < previousEnd) {
                        markSegmentRange(start, previousEnd, studentId, segments, "replay");
                    } else if (start > previousEnd + 15) {
                        markSegmentRange(previousEnd, start, studentId, segments, "skip");
                    }
                }
                previousEnd = Math.max(previousEnd == null ? 0 : previousEnd, end);
            }
        }
    }

    private List<Map<String, Object>> topSegments(List<SegmentStat> segments, String kind) {
        return segments.stream()
                .filter(segment -> ("skip".equals(kind) ? segment.skipEvents() : segment.replayEvents()) > 0)
                .sorted((a, b) -> Integer.compare(
                        "skip".equals(kind) ? b.skipEvents() : b.replayEvents(),
                        "skip".equals(kind) ? a.skipEvents() : a.replayEvents()
                ))
                .limit(3)
                .map(segment -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("label", formatRange(segment.startSecond(), segment.endSecond()));
                    item.put("intensity", "skip".equals(kind) ? segment.skipEvents() : segment.replayEvents());
                    return item;
                })
                .toList();
    }

    private void markSegmentRange(int startSecond, int endSecond, Long studentId, List<SegmentStat> segments, String kind) {
        int start = Math.max(0, Math.min(startSecond, endSecond));
        int end = Math.max(start, Math.max(startSecond, endSecond));
        for (SegmentStat segment : segments) {
            int overlap = Math.max(0, Math.min(end, segment.endSecond()) - Math.max(start, segment.startSecond()));
            if (overlap <= 0 && !isPointInSegment(start, segment)) continue;
            if ("skip".equals(kind)) segment.markSkipped(studentId);
            if ("replay".equals(kind)) segment.markReplayed(studentId);
        }
    }
    private int resolveTrackingDuration(CourseResource resource, List<VideoLearningLog> logs) {
        if (resource.getDurationSeconds() != null && resource.getDurationSeconds() > 0) {
            return resource.getDurationSeconds();
        }
        return logs.stream()
                .map(VideoLearningLog::getPlayEndSecond)
                .filter(second -> second != null && second > 0)
                .mapToInt(Integer::intValue)
                .max()
                .orElse(0);
    }
    private CourseResource findActiveResource(Long resourceId) {
        return courseResourceRepository.findById(resourceId)
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "资源不存在"));
    }

    private Long resourceLogVideoId(Long resourceId) {
        return -Math.abs(resourceId);
    }

    private String normalizeResourceAction(String actionType) {
        String action = actionType == null || actionType.isBlank() ? "PLAY" : actionType.trim().toUpperCase();
        return action.startsWith("RESOURCE_") ? action : "RESOURCE_" + action;
    }

    private boolean isPointInSegment(int second, SegmentStat segment) {
        return second >= segment.startSecond() && second < segment.endSecond();
    }

    private int percentage(int value, int max) {
        if (value <= 0 || max <= 0) return 0;
        return Math.min(100, Math.max(1, Math.round(value * 100.0f / max)));
    }

    private int valueOrZero(Integer value) {
        return value == null ? 0 : value;
    }

    private String formatRange(int startSecond, int endSecond) {
        return formatSecond(startSecond) + "-" + formatSecond(endSecond);
    }

    private String formatSecond(int second) {
        int minute = Math.max(0, second) / 60;
        int sec = Math.max(0, second) % 60;
        return String.format("%02d:%02d", minute, sec);
    }

    private static final class SegmentStat {
        private final int startSecond;
        private final int endSecond;
        private final Map<Long, Integer> watchSecondsByStudent = new LinkedHashMap<>();
        private final Set<Long> skippedStudents = new HashSet<>();
        private final Set<Long> replayedStudents = new HashSet<>();
        private int anonymousWatchEvents;
        private int skipEvents;
        private int replayEvents;

        private SegmentStat(int startSecond, int endSecond) {
            this.startSecond = startSecond;
            this.endSecond = endSecond;
        }

        private int startSecond() {
            return startSecond;
        }

        private int endSecond() {
            return endSecond;
        }

        private int lengthSeconds() {
            return Math.max(1, endSecond - startSecond);
        }

        private void addWatch(Long studentId, int seconds) {
            if (seconds <= 0) return;
            if (studentId == null) {
                anonymousWatchEvents += 1;
                return;
            }
            watchSecondsByStudent.merge(studentId, seconds, Integer::sum);
        }

        private void markSkipped(Long studentId) {
            skipEvents += 1;
            if (studentId != null) skippedStudents.add(studentId);
        }

        private void markReplayed(Long studentId) {
            replayEvents += 1;
            if (studentId != null) replayedStudents.add(studentId);
        }

        private int watchedStudents() {
            return watchSecondsByStudent.size() + anonymousWatchEvents;
        }

        private int skippedStudents() {
            return skippedStudents.size();
        }

        private int replayedStudents() {
            int repeatedBySeconds = (int) watchSecondsByStudent.values().stream()
                    .filter(seconds -> seconds > lengthSeconds())
                    .count();
            return Math.max(replayedStudents.size(), repeatedBySeconds);
        }

        private int normalWatchSeconds() {
            return watchSecondsByStudent.values().stream()
                    .mapToInt(seconds -> Math.min(seconds, lengthSeconds()))
                    .sum();
        }

        private int extraWatchSeconds() {
            return watchSecondsByStudent.values().stream()
                    .mapToInt(seconds -> Math.max(0, seconds - lengthSeconds()))
                    .sum();
        }

        private int skipEvents() {
            return skipEvents;
        }

        private int replayEvents() {
            return Math.max(replayEvents, extraWatchSeconds() / lengthSeconds());
        }
    }

    private StoredFile storeFile(MultipartFile file) {
        return storeFile(file, "");
    }

    private StoredFile storeFile(MultipartFile file, String folder) {
        if (file.isEmpty()) {
            throw new BusinessException(400, "文件不能为空");
        }

        try {
            String originalFilename = file.getOriginalFilename();
            String extension = "";
            if (originalFilename != null && originalFilename.contains(".")) {
                extension = originalFilename.substring(originalFilename.lastIndexOf("."));
            }
            if (!extension.matches("[.][a-zA-Z0-9]{1,12}")) extension = "";
            String datePath = folder + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy/MM"));
            String newFilename = UUID.randomUUID().toString().replace("-", "") + extension;

            Path uploadPath = Paths.get(uploadDir, datePath).toAbsolutePath();
            Files.createDirectories(uploadPath);
            Path filePath = uploadPath.resolve(newFilename);
            Files.copy(file.getInputStream(), filePath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

            String fileUrl = "/uploads/" + datePath + "/" + newFilename;
            return new StoredFile(
                    fileUrl,
                    originalFilename != null ? originalFilename : "",
                    file.getSize(),
                    file.getContentType() != null ? file.getContentType() : "application/octet-stream"
            );
        } catch (IOException e) {
            e.printStackTrace();
            throw new BusinessException(500, "文件上传失败: " + e.getMessage());
        }
    }


    private List<String> extractDocxParagraphs(Path filePath) throws Exception {
        byte[] xml = readZipEntry(filePath, "word/document.xml");
        if (xml.length == 0) return List.of();
        Document document = parseXml(xml);
        NodeList paragraphs = document.getElementsByTagName("w:p");
        List<String> result = new ArrayList<>();
        for (int i = 0; i < paragraphs.getLength(); i++) {
            String text = collectTagText((Element) paragraphs.item(i), "w:t");
            if (!text.isBlank()) result.add(text);
        }
        if (result.isEmpty()) {
            String fallback = collectTagText(document.getDocumentElement(), "w:t");
            if (!fallback.isBlank()) result.add(fallback);
        }
        return result.stream().limit(300).toList();
    }

    private List<Map<String, Object>> extractPptxSlides(Path filePath) throws Exception {
        List<String> slideNames = listZipEntries(filePath, "ppt/slides/slide", ".xml");
        slideNames.sort(Comparator.comparingInt(this::slideNumber));
        List<Map<String, Object>> slides = new ArrayList<>();
        for (String entryName : slideNames) {
            byte[] xml = readZipEntry(filePath, entryName);
            if (xml.length == 0) continue;
            Document document = parseXml(xml);
            NodeList textNodes = document.getElementsByTagName("a:t");
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < textNodes.getLength(); i++) {
                String line = textNodes.item(i).getTextContent().trim();
                if (!line.isBlank()) lines.add(line);
            }
            int number = slideNumber(entryName);
            Map<String, Object> slide = new LinkedHashMap<>();
            slide.put("number", number);
            slide.put("title", lines.isEmpty() ? "第 " + number + " 页" : lines.get(0));
            slide.put("lines", lines.stream().limit(80).toList());
            slides.add(slide);
        }
        return slides.stream().limit(120).toList();
    }

    private Document parseXml(byte[] xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setExpandEntityReferences(false);
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
    }

    private String collectTagText(Element element, String tagName) {
        NodeList nodes = element.getElementsByTagName(tagName);
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < nodes.getLength(); i++) {
            builder.append(nodes.item(i).getTextContent());
        }
        return builder.toString().trim();
    }

    private byte[] readZipEntry(Path filePath, String targetEntry) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(filePath))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory() && targetEntry.equals(entry.getName())) {
                    return zip.readAllBytes();
                }
            }
        }
        return new byte[0];
    }

    private List<String> listZipEntries(Path filePath, String prefix, String suffix) throws IOException {
        List<String> entries = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(filePath))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (!entry.isDirectory() && name.startsWith(prefix) && name.endsWith(suffix)) {
                    entries.add(name);
                }
            }
        }
        return entries;
    }

    private int slideNumber(String entryName) {
        String digits = entryName.replaceAll("\\D+", "");
        if (digits.isBlank()) return Integer.MAX_VALUE;
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException exception) {
            return Integer.MAX_VALUE;
        }
    }

    private Path resolveLocalUploadPath(String fileUrl) {
        String raw = nullToEmpty(fileUrl).trim();
        if (raw.isBlank()) return null;
        String pathPart = raw;
        try {
            if (raw.matches("(?i)^https?://.*")) {
                pathPart = URI.create(raw).getPath();
            }
        } catch (IllegalArgumentException ignored) {
            pathPart = raw;
        }
        pathPart = URLDecoder.decode(pathPart, StandardCharsets.UTF_8);
        if (!pathPart.startsWith("/uploads/")) return null;
        String relativePath = pathPart.substring("/uploads/".length()).replace("/", java.io.File.separator);
        Path basePath = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path filePath = basePath.resolve(relativePath).normalize();
        return filePath.startsWith(basePath) ? filePath : null;
    }

    private String lowerText(String value) {
        return nullToEmpty(value).toLowerCase(java.util.Locale.ROOT);
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
    private record StoredFile(String fileUrl, String fileName, Long fileSize, String mimeType) {
    }

    private void fillDisplayNames(List<CourseResource> records) {
        if (records.isEmpty()) return;
        var classes = records.stream().map(CourseResource::getClassId).filter(java.util.Objects::nonNull).distinct().toList();
        var teachers = records.stream().map(CourseResource::getUploaderId).filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, String> names = new LinkedHashMap<>(), users = new LinkedHashMap<>();
        teachingClassRepository.findAllById(classes).stream().filter(c -> !Boolean.TRUE.equals(c.getDeleted()))
                .forEach(c -> names.put(c.getId(), c.getClassName()));
        userRepository.findAllById(teachers).stream().filter(u -> !Boolean.TRUE.equals(u.getDeleted()))
                .forEach(u -> users.put(u.getId(), u.getRealName()));
        for (CourseResource resource : records) {
            resource.setClassName(names.get(resource.getClassId()));
            resource.setUploaderName(users.get(resource.getUploaderId()));
        }
    }

    @Transactional
    @PutMapping("/api/resources/{resourceId}")
    public ApiResponse<CourseResource> updateResource(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long resourceId,
            @RequestBody UpdateResourceRequest request
    ) {
        bindings.lock();
        CourseResource resource = findTeacherResource(resourceId, parseUserId(authorization));
        access.chapter(request.catalogNodeId());
        if (request.fileUrl() != null && !request.fileUrl().equals(resource.getFileUrl())) {
            throw new BusinessException(400, "请通过上传接口替换资源文件");
        }
        return updateResourceInternal(resource, request, bindings.optional(request.knowledgeNodeIds(), resource.getKnowledgeNodeIdsJson()));
    }

    public ApiResponse<CourseResource> updateResource(Long resourceId, UpdateResourceRequest request) {
        CourseResource resource = courseResourceRepository.findById(resourceId)
                .orElseThrow(() -> new BusinessException(404, "资源不存在"));
        return updateResourceInternal(resource, request, request.knowledgeNodeIds());
    }

    private ApiResponse<CourseResource> updateResourceInternal(CourseResource resource, UpdateResourceRequest request, List<Long> selected) {
        if (request.resourceTitle() != null) {
            resource.setResourceTitle(request.resourceTitle());
        }
        if (request.resourceType() != null) {
            resource.setResourceType(request.resourceType());
        }
        if (request.catalogNodeId() != null || request.resourceType() != null) resource.setCatalogNodeId(request.catalogNodeId());
        if (request.fileUrl() != null) {
            resource.setFileUrl(request.fileUrl());
        }
        if (request.fileName() != null) {
            resource.setFileName(request.fileName());
        }
        if (request.fileSize() != null) {
            resource.setFileSize(request.fileSize());
        }
        if (request.mimeType() != null) {
            resource.setMimeType(request.mimeType());
        }
        if (request.durationSeconds() != null) {
            resource.setDurationSeconds(request.durationSeconds());
        }
        if (selected != null) {
            resource.setKnowledgeNodeIdsJson(RequestMaps.json(selected));
        }
        if (request.downloadEnabled() != null) {
            resource.setDownloadEnabled(request.downloadEnabled());
        }
        return ApiResponse.success(courseResourceRepository.save(resource));
    }

    @DeleteMapping("/api/resources/{resourceId}")
    public ApiResponse<Void> deleteResource(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long resourceId
    ) {
        CourseResource resource = findTeacherResource(resourceId, parseUserId(authorization));
        resource.setDeleted(true);
        courseResourceRepository.save(resource);
        return ApiResponse.success();
    }

    public ApiResponse<Void> deleteResource(Long resourceId) {
        CourseResource resource = courseResourceRepository.findById(resourceId)
                .orElseThrow(() -> new BusinessException(404, "资源不存在"));
        resource.setDeleted(true);
        courseResourceRepository.save(resource);
        return ApiResponse.success();
    }

    private CourseResource findTeacherResource(Long resourceId, Long teacherId) {
        CourseResource resource = findActiveResource(resourceId);
        scope.ownResource(resource);
        return resource;
    }

    private Long parseUserId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer user-")) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        return Long.valueOf(authorization.substring("Bearer user-".length()));
    }
}

