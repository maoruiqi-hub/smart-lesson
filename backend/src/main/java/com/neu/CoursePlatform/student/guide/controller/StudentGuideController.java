package com.neu.CoursePlatform.student.guide.controller;

import com.neu.CoursePlatform.common.Auth;
import com.neu.CoursePlatform.common.Result;
import com.neu.CoursePlatform.entity.Student;
import com.neu.CoursePlatform.service.CourseService;
import com.neu.CoursePlatform.student.guide.GuideApiException;
import com.neu.CoursePlatform.student.guide.GuideArchiveModels;
import com.neu.CoursePlatform.student.guide.GuideModels;
import com.neu.CoursePlatform.student.guide.service.GuideArchiveService;
import com.neu.CoursePlatform.student.guide.service.GuideRecommendationService;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.function.Supplier;

/**
 * C 学习驾驶舱与推荐接口。学生身份只取会话，不信任请求体中的 studentNo。
 */
@RestController
@RequestMapping("/api/student/guide")
public class StudentGuideController {

    private static final Logger log = LoggerFactory.getLogger(StudentGuideController.class);

    private final GuideRecommendationService service;
    private final GuideArchiveService archiveService;
    private final Auth auth;
    private final CourseService courseService;

    public StudentGuideController(GuideRecommendationService service, GuideArchiveService archiveService,
                                  Auth auth, CourseService courseService) {
        this.service = service;
        this.archiveService = archiveService;
        this.auth = auth;
        this.courseService = courseService;
    }

    @GetMapping("/home")
    public Result<GuideModels.HomeResponse> home(
            @RequestParam(value = "courseCode", required = false) String courseCode,
            HttpSession session) {
        return run(() -> {
            String studentNo = requireStudent(session);
            String code = requireCourse(courseCode);
            return service.home(studentNo, code);
        });
    }

    @GetMapping("/grades")
    public Result<GuideModels.GradeResponse> grades(
            @RequestParam(value = "courseCode", required = false) String courseCode,
            @RequestParam(value = "taskNo", required = false) String taskNo,
            HttpSession session) {
        return run(() -> {
            String studentNo = requireStudent(session);
            String code = requireCourse(courseCode);
            return service.grades(studentNo, code, taskNo);
        });
    }

    @GetMapping("/archive")
    public Result<GuideArchiveModels.ArchiveResponse> archive(
            @RequestParam(value = "courseCode", required = false) String courseCode,
            HttpSession session) {
        return run(() -> {
            String studentNo = requireStudent(session);
            String code = requireCourse(courseCode);
            return archiveService.archive(studentNo, code);
        });
    }

    @PostMapping("/refresh")
    public Result<GuideModels.RefreshResponse> refresh(
            @RequestBody(required = false) GuideModels.RefreshRequest request,
            @RequestParam(value = "courseCode", required = false) String courseCodeQuery,
            HttpSession session) {
        return run(() -> {
            String studentNo = requireStudent(session);
            String code = request != null && request.courseCode() != null && !request.courseCode().isBlank()
                    ? request.courseCode() : courseCodeQuery;
            requireCourse(code);
            return service.refresh(studentNo, code, request);
        });
    }

    @GetMapping("/recommendations/{recId}")
    public Result<GuideModels.RecommendationView> recommendation(@PathVariable("recId") String recId,
                                                                  HttpSession session) {
        return run(() -> {
            String studentNo = requireStudent(session);
            return service.getRecommendation(studentNo, recId);
        });
    }

    @PostMapping("/recommendations/{recId}/feedback")
    public Result<GuideModels.FeedbackResponse> feedback(@PathVariable("recId") String recId,
                                                         @RequestBody(required = false) GuideModels.FeedbackRequest request,
                                                         HttpSession session) {
        return run(() -> {
            String studentNo = requireStudent(session);
            return service.feedback(studentNo, recId, request);
        });
    }

    private String requireStudent(HttpSession session) {
        if (session == null) {
            throw new GuideApiException(401, "请先登录学生账号");
        }
        // 拒绝混合角色会话：存在教师/管理员身份时一律 403，优先于学生身份
        if (auth.getTeacher(session) != null || auth.isAdmin(session)) {
            throw new GuideApiException(403, "仅学生可使用学习驾驶舱");
        }
        Student student = auth.getStudent(session);
        if (student == null) {
            throw new GuideApiException(401, "请先登录学生账号");
        }
        if (student.getStudentNo() == null || student.getStudentNo().isBlank()) {
            throw new GuideApiException(401, "学生会话无效");
        }
        return student.getStudentNo();
    }

    private String requireCourse(String courseCode) {
        if (courseCode == null || courseCode.isBlank()) {
            throw new GuideApiException(400, "courseCode 不能为空");
        }
        String code = courseCode.trim();
        if (courseService.getById(code) == null) {
            throw new GuideApiException(404, "课程不存在");
        }
        return code;
    }

    private <T> Result<T> run(Supplier<T> supplier) {
        try {
            return Result.ok(supplier.get());
        } catch (GuideApiException e) {
            return error(e.getCode(), e.getMessage());
        } catch (IllegalArgumentException e) {
            return error(400, e.getMessage() == null ? "参数不合法" : e.getMessage());
        } catch (Exception e) {
            log.error("Student guide API failed", e);
            return error(500, "学习向导服务暂不可用");
        }
    }

    private <T> Result<T> error(int code, String message) {
        Result<T> result = new Result<>();
        result.setCode(code);
        result.setMsg(message);
        return result;
    }
}
