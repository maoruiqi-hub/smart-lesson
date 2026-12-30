package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.dto.ApiRequests.AddClassStudentRequest;
import com.smartcourse.backend.dto.ApiRequests.AiReviewRequest;
import com.smartcourse.backend.dto.ApiRequests.ChangePasswordRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateClassRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateTeacherStudentRequest;
import com.smartcourse.backend.dto.ApiRequests.JoinClassRequest;
import com.smartcourse.backend.dto.ApiRequests.KnowledgeExtractRequest;
import com.smartcourse.backend.dto.ApiRequests.LoginRequest;
import com.smartcourse.backend.dto.ApiRequests.RecommendationRequest;
import com.smartcourse.backend.dto.ApiRequests.RegisterRequest;
import com.smartcourse.backend.dto.ApiRequests.ResetPasswordRequest;
import com.smartcourse.backend.dto.ApiRequests.SendVerificationCodeRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateClassRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateProfileRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateResourceRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateTeacherStudentRequest;
import com.smartcourse.backend.entity.AiResult;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.CourseVideo;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.QaMessage;
import com.smartcourse.backend.entity.QaQuestion;
import com.smartcourse.backend.entity.StudentProfile;
import com.smartcourse.backend.entity.TaskSubmission;
import com.smartcourse.backend.entity.TeacherProfile;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.entity.VideoLearningLog;
import com.smartcourse.backend.kingbase.controller.KbUserController;
import com.smartcourse.backend.kingbase.entity.KbTeacherProfile;
import com.smartcourse.backend.kingbase.entity.KbUser;
import com.smartcourse.backend.kingbase.repository.KbStudentProfileRepository;
import com.smartcourse.backend.kingbase.repository.KbTeacherProfileRepository;
import com.smartcourse.backend.kingbase.repository.KbUserRepository;
import com.smartcourse.backend.repository.AiResultRepository;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.CourseVideoRepository;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.GradeItemRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.QaMessageRepository;
import com.smartcourse.backend.repository.QaQuestionRepository;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TaskSubmissionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.TeacherProfileRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.repository.VideoLearningLogRepository;
import com.smartcourse.backend.service.AiChatService;
import com.smartcourse.backend.service.AiCourseCatalogService;
import com.smartcourse.backend.service.AiKnowledgeGraphService;
import com.smartcourse.backend.service.VerificationCodeService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class ControllerBranchCoverageTest {

    @Test
    void aiControllersCoverChatValidationAndResultEndpoints() throws InterruptedException {
        AiChatService chatService = mock(AiChatService.class);
        AiChatController chatController = new AiChatController(chatService);
        when(chatService.chat("hi", "ctx")).thenReturn("reply");

        assertThat(chatController.chat(Map.of("message", " hi ", "context", "ctx")).getData())
                .containsEntry("reply", "reply");
        verify(chatService).chat("hi", "ctx");
        assertThatThrownBy(() -> chatController.chat(Map.of("message", " ")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> chatController.chatStream(Map.of("message", " ")))
                .isInstanceOf(BusinessException.class);

        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            java.util.function.Consumer<String> onChunk = invocation.getArgument(2);
            onChunk.accept("chunk");
            return null;
        }).when(chatService).chatStream(eq("hi"), eq("ctx"), any());
        chatController.chatStream(Map.of("message", " hi ", "context", "ctx"));
        verify(chatService, timeout(1000)).chatStream(eq("hi"), eq("ctx"), any());
        doThrow(new IllegalStateException("downstream unavailable"))
                .when(chatService).chatStream(eq("fail"), eq("ctx"), any());
        chatController.chatStream(Map.of("message", " fail ", "context", "ctx"));
        verify(chatService, timeout(1000)).chatStream(eq("fail"), eq("ctx"), any());

        AiResultRepository aiResultRepository = mock(AiResultRepository.class);
        AiKnowledgeGraphService graphService = mock(AiKnowledgeGraphService.class);
        AiCourseCatalogService catalogService = mock(AiCourseCatalogService.class);
        AiController aiController = new AiController(aiResultRepository, graphService, catalogService);
        ControllerSecurityFixtures.teacher(aiController, 7L, 100L);
        org.springframework.test.util.ReflectionTestUtils.setField(aiController, "scope",
                mock(com.smartcourse.backend.service.TeachingScope.class));
        AiKnowledgeGraphDraft draft = new AiKnowledgeGraphDraft(
                List.of(new AiKnowledgeGraphDraft.Node("Root", "N1", "", "EASY", 0, null)),
                List.of()
        );
        when(graphService.generateDraft(100L)).thenReturn(draft);

        assertThatThrownBy(()->aiController.extractKnowledge(new KnowledgeExtractRequest(9L)))
                .isInstanceOfSatisfying(BusinessException.class,e->assertThat(e.getCode()).isEqualTo(501));
        assertThat(aiController.generateKnowledgeGraphDraft(new AiController.KnowledgeGraphDraftRequest(100L)).getData())
                .isSameAs(draft);

        AiResult saved = new AiResult();
        saved.setId(1L);
        saved.setClassId(100L);
        saved.setStatus("SUCCEEDED");
        when(aiResultRepository.findById(1L)).thenReturn(Optional.of(saved));
        assertThat(aiController.getResult(1L).getData()).isSameAs(saved);
        assertThatThrownBy(() -> aiController.getResult(404L)).isInstanceOf(BusinessException.class);

        assertThatThrownBy(()->aiController.createRecommendations(new RecommendationRequest(100L, 5L)))
                .isInstanceOfSatisfying(BusinessException.class,e->assertThat(e.getCode()).isEqualTo(501));
        assertThatThrownBy(()->aiController.review(new AiReviewRequest("SUBMISSION", 20L)))
                .isInstanceOfSatisfying(BusinessException.class,e->assertThat(e.getCode()).isEqualTo(501));
        org.mockito.Mockito.verify(aiResultRepository,org.mockito.Mockito.never()).save(any());
    }

    private static final class FailingEmitter extends SseEmitter {
        private final CountDownLatch latch = new CountDownLatch(1);
        private final AtomicReference<Throwable> error = new AtomicReference<>();

        @Override
        public void send(SseEmitter.SseEventBuilder builder) throws java.io.IOException {
            throw new java.io.IOException("send failed");
        }

        @Override
        public void completeWithError(Throwable ex) {
            error.set(ex);
            latch.countDown();
        }

        boolean awaitError() throws InterruptedException {
            return latch.await(1, TimeUnit.SECONDS);
        }

        Throwable error() {
            return error.get();
        }
    }

    @Test
    void authControllerCoversTeacherProfilesAndErrorBranches() {
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
        TeacherProfileRepository teacherProfileRepository = mock(TeacherProfileRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        VerificationCodeService verification = mock(VerificationCodeService.class);
        AuthController controller = new AuthController(
                userRepository, studentProfileRepository, teacherProfileRepository,
                mock(com.smartcourse.backend.service.FoundationDataService.class), passwordEncoder, verification,
                new com.smartcourse.backend.service.SessionTokens()
        );

        User teacher = user(7L, "t007", "Teacher Wang", "TEACHER");
        teacher.setPasswordHash("hash");
        TeacherProfile teacherProfile = teacherProfile(7L, "t007", "Lecturer");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(7L);
            }
            return saved;
        });
        when(teacherProfileRepository.save(any(TeacherProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(passwordEncoder.encode("pw")).thenReturn("hash");
        when(userRepository.findByUsernameAndDeletedFalse("t007")).thenReturn(Optional.empty());
        when(teacherProfileRepository.findByTeacherNoAndDeletedFalse("t007")).thenReturn(Optional.empty());
        when(teacherProfileRepository.findByUserIdAndDeletedFalse(7L)).thenReturn(Optional.of(teacherProfile));

        Map<String, Object> registered = controller.register(new RegisterRequest(
                "TEACHER", "NEU", null, "t007", "teacher@example.com", "482910", "pw", "pw", ""
        )).getData();
        assertThat(registered.get("token").toString()).matches("[a-zA-Z0-9_-]{43}");

        controller.sendVerificationCode(new SendVerificationCodeRequest("teacher@example.com", "UPDATE_EMAIL"));
        verify(verification).sendCode("teacher@example.com", "UPDATE_EMAIL");
        assertThatThrownBy(() -> controller.sendVerificationCode(null)).isInstanceOf(BusinessException.class);

        when(userRepository.findByUsernameAndDeletedFalse("dup")).thenReturn(Optional.of(teacher));
        assertThatThrownBy(() -> controller.register(new RegisterRequest(
                "TEACHER", "NEU", null, "dup", "dup@example.com", "482910", "pw", "pw", null
        ))).isInstanceOf(BusinessException.class);
        when(studentProfileRepository.findByStudentNoAndDeletedFalse("s999")).thenReturn(Optional.of(profile(9L, "s999", null, null)));
        assertThatThrownBy(() -> controller.register(new RegisterRequest(
                "STUDENT", "NEU", "s999", null, "s999@example.com", "482910", "pw", "pw", null
        ))).isInstanceOf(BusinessException.class);
        when(teacherProfileRepository.findByTeacherNoAndDeletedFalse("taken")).thenReturn(Optional.of(teacherProfile));
        assertThatThrownBy(() -> controller.register(new RegisterRequest(
                "TEACHER", "NEU", null, "taken", "taken@example.com", "482910", "pw", "pw", null
        ))).isInstanceOf(BusinessException.class);

        assertThatThrownBy(() -> controller.register(new RegisterRequest(
                "ADMIN", "NEU", null, null, "a@example.com", "482910", "pw", "pw", null
        ))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.register(new RegisterRequest(
                "TEACHER", "", null, "blank-school", "blank@example.com", "482910", "pw", "pw", null
        ))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.register(new RegisterRequest(
                "TEACHER", "NEU", null, "blank-password", "blank-pw@example.com", "482910", "", "pw", null
        ))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.register(new RegisterRequest(
                "TEACHER", "NEU", null, "mismatch", "mismatch@example.com", "482910", "pw", "other", null
        ))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.register(new RegisterRequest(
                "STUDENT", "NEU", null, null, "s@example.com", "482910", "pw", "pw", null
        ))).isInstanceOf(BusinessException.class);

        when(userRepository.findByUsernameAndDeletedFalse("t007")).thenReturn(Optional.of(teacher));
        teacher.setStatus("DISABLED");
        assertThatThrownBy(() -> controller.login(new LoginRequest("t007", "pw"))).isInstanceOf(BusinessException.class);
        teacher.setStatus("ENABLED");
        when(passwordEncoder.matches("bad", "hash")).thenReturn(false);
        assertThatThrownBy(() -> controller.login(new LoginRequest("t007", "bad"))).isInstanceOf(BusinessException.class);

        when(userRepository.findById(7L)).thenReturn(Optional.of(teacher));
        assertThatThrownBy(() -> controller.changePassword("Bearer user-7", new ChangePasswordRequest("", "new", "new")))
                .isInstanceOf(BusinessException.class);
        when(passwordEncoder.matches("old", "hash")).thenReturn(false);
        assertThatThrownBy(() -> controller.changePassword("Bearer user-7", new ChangePasswordRequest("old", "new", "new")))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getCode()).isEqualTo(400));
        when(passwordEncoder.matches("old", "hash")).thenReturn(true);
        assertThatThrownBy(() -> controller.changePassword("Bearer user-7", new ChangePasswordRequest("old", "old", "old")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.changePassword("Bearer user-7", new ChangePasswordRequest("old", "new", "mismatch")))
                .isInstanceOf(BusinessException.class);

        assertThatThrownBy(() -> controller.resetPassword(new ResetPasswordRequest("", "1", "pw", "pw")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.resetPassword(new ResetPasswordRequest("x@example.com", "1", "pw", "other")))
                .isInstanceOf(BusinessException.class);
        when(userRepository.findByEmailIgnoreCaseAndDeletedFalse("missing@example.com")).thenReturn(List.of());
        assertThatThrownBy(() -> controller.resetPassword(new ResetPasswordRequest("missing@example.com", "1", "pw", "pw")))
                .isInstanceOf(BusinessException.class);
        when(userRepository.findByEmailIgnoreCaseAndDeletedFalse("multi@example.com")).thenReturn(List.of(teacher, user(8L, "t008", "T2", "TEACHER")));
        assertThatThrownBy(() -> controller.resetPassword(new ResetPasswordRequest("multi@example.com", "1", "pw", "pw")))
                .isInstanceOf(BusinessException.class);
        teacher.setStatus("DISABLED");
        when(userRepository.findByEmailIgnoreCaseAndDeletedFalse("teacher@example.com")).thenReturn(List.of(teacher));
        assertThatThrownBy(() -> controller.resetPassword(new ResetPasswordRequest("teacher@example.com", "1", "pw", "pw")))
                .isInstanceOf(BusinessException.class);

        teacher.setStatus("ENABLED");
        assertThatThrownBy(() -> controller.updateProfile("Bearer user-7", new UpdateProfileRequest(
                null, "next@example.com", "", null, null, null, null
        ))).isInstanceOf(BusinessException.class);
        Map<String, Object> updated = controller.updateProfile("Bearer user-7", new UpdateProfileRequest(
                "Teacher Updated", "next@example.com", "654321", "/avatar.png", "NEU", "Computer", "Professor"
        )).getData();
        assertThat(updated).containsEntry("realName", "Teacher Updated").containsEntry("email", "next@example.com");
        verify(verification).verifyAndConsume("next@example.com", "UPDATE_EMAIL", "654321");

        User student = user(5L, "s005", "Alice", "STUDENT");
        student.setEmail("alice@example.com");
        StudentProfile studentProfile = profile(5L, "s005", "Software", "CS");
        when(userRepository.findById(5L)).thenReturn(Optional.of(student));
        when(studentProfileRepository.findByUserIdAndDeletedFalse(5L)).thenReturn(Optional.of(studentProfile));
        controller.updateProfile("Bearer user-5", new UpdateProfileRequest(
                "Alice", "alice@example.com", null, null, "NEU", "Data", "2026"
        ));
        assertThat(studentProfile.getDepartment()).isEqualTo("Data");
        assertThat(studentProfile.getGrade()).isEqualTo("2026");

        assertThatThrownBy(() -> controller.me("bad-token")).isInstanceOf(BusinessException.class);
    }

    @Test
    void classControllerCoversTeacherAndStudentClassLifecycle() {
        TeachingClassRepository classRepository = mock(TeachingClassRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository profileRepository = mock(StudentProfileRepository.class);
        var foundationData = mock(com.smartcourse.backend.service.FoundationDataService.class);
        var admin = new com.smartcourse.backend.entity.FoundationClass();
        when(foundationData.activeClasses()).thenReturn(List.of(admin));
        when(foundationData.classSummary(any())).thenReturn(Map.of("college","Software","major","CS"));
        ClassController controller = new ClassController(classRepository, classStudentRepository, userRepository, foundationData);

        TeachingClass courseClass = teachingClass(100L, 7L, "Class A", "COURSE");
        TeachingClass importedClass = teachingClass(200L, 8L, "Imported A", "IMPORTED");
        User student = user(5L, "s005", "Alice", "STUDENT");
        User teacher = user(7L, "t007", "Teacher Wang", "TEACHER");
        StudentProfile profile = profile(5L, "s005", "Software", "CS");
        ClassStudent relation = relation(100L, 5L);

        when(classRepository.save(any(TeachingClass.class))).thenAnswer(invocation -> {
            TeachingClass saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(100L);
            }
            return saved;
        });
        when(classStudentRepository.save(any(ClassStudent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(classStudentRepository.findByClassIdAndDeletedFalse(100L)).thenReturn(List.of(relation));
        when(classStudentRepository.findByClassIdAndDeletedFalse(200L)).thenReturn(List.of(relation));
        when(classRepository.findByTeacherIdAndDeletedFalse(7L)).thenReturn(List.of(courseClass, importedClass));
        when(classRepository.findAll()).thenReturn(List.of(courseClass, importedClass));
        when(classRepository.findById(100L)).thenReturn(Optional.of(courseClass));
        when(classRepository.findById(200L)).thenReturn(Optional.of(importedClass));
        when(userRepository.findByIdAndDeletedFalse(5L)).thenReturn(Optional.of(student));
        when(userRepository.findById(7L)).thenReturn(Optional.of(teacher));
        when(profileRepository.findByUserIdAndDeletedFalse(5L)).thenReturn(Optional.of(profile));

        Map<String, Object> created = controller.createClass("Bearer user-7", new CreateClassRequest(
                null, "Class A", "2026 Spring", "Python", "PY101", "Software",
                3, 48, "Exam", "Teacher Wang", "Basic", "Book", "Intro", "/cover.png",
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 7, 1)
        )).getData();
        assertThat(created).containsEntry("teacherId", 7L).containsEntry("status", "OPEN");
        assertThat(String.valueOf(created.get("inviteCode"))).hasSize(6);

        PageResult<Map<String, Object>> listed = controller.listClasses("Bearer user-7", 1, 10).getData();
        assertThat(listed.getRecords()).hasSize(1);
        assertThat(listed.getRecords().get(0).get("courseInfo").toString()).contains("Python");

        List<Map<String, Object>> imported = controller.listImportedClasses().getData();
        assertThat(imported).hasSize(1);
        assertThat(imported.get(0)).containsEntry("college", "Software").containsEntry("major", "CS");
        assertThat(controller.getClassDetail("Bearer user-7", 100L).getData()).containsEntry("className", "Class A");

        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(100L, 5L)).thenReturn(Optional.empty());
        ClassStudent added = controller.addStudent(100L, new AddClassStudentRequest(5L, null)).getData();
        assertThat(added.getStatus()).isEqualTo("ACTIVE");

        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(100L, 5L)).thenReturn(Optional.of(relation));
        assertThatThrownBy(() -> controller.addStudent(100L, new AddClassStudentRequest(5L, null)))
                .isInstanceOf(BusinessException.class);
        assertThat(controller.listStudents(100L, 1, 10).getData().getTotal()).isEqualTo(1L);

        Map<String, Object> updated = controller.updateClass("Bearer user-7", 100L, new UpdateClassRequest(
                "Class A+", "2026 Fall", "Java", "JAVA101", "CS", 4, 64,
                "Exam", "Teacher Li", "OOP", "Java Book", "Updated", "/java.png",
                List.of(Map.of("title", "Chapter 1")), LocalDate.of(2026, 9, 1), LocalDate.of(2027, 1, 1)
        )).getData();
        assertThat(updated).containsEntry("className", "Class A+");
        assertThat(String.valueOf(updated.get("courseInfoJson"))).contains("JAVA101", "Chapter 1");

        courseClass.setCourseInfoJson("{}");
        Map<String, Object> catalogOnly = controller.updateClass("Bearer user-7", 100L, new UpdateClassRequest(
                null, null, null, null, null, null, null,
                null, null, null, null, null, null,
                List.of(Map.of("title", "Only catalog")), null, null
        )).getData();
        assertThat(String.valueOf(catalogOnly.get("courseInfoJson"))).contains("Only catalog");

        courseClass.setCourseInfoJson(" ");
        assertThat(((Map<?, ?>) controller.getClassDetail("Bearer user-7", 100L).getData().get("courseInfo")).get("teacher"))
                .isEqualTo("教师 7");
        courseClass.setCourseInfoJson("{bad-json");
        assertThat(((Map<?, ?>) controller.getClassDetail("Bearer user-7", 100L).getData().get("courseInfo")).get("teacher"))
                .isEqualTo("教师 7");

        assertThat(controller.archiveClass("Bearer user-7", 100L).getData()).containsEntry("status", "ARCHIVED");
        controller.deleteClass("Bearer user-7", 100L);
        assertThat(courseClass.getDeleted()).isTrue();

        courseClass.setDeleted(false);
        courseClass.setStatus("OPEN");
        courseClass.setInviteCode("ABC123");
        when(classRepository.findByInviteCodeAndDeletedFalse("ABC123")).thenReturn(Optional.of(courseClass));
        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(100L, 5L)).thenReturn(Optional.empty());
        assertThat(controller.joinByInviteCode("Bearer user-5", new JoinClassRequest("ABC123")).getData()).isSameAs(courseClass);

        courseClass.setStatus("CLOSED");
        assertThatThrownBy(() -> controller.joinByInviteCode("Bearer user-5", new JoinClassRequest("ABC123")))
                .isInstanceOf(BusinessException.class);
        courseClass.setStatus("OPEN");
        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(100L, 5L)).thenReturn(Optional.of(relation));
        assertThatThrownBy(() -> controller.joinByInviteCode("Bearer user-5", new JoinClassRequest("ABC123")))
                .isInstanceOf(BusinessException.class);

        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(100L, 5L)).thenReturn(Optional.of(relation));
        controller.removeStudent(100L, 5L);
        assertThat(relation.getDeleted()).isTrue();

        when(classStudentRepository.findByStudentIdAndDeletedFalse(5L)).thenReturn(List.of(relation));
        relation.setDeleted(false);
        List<Map<String, Object>> studentClasses = controller.getStudentClasses("Bearer user-5").getData();
        assertThat(studentClasses).hasSize(1);
        assertThat(studentClasses.get(0)).containsEntry("teacherName", "Teacher Wang");

        courseClass.setTeacherId(99L);
        when(userRepository.findById(99L)).thenReturn(Optional.empty());
        assertThat(String.valueOf(controller.getStudentClasses("Bearer user-5").getData().get(0).get("teacherName")))
                .contains("99");
        courseClass.setTeacherId(7L);

        assertThatThrownBy(() -> controller.listClasses("bad-token", 1, 10))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.joinByInviteCode("Bearer user-5", new JoinClassRequest(" ")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void teacherStudentControllerCoversCreateSearchUpdateAndDelete() {
        TeachingClassRepository classRepository = mock(TeachingClassRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository profileRepository = mock(StudentProfileRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        var foundationData = mock(com.smartcourse.backend.service.FoundationDataService.class);
        var entry = new com.smartcourse.backend.entity.FoundationStudent();
        when(foundationData.activeStudents()).thenReturn(List.of(entry));
        when(foundationData.studentSummary(entry)).thenReturn(Map.of("name","Alice","studentNo","s005"));
        TeacherStudentController controller = new TeacherStudentController(
                classRepository, classStudentRepository, userRepository, profileRepository, passwordEncoder, foundationData
        );

        TeachingClass firstClass = teachingClass(100L, 7L, "Class A", "COURSE");
        TeachingClass secondClass = teachingClass(101L, 7L, "Class B", "COURSE");
        User student = user(5L, "s005", "Alice", "STUDENT");
        StudentProfile profile = profile(5L, "s005", "Software", "CS");
        ClassStudent firstRelation = relation(100L, 5L);
        ClassStudent secondRelation = relation(101L, 5L);

        when(classRepository.findByTeacherIdAndDeletedFalse(7L)).thenReturn(List.of(firstClass, secondClass));
        when(classRepository.findById(100L)).thenReturn(Optional.of(firstClass));
        when(classStudentRepository.findByClassIdAndDeletedFalse(100L)).thenReturn(List.of(firstRelation));
        when(classStudentRepository.findByClassIdAndDeletedFalse(101L)).thenReturn(List.of(secondRelation));
        when(userRepository.findByIdAndDeletedFalse(5L)).thenReturn(Optional.of(student));
        when(profileRepository.findByUserIdAndDeletedFalse(5L)).thenReturn(Optional.of(profile));
        when(classStudentRepository.save(any(ClassStudent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PageResult<Map<String, Object>> students = controller.listStudents("Bearer user-7", 1, 10, "Alice", null, "CS").getData();
        assertThat(students.getTotal()).isEqualTo(2L);
        assertThat(students.getRecords()).extracting(row -> row.get("className")).containsExactlyInAnyOrder("Class A", "Class B");
        assertThat(controller.listStudents("Bearer user-7", 1, 10, "", 100L, "").getData().getTotal()).isEqualTo(1L);
        assertThat(controller.listStudents("Bearer user-7", 1, 10, "missing", null, "").getData().getTotal()).isZero();

        when(userRepository.findByUserTypeAndDeletedFalse("STUDENT")).thenReturn(List.of(student));
        List<Map<String, Object>> search = controller.searchAllStudents("ali").getData();
        assertThat(search).hasSize(1);
        assertThat(search.get(0)).containsEntry("studentNo", "s005");

        when(profileRepository.findByStudentNoAndDeletedFalse("s006")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("pw")).thenReturn("hash");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(6L);
            return saved;
        });
        when(profileRepository.save(any(StudentProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(100L, 6L)).thenReturn(Optional.empty());

        Map<String, Object> created = controller.createStudent("Bearer user-7", new CreateTeacherStudentRequest(
                "Bob", "s006", "bob@example.com", "NEU", "Software", "SE", 100L, "pw"
        )).getData();
        assertThat(created).containsEntry("id", 6L).containsEntry("studentNo", "s006");

        assertThatThrownBy(() -> controller.createStudent("Bearer user-7", new CreateTeacherStudentRequest(
                " ", "s007", null, null, null, null, null, null
        ))).isInstanceOf(BusinessException.class);
        when(profileRepository.findByStudentNoAndDeletedFalse("s008")).thenReturn(Optional.of(profile));
        assertThatThrownBy(() -> controller.createStudent("Bearer user-7", new CreateTeacherStudentRequest(
                "Dup", "s008", null, null, null, null, null, null
        ))).isInstanceOf(BusinessException.class);

        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(100L, 5L)).thenReturn(Optional.of(firstRelation));
        assertThat(controller.getStudent("Bearer user-7", 5L).getData()).containsEntry("name", "Alice");
        Map<String, Object> updated = controller.updateStudent("Bearer user-7", 5L, new UpdateTeacherStudentRequest(
                "Alice Updated", "alice@example.com", "NEU", "Computer", "AI"
        )).getData();
        assertThat(updated).containsEntry("name", "Alice Updated").containsEntry("major", "AI");

        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(101L, 5L)).thenReturn(Optional.empty());
        controller.removeStudentFromTeacherClasses("Bearer user-7", 5L);
        assertThat(firstRelation.getDeleted()).isTrue();

        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(100L, 404L)).thenReturn(Optional.empty());
        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(101L, 404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> controller.getStudent("Bearer user-7", 404L))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.removeStudentFromTeacherClasses("Bearer user-7", 404L))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.listStudents("bad-token", 1, 10, "", null, ""))
                .isInstanceOf(BusinessException.class);

        assertThatThrownBy(() -> controller.createStudent("Bearer user-7", new CreateTeacherStudentRequest(
                " ", " ", null, null, null, null, null, null
        ))).isInstanceOf(BusinessException.class);
    }

    @Test
    void studentControllerCoversLearningDashboardReportRemindersAndContacts() {
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        TeachingClassRepository classRepository = mock(TeachingClassRepository.class);
        CourseResourceRepository resourceRepository = mock(CourseResourceRepository.class);
        CourseVideoRepository videoRepository = mock(CourseVideoRepository.class);
        LearningTaskRepository taskRepository = mock(LearningTaskRepository.class);
        TaskSubmissionRepository submissionRepository = mock(TaskSubmissionRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        GradeItemRepository gradeRepository = mock(GradeItemRepository.class);
        VideoLearningLogRepository logRepository = mock(VideoLearningLogRepository.class);
        QaQuestionRepository questionRepository = mock(QaQuestionRepository.class);
        QaMessageRepository messageRepository = mock(QaMessageRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository profileRepository = mock(StudentProfileRepository.class);
        StudentController controller = new StudentController(
                classStudentRepository, classRepository, resourceRepository, videoRepository, taskRepository,
                submissionRepository, examAttemptRepository, gradeRepository, logRepository, questionRepository, messageRepository,
                userRepository, profileRepository
        );

        TeachingClass courseClass = teachingClass(100L, 7L, "Class A", "COURSE");
        ClassStudent self = relation(100L, 5L);
        ClassStudent classmateRelation = relation(100L, 6L);
        CourseVideo firstVideo = video(10L, 100L, "Intro", 100, 1);
        CourseVideo secondVideo = video(11L, 100L, "Advanced", 200, 2);
        VideoLearningLog firstLog = videoLog(10L, 5L, 100, LocalDateTime.now().minusDays(1));
        VideoLearningLog secondLog = videoLog(11L, 5L, 50, LocalDateTime.now());
        CourseResource resource = resource(200L, 100L, 7L, "Guide", "PDF");
        resource.setCreatedAt(LocalDateTime.now());
        LearningTask gradedTask = task(300L, 100L, "Quiz", LocalDateTime.now().plusDays(5));
        LearningTask dueTask = task(301L, 100L, "Homework", LocalDateTime.now().plusDays(1));
        TaskSubmission submission = submission(300L, 5L, "GRADED", new BigDecimal("90"));
        GradeItem grade = grade(100L, 5L, new BigDecimal("90"), new BigDecimal("100"));
        gradedTask.setStatus("GRADED");
        grade.setTaskId(gradedTask.getId());
        var book=mock(com.smartcourse.backend.service.GradebookService.class);
        when(book.studentSummary(100L,5L)).thenReturn(new com.smartcourse.backend.service.GradebookService.Summary(
                grade.getScore(),null,BigDecimal.TEN,1));
        org.springframework.test.util.ReflectionTestUtils.setField(controller,"gradebook",book);
        QaQuestion question = new QaQuestion();
        question.setId(400L);
        question.setStudentId(5L);
        question.setClassId(100L);
        QaMessage teacherReply = new QaMessage();
        teacherReply.setContent("answer from teacher");
        teacherReply.setCreatedAt(LocalDateTime.now());
        User teacher = user(7L, "t007", "Teacher Wang", "TEACHER");
        User classmate = user(6L, "s006", "Bob", "STUDENT");

        when(classStudentRepository.findByStudentIdAndDeletedFalse(5L)).thenReturn(List.of(self));
        when(classStudentRepository.findByClassIdAndDeletedFalse(100L)).thenReturn(List.of(self, classmateRelation));
        when(classRepository.findById(100L)).thenReturn(Optional.of(courseClass));
        when(videoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(100L)).thenReturn(List.of(firstVideo, secondVideo));
        when(logRepository.findByStudentId(5L)).thenReturn(List.of(firstLog, secondLog));
        when(logRepository.findByVideoIdAndStudentId(10L, 5L)).thenReturn(List.of(firstLog));
        when(logRepository.findByVideoIdAndStudentId(11L, 5L)).thenReturn(List.of(secondLog));
        when(resourceRepository.findByClassIdAndDeletedFalse(100L)).thenReturn(List.of(resource));
        when(resourceRepository.findById(200L)).thenReturn(Optional.of(resource));
        when(taskRepository.findByClassIdAndDeletedFalse(100L)).thenReturn(List.of(gradedTask, dueTask));
        when(taskRepository.findByClassIdInAndDeletedFalse(List.of(100L))).thenReturn(List.of(gradedTask, dueTask));
        when(submissionRepository.findByTaskIdAndStudentId(300L, 5L)).thenReturn(Optional.of(submission));
        when(submissionRepository.findByTaskIdAndStudentId(301L, 5L)).thenReturn(Optional.empty());
        when(submissionRepository.findByStudentIdAndDeletedFalse(5L)).thenReturn(List.of(submission));
        when(gradeRepository.findByStudentId(5L)).thenReturn(List.of(grade));
        when(questionRepository.findByStudentIdAndDeletedFalse(5L)).thenReturn(List.of(question));
        when(messageRepository.findByQuestionIdInAndSenderTypeAndDeletedFalse(List.of(400L), "TEACHER")).thenReturn(List.of(teacherReply));
        when(userRepository.findByIdAndDeletedFalse(7L)).thenReturn(Optional.of(teacher));
        when(userRepository.findByIdAndDeletedFalse(6L)).thenReturn(Optional.of(classmate));

        Map<String, Object> continueLearning = controller.getContinueLearning("Bearer user-5").getData();
        assertThat(continueLearning).containsEntry("videoId", 11L).containsEntry("progress", 50);

        ClassStudent fallbackSelf = relation(100L, 8L);
        when(classStudentRepository.findByStudentIdAndDeletedFalse(8L)).thenReturn(List.of(fallbackSelf));
        when(logRepository.findByStudentId(8L)).thenReturn(List.of(videoLog(999L, 8L, 10, LocalDateTime.now())));
        when(logRepository.findByVideoIdAndStudentId(10L, 8L)).thenReturn(List.of());
        when(logRepository.findByVideoIdAndStudentId(11L, 8L)).thenReturn(List.of());
        assertThat(controller.getContinueLearning("Bearer user-8").getData()).containsEntry("videoId", 10L);

        TeachingClass emptyVideoClass = teachingClass(101L, 7L, "No Video Class", "COURSE");
        ClassStudent emptyVideoSelf = relation(101L, 9L);
        when(classStudentRepository.findByStudentIdAndDeletedFalse(9L)).thenReturn(List.of(emptyVideoSelf));
        when(classRepository.findById(101L)).thenReturn(Optional.of(emptyVideoClass));
        when(videoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(101L)).thenReturn(List.of());
        when(logRepository.findByStudentId(9L)).thenReturn(List.of());
        assertThat(controller.getContinueLearning("Bearer user-9").getData()).isEmpty();

        ClassStudent completedFirstSelf = relation(100L, 10L);
        when(classStudentRepository.findByStudentIdAndDeletedFalse(10L)).thenReturn(List.of(completedFirstSelf));
        when(logRepository.findByStudentId(10L)).thenReturn(List.of(videoLog(10L, 10L, 100, LocalDateTime.now())));
        when(logRepository.findByVideoIdAndStudentId(10L, 10L)).thenReturn(List.of(videoLog(10L, 10L, 100, LocalDateTime.now())));
        when(logRepository.findByVideoIdAndStudentId(11L, 10L)).thenReturn(List.of());
        assertThat(controller.getContinueLearning("Bearer user-10").getData()).containsEntry("videoId", 11L);

        ClassStudent completedLastSelf = relation(100L, 13L);
        when(classStudentRepository.findByStudentIdAndDeletedFalse(13L)).thenReturn(List.of(completedLastSelf));
        when(logRepository.findByStudentId(13L)).thenReturn(List.of(videoLog(11L, 13L, 200, LocalDateTime.now())));
        when(logRepository.findByVideoIdAndStudentId(11L, 13L)).thenReturn(List.of(videoLog(11L, 13L, 200, LocalDateTime.now())));
        assertThat(controller.getContinueLearning("Bearer user-13").getData()).containsEntry("videoId", 11L);

        List<Map<String, Object>> courses = controller.getMyCourses("Bearer user-5").getData();
        assertThat(courses).hasSize(1);
        assertThat(courses.get(0)).containsEntry("completedTasks", 1L).containsEntry("videoCount", 2);

        Map<String, Object> outline = controller.getCourseOutline("Bearer user-5", 100L).getData();
        assertThat((List<?>) outline.get("videos")).hasSize(2);
        assertThat((List<?>) outline.get("tasks")).hasSize(2);
        assertThat(controller.getResourceDetail("Bearer user-5", 100L, 200L).getData())
                .containsEntry("title", "Guide");

        assertThat(controller.getWeeklyOverview("Bearer user-5").getData())
                .containsKeys("weeklyStudyHours", "studyDaysThisWeek");
        Map<String, Object> report = controller.getReport("Bearer user-5").getData();
        assertThat(report).containsEntry("totalTasks", 2).containsEntry("completedTasks", 1);
        assertThat(controller.getReminders("Bearer user-5").getData())
                .extracting(item -> item.get("type"))
                .contains("GRADE", "TASK_DUE", "RESOURCE", "QA_REPLY");
        assertThat(controller.getContacts("Bearer user-5").getData())
                .extracting(item -> item.get("name"))
                .contains("Teacher Wang", "Bob");

        when(classStudentRepository.findByStudentIdAndDeletedFalse(999L)).thenReturn(List.of());
        assertThat(controller.getContinueLearning("Bearer user-999").getData()).isEmpty();
        assertThat(controller.getReport("Bearer user-999").getData()).containsEntry("totalTasks", 0);

        LearningTask submittedTask = task(302L, 100L, "Submitted", LocalDateTime.now().plusDays(3));
        LearningTask overdueTask = task(303L, 100L, "Overdue", LocalDateTime.now().minusDays(1));
        when(taskRepository.findByClassIdAndDeletedFalse(100L)).thenReturn(List.of(gradedTask, dueTask, submittedTask, overdueTask));
        when(submissionRepository.findByTaskIdAndStudentId(302L, 5L))
                .thenReturn(Optional.of(submission(302L, 5L, "SUBMITTED", null)));
        when(submissionRepository.findByTaskIdAndStudentId(303L, 5L)).thenReturn(Optional.empty());
        when(submissionRepository.findByStudentIdAndDeletedFalse(5L)).thenReturn(
                List.of(submission,submission(302L, 5L, "SUBMITTED", null)));
        List<?> outlineTasks = (List<?>) controller.getCourseOutline("Bearer user-5", 100L).getData().get("tasks");
        assertThat(outlineTasks.toString()).contains("in-progress", "overdue");

        List<GradeItem> manyGrades = new ArrayList<>();
        List<LearningTask> publishedTasks = new ArrayList<>();
        for (int index = 0; index < 9; index++) {
            GradeItem item = grade(100L, 11L, new BigDecimal("90"), new BigDecimal("100"));
            item.setGradedAt(LocalDateTime.now().minusHours(index));
            var testTask = task(400L+index,100L,"作业 "+index,LocalDateTime.now().minusDays(2));
            testTask.setStatus("GRADED");
            item.setTaskId(testTask.getId());
            publishedTasks.add(testTask);
            manyGrades.add(item);
        }
        when(classStudentRepository.findByStudentIdAndDeletedFalse(11L)).thenReturn(List.of(relation(100L, 11L)));
        when(gradeRepository.findByStudentId(11L)).thenReturn(manyGrades);
        when(taskRepository.findByClassIdInAndDeletedFalse(List.of(100L))).thenReturn(publishedTasks);
        when(submissionRepository.findByStudentIdAndDeletedFalse(11L)).thenReturn(List.of());
        when(resourceRepository.findByClassIdAndDeletedFalse(100L)).thenReturn(List.of());
        when(questionRepository.findByStudentIdAndDeletedFalse(11L)).thenReturn(List.of());
        assertThat(controller.getReminders("Bearer user-11").getData()).hasSize(8);

        TeachingClass blankInfoClass = teachingClass(104L, 7L, "Blank Info", "COURSE");
        blankInfoClass.setCourseInfoJson(" ");
        TeachingClass invalidInfoClass = teachingClass(105L, 7L, "Invalid Info", "COURSE");
        invalidInfoClass.setCourseInfoJson("{bad-json");
        when(classStudentRepository.findByStudentIdAndDeletedFalse(12L)).thenReturn(List.of(relation(104L, 12L), relation(105L, 12L)));
        when(classRepository.findById(104L)).thenReturn(Optional.of(blankInfoClass));
        when(classRepository.findById(105L)).thenReturn(Optional.of(invalidInfoClass));
        assertThat(controller.getMyCourses("Bearer user-12").getData()).hasSize(2);

        assertThatThrownBy(() -> controller.getCourseOutline("bad", 100L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void resourceControllerCoversListUpdateDeleteAndUploadValidation() {
        CourseResourceRepository resourceRepository = mock(CourseResourceRepository.class);
        VideoLearningLogRepository logRepository = mock(VideoLearningLogRepository.class);
        TeachingClassRepository classRepository = mock(TeachingClassRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ResourceController controller = new ResourceController(resourceRepository, logRepository, classRepository, userRepository);

        CourseResource active = resource(200L, 100L, 7L, "Guide", "PDF");
        CourseResource deleted = resource(201L, 100L, 7L, "Old Guide", "PDF");
        deleted.setDeleted(true);
        TeachingClass courseClass = teachingClass(100L, 7L, "Class A", "COURSE");
        User teacher = user(7L, "t007", "Teacher Wang", "TEACHER");

        when(resourceRepository.findAll()).thenReturn(List.of(active, deleted));
        when(resourceRepository.findById(200L)).thenReturn(Optional.of(active));
        when(resourceRepository.findById(404L)).thenReturn(Optional.empty());
        when(resourceRepository.save(any(CourseResource.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(classRepository.findAllById(List.of(100L))).thenReturn(List.of(courseClass));
        when(userRepository.findAllById(List.of(7L))).thenReturn(List.of(teacher));

        PageResult<CourseResource> page = controller.listResources(100L, "PDF", "Guide", 1, 10).getData();
        assertThat(page.getRecords()).containsExactly(active);
        assertThat(active.getClassName()).isEqualTo("Class A");
        assertThat(active.getUploaderName()).isEqualTo("Teacher Wang");
        assertThat(controller.getResource(200L).getData()).isSameAs(active);
        assertThatThrownBy(() -> controller.getResource(404L)).isInstanceOf(BusinessException.class);

        CourseResource updated = controller.updateResource(200L, new UpdateResourceRequest(
                "Guide Updated", "VIDEO", 3L, "/u.mp4", "u.mp4", 99L, "video/mp4", 60,
                List.of(1L, 2L), false
        )).getData();
        assertThat(updated.getResourceTitle()).isEqualTo("Guide Updated");
        assertThat(updated.getDownloadEnabled()).isFalse();
        assertThat(updated.getKnowledgeNodeIdsJson()).contains("1", "2");

        controller.deleteResource(200L);
        assertThat(active.getDeleted()).isTrue();
        assertThatThrownBy(() -> controller.uploadFile(new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0])))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void requestMapsCoverPrimitiveAndJsonConversions() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("string", "value");
        body.put("long", "7");
        body.put("int", 3);
        body.put("decimal", "1.25");
        body.put("bool", "true");
        body.put("date", "2026-07-02");
        body.put("dateTime", "2026-07-02T12:30:00");
        body.put("json", Map.of("a", 1));
        body.put("blank", " ");

        assertThat(RequestMaps.string(body, "string")).isEqualTo("value");
        assertThat(RequestMaps.longValue(body, "long")).isEqualTo(7L);
        assertThat(RequestMaps.longValue(body, "blank")).isNull();
        assertThat(RequestMaps.intValue(body, "int")).isEqualTo(3);
        assertThat(RequestMaps.intValue(body, "blank")).isNull();
        assertThat(RequestMaps.decimal(body, "decimal")).isEqualByComparingTo("1.25");
        assertThat(RequestMaps.bool(body, "bool")).isTrue();
        assertThat(RequestMaps.bool(body, "missing")).isNull();
        assertThat(RequestMaps.date(body, "date")).isEqualTo(LocalDate.of(2026, 7, 2));
        assertThat(RequestMaps.dateTime(body, "dateTime")).isEqualTo(LocalDateTime.of(2026, 7, 2, 12, 30));
        assertThat(RequestMaps.json(body, "json")).contains("\"a\":1");
        assertThat(RequestMaps.json(null)).isNull();
        Map<String, Object> recursive = new LinkedHashMap<>();
        recursive.put("self", recursive);
        assertThatThrownBy(() -> RequestMaps.json(recursive)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void kingbaseUserControllerCoversTeacherProfileAndGuardBranches() {
        KbUserRepository userRepository = mock(KbUserRepository.class);
        KbStudentProfileRepository studentProfileRepository = mock(KbStudentProfileRepository.class);
        KbTeacherProfileRepository teacherProfileRepository = mock(KbTeacherProfileRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        KbUserController controller = new KbUserController(
                userRepository, studentProfileRepository, teacherProfileRepository, passwordEncoder
        );

        when(passwordEncoder.encode("pw")).thenReturn("hash");
        when(userRepository.save(any(KbUser.class))).thenAnswer(invocation -> {
            KbUser saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(77L);
            }
            return saved;
        });
        when(teacherProfileRepository.save(any(KbTeacherProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        KbUserController.RegisterRequest register = new KbUserController.RegisterRequest();
        register.username = "kbt";
        register.password = "pw";
        register.realName = "Kingbase Teacher";
        register.userType = "TEACHER";
        register.email = "kbt@example.com";
        register.school = "NEU";
        register.teacherNo = "kbt";
        register.department = "Software";
        register.title = "Professor";
        var kbCreated = controller.register(register).getData();
        assertThat(kbCreated.get("token").toString()).hasSize(43);
        assertThatThrownBy(() -> controller.me("Bearer kb-user-77")).isInstanceOf(BusinessException.class);

        assertThatThrownBy(() -> {
            KbUserController.RegisterRequest bad = new KbUserController.RegisterRequest();
            bad.password = "pw";
            bad.realName = "Bad";
            controller.register(bad);
        }).isInstanceOf(BusinessException.class);
        when(userRepository.findByUsernameAndDeletedFalse("kbt")).thenReturn(Optional.of(kbUser(77L, "kbt", "TEACHER")));
        assertThatThrownBy(() -> controller.register(register)).isInstanceOf(BusinessException.class);

        KbUser kbUser = kbUser(77L, "kbt", "TEACHER");
        kbUser.setPasswordHash("hash");
        kbUser.setStatus("DISABLED");
        when(userRepository.findByUsernameAndDeletedFalse("login")).thenReturn(Optional.of(kbUser));
        KbUserController.LoginRequest login = new KbUserController.LoginRequest();
        login.username = "login";
        login.password = "pw";
        assertThatThrownBy(() -> controller.login(login)).isInstanceOf(BusinessException.class);
        kbUser.setStatus("ENABLED");
        when(passwordEncoder.matches("pw", "hash")).thenReturn(false);
        assertThatThrownBy(() -> controller.login(login)).isInstanceOf(BusinessException.class);

        KbTeacherProfile profile = kbTeacherProfile(77L, "kbt");
        when(userRepository.findById(77L)).thenReturn(Optional.of(kbUser));
        when(teacherProfileRepository.findByUserIdAndDeletedFalse(77L)).thenReturn(Optional.of(profile));
        KbUserController.UpdateProfileRequest update = new KbUserController.UpdateProfileRequest();
        update.realName = "Updated";
        update.email = "updated@example.com";
        update.school = "NEU";
        update.department = "Computer";
        update.title = "Dean";
        assertThat(controller.updateProfile("Bearer "+kbCreated.get("token"), update).getData())
                .containsEntry("realName", "Updated").containsEntry("email", "updated@example.com");
        assertThat(profile.getDepartment()).isEqualTo("Computer");
        assertThat(profile.getTitle()).isEqualTo("Dean");

        assertThatThrownBy(() -> controller.me("Bearer user-77")).isInstanceOf(BusinessException.class);
    }

    @Test
    void verificationCodeServiceCoversMailAndValidationBranches() {
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        JavaMailSender sender = mock(JavaMailSender.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        VerificationCodeService service = new VerificationCodeService(provider, true, "noreply@example.com", "", 10, 0);

        service.sendCode(" Mail@Example.com ", "update_email");
        verify(sender).send(any(SimpleMailMessage.class));
        service.sendCode("reset@example.com", "RESET_PASSWORD");
        service.sendCode("register@example.com", "REGISTER");
        verify(sender, times(3)).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> service.sendCode(null, "REGISTER")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.sendCode("mail@example.com", " ")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.sendCode("mail@example.com", "BAD")).isInstanceOf(BusinessException.class);

        VerificationCodeService wrongCodeService = new VerificationCodeService(provider, false, "", "", 10, 0);
        wrongCodeService.sendCode("wrong@example.com", "REGISTER");
        assertThatThrownBy(() -> wrongCodeService.verifyAndConsume("wrong@example.com", "REGISTER", "000000"))
                .isInstanceOf(BusinessException.class);

        doThrow(new MailSendException("mail down")).when(sender).send(any(SimpleMailMessage.class));
        assertThatThrownBy(() -> service.sendCode("fail@example.com", "REGISTER"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.verifyAndConsume("mail@example.com", "REGISTER", "000000"))
                .isInstanceOf(BusinessException.class);
    }

    private TeachingClass teachingClass(Long id, Long teacherId, String name, String classType) {
        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(id);
        teachingClass.setTeacherId(teacherId);
        teachingClass.setClassName(name);
        teachingClass.setSemester("2026 Spring");
        teachingClass.setCourseInfoJson("{\"courseName\":\"Python\"}");
        teachingClass.setStatus("OPEN");
        teachingClass.setInviteCode("ABC123");
        teachingClass.setClassType(classType);
        teachingClass.setCreatedAt(LocalDateTime.now());
        return teachingClass;
    }

    private ClassStudent relation(Long classId, Long studentId) {
        ClassStudent relation = new ClassStudent();
        relation.setClassId(classId);
        relation.setStudentId(studentId);
        relation.setJoinedAt(LocalDateTime.now());
        relation.setStatus("ACTIVE");
        return relation;
    }

    private User user(Long id, String username, String name, String type) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setRealName(name);
        user.setUserType(type);
        user.setEmail(username + "@example.com");
        user.setStatus("ENABLED");
        user.setLastLoginAt(LocalDateTime.now());
        return user;
    }

    private StudentProfile profile(Long userId, String studentNo, String department, String major) {
        StudentProfile profile = new StudentProfile();
        profile.setUserId(userId);
        profile.setSchool("NEU");
        profile.setStudentNo(studentNo);
        profile.setDepartment(department);
        profile.setMajor(major);
        return profile;
    }

    private TeacherProfile teacherProfile(Long userId, String teacherNo, String title) {
        TeacherProfile profile = new TeacherProfile();
        profile.setUserId(userId);
        profile.setSchool("NEU");
        profile.setTeacherNo(teacherNo);
        profile.setDepartment("Software");
        profile.setTitle(title);
        return profile;
    }

    private KbUser kbUser(Long id, String username, String type) {
        KbUser user = new KbUser();
        user.setId(id);
        user.setUsername(username);
        user.setRealName("Kingbase User");
        user.setUserType(type);
        user.setEmail(username + "@example.com");
        user.setAvatarUrl("");
        user.setStatus("ENABLED");
        return user;
    }

    private KbTeacherProfile kbTeacherProfile(Long userId, String teacherNo) {
        KbTeacherProfile profile = new KbTeacherProfile();
        profile.setUserId(userId);
        profile.setSchool("NEU");
        profile.setTeacherNo(teacherNo);
        profile.setDepartment("Software");
        profile.setTitle("Professor");
        return profile;
    }

    private CourseVideo video(Long id, Long classId, String title, Integer duration, Integer sortOrder) {
        CourseVideo video = new CourseVideo();
        video.setId(id);
        video.setClassId(classId);
        video.setTitle(title);
        video.setDescription(title + " description");
        video.setChapterTitle("Chapter");
        video.setFileUrl("/v.mp4");
        video.setFileName(title + ".mp4");
        video.setFileSize(100L);
        video.setDurationSeconds(duration);
        video.setSortOrder(sortOrder);
        return video;
    }

    private VideoLearningLog videoLog(Long videoId, Long studentId, Integer watchedSeconds, LocalDateTime eventAt) {
        VideoLearningLog log = new VideoLearningLog();
        log.setVideoId(videoId);
        log.setStudentId(studentId);
        log.setWatchedSeconds(watchedSeconds);
        log.setEventAt(eventAt);
        return log;
    }

    private CourseResource resource(Long id, Long classId, Long uploaderId, String title, String type) {
        CourseResource resource = new CourseResource();
        resource.setId(id);
        resource.setClassId(classId);
        resource.setUploaderId(uploaderId);
        resource.setResourceTitle(title);
        resource.setResourceType(type);
        resource.setFileUrl("/files/" + id);
        resource.setFileName(title + ".pdf");
        resource.setFileSize(10L);
        resource.setMimeType("application/pdf");
        resource.setDownloadEnabled(true);
        resource.setSortOrder(1);
        return resource;
    }

    private LearningTask task(Long id, Long classId, String title, LocalDateTime deadline) {
        LearningTask task = new LearningTask();
        task.setId(id);
        task.setClassId(classId);
        task.setTaskTitle(title);
        task.setTaskType("HOMEWORK");
        task.setDeadlineAt(deadline);
        task.setTotalScore(new BigDecimal("100"));
        task.setStatus("PUBLISHED");
        return task;
    }

    private TaskSubmission submission(Long taskId, Long studentId, String status, BigDecimal score) {
        TaskSubmission submission = new TaskSubmission();
        submission.setTaskId(taskId);
        submission.setStudentId(studentId);
        submission.setStatus(status);
        submission.setScore(score);
        return submission;
    }

    private GradeItem grade(Long classId, Long studentId, BigDecimal score, BigDecimal totalScore) {
        GradeItem grade = new GradeItem();
        grade.setClassId(classId);
        grade.setStudentId(studentId);
        grade.setScore(score);
        grade.setTotalScore(totalScore);
        grade.setWeight(BigDecimal.ONE);
        grade.setGradedAt(LocalDateTime.now());
        return grade;
    }
}
