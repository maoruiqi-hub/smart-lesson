package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.StudentProfile;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class TeacherStudentControllerTest {

    @Test
    void listStudentsReturnsStudentProfilesForTeacherClasses() {
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        TeacherStudentController controller = new TeacherStudentController(
                teachingClassRepository,
                classStudentRepository,
                userRepository,
                studentProfileRepository,
                passwordEncoder, mock(com.smartcourse.backend.service.FoundationDataService.class)
        );

        TeachingClass classOne = new TeachingClass();
        classOne.setId(10L);
        classOne.setTeacherId(2L);
        classOne.setClassName("软件2301班");

        ClassStudent relation = new ClassStudent();
        relation.setClassId(10L);
        relation.setStudentId(1L);
        relation.setJoinedAt(LocalDateTime.of(2026, 6, 1, 9, 30));
        relation.setStatus("ACTIVE");

        User student = new User();
        student.setId(1L);
        student.setUsername("20245701");
        student.setRealName("李明");
        student.setUserType("STUDENT");
        student.setEmail("liming@neu.edu.cn");
        student.setStatus("ENABLED");
        student.setLastLoginAt(LocalDateTime.of(2026, 6, 24, 10, 30));

        StudentProfile profile = new StudentProfile();
        profile.setUserId(1L);
        profile.setStudentNo("20245701");
        profile.setSchool("东北大学");
        profile.setDepartment("软件学院");
        profile.setGrade("2023级");
        profile.setMajor("软件工程");

        when(teachingClassRepository.findByTeacherIdAndDeletedFalse(2L)).thenReturn(List.of(classOne));
        when(classStudentRepository.findByClassIdAndDeletedFalse(10L)).thenReturn(List.of(relation));
        when(userRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(student));
        when(studentProfileRepository.findByUserIdAndDeletedFalse(1L)).thenReturn(Optional.of(profile));

        ApiResponse<PageResult<Map<String, Object>>> response = controller.listStudents(
                "Bearer user-2",
                1,
                10,
                "",
                null,
                ""
        );

        PageResult<Map<String, Object>> page = response.getData();
        assertThat(page.getTotal()).isEqualTo(1);
        assertThat(page.getRecords()).hasSize(1);
        assertThat(page.getRecords().get(0))
                .containsEntry("id", 1L)
                .containsEntry("name", "李明")
                .containsEntry("studentNo", "20245701")
                .containsEntry("email", "liming@neu.edu.cn")
                .containsEntry("school", "东北大学")
                .containsEntry("college", "软件学院")
                .containsEntry("major", "软件工程")
                .containsEntry("className", "软件2301班")
                .containsEntry("lastLogin", "2026-06-24 10:30");
    }
}
