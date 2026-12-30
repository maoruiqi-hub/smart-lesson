package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ClassControllerTest {

    @Test
    void listClassesReturnsTeacherOwnedSummariesWithStudentCount() {
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
        ClassController controller = new ClassController(
                teachingClassRepository,
                classStudentRepository,
                userRepository,
                mock(com.smartcourse.backend.service.FoundationDataService.class)
        );

        TeachingClass classOne = new TeachingClass();
        classOne.setId(10L);
        classOne.setTeacherId(2L);
        classOne.setClassName("软件2301班");
        classOne.setSemester("2026 春季");
        classOne.setCourseInfoJson("{\"courseName\":\"Python 程序设计\",\"department\":\"软件学院\"}");
        classOne.setStartDate(LocalDate.of(2026, 3, 1));
        classOne.setEndDate(LocalDate.of(2026, 7, 1));
        classOne.setStatus("OPEN");
        classOne.setInviteCode("ABC123");
        classOne.setCreatedAt(LocalDateTime.of(2026, 3, 1, 9, 0));

        ClassStudent relationOne = new ClassStudent();
        relationOne.setClassId(10L);
        relationOne.setStudentId(101L);
        ClassStudent relationTwo = new ClassStudent();
        relationTwo.setClassId(10L);
        relationTwo.setStudentId(102L);

        when(teachingClassRepository.findByTeacherIdAndDeletedFalse(2L)).thenReturn(List.of(classOne));
        when(classStudentRepository.findByClassIdAndDeletedFalse(10L)).thenReturn(List.of(relationOne, relationTwo));

        ApiResponse<PageResult<Map<String, Object>>> response = controller.listClasses(
                "Bearer user-2",
                1,
                10
        );

        PageResult<Map<String, Object>> page = response.getData();
        assertThat(page.getTotal()).isEqualTo(1);
        assertThat(page.getRecords()).hasSize(1);
        assertThat(page.getRecords().get(0))
                .containsEntry("id", 10L)
                .containsEntry("teacherId", 2L)
                .containsEntry("className", "软件2301班")
                .containsEntry("semester", "2026 春季")
                .containsEntry("studentCount", 2)
                .containsEntry("inviteCode", "ABC123");
        assertThat(page.getRecords().get(0).get("courseInfo"))
                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.MAP)
                .containsEntry("courseName", "Python 程序设计")
                .containsEntry("department", "软件学院");
    }
}
