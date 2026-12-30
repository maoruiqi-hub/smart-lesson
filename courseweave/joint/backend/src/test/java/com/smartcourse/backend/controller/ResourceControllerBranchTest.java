package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.FileUploadResponse;
import com.smartcourse.backend.dto.ApiRequests.UpdateResourceRequest;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.repository.VideoLearningLogRepository;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

class ResourceControllerBranchTest {

    @Test
    void uploadEndpointsCoverDefaultMetadataAndResourceCreation() throws Exception {
        Fixture fixture = fixture();
        Path uploadDir = Files.createTempDirectory("smart-course-resource-branch");
        ReflectionTestUtils.setField(fixture.controller, "uploadDir", uploadDir.toString());
        when(fixture.resourceRepository.save(any(CourseResource.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MockMultipartFile anonymousFile = new MockMultipartFile(
                "file",
                null,
                null,
                "abc".getBytes(StandardCharsets.UTF_8)
        );
        FileUploadResponse upload = fixture.controller.uploadFile(anonymousFile).getData();
        assertThat(upload.fileUrl()).startsWith("/uploads/");
        assertThat(upload.fileName()).isEmpty();
        assertThat(upload.fileSize()).isEqualTo(3L);
        assertThat(upload.mimeType()).isEqualTo("application/octet-stream");

        MockMultipartFile namedFile = new MockMultipartFile(
                "file",
                "lesson.mp4",
                "video/mp4",
                "video".getBytes(StandardCharsets.UTF_8)
        );
        CourseResource resource = fixture.controller.uploadAndCreateResource(
                namedFile,
                10L,
                null,
                2L,
                "Lesson",
                "VIDEO",
                null,
                false
        ).getData();
        assertThat(resource.getClassId()).isEqualTo(10L);
        assertThat(resource.getUploaderId()).isEqualTo(2L);
        assertThat(resource.getResourceTitle()).isEqualTo("Lesson");
        assertThat(resource.getResourceType()).isEqualTo("VIDEO");
        assertThat(resource.getFileName()).isEqualTo("lesson.mp4");
        assertThat(resource.getMimeType()).isEqualTo("video/mp4");
        assertThat(resource.getPreviewStatus()).isEqualTo("READY");
        assertThat(resource.getDownloadEnabled()).isFalse();
        assertThat(resource.getSortOrder()).isZero();
    }

    @Test
    void missingResourcesAndFileIoFailuresBecomeBusinessExceptions() throws Exception {
        Fixture fixture = fixture();
        when(fixture.resourceRepository.findById(404L)).thenReturn(Optional.empty());

        UpdateResourceRequest emptyUpdate = new UpdateResourceRequest(
                null, null, null, null, null, null, null, null, null, null
        );
        assertThatThrownBy(() -> fixture.controller.updateResource(404L, emptyUpdate))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> fixture.controller.deleteResource(404L))
                .isInstanceOf(BusinessException.class);

        Path fileInsteadOfDirectory = Files.createTempFile("smart-course-upload-root", ".tmp");
        ReflectionTestUtils.setField(fixture.controller, "uploadDir", fileInsteadOfDirectory.toString());
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "broken.txt",
                "text/plain",
                "content".getBytes(StandardCharsets.UTF_8)
        );

        PrintStream originalErr = System.err;
        try {
            System.setErr(new PrintStream(new ByteArrayOutputStream()));
            assertThatThrownBy(() -> fixture.controller.uploadFile(file))
                    .isInstanceOf(BusinessException.class);
        } finally {
            System.setErr(originalErr);
        }
    }

    private Fixture fixture() {
        CourseResourceRepository resourceRepository = mock(CourseResourceRepository.class);
        VideoLearningLogRepository logRepository = mock(VideoLearningLogRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ResourceController controller = new ResourceController(
                resourceRepository,
                logRepository,
                teachingClassRepository,
                userRepository
        );
        return new Fixture(resourceRepository, controller);
    }

    private record Fixture(
            CourseResourceRepository resourceRepository,
            ResourceController controller
    ) {
    }
}
