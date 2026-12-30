package com.smartcourse.backend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.ExamPaperRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** A teacher owns a paper. Assignments and attempts belong to a specific class. */
@Service
public class TeachingScope {
    private static final ObjectMapper JSON = new ObjectMapper();
    @org.springframework.beans.factory.annotation.Autowired
    private com.smartcourse.backend.repository.TaskSubmissionRepository submissions;

    private final ClassAccess access;
    private final PythonCourseService course;
    private final LearningTaskRepository tasks;
    private final ExamPaperRepository papers;
    private final CourseResourceRepository resources;

    public TeachingScope(ClassAccess access, PythonCourseService course, LearningTaskRepository tasks,
                         ExamPaperRepository papers, CourseResourceRepository resources) {
        this.access = access;
        this.course = course;
        this.tasks = tasks;
        this.papers = papers;
        this.resources = resources;
    }

    public boolean visible(LearningTask task) {
        if (Boolean.TRUE.equals(task.getDeleted())) return false;
        if (access.isTeacher()) return task.getCreatorId() == null || access.teacherId().equals(task.getCreatorId());
        return !"DRAFT".equals(task.getStatus()) && task.getStatus() != null
                && (task.getCatalogNodeId() == null || course.chapterPublished(task.getCatalogNodeId()))
                && (task.getStartAt() == null || !task.getStartAt().isAfter(ExamClock.now()));
    }

    /** A legacy item can lack course_id only if its class still belongs to this teacher and course. */
    public static boolean ownsCourseItem(Long teacher, Long courseId, Set<Long> classes,
                                          Long creator, Long itemCourse, Long itemClass) {
        return teacher.equals(creator) && (itemClass == null || classes.contains(itemClass))
                && (itemCourse == null ? itemClass != null : itemCourse.equals(courseId));
    }

    public LearningTask read(Long id) {
        if (id == null) throw new BusinessException(400, "任务不能为空");
        LearningTask task = tasks.findById(id).filter(this::visible)
                .orElseThrow(() -> new BusinessException(404, "任务不存在或尚未发布"));
        access.read(task.getClassId());
        return task;
    }

    public LearningTask manage(Long id) {
        access.teacherId();
        return read(id);
    }

    public Long submitting(LearningTask task, Long studentId, Long paperId) {
        Long current = access.self(studentId);
        if (!"PUBLISHED".equals(task.getStatus()) ||
                (task.getDeadlineAt() != null && ExamClock.now().isAfter(task.getDeadlineAt())
                        && (paperId != null || !Boolean.TRUE.equals(task.getAllowLateSubmit())))) {
            throw new BusinessException(400, "当前任务不允许提交");
        }
        if ("EXAM".equals(task.getTaskType()) != (paperId != null) ||
                (paperId != null && !paperId.equals(task.getPaperId()))) {
            throw new BusinessException(400, "试卷和任务不匹配");
        }
        return current;
    }

    public void validateLinks(String type, Long paperId, Long chapterId, List<Long> resourceIds) {
        access.chapter(chapterId);
        if ("EXAM".equals(type)) {
            if (paperId == null) throw new BusinessException(400, "考试必须指定试卷");
            ExamPaper paper = papers.findById(paperId)
                    .filter(p -> !Boolean.TRUE.equals(p.getDeleted()) && "READY".equals(p.getStatus()) && !"DRAFT".equals(p.getGenerateType()))
                    .filter(p -> access.teacherId().equals(p.getCreatedBy()))
                    .orElseThrow(ClassAccess::denied);
            if (paper.getClassId() != null) access.manage(paper.getClassId());
            if (paper.getCourseId() == null && paper.getClassId() == null ||
                    paper.getCourseId() != null && !course.courseId().equals(paper.getCourseId())) {
                throw ClassAccess.denied();
            }
        } else if (paperId != null) {
            throw new BusinessException(400, "非考试任务不能关联试卷");
        }
        if (resourceIds != null && !resourceIds.isEmpty()) {
            if (resourceIds.stream().anyMatch(java.util.Objects::isNull)) throw new BusinessException(400, "无效资源");
            var uniqueIds = Set.copyOf(resourceIds);
            var selected = resources.findAllById(uniqueIds);
            Long teacher = access.teacherId();
            Set<Long> classes = access.classIds();
            if (selected.size() != uniqueIds.size() || selected.stream().anyMatch(r -> Boolean.TRUE.equals(r.getDeleted())
                    || !teacher.equals(r.getUploaderId()) || r.getClassId() == null || !classes.contains(r.getClassId()))) {
                throw ClassAccess.denied();
            }
        }
    }

    public void ownResource(CourseResource resource) {
        if (Boolean.TRUE.equals(resource.getDeleted()) || !access.teacherId().equals(resource.getUploaderId())) {
            throw ClassAccess.denied();
        }
        access.manage(resource.getClassId());
    }

    public Set<Long> assignedResources(Set<Long> classIds) {
        if (classIds.isEmpty() || access.isTeacher()) return Set.of();
        return tasks.findByClassIdInAndDeletedFalse(List.copyOf(classIds)).stream()
                .filter(this::visible)
                .flatMap(task -> resourceIds(task.getResourceIdsJson()).stream())
                .collect(Collectors.toSet());
    }

    private List<Long> resourceIds(String source) {
        if (source == null || source.isBlank()) return List.of();
        try {
            List<Long> ids = JSON.readValue(source, new TypeReference<>() {});
            return ids == null ? List.of() : ids;
        } catch (java.io.IOException ignored) {
            return List.of();
        }
    }

    public boolean publishedResource(CourseResource resource) {
        return resource.getCatalogNodeId() == null || course.chapterPublished(resource.getCatalogNodeId());
    }

    public boolean canReadResource(CourseResource resource) {
        if (Boolean.TRUE.equals(resource.getDeleted())) return false;
        Set<Long> classes = access.classIds();
        if (access.isTeacher()) {
            return access.teacherId().equals(resource.getUploaderId()) && classes.contains(resource.getClassId());
        }
        return publishedResource(resource) && (classes.contains(resource.getClassId()) ||
                assignedResources(classes).contains(resource.getId()));
    }

    public Long reviewClass(String type, Long id) {
        if (id == null || !("SUBMISSION".equals(type) || "TASK_SUBMISSION".equals(type))) {
            throw new BusinessException(400, "请指定有效的作业提交记录");
        }
        var submission = submissions.findById(id).filter(s -> !Boolean.TRUE.equals(s.getDeleted()))
                .orElseThrow(ClassAccess::denied);
        Long classId = manage(submission.getTaskId()).getClassId();
        access.studentIn(classId, submission.getStudentId());
        return classId;
    }

    public void readResource(Long id) {
        if (id == null || resources.findById(id).filter(this::canReadResource).isEmpty()) throw ClassAccess.denied();
    }
}
