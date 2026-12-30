package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.service.ClassAccess;
import com.smartcourse.backend.service.GradeSource;
import com.smartcourse.backend.service.GradebookService;
import com.smartcourse.backend.service.PythonCourseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestParam;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.CourseVideo;
import com.smartcourse.backend.entity.ExamAttempt;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.QaMessage;
import com.smartcourse.backend.entity.QaQuestion;
import com.smartcourse.backend.entity.StudentProfile;
import com.smartcourse.backend.entity.TaskSubmission;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.entity.VideoLearningLog;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.CourseVideoRepository;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.GradeItemRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.QaMessageRepository;
import com.smartcourse.backend.repository.QaQuestionRepository;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TaskSubmissionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.repository.VideoLearningLogRepository;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/student")
public class StudentController {

    @Autowired private ClassAccess access;
    @Autowired private GradebookService gradebook;
    @Autowired private com.smartcourse.backend.service.VideoInsights study;
    @Autowired private com.smartcourse.backend.service.ExamPublicationService publications;
    @Autowired private PythonCourseService courses;

    private final ClassStudentRepository classStudentRepository;
    private final TeachingClassRepository teachingClassRepository;
    private final CourseResourceRepository courseResourceRepository;
    private final CourseVideoRepository courseVideoRepository;
    private final LearningTaskRepository learningTaskRepository;
    private final TaskSubmissionRepository taskSubmissionRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final GradeItemRepository gradeItemRepository;
    private final VideoLearningLogRepository videoLearningLogRepository;
    private final QaQuestionRepository qaQuestionRepository;
    private final QaMessageRepository qaMessageRepository;
    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;

    public StudentController(
            ClassStudentRepository classStudentRepository,
            TeachingClassRepository teachingClassRepository,
            CourseResourceRepository courseResourceRepository,
            CourseVideoRepository courseVideoRepository,
            LearningTaskRepository learningTaskRepository,
            TaskSubmissionRepository taskSubmissionRepository,
            ExamAttemptRepository examAttemptRepository,
            GradeItemRepository gradeItemRepository,
            VideoLearningLogRepository videoLearningLogRepository,
            QaQuestionRepository qaQuestionRepository,
            QaMessageRepository qaMessageRepository,
            UserRepository userRepository,
            StudentProfileRepository studentProfileRepository
    ) {
        this.classStudentRepository = classStudentRepository;
        this.teachingClassRepository = teachingClassRepository;
        this.courseResourceRepository = courseResourceRepository;
        this.courseVideoRepository = courseVideoRepository;
        this.learningTaskRepository = learningTaskRepository;
        this.taskSubmissionRepository = taskSubmissionRepository;
        this.examAttemptRepository = examAttemptRepository;
        this.gradeItemRepository = gradeItemRepository;
        this.videoLearningLogRepository = videoLearningLogRepository;
        this.qaQuestionRepository = qaQuestionRepository;
        this.qaMessageRepository = qaMessageRepository;
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
    }

    public ApiResponse<Map<String, Object>> getContinueLearning(String authorization) {
        return getContinueLearning(authorization, null);
    }

    @GetMapping("/continue-learning")
    public ApiResponse<Map<String, Object>> getContinueLearning(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(name = "classId", required = false) Long selectedClassId
    ) {
        Long studentId = parseUserId(authorization);
        List<TeachingClass> classes = selectedClasses(studentId, selectedClassId);
        if (classes.isEmpty()) {
            return ApiResponse.success(Map.of());
        }

        if(study!=null)return ApiResponse.success(study.resume(classes));
        List<VideoLearningLog> logs = scopedVideoLogs(studentId, classes);
        Map<Long, TeachingClass> classMap = classes.stream()
                .collect(Collectors.toMap(TeachingClass::getId, tc -> tc, (a, b) -> a));

        CourseVideo targetVideo = null;
        TeachingClass targetClass = null;
        if (!logs.isEmpty()) {
            Optional<VideoLearningLog> latestLog = logs.stream()
                    .filter(log -> log.getVideoId() != null)
                    .max(Comparator.comparing(
                            VideoLearningLog::getEventAt,
                            Comparator.nullsFirst(Comparator.naturalOrder())
                    ));
            if (latestLog.isPresent()) {
                for (TeachingClass tc : classes) {
                    List<CourseVideo> videos = courseVideoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(tc.getId());
                    Optional<CourseVideo> matched = videos.stream()
                            .filter(video -> latestLog.get().getVideoId().equals(video.getId()))
                            .findFirst();
                    if (matched.isPresent()) {
                        targetClass = tc;
                        targetVideo = nextVideoForContinue(videos, matched.get(), studentId);
                        break;
                    }
                }
            }
        }

        if (targetVideo == null) {
            for (TeachingClass tc : classes) {
                List<CourseVideo> videos = courseVideoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(tc.getId());
                if (!videos.isEmpty()) {
                    targetClass = tc;
                    targetVideo = videos.get(0);
                    break;
                }
            }
        }

        if (targetVideo == null || targetClass == null || !classMap.containsKey(targetClass.getId())) {
            return ApiResponse.success(Map.of());
        }

        List<CourseVideo> courseVideos = courseVideoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(targetClass.getId());
        int totalDuration = courseVideos.stream()
                .map(CourseVideo::getDurationSeconds)
                .filter(duration -> duration != null && duration > 0)
                .mapToInt(Integer::intValue)
                .sum();
        int watchedDuration = 0;
        for (CourseVideo video : courseVideos) {
            int videoDuration = video.getDurationSeconds() == null ? 0 : video.getDurationSeconds();
            int watchedSeconds = videoLearningLogRepository.findByVideoIdAndStudentId(video.getId(), studentId).stream()
                    .map(VideoLearningLog::getWatchedSeconds)
                    .filter(seconds -> seconds != null && seconds > 0)
                    .mapToInt(Integer::intValue)
                    .sum();
            watchedDuration += videoDuration > 0 ? Math.min(watchedSeconds, videoDuration) : watchedSeconds;
        }
        int progress = totalDuration > 0 ? Math.min(100, Math.round(watchedDuration * 100.0f / totalDuration)) : 0;

        Map<String, Object> courseInfo = studentInfo(targetClass);
        String courseName = String.valueOf(courseInfo.getOrDefault("courseName", targetClass.getClassName()));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("classId", targetClass.getId());
        result.put("videoId", targetVideo.getId());
        result.put("courseName", courseName);
        result.put("chapterTitle", targetVideo.getChapterTitle());
        result.put("lastLearn", targetVideo.getTitle());
        result.put("progress", progress);
        result.put("link", "/student/courses/" + targetClass.getId() + "/lessons/" + targetVideo.getId());
        return ApiResponse.success(result);
    }

    @GetMapping("/courses")
    public ApiResponse<List<Map<String, Object>>> getMyCourses(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long studentId = parseUserId(authorization);
        List<TeachingClass> classes = getStudentClasses(studentId);
        List<Map<String, Object>> result = new ArrayList<>();

        Set<Long> completed = examAttemptRepository.findByStudentId(studentId).stream()
                .filter(a -> a.getSubmittedAt()!=null && ("SUBMITTED".equals(a.getStatus()) || "GRADED".equals(a.getStatus())))
                .map(ExamAttempt::getTaskId).collect(Collectors.toSet());
        taskSubmissionRepository.findByStudentIdAndDeletedFalse(studentId).stream()
                .filter(s -> !Boolean.TRUE.equals(s.getDeleted()) && (courses==null || s.getSubmitAt()!=null))
                .filter(s -> "GRADED".equals(s.getStatus()) || "SUBMITTED".equals(s.getStatus()) || "LATE".equals(s.getStatus()))
                .map(TaskSubmission::getTaskId).forEach(completed::add);

        for (TeachingClass tc : classes) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", tc.getId());
            item.put("className", tc.getClassName());
            item.put("courseId", tc.getCourseId());
            item.put("semester", tc.getSemester());
            Map<String, Object> parsedCourseInfo = studentInfo(tc);
            Set<Long> publishedCatalogNodeIds = publishedCatalogNodeIds(parsedCourseInfo);
            item.put("courseInfo", withPublishedCatalogNodes(parsedCourseInfo));
            item.put("status", tc.getStatus());

            List<CourseResource> resources = courseResourceRepository.findByClassIdAndDeletedFalse(tc.getId()).stream()
                    .filter(resource -> isVisibleCatalogItem(resource.getCatalogNodeId(), publishedCatalogNodeIds))
                    .collect(Collectors.toList());
            item.put("resourceCount", resources.size());

            List<CourseVideo> videos = courseVideoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(tc.getId()).stream()
                    .filter(video -> isVisibleChapterTitle(video.getChapterTitle(), parsedCourseInfo))
                    .collect(Collectors.toList());
            item.put("videoCount", videos.size());

            List<LearningTask> tasks = learningTaskRepository.findByClassIdAndDeletedFalse(tc.getId()).stream()
                    .filter(task -> started(task))
                    .filter(task -> isVisibleCatalogItem(task.getCatalogNodeId(), publishedCatalogNodeIds))
                    .collect(Collectors.toList());
            item.put("taskCount", tasks.size());

            long completedTasks = tasks.stream().filter(t -> completed.contains(t.getId())).count();
            item.put("completedTasks", completedTasks);

            result.add(item);
        }

        return ApiResponse.success(result);
    }

    private CourseVideo nextVideoForContinue(List<CourseVideo> videos, CourseVideo latestVideo, Long studentId) {
        int latestDuration = latestVideo.getDurationSeconds() == null ? 0 : latestVideo.getDurationSeconds();
        int watchedSeconds = videoLearningLogRepository.findByVideoIdAndStudentId(latestVideo.getId(), studentId).stream()
                .map(VideoLearningLog::getWatchedSeconds)
                .filter(seconds -> seconds != null && seconds > 0)
                .mapToInt(Integer::intValue)
                .sum();
        if (latestDuration <= 0 || watchedSeconds < latestDuration) {
            return latestVideo;
        }

        int index = videos.indexOf(latestVideo);
        if (index >= 0 && index + 1 < videos.size()) {
            return videos.get(index + 1);
        }
        return latestVideo;
    }


    public ApiResponse<List<Map<String, Object>>> getMyTasks(String authorization) {
        return getMyTasks(authorization, null);
    }

    @GetMapping("/tasks")
    public ApiResponse<List<Map<String, Object>>> getMyTasks(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(name = "classId", required = false) Long selectedClassId
    ) {
        Long studentId = parseUserId(authorization);
        List<TeachingClass> classes = selectedClasses(studentId, selectedClassId);
        List<Long> classIds = classes.stream().map(TeachingClass::getId).collect(Collectors.toList());
        Map<Long, TeachingClass> classMap = classes.stream()
                .collect(Collectors.toMap(TeachingClass::getId, tc -> tc, (a, b) -> a));
        Map<Long, Set<Long>> publishedNodeIdsByClass = classes.stream()
                .collect(Collectors.toMap(
                        TeachingClass::getId,
                        tc -> publishedCatalogNodeIds(studentInfo(tc)),
                        (a, b) -> a
                ));
        List<LearningTask> tasks = classIds.isEmpty()
                ? List.of()
                : learningTaskRepository.findByClassIdInAndDeletedFalse(classIds).stream()
                        .filter(task -> started(task))
                        .filter(task -> isVisibleCatalogItem(
                                task.getCatalogNodeId(),
                                publishedNodeIdsByClass.getOrDefault(task.getClassId(), Set.of())
                        ))
                        .collect(Collectors.toList());
        Map<Long, TaskSubmission> submissionMap = taskSubmissionRepository.findByStudentIdAndDeletedFalse(studentId).stream()
                .collect(Collectors.toMap(TaskSubmission::getTaskId, s -> s, (a, b) -> a));
        Map<Long, ExamAttempt> attemptMap = examAttemptRepository.findByStudentId(studentId).stream()
                .filter(attempt -> attempt.getTaskId() != null)
                .collect(Collectors.toMap(ExamAttempt::getTaskId, a -> a, (a, b) -> a));
        Map<Long, GradeItem> publishedGradeMap = officialGrades(studentId,classIds,tasks);

        List<Map<String, Object>> result = new ArrayList<>();
        LocalDateTime now = com.smartcourse.backend.service.ExamClock.now();
        var examIds = tasks.stream().filter(t -> "EXAM".equals(t.getTaskType())).map(LearningTask::getId).toList();
        var metadata = publications == null ? java.util.Map.<Long,com.smartcourse.backend.repository.ExamPublicationRepository.Summary>of()
                : publications.summaries(examIds);
        for (LearningTask task : tasks) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", task.getId());
            var paper = metadata.get(task.getId());
            if (paper != null) {
                item.put("durationMinutes",paper.getDurationMinutes());
                item.put("questionCount",paper.getQuestionCount());
            }
            item.put("classId", task.getClassId());
            item.put("catalogNodeId", task.getCatalogNodeId());
            item.put("paperId", task.getPaperId());
            item.put("creatorId", task.getCreatorId());
            item.put("taskTitle", task.getTaskTitle());
            item.put("taskType", task.getTaskType());
            item.put("description", cleanTaskDescription(task.getDescription()));
            item.put("startAt", task.getStartAt());
            item.put("deadlineAt", task.getDeadlineAt());
            item.put("submitMethod", task.getSubmitMethod());
            item.put("totalScore", task.getTotalScore());
            item.put("scoreComponent", task.getScoreComponent());
            item.put("allowLateSubmit", task.getAllowLateSubmit());
            item.put("status", task.getStatus());
            TeachingClass cls = classMap.get(task.getClassId());
            Map<String, Object> courseInfo = cls == null ? Map.of() : studentInfo(cls);
            item.put("className", cls == null ? "" : cls.getClassName());
            item.put("courseInfo", courseInfo);
            item.put("chapterTitle", catalogNodeTitle(courseInfo, task.getCatalogNodeId()));

            String studentStatus = "TODO";
            TaskSubmission submission = submissionMap.get(task.getId());
            ExamAttempt attempt = attemptMap.get(task.getId());
            if (submission != null && submission.getSubmitAt()!=null) {
                if ("GRADED".equals(submission.getStatus())) {
                    studentStatus = "SUBMITTED";
                } else if ("SUBMITTED".equals(submission.getStatus()) || "LATE".equals(submission.getStatus())) {
                    studentStatus = "SUBMITTED";
                }
                item.put("submittedAt", submission.getSubmitAt());
            }
            if ("EXAM".equals(task.getTaskType()) && task.getStartAt() != null && now.isBefore(task.getStartAt()))
                studentStatus = "UPCOMING";
            if (attempt != null && "IN_PROGRESS".equals(attempt.getStatus())) {
                var end = com.smartcourse.backend.service.ExamSessionService.expiresAt(task,attempt.getStartedAt(),
                        paper == null ? 90 : paper.getDurationMinutes());
                studentStatus = now.isBefore(end) ? "IN_PROGRESS" : "OVERDUE";
            } else if (attempt != null) {
                studentStatus = "SUBMITTED";
                item.put("submittedAt", attempt.getSubmittedAt());
            }
            GradeItem publishedGrade = publishedGradeMap.get(task.getId());
            if (publishedGrade != null && "GRADED".equals(task.getStatus())) {
                studentStatus = "GRADED";
                item.put("outcome",publishedGrade.getOutcome());
                if (GradeSource.valid(publishedGrade)) {
                    item.put("score",publishedGrade.getScore());
                    if (attempt!=null && attempt.getId()!=null && attempt.getId().equals(publishedGrade.getSourceId())) {
                        item.put("objectiveScore",attempt.getObjectiveScore());
                        item.put("subjectiveScore",attempt.getSubjectiveScore());
                    }
                }
            }
            if ("TODO".equals(studentStatus) && task.getDeadlineAt() != null && !now.isBefore(task.getDeadlineAt())) {
                studentStatus = "OVERDUE";
            }
            item.put("studentStatus", studentStatus);
            result.add(item);
        }
        result.sort((a, b) -> String.valueOf(b.get("deadlineAt")).compareTo(String.valueOf(a.get("deadlineAt"))));
        return ApiResponse.success(result);
    }

    @GetMapping("/courses/{classId}/outline")
    public ApiResponse<Map<String, Object>> getCourseOutline(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long classId
    ) {
        Long studentId = parseUserId(authorization);

        TeachingClass tc = access != null ? access.read(classId) : teachingClassRepository.findById(classId)
                .filter(t -> !Boolean.TRUE.equals(t.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "班级不存在"));

        if (access != null && !"OPEN".equals(tc.getStatus())) throw new BusinessException(403, "教学班已归档");
        List<CourseVideo> videos = courseVideoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(classId);
        List<CourseResource> resources = courseResourceRepository.findByClassIdAndDeletedFalse(classId);
        List<LearningTask> tasks = learningTaskRepository.findByClassIdAndDeletedFalse(classId);
        Map<String, Object> parsedCourseInfo = studentInfo(tc);
        Set<Long> publishedCatalogNodeIds = publishedCatalogNodeIds(parsedCourseInfo);
        Map<String, Object> visibleCourseInfo = withPublishedCatalogNodes(parsedCourseInfo);

        var studyState=study==null?null:study.activity(classId);
        List<Map<String, Object>> videoList = new ArrayList<>();
        for (CourseVideo v : videos) {
            if (!isVisibleChapterTitle(v.getChapterTitle(), parsedCourseInfo)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", v.getId());
            item.put("title", v.getTitle());
            item.put("description", v.getDescription());
            item.put("chapterTitle", v.getChapterTitle());
            item.put("fileUrl", v.getFileUrl());
            item.put("fileName", v.getFileName());
            item.put("fileSize", v.getFileSize());
            item.put("durationSeconds", v.getDurationSeconds());
            item.put("sortOrder", v.getSortOrder());

            String status = "todo";
            if(studyState!=null){
                var p=studyState.progress().get("VIDEO:"+v.getId());
                if(p!=null){
                    item.put("progress",p.percent());
                    status=p.complete()?"completed":p.covered()>0?"in-progress":"todo";
                }
            }else if (v.getDurationSeconds() != null && v.getDurationSeconds() > 0) {
                List<VideoLearningLog> logs = videoLearningLogRepository.findByVideoIdAndStudentId(v.getId(), studentId);
                int totalWatched = logs.stream().mapToInt(VideoLearningLog::getWatchedSeconds).sum();
                if (totalWatched >= v.getDurationSeconds()) {
                    status = "completed";
                } else if (totalWatched > 0) {
                    status = "in-progress";
                }
            }
            item.put("status", status);
            videoList.add(item);
        }

        List<Map<String, Object>> resourceList = new ArrayList<>();
        for (CourseResource r : resources) {
            if (!isVisibleCatalogItem(r.getCatalogNodeId(), publishedCatalogNodeIds)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", r.getId());
            item.put("title", r.getResourceTitle());
            item.put("type", r.getResourceType());
            item.put("fileName", r.getFileName());
            item.put("fileSize", r.getFileSize());
            item.put("fileUrl", r.getFileUrl());
            item.put("downloadEnabled", r.getDownloadEnabled());
            item.put("durationSeconds", r.getDurationSeconds());
            item.put("sortOrder", r.getSortOrder());
            item.put("catalogNodeId", r.getCatalogNodeId());
            item.put("chapterTitle", catalogNodeTitle(parsedCourseInfo, r.getCatalogNodeId()));
            if(studyState!=null){
                var p=studyState.progress().get("RESOURCE:"+r.getId());
                if(p!=null){item.put("progress",p.percent());item.put("watchedSeconds",p.seconds());}
            }
            resourceList.add(item);
        }

        Map<Long,GradeItem> released = officialGrades(studentId,List.of(classId),tasks);
        Map<Long,TaskSubmission> work = taskSubmissionRepository.findByStudentIdAndDeletedFalse(studentId).stream()
                .collect(Collectors.toMap(TaskSubmission::getTaskId, sub -> sub,(left,right)->left));
        Set<Long> exams = examAttemptRepository.findByStudentId(studentId).stream()
                .filter(a -> a.getSubmittedAt()!=null).map(ExamAttempt::getTaskId).collect(Collectors.toSet());
        List<Map<String, Object>> taskList = new ArrayList<>();
        for (LearningTask t : tasks) {
            if (!started(t) || !isVisibleCatalogItem(t.getCatalogNodeId(), publishedCatalogNodeIds)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", t.getId());
            item.put("title", t.getTaskTitle());
            item.put("taskType", t.getTaskType());
            item.put("deadlineAt", t.getDeadlineAt());
            item.put("totalScore", t.getTotalScore());
            item.put("catalogNodeId", t.getCatalogNodeId());
            item.put("chapterTitle", catalogNodeTitle(parsedCourseInfo, t.getCatalogNodeId()));

            String status = "todo";
            TaskSubmission sub=work.get(t.getId());
            if (sub!=null && ("SUBMITTED".equals(sub.getStatus()) || "LATE".equals(sub.getStatus())))
                status="in-progress";
            if ((sub!=null && "GRADED".equals(sub.getStatus()) && sub.getSubmitAt()!=null) || exams.contains(t.getId())) status="completed";
            var grade=released.get(t.getId());
            if (grade!=null) {
                status="ABSENT".equals(grade.getOutcome()) || "MISSING".equals(grade.getOutcome()) ? "overdue" : "completed";
                if (GradeSource.valid(grade)) item.put("score",grade.getScore());
                item.put("outcome",grade.getOutcome());
            }
            if (t.getDeadlineAt() != null && t.getDeadlineAt().isBefore(LocalDateTime.now()) && "todo".equals(status)) {
                status = "overdue";
            }
            item.put("status", status);
            taskList.add(item);
        }

        Map<String, Object> courseInfo = new LinkedHashMap<>();
        courseInfo.put("id", tc.getId());
        courseInfo.put("classId", tc.getId());
        courseInfo.put("courseId", tc.getCourseId());
        courseInfo.put("className", tc.getClassName());
        courseInfo.put("semester", tc.getSemester());
        courseInfo.put("courseInfo", visibleCourseInfo);
        courseInfo.put("status", tc.getStatus());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("course", courseInfo);
        result.put("videos", videoList);
        result.put("resources", resourceList);
        result.put("tasks", taskList);
        return ApiResponse.success(result);
    }

    private List<Map<String, Object>> catalogNodeMaps(Map<String, Object> courseInfo) {
        if (courseInfo == null) {
            return List.of();
        }
        Object nodes = courseInfo.get("catalogNodes");
        if (!(nodes instanceof List<?> list)) {
            return List.of();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object node : list) {
            if (!(node instanceof Map<?, ?> map)) {
                continue;
            }
            Map<String, Object> typed = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                typed.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            result.add(typed);
        }
        return result;
    }

    private boolean isPublishedCatalogNode(Map<String, Object> node) {
        Object published = node.get("published");
        return Boolean.TRUE.equals(published) || "true".equalsIgnoreCase(String.valueOf(published));
    }

    private Long objectToLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private Set<Long> publishedCatalogNodeIds(Map<String, Object> courseInfo) {
        Set<Long> ids = new HashSet<>();
        for (Map<String, Object> node : catalogNodeMaps(courseInfo)) {
            if (!isPublishedCatalogNode(node)) {
                continue;
            }
            Long id = objectToLong(node.get("id"));
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    private Map<String, Object> withPublishedCatalogNodes(Map<String, Object> courseInfo) {
        Map<String, Object> visible = new LinkedHashMap<>(courseInfo == null ? Map.of() : courseInfo);
        List<Map<String, Object>> visibleNodes = catalogNodeMaps(courseInfo).stream()
                .filter(this::isPublishedCatalogNode)
                .collect(Collectors.toList());
        visible.put("catalogNodes", visibleNodes);
        return visible;
    }

    private boolean started(LearningTask task) {
        return !"DRAFT".equals(task.getStatus()) && !Boolean.TRUE.equals(task.getDeleted())
                && ("EXAM".equals(task.getTaskType()) || task.getStartAt() == null || !task.getStartAt().isAfter(LocalDateTime.now()));
    }

    private boolean isVisibleCatalogItem(Long catalogNodeId, Set<Long> publishedCatalogNodeIds) {
        return catalogNodeId == null || publishedCatalogNodeIds.contains(catalogNodeId);
    }
    private boolean isVisibleChapterTitle(String chapterTitle, Map<String, Object> courseInfo) {
        if (chapterTitle == null || chapterTitle.isBlank()) {
            return true;
        }
        for (Map<String, Object> node : catalogNodeMaps(courseInfo)) {
            Object title = node.get("title");
            if (title != null && chapterTitle.trim().equals(String.valueOf(title).trim())) {
                return isPublishedCatalogNode(node);
            }
        }
        return true;
    }
    private String cleanTaskDescription(String description) {
        if (description == null || description.isBlank()) {
            return "";
        }
        return description.replaceAll("(?s)<!--TASK_META:.*?-->", "").trim();
    }

    private String catalogNodeTitle(Map<String, Object> courseInfo, Long catalogNodeId) {
        if (catalogNodeId == null || courseInfo == null) {
            return "整门课程";
        }
        Object nodes = courseInfo.get("catalogNodes");
        if (!(nodes instanceof List<?> list)) {
            return "整门课程";
        }
        for (Object node : list) {
            if (!(node instanceof Map<?, ?> map)) {
                continue;
            }
            Object id = map.get("id");
            if (id != null && catalogNodeId.toString().equals(String.valueOf(id))) {
                Object title = map.get("title");
                return title == null || String.valueOf(title).isBlank() ? "整门课程" : String.valueOf(title);
            }
        }
        return "整门课程";
    }

    @GetMapping("/courses/{classId}/resources/{resourceId}")
    public ApiResponse<Map<String, Object>> getResourceDetail(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long classId,
            @PathVariable Long resourceId
    ) {
        Long studentId = parseUserId(authorization);

        TeachingClass owner = access == null ? null : selectedClasses(studentId, classId).get(0);
        CourseResource resource = courseResourceRepository.findById(resourceId)
                .filter(r -> !Boolean.TRUE.equals(r.getDeleted()) && classId.equals(r.getClassId()))
                .filter(r -> owner == null || isVisibleCatalogItem(r.getCatalogNodeId(), publishedCatalogNodeIds(studentInfo(owner))))
                .orElseThrow(() -> new BusinessException(404, "资源不存在"));

        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", resource.getId());
        item.put("title", resource.getResourceTitle());
        item.put("type", resource.getResourceType());
        item.put("fileUrl", resource.getFileUrl());
        item.put("fileName", resource.getFileName());
        item.put("fileSize", resource.getFileSize());
        item.put("mimeType", resource.getMimeType());
        item.put("downloadEnabled", resource.getDownloadEnabled());
        item.put("durationSeconds", resource.getDurationSeconds());
        if(study!=null){
            var watched=study.activity(classId).progress().get("RESOURCE:"+resourceId);
            item.put("watchedSeconds",watched==null?0:Math.round(watched.seconds()));
            item.put("progress",watched==null?null:watched.percent());
            return ApiResponse.success(item);
        }
        int watchedSeconds = videoLearningLogRepository.findByVideoIdAndStudentId(resourceLogVideoId(resource.getId()), studentId).stream()
                .map(VideoLearningLog::getWatchedSeconds)
                .filter(seconds -> seconds != null && seconds > 0)
                .mapToInt(Integer::intValue)
                .sum();
        item.put("watchedSeconds", watchedSeconds);

        return ApiResponse.success(item);
    }

    private Long resourceLogVideoId(Long resourceId) {
        return -Math.abs(resourceId);
    }

    public ApiResponse<Map<String, Object>> getWeeklyOverview(String authorization) {
        return getWeeklyOverview(authorization, null);
    }

    @GetMapping("/weekly-overview")
    public ApiResponse<Map<String, Object>> getWeeklyOverview(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(name = "classId", required = false) Long selectedClassId
    ) {
        Long studentId = parseUserId(authorization);
        List<TeachingClass> classes = selectedClasses(studentId, selectedClassId);
        List<VideoLearningLog> logs = study==null?scopedVideoLogs(studentId, classes):List.of();

        LocalDate today = LocalDate.now();
        LocalDate weekStart = today.with(DayOfWeek.MONDAY);
        int weeklyWatchedSeconds = logs.stream()
                .filter(log -> log.getEventAt() != null && !log.getEventAt().toLocalDate().isBefore(weekStart))
                .map(VideoLearningLog::getWatchedSeconds)
                .filter(seconds -> seconds != null && seconds > 0)
                .mapToInt(Integer::intValue)
                .sum();

        Set<LocalDate> activeDates = logs.stream()
                .filter(log -> log.getEventAt() != null)
                .filter(log -> log.getWatchedSeconds() != null && log.getWatchedSeconds() > 0)
                .map(log -> log.getEventAt().toLocalDate())
                .collect(Collectors.toCollection(HashSet::new));

        if(study!=null)for(var tc:classes){
            for(var d:study.activity(tc.getId()).days()){
                var day=LocalDate.parse(d.day());
                activeDates.add(day);
                if(!day.isBefore(weekStart))weeklyWatchedSeconds+=Math.round(d.seconds());
            }
        }
        int continuousStudyDays = 0;
        LocalDate cursor = today;
        while (activeDates.contains(cursor)) {
            continuousStudyDays++;
            cursor = cursor.minusDays(1);
        }

        long studyDaysThisWeek = activeDates.stream()
                .filter(date -> !date.isBefore(weekStart) && !date.isAfter(today))
                .count();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("weeklyStudySeconds", weeklyWatchedSeconds);
        result.put("weeklyStudyHours", Math.round((weeklyWatchedSeconds / 3600.0) * 10) / 10.0);
        result.put("continuousStudyDays", continuousStudyDays);
        result.put("studyDaysThisWeek", studyDaysThisWeek);
        result.put("generatedAt", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        return ApiResponse.success(result);
    }

    public ApiResponse<Map<String, Object>> getReport(String authorization) {
        return getReport(authorization, null);
    }

    @GetMapping("/report")
    public ApiResponse<Map<String, Object>> getReport(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(name = "classId", required = false) Long selectedClassId
    ) {
        Long studentId = parseUserId(authorization);
        List<TeachingClass> classes = selectedClasses(studentId, selectedClassId);
        List<Long> classIds = classes.stream().map(TeachingClass::getId).collect(Collectors.toList());

        List<LearningTask> allTasks = classIds.isEmpty()
                ? List.of()
                : learningTaskRepository.findByClassIdInAndDeletedFalse(classIds);

        List<TaskSubmission> submissions = taskSubmissionRepository.findByStudentIdAndDeletedFalse(studentId);
        Map<Long, TaskSubmission> submissionMap = submissions.stream()
                .collect(Collectors.toMap(TaskSubmission::getTaskId, s -> s, (a, b) -> a));
        Map<Long, ExamAttempt> examAttemptMap = examAttemptRepository.findByStudentId(studentId).stream()
                .collect(Collectors.toMap(ExamAttempt::getTaskId, a -> a, (a, b) -> a));

        if (courses != null) {
            Map<Long, Set<Long>> visible = classes.stream().collect(Collectors.toMap(
                    TeachingClass::getId, tc -> publishedCatalogNodeIds(studentInfo(tc)), (a, b) -> a));
            allTasks = allTasks.stream()
                    .filter(task -> started(task))
                    .filter(task -> isVisibleCatalogItem(task.getCatalogNodeId(), visible.getOrDefault(task.getClassId(), Set.of())))
                    .toList();
        }
        int totalTasks = allTasks.size();
        int completedTasks = 0;
        for (LearningTask task : allTasks) {
            TaskSubmission sub = submissionMap.get(task.getId());
            ExamAttempt examAttempt = examAttemptMap.get(task.getId());
            boolean taskSubmitted = sub != null && (courses == null || sub.getSubmitAt() != null)
                    && ("SUBMITTED".equals(sub.getStatus())
                            || "GRADED".equals(sub.getStatus())
                            || "LATE".equals(sub.getStatus()));
            boolean examSubmitted = examAttempt != null && examAttempt.getSubmittedAt() != null;
            if (taskSubmitted || examSubmitted) {
                completedTasks++;
            }
        }

        // A multi-class overview never silently chooses one class or mixes its weights with another.
        GradebookService.Summary released = classIds.size()==1 ? gradebook.studentSummary(classIds.get(0),studentId) : null;
        BigDecimal avgScore=released==null ? null : released.stageScore();
        if (avgScore!=null) avgScore=avgScore.setScale(Math.max(1,avgScore.stripTrailingZeros().scale()));

        var activities=classes.stream().filter(tc->study!=null).map(tc->study.activity(tc.getId())).toList();
        List<VideoLearningLog> allLogs = study==null?scopedVideoLogs(studentId, classes):List.of();
        int totalWatchedSeconds = allLogs.stream().mapToInt(VideoLearningLog::getWatchedSeconds).sum();
        double studyHours = (study==null?totalWatchedSeconds:activities.stream().mapToDouble(a->a.seconds()).sum()) / 3600.0;

        long gradedCount=released==null
                ? officialGrades(studentId,classIds,allTasks).values().stream().filter(GradeSource::valid).count()
                : released.publishedCount();

        double completionRate = totalTasks > 0 ? (completedTasks * 100.0 / totalTasks) : 0;

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalTasks", totalTasks);
        result.put("completedTasks", completedTasks);
        result.put("completionRate", Math.round(completionRate));
        result.put("averageScore", avgScore);
        result.put("studySeconds", Math.floor(studyHours * 3600 + 1e-6));
        result.put("studyHours", Math.round(studyHours * 10) / 10.0);
        result.put("totalResources", study!=null ? activities.stream().mapToInt(a->(int)a.watched()).sum() : (int) allLogs.stream().map(log -> log.getVideoId() == null
                ? "r" + log.getResourceId() : "v" + log.getVideoId()).distinct().count());
        result.put("gradedCount", gradedCount);
        if (released!=null) {
            result.put("stageScore",released.stageScore());
            result.put("finalScore",released.finalScore());
            result.put("completedWeight",released.completedWeight());
        }
        result.put("classCount", classes.size());
        result.put("generatedAt", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));

        return ApiResponse.success(result);
    }

    private Map<Long,GradeItem> officialGrades(Long studentId,List<Long> classIds,List<LearningTask> tasks) {
        if (classIds.isEmpty() || tasks.isEmpty()) return Map.of();
        var rows=gradeItemRepository.findByStudentId(studentId);
        Map<Long,GradeItem> result=new LinkedHashMap<>();
        for (Long id:classIds) {
            for (var g:GradeSource.official(rows,tasks,id))
                if (studentId.equals(g.getStudentId())) result.put(g.getTaskId(),g);
            // Only a legacy exam can have an official score without a GradeItem.
            boolean historical=tasks.stream().anyMatch(t->id.equals(t.getClassId()) && GradeSource.published(t)
                    && "EXAM".equals(t.getTaskType()) && t.getPaperId()!=null && !result.containsKey(t.getId()));
            if (historical) for (var g:gradebook.officialFor(id,studentId)) result.putIfAbsent(g.getTaskId(),g);
        }
        return result;
    }

    public ApiResponse<List<Map<String, Object>>> getReminders(String authorization) {
        return getReminders(authorization, null);
    }

    @GetMapping("/reminders")
    public ApiResponse<List<Map<String, Object>>> getReminders(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(name = "classId", required = false) Long selectedClassId
    ) {
        Long studentId = parseUserId(authorization);
        List<TeachingClass> classes = selectedClasses(studentId, selectedClassId);
        List<Long> classIds = classes.stream().map(TeachingClass::getId).collect(Collectors.toList());

        List<Map<String, Object>> reminders = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime weekAgo = now.minusDays(7);
        LocalDateTime twoDaysLater = now.plusDays(2);

        List<LearningTask> tasks = classIds.isEmpty() ? List.of() :
                learningTaskRepository.findByClassIdInAndDeletedFalse(classIds);
        for (GradeItem g : officialGrades(studentId,classIds,tasks).values()) {
            LocalDateTime time = g.getCorrectedAt()!=null ? g.getCorrectedAt()
                    : g.getPublishedAt()!=null ? g.getPublishedAt() : g.getGradedAt();
            if (time!=null && time.isAfter(weekAgo)) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("type", "GRADE");
                item.put("title",g.getCorrectedAt()!=null ? "成绩已更正" : "成绩已发布");
                TeachingClass cls = classes.stream().filter(c -> c.getId().equals(g.getClassId())).findFirst().orElse(null);
                String clsName = cls != null ? cls.getClassName() : "";
                item.put("description", clsName + " 测验成绩");
                item.put("time",time.toString());
                item.put("link", "/student/grades");
                reminders.add(item);
            }
        }

        // 2. 未来 2 天内截止且未提交 / 未关闭的任务
        if (!classIds.isEmpty()) {
            Map<Long, TaskSubmission> submissionMap = taskSubmissionRepository.findByStudentIdAndDeletedFalse(studentId)
                    .stream()
                    .collect(Collectors.toMap(
                            TaskSubmission::getTaskId,
                            s -> s,
                            (a, b) -> {
                                LocalDateTime at = a.getSubmitAt();
                                LocalDateTime bt = b.getSubmitAt();
                                if (at == null) return b;
                                if (bt == null) return a;
                                return bt.isAfter(at) ? b : a;
                            }));
            Map<Long, ExamAttempt> examAttemptMap = examAttemptRepository.findByStudentId(studentId).stream()
                    .collect(Collectors.toMap(
                            ExamAttempt::getTaskId,
                            a -> a,
                            (a, b) -> {
                                LocalDateTime at = a.getSubmittedAt();
                                LocalDateTime bt = b.getSubmittedAt();
                                if (at == null) return b;
                                if (bt == null) return a;
                                return bt.isAfter(at) ? b : a;
                            }));

            for (LearningTask t : tasks) {
                if (started(t) && !"CLOSED".equals(t.getStatus())
                        && t.getDeadlineAt() != null
                        && t.getDeadlineAt().isAfter(now)
                        && t.getDeadlineAt().isBefore(twoDaysLater)) {
                    TaskSubmission sub = submissionMap.get(t.getId());
                    String subStatus = sub == null ? null : sub.getStatus();
                    ExamAttempt attempt = examAttemptMap.get(t.getId());
                    boolean alreadySubmitted = (sub != null && (
                            "SUBMITTED".equals(subStatus)
                                    || "GRADED".equals(subStatus)
                                    || "LATE".equals(subStatus)
                                    || sub.getSubmitAt() != null))
                            || (attempt != null && attempt.getSubmittedAt() != null);
                    if (!alreadySubmitted) {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("type", "TASK_DUE");
                        item.put("title", "作业待提交");
                        item.put("description", t.getTaskTitle());
                        item.put("time", t.getDeadlineAt().toString());
                        item.put("link", "/student/tasks/" + t.getId());
                        reminders.add(item);
                    }
                }
            }
        }

        // 3. 近 7 天上传的资源
        if (!classIds.isEmpty()) {
            for (Long classId : classIds) {
                List<CourseResource> resources = courseResourceRepository.findByClassIdAndDeletedFalse(classId);
                for (CourseResource r : resources) {
                    if (r.getCreatedAt() != null && r.getCreatedAt().isAfter(weekAgo)) {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("type", "RESOURCE");
                        item.put("title", "资源已更新");
                        item.put("description", r.getResourceTitle());
                        item.put("time", r.getCreatedAt().toString());
                        item.put("link", "/student/resources");
                        reminders.add(item);
                    }
                }
            }
        }

        // 4. 近 7 天教师回复
        List<QaQuestion> questions = qaQuestionRepository.findByStudentIdAndDeletedFalse(studentId).stream()
                .filter(q -> classIds.contains(q.getClassId())).toList();
        if (!questions.isEmpty()) {
            List<Long> questionIds = questions.stream().map(QaQuestion::getId).collect(Collectors.toList());
            List<QaMessage> teacherMessages = qaMessageRepository.findByQuestionIdInAndSenderTypeAndDeletedFalse(questionIds, "TEACHER");
            for (QaMessage m : teacherMessages) {
                if (m.getCreatedAt() != null && m.getCreatedAt().isAfter(weekAgo)) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("type", "QA_REPLY");
                    item.put("title", "问题已回复");
                    String desc = m.getContent();
                    item.put("description", desc.length() > 30 ? desc.substring(0, 30) + "..." : desc);
                    item.put("time", m.getCreatedAt().toString());
                    item.put("link", "/student/qa");
                    reminders.add(item);
                }
            }
        }

        // 按时间倒序排列
        reminders.sort((a, b) -> {
            String ta = (String) a.get("time");
            String tb = (String) b.get("time");
            return tb.compareTo(ta);
        });

        // 最多返回 8 条
        if (reminders.size() > 8) {
            reminders = reminders.subList(0, 8);
        }

        return ApiResponse.success(reminders);
    }

    public ApiResponse<List<Map<String, Object>>> getContacts(String authorization) {
        return getContacts(authorization, null);
    }

    @GetMapping("/contacts")
    public ApiResponse<List<Map<String, Object>>> getContacts(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(name = "classId", required = false) Long selectedClassId
    ) {
        Long studentId = parseUserId(authorization);
        List<TeachingClass> classes = selectedClasses(studentId, selectedClassId);
        Set<Long> seenUserIds = new HashSet<>();
        List<Map<String, Object>> contacts = new ArrayList<>();

        // 获取每个班级的教师
        for (TeachingClass tc : classes) {
            Long teacherId = tc.getTeacherId();
            if (teacherId == null || seenUserIds.contains(teacherId)) continue;
            seenUserIds.add(teacherId);

            User teacher = userRepository.findByIdAndDeletedFalse(teacherId).orElse(null);
            if (teacher == null) continue;

            Map<String, Object> contact = new LinkedHashMap<>();
            contact.put("id", teacher.getId());
            contact.put("name", teacher.getRealName());
            contact.put("userType", "TEACHER");
            contact.put("className", tc.getClassName());
            contacts.add(contact);
        }

        // 获取同班同学
        for (TeachingClass tc : classes) {
            List<ClassStudent> classmates = classStudentRepository.findByClassIdAndDeletedFalse(tc.getId());
            for (ClassStudent cs : classmates) {
                if (cs.getStudentId().equals(studentId)) continue;
                if (seenUserIds.contains(cs.getStudentId())) continue;
                seenUserIds.add(cs.getStudentId());

                User classmate = userRepository.findByIdAndDeletedFalse(cs.getStudentId()).orElse(null);
                if (classmate == null || !"STUDENT".equals(classmate.getUserType())) continue;

                Map<String, Object> contact = new LinkedHashMap<>();
                contact.put("id", classmate.getId());
                contact.put("name", classmate.getRealName());
                contact.put("userType", "STUDENT");
                contact.put("className", tc.getClassName());
                contacts.add(contact);
            }
        }

        return ApiResponse.success(contacts);
    }

    private List<TeachingClass> selectedClasses(Long studentId, Long selectedClassId) {
        if (selectedClassId == null) return getStudentClasses(studentId);
        TeachingClass tc = access.read(selectedClassId);
        if (!courses.active(tc) || !"OPEN".equals(tc.getStatus())) throw new BusinessException(403, "教学班不可访问");
        return List.of(tc);
    }

    private List<VideoLearningLog> scopedVideoLogs(Long studentId, List<TeachingClass> classes) {
        List<VideoLearningLog> logs = videoLearningLogRepository.findByStudentId(studentId);
        if (courses == null) return logs;
        Set<Long> videoIds = new java.util.HashSet<>();
        Set<Long> resourceIds = new java.util.HashSet<>();
        for (TeachingClass tc : classes) {
            courseVideoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(tc.getId())
                    .forEach(video -> videoIds.add(video.getId()));
            courseResourceRepository.findByClassIdAndDeletedFalse(tc.getId())
                    .forEach(resource -> resourceIds.add(resource.getId()));
        }
        // 资源播放器使用负 videoId，独立视频使用正 ID，两张表的主键可能相同。
        return logs.stream().filter(log -> {
            Long id = log.getVideoId();
            if (id == null) return resourceIds.contains(log.getResourceId());
            return id < 0 ? resourceIds.contains(-id) : videoIds.contains(id);
        }).toList();
    }

    private Map<String, Object> studentInfo(TeachingClass tc) {
        return courses == null ? parseJsonSafe(tc.getCourseInfoJson()) : courses.studentCourseInfo(tc);
    }

    private Long parseUserId(String authorization) {
        if (access != null) return access.studentId();
        if (authorization == null || !authorization.startsWith("Bearer user-")) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        return Long.valueOf(authorization.substring("Bearer user-".length()));
    }

    private List<TeachingClass> getStudentClasses(Long studentId) {
        List<ClassStudent> relations = classStudentRepository.findByStudentIdAndDeletedFalse(studentId);
        List<TeachingClass> classes = new ArrayList<>();
        for (ClassStudent cs : relations) {
            if (!Boolean.TRUE.equals(cs.getDeleted()) && (access == null || "ACTIVE".equals(cs.getStatus()))) {
                teachingClassRepository.findById(cs.getClassId())
                        .filter(tc -> !Boolean.TRUE.equals(tc.getDeleted()))
                        .filter(tc -> courses == null || courses.active(tc) && "OPEN".equals(tc.getStatus()))
                        .ifPresent(classes::add);
            }
        }
        return classes;
    }

    private Map<String, Object> parseJsonSafe(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            return mapper.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }
}
