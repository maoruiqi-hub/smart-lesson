package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.dto.ApiRequests.UpdateProfileRequest;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TeacherProfileRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.service.VerificationCodeService;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthControllerTest {

    @Test
    void updateProfileCanChangeRealName() {
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
        TeacherProfileRepository teacherProfileRepository = mock(TeacherProfileRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        VerificationCodeService verificationCodeService = mock(VerificationCodeService.class);
        AuthController controller = new AuthController(
                userRepository,
                studentProfileRepository,
                teacherProfileRepository,
                mock(com.smartcourse.backend.service.FoundationDataService.class),
                passwordEncoder,
                verificationCodeService,
                new com.smartcourse.backend.service.SessionTokens()
        );

        User user = new User();
        user.setUsername("20246047");
        user.setRealName("20246047");
        user.setUserType("STUDENT");
        user.setEmail("student@example.com");
        user.setAvatarUrl("");
        user.setStatus("ENABLED");

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(studentProfileRepository.findByUserIdAndDeletedFalse(1L)).thenReturn(Optional.empty());

        ApiResponse<Map<String, Object>> response = controller.updateProfile(
                "Bearer user-1",
                new UpdateProfileRequest("张三", null, null, null, null, null, null)
        );

        assertThat(user.getRealName()).isEqualTo("张三");
        assertThat(response.getData()).containsEntry("realName", "张三");
    }
}
