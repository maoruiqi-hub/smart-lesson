package com.neu.CoursePlatform.integration;

import com.neu.CoursePlatform.entity.Course;
import com.neu.CoursePlatform.entity.Student;
import com.neu.CoursePlatform.service.CourseService;
import com.neu.CoursePlatform.service.StudentService;
import org.springframework.stereotype.Service;

/** Verifies CourseWeave identity, class ownership and local bindings before issuing a camp session. */
@Service
public class CourseWeaveIntegrationService {
    private final CourseWeaveIntegrationProperties properties;
    private final CourseWeaveBindings bindings;
    private final CourseWeaveClient client;
    private final StudentService studentService;
    private final CourseService courseService;

    public record SessionResponse(
            long userId,
            String studentNo,
            String name,
            String role,
            String courseCode,
            String courseName,
            long classId,
            long courseId
    ) {}

    public record Resolved(SessionResponse response, Student sessionStudent, CourseWeaveSession session) {}

    public CourseWeaveIntegrationService(CourseWeaveIntegrationProperties properties,
                                         CourseWeaveBindings bindings,
                                         CourseWeaveClient client,
                                         StudentService studentService,
                                         CourseService courseService) {
        this.properties = properties;
        this.bindings = bindings;
        this.client = client;
        this.studentService = studentService;
        this.courseService = courseService;
    }

    public void requireAvailable() {
        ensureAvailable();
        client.ensureConfigured();
    }

    public Resolved establish(String token, long classId) {
        ensureAvailable();
        if (token == null || token.isBlank()) {
            throw new IntegrationException(401, "登录凭证缺失，请重新登录文枢");
        }
        CourseWeaveClient.UpstreamUser user = client.fetchUser(token);
        if (!"STUDENT".equals(user.userType())) {
            throw new IntegrationException(403, "仅学生账号可使用星火营地联通");
        }
        CourseWeaveClient.UpstreamClass clazz = client.findStudentClass(token, classId)
                .orElseThrow(() -> new IntegrationException(403, "无权访问该班级"));
        if (!"OPEN".equals(clazz.status())) {
            throw new IntegrationException(403, "该班级未开放");
        }
        CourseWeaveBindings.Binding binding = bindings.find(user.id(), classId, clazz.courseId())
                .orElseThrow(() -> new IntegrationException(404, "本班尚未绑定星火营地"));
        Student student = studentService.getById(binding.studentNo());
        if (student == null) {
            throw new IntegrationException(404, "游戏端学生记录不存在");
        }
        Course course = courseService.getById(binding.courseCode());
        if (course == null) {
            throw new IntegrationException(404, "游戏端课程记录不存在");
        }
        SessionResponse response = new SessionResponse(
                binding.userId(),
                binding.studentNo(),
                student.getName(),
                "student",
                binding.courseCode(),
                course.getCourseName(),
                binding.classId(),
                binding.courseId()
        );
        Student sessionStudent = new Student();
        sessionStudent.setStudentNo(student.getStudentNo());
        sessionStudent.setName(student.getName());
        CourseWeaveSession session = new CourseWeaveSession(
                user.id(),
                binding.classId(),
                binding.courseId(),
                binding.studentNo(),
                binding.courseCode(),
                token
        );
        return new Resolved(response, sessionStudent, session);
    }

    /**
     * Re-checks an existing integration session against CourseWeave and the
     * local bindings. A changed identity/binding invalidates the session.
     */
    public Resolved verify(CourseWeaveSession existing) {
        ensureAvailable();
        if (existing == null) {
            throw new IntegrationException(401, "联通会话不存在，请从文枢重新进入");
        }
        Resolved resolved = establish(existing.token(), existing.classId());
        CourseWeaveSession fresh = resolved.session();
        boolean sameIdentity = existing.userId() == fresh.userId()
                && existing.classId() == fresh.classId()
                && existing.courseId() == fresh.courseId()
                && existing.studentNo().equals(fresh.studentNo())
                && existing.courseCode().equals(fresh.courseCode());
        if (!sameIdentity) {
            throw new IntegrationException(401, "联通身份已变更，请重新登录");
        }
        return resolved;
    }

    private void ensureAvailable() {
        if (!properties.isEnabled()) {
            throw new IntegrationException(503, "文枢联通未开启");
        }
        if (!bindings.isAvailable()) {
            throw new IntegrationException(503, "文枢联通绑定配置不可用，请检查配置");
        }
    }
}
