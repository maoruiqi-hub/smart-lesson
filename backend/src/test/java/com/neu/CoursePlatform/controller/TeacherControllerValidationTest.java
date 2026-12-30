package com.neu.CoursePlatform.controller;

import com.neu.CoursePlatform.common.Auth;
import com.neu.CoursePlatform.common.Result;
import com.neu.CoursePlatform.dto.LoginResponse;
import com.neu.CoursePlatform.entity.Teacher;
import com.neu.CoursePlatform.service.TeacherService;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TeacherControllerValidationTest {
    @Mock TeacherService teacherService;
    @Mock Auth auth;
    @Mock HttpSession session;

    private TeacherController controller;

    @BeforeEach
    void setUp() {
        controller = new TeacherController(teacherService, auth);
    }

    @Test
    void blankRegistrationReturnsFieldSpecificReasonWithoutCallingService() {
        Teacher teacher = new Teacher();
        teacher.setUsername(" ");
        teacher.setPassword("secret");
        teacher.setName("Teacher");

        Result<Void> result = controller.register(teacher);

        assertEquals(500, result.getCode());
        assertTrue(result.getMsg().contains("用户名"));
        verify(teacherService, never()).register(any());
    }

    @Test
    void successfulLoginClearsStudentIdentityFromSameSession() {
        Teacher stored = new Teacher();
        stored.setUsername("bob");
        stored.setPassword("secret");
        stored.setName("Bob");
        stored.setTeacherNo("T1");
        stored.setRole("teacher");
        when(teacherService.login("bob", "secret")).thenReturn(stored);

        Result<LoginResponse> result = controller.login(stored, session);

        assertEquals(200, result.getCode());
        verify(session).removeAttribute("student");
        verify(session).setAttribute(eq("teacher"), any());
    }

    @Test
    void nullLoginKeepsUnifiedCredentialError() {
        Result<LoginResponse> result = controller.login(null, session);

        assertEquals(500, result.getCode());
        assertEquals("账号或密码错误", result.getMsg());
        verify(teacherService, never()).login(any(), any());
    }
}
