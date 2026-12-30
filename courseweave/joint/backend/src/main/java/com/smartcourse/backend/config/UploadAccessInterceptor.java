package com.smartcourse.backend.config;

import com.smartcourse.backend.entity.TaskSubmission;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.CourseVideoRepository;
import com.smartcourse.backend.repository.TaskSubmissionRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.service.PythonCourseService;
import com.smartcourse.backend.service.ClassAccess;
import com.smartcourse.backend.service.TeachingScope;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** Static media links must obey the same scope as the business object they belong to. */
@Component
public class UploadAccessInterceptor implements HandlerInterceptor {
    private final ClassAccess access;
    private final TeachingScope scope;
    private final TaskSubmissionRepository submissions;
    private final CourseResourceRepository resources;
    private final CourseVideoRepository videos;
    private final UserRepository users;
    private final PythonCourseService course;

    public UploadAccessInterceptor(ClassAccess access, TeachingScope scope, TaskSubmissionRepository submissions,
                                   CourseResourceRepository resources, CourseVideoRepository videos,
                                   UserRepository users, PythonCourseService course) {
        this.access = access;
        this.scope = scope;
        this.submissions = submissions;
        this.resources = resources;
        this.videos = videos;
        this.users = users;
        this.course = course;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        // Generated names use ASCII UUIDs. Do not let alternative encodings bypass the exact DB lookup.
        if (!path.matches("/uploads/(?:users/[0-9]+/)?[0-9]{4}/[0-9]{2}/[a-fA-F0-9-]+(?:[.][a-zA-Z0-9]+)?")) {
            throw ClassAccess.denied();
        }
        response.setHeader("Cache-Control", "private, no-store");
        response.setHeader("Content-Security-Policy", "sandbox");
        var attached = submissions.findBySubmitFileUrl(path);
        if (!attached.isEmpty()) {
            for (TaskSubmission submission : attached) {
                if (Boolean.TRUE.equals(submission.getDeleted())) continue;
                if (!access.isTeacher() && !access.studentId().equals(submission.getStudentId())) continue;
                scope.read(submission.getTaskId());
                return true;
            }
            throw ClassAccess.denied();
        }
        var files = resources.findByFileUrl(path);
        if (!files.isEmpty()) {
            if (files.stream().anyMatch(scope::canReadResource)) return true;
            throw ClassAccess.denied();
        }
        var media = videos.findByFileUrl(path);
        if (!media.isEmpty()) {
            var classes = access.classIds();
            if (media.stream().anyMatch(v -> !Boolean.TRUE.equals(v.getDeleted()) && classes.contains(v.getClassId()))) {
                return true;
            }
            throw ClassAccess.denied();
        }
        // A new generic upload is private until explicitly used in a submission, avatar or cover.
        if (path.startsWith("/uploads/users/" + access.userId() + "/")) return true;
        if (path.matches("(?i).*[.](png|jpe?g|webp|gif|bmp)$") &&
                (users.existsByAvatarUrlAndDeletedFalse(path) || path.equals(course.describe(null).get("coverUrl")))) {
            return true;
        }
        throw ClassAccess.denied();
    }
}
