package com.neu.CoursePlatform.student.guide;

import com.neu.CoursePlatform.common.Auth;
import com.neu.CoursePlatform.common.Result;
import com.neu.CoursePlatform.entity.Course;
import com.neu.CoursePlatform.entity.Student;
import com.neu.CoursePlatform.entity.Teacher;
import com.neu.CoursePlatform.service.CourseService;
import com.neu.CoursePlatform.student.guide.controller.StudentGuideController;
import com.neu.CoursePlatform.student.guide.service.GuideArchiveService;
import com.neu.CoursePlatform.student.guide.service.GuideRecommendationService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudentGuideControllerTest {

    @Test
    void homeUsesSessionStudentAndValidatesCourse() {
        GuideRecommendationService service = mock(GuideRecommendationService.class);
        Auth auth = mock(Auth.class);
        CourseService courseService = mock(CourseService.class);
        StudentGuideController controller = new StudentGuideController(service, mock(GuideArchiveService.class), auth, courseService);
        MockHttpSession session = new MockHttpSession();
        Student student = new Student();
        student.setStudentNo("7701");
        when(auth.getStudent(session)).thenReturn(student);
        when(courseService.getById("1")).thenReturn(new Course());
        GuideModels.HomeResponse response = new GuideModels.HomeResponse(null, List.of(), null, List.of(), null,
                null, List.of(), "2026-12-18T12:00:00+08:00", null);
        when(service.home("7701", "1")).thenReturn(response);

        Result<GuideModels.HomeResponse> result = controller.home("1", session);
        assertEquals(200, result.getCode());
        assertEquals("2026-12-18T12:00:00+08:00", result.getData().asOf());
    }

    @Test
    void rejectsAnonymousAndTeacherAndMissingCourse() {
        GuideRecommendationService service = mock(GuideRecommendationService.class);
        Auth auth = mock(Auth.class);
        CourseService courseService = mock(CourseService.class);
        StudentGuideController controller = new StudentGuideController(service, mock(GuideArchiveService.class), auth, courseService);
        MockHttpSession session = new MockHttpSession();
        assertEquals(401, controller.home("1", session).getCode());

        when(auth.getTeacher(session)).thenReturn(new Teacher());
        assertEquals(403, controller.home("1", session).getCode());

        Student student = new Student();
        student.setStudentNo("7701");
        when(auth.getTeacher(session)).thenReturn(null);
        when(auth.getStudent(session)).thenReturn(student);
        assertEquals(400, controller.home(" ", session).getCode());
        assertEquals(404, controller.home("404", session).getCode());
    }

    @Test
    void mapsServiceExceptionsToBusinessCodes() {
        GuideRecommendationService service = mock(GuideRecommendationService.class);
        Auth auth = mock(Auth.class);
        CourseService courseService = mock(CourseService.class);
        StudentGuideController controller = new StudentGuideController(service, mock(GuideArchiveService.class), auth, courseService);
        MockHttpSession session = new MockHttpSession();
        Student student = new Student();
        student.setStudentNo("7701");
        when(auth.getStudent(session)).thenReturn(student);
        when(courseService.getById("1")).thenReturn(new Course());
        when(service.refresh(eq("7701"), eq("1"), any()))
                .thenThrow(new GuideApiException(409, "版本冲突"));

        Result<GuideModels.RefreshResponse> result = controller.refresh(
                new GuideModels.RefreshRequest("1", "old", "s0"), null, session);
        assertEquals(409, result.getCode());
        assertEquals("版本冲突", result.getMsg());
        assertNull(result.getData());

        when(service.feedback("7701", "rec-x", null)).thenThrow(new GuideApiException(400, "反馈内容不能为空"));
        Result<GuideModels.FeedbackResponse> fb = controller.feedback("rec-x", null, session);
        assertEquals(400, fb.getCode());
    }

    @Test
    void archiveRequiresStudentAndExistingCourseAndDelegates() {
        GuideRecommendationService service = mock(GuideRecommendationService.class);
        GuideArchiveService archiveService = mock(GuideArchiveService.class);
        Auth auth = mock(Auth.class);
        CourseService courseService = mock(CourseService.class);
        StudentGuideController controller = new StudentGuideController(service, archiveService, auth, courseService);
        MockHttpSession session = new MockHttpSession();
        assertEquals(401, controller.archive("1", session).getCode());

        Student student = new Student();
        student.setStudentNo("7701");
        when(auth.getStudent(session)).thenReturn(student);
        assertEquals(400, controller.archive(" ", session).getCode());
        assertEquals(404, controller.archive("404", session).getCode());

        when(courseService.getById("1")).thenReturn(new Course());
        GuideArchiveModels.ArchiveResponse response = new GuideArchiveModels.ArchiveResponse(
                "1", "2026-12-18T12:00:00+08:00", 30, "archive-v1", null, null, List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of());
        when(archiveService.archive("7701", "1")).thenReturn(response);
        Result<GuideArchiveModels.ArchiveResponse> result = controller.archive("1", session);
        assertEquals(200, result.getCode());
        assertEquals("archive-v1", result.getData().formulaVersion());
    }
}
