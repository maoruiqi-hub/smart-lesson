package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.repository.VideoLearningLogRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

class ResourceControllerTest {

    @Test
    void createResourceCanReceiveSwaggerFileUpload() throws Exception {
        CourseResourceRepository courseResourceRepository = mock(CourseResourceRepository.class);
        VideoLearningLogRepository videoLearningLogRepository = mock(VideoLearningLogRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ResourceController controller = new ResourceController(
                courseResourceRepository,
                videoLearningLogRepository,
                teachingClassRepository,
                userRepository
        );
        Path uploadDir = Files.createTempDirectory("smart-course-resource-test");
        ReflectionTestUtils.setField(controller, "uploadDir", uploadDir.toString());

        when(courseResourceRepository.save(any(CourseResource.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "python-list.pdf",
                "application/pdf",
                "pdf-content".getBytes()
        );

        ApiResponse<CourseResource> response = controller.createResource(
                1L,
                null,
                2L,
                "Python 列表基础",
                "PDF",
                600,
                List.of(11L, 12L),
                true,
                file
        );

        CourseResource resource = response.getData();
        assertThat(resource.getClassId()).isEqualTo(1L);
        assertThat(resource.getUploaderId()).isEqualTo(2L);
        assertThat(resource.getResourceTitle()).isEqualTo("Python 列表基础");
        assertThat(resource.getResourceType()).isEqualTo("PDF");
        assertThat(resource.getFileUrl()).startsWith("/uploads/");
        assertThat(resource.getFileName()).isEqualTo("python-list.pdf");
        assertThat(resource.getFileSize()).isEqualTo(11L);
        assertThat(resource.getMimeType()).isEqualTo("application/pdf");
        assertThat(resource.getDurationSeconds()).isEqualTo(600);
        assertThat(resource.getKnowledgeNodeIdsJson()).contains("11", "12");
        assertThat(resource.getDownloadEnabled()).isTrue();
    }

    @Test
    void listResourcesReturnsDisplayClassAndUploaderNames() {
        CourseResourceRepository courseResourceRepository = mock(CourseResourceRepository.class);
        VideoLearningLogRepository videoLearningLogRepository = mock(VideoLearningLogRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ResourceController controller = new ResourceController(
                courseResourceRepository,
                videoLearningLogRepository,
                teachingClassRepository,
                userRepository
        );

        CourseResource resource = new CourseResource();
        resource.setId(7L);
        resource.setClassId(4L);
        resource.setUploaderId(2L);
        resource.setResourceTitle("平时练习");
        resource.setResourceType("DOC");
        resource.setFileName("材料.docx");
        resource.setFileUrl("/uploads/2026/06/demo.docx");
        resource.setDownloadEnabled(true);

        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(4L);
        teachingClass.setClassName("软件2301班");

        User teacher = new User();
        teacher.setId(2L);
        teacher.setRealName("王老师");

        when(courseResourceRepository.findAll()).thenReturn(List.of(resource));
        when(teachingClassRepository.findAllById(List.of(4L))).thenReturn(List.of(teachingClass));
        when(userRepository.findAllById(List.of(2L))).thenReturn(List.of(teacher));

        ApiResponse<PageResult<CourseResource>> response = controller.listResources(null, null, null, 1, 10);

        CourseResource item = response.getData().getRecords().get(0);
        assertThat(item.getClassName()).isEqualTo("软件2301班");
        assertThat(item.getUploaderName()).isEqualTo("王老师");
    }

    @Test
    void listResourcesOnlyReturnsCurrentTeacherResources() {
        CourseResourceRepository courseResourceRepository = mock(CourseResourceRepository.class);
        VideoLearningLogRepository videoLearningLogRepository = mock(VideoLearningLogRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ResourceController controller = new ResourceController(
                courseResourceRepository,
                videoLearningLogRepository,
                teachingClassRepository,
                userRepository
        );

        TeachingClass ownClass = new TeachingClass();
        ownClass.setId(10L);
        ownClass.setTeacherId(2L);
        ownClass.setClassType("NORMAL");

        CourseResource ownResource = new CourseResource();
        ownResource.setId(101L);
        ownResource.setClassId(10L);
        ownResource.setUploaderId(2L);
        ownResource.setResourceTitle("自己的资料");
        ownResource.setResourceType("PDF");
        ownResource.setFileName("own.pdf");

        CourseResource otherTeacherResource = new CourseResource();
        otherTeacherResource.setId(102L);
        otherTeacherResource.setClassId(20L);
        otherTeacherResource.setUploaderId(3L);
        otherTeacherResource.setResourceTitle("其他老师资料");
        otherTeacherResource.setResourceType("PDF");
        otherTeacherResource.setFileName("other.pdf");

        when(teachingClassRepository.findByTeacherIdAndDeletedFalse(2L)).thenReturn(List.of(ownClass));
        ControllerSecurityFixtures.teacher(controller, 2L, 10L);
        when(courseResourceRepository.findByClassIdInAndDeletedFalse(java.util.Set.of(10L)))
                .thenReturn(List.of(ownResource, otherTeacherResource));

        PageResult<CourseResource> page = controller
                .listResources("Bearer user-2", null, null, null, 1, 10)
                .getData();

        assertThat(page.getRecords())
                .extracting(CourseResource::getId)
                .containsExactly(101L);
    }

    @Test
    void listResourcesOnlyReturnsCurrentStudentClassResources() {
        CourseResourceRepository courseResourceRepository = mock(CourseResourceRepository.class);
        VideoLearningLogRepository videoLearningLogRepository = mock(VideoLearningLogRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        ResourceController controller = new ResourceController(
                courseResourceRepository,
                videoLearningLogRepository,
                teachingClassRepository,
                userRepository,
                classStudentRepository
        );

        User student = new User();
        student.setId(8L);
        student.setUserType("STUDENT");

        ClassStudent relation = new ClassStudent();
        relation.setClassId(10L);
        relation.setStudentId(8L);

        CourseResource ownClassResource = new CourseResource();
        ownClassResource.setId(201L);
        ownClassResource.setClassId(10L);
        ownClassResource.setUploaderId(2L);
        ownClassResource.setResourceTitle("所在班级资料");
        ownClassResource.setResourceType("PDF");
        ownClassResource.setFileName("student.pdf");

        CourseResource otherClassResource = new CourseResource();
        otherClassResource.setId(202L);
        otherClassResource.setClassId(20L);
        otherClassResource.setUploaderId(3L);
        otherClassResource.setResourceTitle("其他班级资料");
        otherClassResource.setResourceType("PDF");
        otherClassResource.setFileName("other.pdf");

        when(userRepository.findByIdAndDeletedFalse(8L)).thenReturn(Optional.of(student));
        when(classStudentRepository.findByStudentIdAndDeletedFalse(8L)).thenReturn(List.of(relation));
        var access = mock(com.smartcourse.backend.service.ClassAccess.class);
        when(access.classIds()).thenReturn(java.util.Set.of(10L));
        ReflectionTestUtils.setField(controller, "access", access);
        CourseResource hiddenChapterResource = new CourseResource();
        hiddenChapterResource.setId(203L);
        hiddenChapterResource.setClassId(10L);
        hiddenChapterResource.setCatalogNodeId(22L);
        var course = mock(com.smartcourse.backend.service.PythonCourseService.class);
        when(course.chapterPublished(22L)).thenReturn(false);
        var scope = new com.smartcourse.backend.service.TeachingScope(access, course,
                mock(com.smartcourse.backend.repository.LearningTaskRepository.class),
                mock(com.smartcourse.backend.repository.ExamPaperRepository.class), courseResourceRepository);
        ReflectionTestUtils.setField(controller, "scope", scope);
        when(courseResourceRepository.findByClassIdInAndDeletedFalse(java.util.Set.of(10L)))
                .thenReturn(List.of(ownClassResource, otherClassResource, hiddenChapterResource));

        PageResult<CourseResource> page = controller
                .listResources("Bearer user-8", null, null, null, 1, 10)
                .getData();

        assertThat(page.getRecords())
                .extracting(CourseResource::getId)
                .containsExactly(201L);
    }

    @Test
    void resourceMutationRequiresCurrentTeacherClass() throws Exception {
        CourseResourceRepository courseResourceRepository = mock(CourseResourceRepository.class);
        VideoLearningLogRepository videoLearningLogRepository = mock(VideoLearningLogRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ResourceController controller = new ResourceController(
                courseResourceRepository,
                videoLearningLogRepository,
                teachingClassRepository,
                userRepository
        );
        var courses = mock(com.smartcourse.backend.service.PythonCourseService.class);
        ControllerSecurityFixtures.bindings(controller, mock(com.smartcourse.backend.repository.QuestionKnowledgeRepository.class));
        var access = org.mockito.Mockito.spy(new com.smartcourse.backend.service.ClassAccess(
                teachingClassRepository, mock(ClassStudentRepository.class), courses));
        org.mockito.Mockito.doReturn(2L).when(access).teacherId();
        when(courses.active(any())).thenReturn(true);
        ReflectionTestUtils.setField(controller, "access", access);
        Path uploadDir = Files.createTempDirectory("smart-course-resource-auth-test");
        ReflectionTestUtils.setField(controller, "uploadDir", uploadDir.toString());

        TeachingClass ownClass = new TeachingClass();
        ownClass.setId(10L);
        ownClass.setTeacherId(2L);
        ownClass.setClassType("NORMAL");

        when(teachingClassRepository.findById(10L)).thenReturn(Optional.of(ownClass));
        when(courseResourceRepository.save(any(CourseResource.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "resource.pdf",
                "application/pdf",
                "pdf".getBytes()
        );

        CourseResource resource = controller.createResource(
                "Bearer user-2",
                10L,
                null,
                999L,
                "后端绑定老师",
                "PDF",
                null,
                null,
                true,
                file
        ).getData();

        assertThat(resource.getUploaderId()).isEqualTo(2L);

        MockMultipartFile forbiddenFile = new MockMultipartFile(
                "file",
                "forbidden.pdf",
                "application/pdf",
                "pdf".getBytes()
        );
        assertThatThrownBy(() -> controller.createResource(
                "Bearer user-2",
                20L,
                null,
                2L,
                "越权资源",
                "PDF",
                null,
                null,
                true,
                forbiddenFile
        )).isInstanceOf(BusinessException.class)
                .hasMessageContaining("无权访问该数据");
    }
}
