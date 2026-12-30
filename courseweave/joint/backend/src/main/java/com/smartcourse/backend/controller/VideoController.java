package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.service.KnowledgeBindingService;
import org.springframework.transaction.annotation.Transactional;
import com.smartcourse.backend.entity.CourseVideo;
import com.smartcourse.backend.entity.VideoLearningLog;
import com.smartcourse.backend.repository.CourseVideoRepository;
import com.smartcourse.backend.repository.VideoLearningLogRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/videos")
public class VideoController {
    @org.springframework.beans.factory.annotation.Autowired private com.smartcourse.backend.service.VideoInsights study;
    @org.springframework.beans.factory.annotation.Autowired private KnowledgeBindingService bindings;
    @org.springframework.beans.factory.annotation.Autowired private com.smartcourse.backend.service.ClassAccess access;

    private final CourseVideoRepository videoRepository;
    private final VideoLearningLogRepository videoLogRepository;

    @Value("${file.upload-dir:uploads}")
    private String uploadDir;

    public VideoController(
            CourseVideoRepository videoRepository,
            VideoLearningLogRepository videoLogRepository
    ) {
        this.videoRepository = videoRepository;
        this.videoLogRepository = videoLogRepository;
    }

    public ApiResponse<CourseVideo> uploadVideo(MultipartFile file, Long classId, Long uploaderId, String title,
            String description, String chapterTitle, Integer durationSeconds, Integer sortOrder) {
        return uploadVideo(file, classId, uploaderId, title, description, chapterTitle, durationSeconds, sortOrder, null);
    }

    @Transactional
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<CourseVideo> uploadVideo(
            @RequestParam("file") MultipartFile file,
            @RequestParam Long classId,
            @RequestParam(required = false) Long uploaderId,
            @RequestParam String title,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String chapterTitle,
            @RequestParam(required = false) Integer durationSeconds,
            @RequestParam(defaultValue = "0") Integer sortOrder,
            @RequestParam(required = false) List<Long> knowledgeNodeIds
    ) {
        bindings.lock();
        access.manage(classId);
        List<Long> selected = bindings.optional(knowledgeNodeIds, null);
        if (file.isEmpty()) {
            throw new BusinessException(400, "文件不能为空");
        }

        String fileUrl;
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "";
        long fileSize = file.getSize();
        String mimeType = file.getContentType() != null ? file.getContentType() : "application/octet-stream";

        try {
            String extension = "";
            if (fileName.contains(".")) {
                extension = fileName.substring(fileName.lastIndexOf("."));
            }
            if (!extension.matches("[.][a-zA-Z0-9]{1,12}")) extension = "";
            String datePath = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy/MM"));
            String newFilename = UUID.randomUUID().toString().replace("-", "") + extension;
            Path uploadPath = Paths.get(uploadDir, datePath).toAbsolutePath();
            Files.createDirectories(uploadPath);
            Files.copy(file.getInputStream(), uploadPath.resolve(newFilename), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            fileUrl = "/uploads/" + datePath + "/" + newFilename;
        } catch (IOException e) {
            throw new BusinessException(500, "文件上传失败: " + e.getMessage());
        }

        CourseVideo video = new CourseVideo();
        video.setClassId(classId);
        video.setUploaderId(access.teacherId());
        video.setTitle(title);
        video.setKnowledgeNodeIdsJson(RequestMaps.json(selected));
        video.setDescription(description);
        video.setChapterTitle(chapterTitle);
        video.setFileUrl(fileUrl);
        video.setFileName(fileName);
        video.setFileSize(fileSize);
        video.setMimeType(mimeType);
        video.setDurationSeconds(durationSeconds);
        video.setSortOrder(sortOrder);
        return ApiResponse.success(videoRepository.save(video));
    }

    public ApiResponse<List<CourseVideo>> listVideos(Long classId) {
        return listVideos(classId, null);
    }

    @GetMapping
    public ApiResponse<List<CourseVideo>> listVideos(
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) List<Long> knowledgeNodeIds
    ) {
        if (classId != null) access.read(classId);
        var classes = classId == null ? access.classIds() : java.util.Set.of(classId);
        List<CourseVideo> all = classes.stream()
                .flatMap(id -> videoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(id).stream())
                .filter(video -> !Boolean.TRUE.equals(video.getDeleted()))
                .filter(video -> !access.isTeacher() || access.teacherId().equals(video.getUploaderId()))
                .filter(video -> KnowledgeBindingService.matches(video.getKnowledgeNodeIdsJson(), knowledgeNodeIds)).toList();
        return ApiResponse.success(all);
    }

    @GetMapping("/{videoId}")
    public ApiResponse<CourseVideo> getVideo(@PathVariable Long videoId) {
        CourseVideo video = videoRepository.findById(videoId)
                .filter(v -> !Boolean.TRUE.equals(v.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "视频不存在"));
        access.read(video.getClassId());
        if (access.isTeacher()) requireOwner(video);
        return ApiResponse.success(video);
    }

    private void requireOwner(CourseVideo video) {
        if (!access.teacherId().equals(video.getUploaderId())) throw com.smartcourse.backend.service.ClassAccess.denied();
    }

    @Transactional
    @PutMapping("/{videoId}")
    public ApiResponse<CourseVideo> updateVideo(
            @PathVariable Long videoId,
            @RequestBody Map<String, Object> body
    ) {
        bindings.lock();
        CourseVideo video = videoRepository.findById(videoId)
                .filter(v -> !Boolean.TRUE.equals(v.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "视频不存在"));

        access.manage(video.getClassId());
        requireOwner(video);
        if (body.containsKey("knowledgeNodeIds")) {
            Object value = body.get("knowledgeNodeIds");
            if (!(value instanceof List<?> raw)) throw new BusinessException(400, "请提交知识点 ID 列表。");
            List<Long> selected = raw.stream().map(id -> {
                if (!(id instanceof Integer || id instanceof Long)) throw new BusinessException(400, "知识点 ID 无效。");
                return ((Number) id).longValue();
            }).toList();
            video.setKnowledgeNodeIdsJson(RequestMaps.json(bindings.optional(selected, video.getKnowledgeNodeIdsJson())));
        }
        if (body.containsKey("title") && body.get("title") != null) {
            video.setTitle((String) body.get("title"));
        }
        if (body.containsKey("description")) {
            video.setDescription((String) body.get("description"));
        }
        if (body.containsKey("chapterTitle")) {
            video.setChapterTitle((String) body.get("chapterTitle"));
        }
        if (body.containsKey("durationSeconds") && body.get("durationSeconds") != null) {
            video.setDurationSeconds(((Number) body.get("durationSeconds")).intValue());
        }
        if (body.containsKey("sortOrder") && body.get("sortOrder") != null) {
            video.setSortOrder(((Number) body.get("sortOrder")).intValue());
        }
        return ApiResponse.success(videoRepository.save(video));
    }

    @DeleteMapping("/{videoId}")
    public ApiResponse<Void> deleteVideo(@PathVariable Long videoId) {
        CourseVideo video = videoRepository.findById(videoId)
                .filter(v -> !Boolean.TRUE.equals(v.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "视频不存在"));
        access.manage(video.getClassId());
        requireOwner(video);
        video.setDeleted(true);
        videoRepository.save(video);
        return ApiResponse.success();
    }

    @PostMapping("/{videoId}/logs")
    public ApiResponse<VideoLearningLog> createVideoLog(
            @PathVariable Long videoId,
            @RequestBody Map<String, Object> body
    ) {
        CourseVideo video = videoRepository.findById(videoId)
                .filter(v -> !Boolean.TRUE.equals(v.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "视频不存在"));

        access.read(video.getClassId());
        VideoLearningLog log = new VideoLearningLog();
        log.setVideoId(videoId);
        log.setStudentId(access.self(RequestMaps.longValue(body, "studentId")));
        log.setPlayStartSecond(((Number) body.get("playStartSecond")).intValue());
        log.setPlayEndSecond(((Number) body.get("playEndSecond")).intValue());
        log.setWatchedSeconds(((Number) body.get("watchedSeconds")).intValue());
        log.setActionType((String) body.get("actionType"));
        log.setClientSessionId((String) body.get("clientSessionId"));
        log.setEventAt(LocalDateTime.now());
        return ApiResponse.success(videoLogRepository.save(log));
    }

    @GetMapping("/{videoId}/progress")
    public ApiResponse<Map<String, Object>> getVideoProgress(
            @PathVariable Long videoId,
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long studentId = access.studentId();
        if(study!=null){
            var video=getVideo(videoId).getData();
            var progress=study.activity(video.getClassId()).progress().get("VIDEO:"+videoId);
            Map<String,Object> out=new LinkedHashMap<>();out.put("videoId",videoId);out.put("studentId",studentId);
            out.put("watchedSeconds",progress==null?0:Math.round(progress.seconds()));
            out.put("progress",progress==null?null:progress.percent());
            return ApiResponse.success(out);
        }
        if (!("Bearer user-" + studentId).equals(authorization)) throw new BusinessException(401, "请重新登录");
        getVideo(videoId);
        List<VideoLearningLog> logs = videoLogRepository.findByVideoIdAndStudentId(videoId, studentId);
        int totalWatched = logs.stream().filter(log -> !Boolean.TRUE.equals(log.getDeleted()))
                .mapToInt(VideoLearningLog::getWatchedSeconds).sum();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("videoId", videoId);
        result.put("studentId", studentId);
        result.put("watchedSeconds", totalWatched);
        return ApiResponse.success(result);
    }

}
