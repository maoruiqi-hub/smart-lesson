package com.neu.CoursePlatform.controller;

import com.neu.CoursePlatform.common.Auth;
import com.neu.CoursePlatform.common.Result;
import com.neu.CoursePlatform.dto.LoginResponse;
import com.neu.CoursePlatform.entity.Student;
import com.neu.CoursePlatform.service.StudentService;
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
class StudentControllerValidationTest {
    @Mock StudentService studentService;
    @Mock Auth auth;
    @Mock HttpSession session;

    private StudentController controller;

    @BeforeEach
    void setUp() {
        controller = new StudentController(studentService, auth);
    }

    @Test
    void blankRegistrationIsRejectedWithoutSaving() {
        Student student = student(" ", " ", " ");

        Result<Void> result = controller.register(student);

        assertEquals(500, result.getCode());
        verify(studentService, never()).register(any());
    }

    @Test
    void nullLoginKeepsUnifiedCredentialError() {
        Result<LoginResponse> result = controller.login(null, session);

        assertEquals(500, result.getCode());
        assertEquals("账号或密码错误", result.getMsg());
        verify(studentService, never()).login(any(), any());
    }

    @Test
    void duplicateUsernameHasExplicitMessage() {
        Student student = student("same", "secret", "Student");
        when(studentService.findByUsername("same")).thenReturn(student("same", "stored", "Existing"));

        Result<Void> result = controller.register(student);

        assertEquals(500, result.getCode());
        assertTrue(result.getMsg().contains("已存在"));
        verify(studentService, never()).register(any());
    }

    @Test
    void serviceFailureDoesNotReturnFalseSuccess() {
        Student student = student("new-user", "secret", "Student");
        when(studentService.register(student)).thenReturn(false);

        Result<Void> result = controller.register(student);

        assertEquals(500, result.getCode());
    }

    @Test
    void nonexistentStudentUpdateFailsWithoutWriting() {
        when(auth.isAdmin(session)).thenReturn(true);
        when(studentService.getById("missing")).thenReturn(null);

        Result<Void> result = controller.update("missing", student("user", "", "Student"), session);

        assertEquals(500, result.getCode());
        assertTrue(result.getMsg().contains("不存在"));
        verify(studentService, never()).updateById(any());
    }

    @Test
    void failedUpdateDoesNotReturnSuccess() {
        Student existing = student("user", "stored", "Student");
        existing.setStudentNo("100");
        when(auth.isAdmin(session)).thenReturn(true);
        when(studentService.getById("100")).thenReturn(existing);
        when(studentService.findByUsername("user")).thenReturn(existing);
        when(studentService.updateById(any())).thenReturn(false);

        Result<Void> result = controller.update("100", student("user", "", "New Name"), session);

        assertEquals(500, result.getCode());
    }

    @Test
    void successfulLoginClearsTeacherIdentityFromSameSession() {
        Student stored = student("alice", "secret", "Alice");
        stored.setStudentNo("S1");
        when(studentService.login("alice", "secret")).thenReturn(stored);

        Result<LoginResponse> result = controller.login(stored, session);

        assertEquals(200, result.getCode());
        verify(session).removeAttribute("teacher");
        verify(session).setAttribute(eq("student"), any());
    }

    private Student student(String username, String password, String name) {
        Student student = new Student();
        student.setUsername(username);
        student.setPassword(password);
        student.setName(name);
        return student;
    }
}
