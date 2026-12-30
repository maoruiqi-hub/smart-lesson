package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.dto.ApiRequests.ChangePasswordRequest;
import com.smartcourse.backend.dto.ApiRequests.RegisterRequest;
import com.smartcourse.backend.dto.ApiRequests.ResetPasswordRequest;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.CourseVideo;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.Message;
import com.smartcourse.backend.entity.Notification;
import com.smartcourse.backend.entity.StudentProfile;
import com.smartcourse.backend.entity.TaskSubmission;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.kingbase.controller.KbTaskController;
import com.smartcourse.backend.kingbase.controller.KbUserController;
import com.smartcourse.backend.kingbase.entity.KbLearningTask;
import com.smartcourse.backend.kingbase.entity.KbStudentProfile;
import com.smartcourse.backend.kingbase.entity.KbTaskSubmission;
import com.smartcourse.backend.kingbase.entity.KbUser;
import com.smartcourse.backend.kingbase.repository.KbLearningTaskRepository;
import com.smartcourse.backend.kingbase.repository.KbStudentProfileRepository;
import com.smartcourse.backend.kingbase.repository.KbTaskSubmissionRepository;
import com.smartcourse.backend.kingbase.repository.KbTeacherProfileRepository;
import com.smartcourse.backend.kingbase.repository.KbUserRepository;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.CourseVideoRepository;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.GradeItemRepository;
import com.smartcourse.backend.repository.KnowledgeNodeRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.MessageRepository;
import com.smartcourse.backend.repository.NotificationRepository;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TaskSubmissionRepository;
import com.smartcourse.backend.repository.TeacherProfileRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.service.AiChatService;
import com.smartcourse.backend.service.AiKnowledgeGraphService;
import com.smartcourse.backend.service.AiLearningRecommendationService;
import com.smartcourse.backend.service.DifyGatewayService;
import com.smartcourse.backend.service.VerificationCodeService;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;

class PlatformServiceControllerTest {

    @Test
    void authControllerCoversRegisterLoginPasswordResetAndProfileLookup() {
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

        when(userRepository.findByUsernameAndDeletedFalse("s001")).thenReturn(Optional.empty());
        when(studentProfileRepository.findByStudentNoAndDeletedFalse("s001")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("pw")).thenReturn("hash-pw");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            if (user.getId() == null) {
                user.setId(1L);
            }
            return user;
        });
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Map<String, Object> registered = controller.register(new RegisterRequest(
                "STUDENT",
                "NEU",
                "s001",
                null,
                "student@example.com",
                "482910",
                "pw",
                "pw",
                "Alice"
        )).getData();

        assertThat(registered.get("token").toString()).matches("[a-zA-Z0-9_-]{43}");
        verify(verificationCodeService).verifyAndConsume("student@example.com", "REGISTER", "482910");

        User loginUser = new User();
        loginUser.setId(1L);
        loginUser.setUsername("s001");
        loginUser.setPasswordHash("hash-pw");
        loginUser.setRealName("Alice");
        loginUser.setUserType("STUDENT");
        loginUser.setEmail("student@example.com");
        loginUser.setStatus("ENABLED");

        StudentProfile profile = new StudentProfile();
        profile.setUserId(1L);
        profile.setSchool("NEU");
        profile.setStudentNo("s001");
        profile.setDepartment("Software");
        profile.setGrade("2024");
        profile.setMajor("CS");

        when(userRepository.findByUsernameAndDeletedFalse("s001")).thenReturn(Optional.of(loginUser));
        when(passwordEncoder.matches("pw", "hash-pw")).thenReturn(true);
        when(studentProfileRepository.findByUserIdAndDeletedFalse(1L)).thenReturn(Optional.of(profile));

        Map<String, Object> loggedIn = controller.login(new com.smartcourse.backend.dto.ApiRequests.LoginRequest("s001", "pw")).getData();
        assertThat(loggedIn.get("token").toString()).matches("[a-zA-Z0-9_-]{43}");
        assertThat(loginUser.getLastLoginAt()).isNotNull();

        when(userRepository.findById(1L)).thenReturn(Optional.of(loginUser));
        Map<String, Object> me = controller.me("Bearer user-1").getData();
        assertThat(me).containsEntry("username", "s001");
        Map<?, ?> profileMap = (Map<?, ?>) me.get("profile");
        assertThat(profileMap.get("studentNo")).isEqualTo("s001");

        when(passwordEncoder.matches("old", "hash-pw")).thenReturn(true);
        when(passwordEncoder.encode("new")).thenReturn("hash-new");
        controller.changePassword("Bearer user-1", new ChangePasswordRequest("old", "new", "new"));
        assertThat(loginUser.getPasswordHash()).isEqualTo("hash-new");

        when(userRepository.findByEmailIgnoreCaseAndDeletedFalse("student@example.com")).thenReturn(List.of(loginUser));
        when(passwordEncoder.encode("reset")).thenReturn("hash-reset");
        controller.resetPassword(new ResetPasswordRequest("student@example.com", "654321", "reset", "reset"));
        assertThat(loginUser.getPasswordHash()).isEqualTo("hash-reset");
        verify(verificationCodeService).verifyAndConsume("student@example.com", "RESET_PASSWORD", "654321");

        assertThatThrownBy(() -> controller.login(new com.smartcourse.backend.dto.ApiRequests.LoginRequest("", "")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void messageAndNotificationControllersCoverSendListAndReadFlows() {
        MessageRepository messageRepository = mock(MessageRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        MessageController messageController = new MessageController(messageRepository, userRepository);

        when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> {
            Message message = invocation.getArgument(0);
            if (message.getId() == null) {
                message.setId(10L);
            }
            return message;
        });

        MessageController.SendMessageRequest sendRequest = new MessageController.SendMessageRequest();
        sendRequest.receiverId = 2L;
        sendRequest.content = " hello ";
        Map<String, Object> sent = messageController.sendMessage("Bearer user-1", sendRequest).getData();
        assertThat(sent).containsEntry("senderId", 1L).containsEntry("receiverId", 2L).containsEntry("content", "hello");

        Message outgoing = message(11L, 1L, 2L, "outgoing", true, LocalDateTime.of(2026, 7, 1, 9, 0));
        Message incoming = message(12L, 2L, 1L, "incoming", false, LocalDateTime.of(2026, 7, 1, 10, 0));
        Message incomingOnly = message(13L, 3L, 1L, "incoming only", false, LocalDateTime.of(2026, 7, 1, 11, 0));
        User other = new User();
        other.setId(2L);
        other.setRealName("Bob");
        other.setUserType("TEACHER");
        when(messageRepository.findBySenderIdAndDeletedFalseOrderByCreatedAtDesc(1L)).thenReturn(List.of(outgoing));
        when(messageRepository.findByReceiverIdAndDeletedFalseOrderByCreatedAtDesc(1L)).thenReturn(List.of(incoming, incomingOnly));
        when(userRepository.findByIdAndDeletedFalse(2L)).thenReturn(Optional.of(other));
        User third = new User();
        third.setId(3L);
        third.setRealName("Carol");
        third.setUserType("STUDENT");
        when(userRepository.findByIdAndDeletedFalse(3L)).thenReturn(Optional.of(third));

        List<Map<String, Object>> conversations = messageController.getConversations("Bearer user-1").getData();
        assertThat(conversations).hasSize(2);
        assertThat(conversations.get(0)).containsEntry("userId", 3L).containsEntry("unreadCount", 1L)
                .containsEntry("lastMessage", "incoming only");
        assertThat(conversations.get(1)).containsEntry("userId", 2L).containsEntry("unreadCount", 1L)
                .containsEntry("lastMessage", "incoming").containsEntry("lastTime", incoming.getCreatedAt());
        assertThatThrownBy(() -> messageController.getConversations("bad-token"))
                .isInstanceOf(BusinessException.class);

        when(messageRepository.findBySenderIdAndReceiverIdAndDeletedFalseOrderByCreatedAtAsc(1L, 2L)).thenReturn(List.of(outgoing));
        when(messageRepository.findBySenderIdAndReceiverIdAndDeletedFalseOrderByCreatedAtAsc(2L, 1L)).thenReturn(List.of(incoming));
        List<Map<String, Object>> thread = messageController.getConversation("Bearer user-1", 2L).getData();
        assertThat(thread).extracting(item -> item.get("id")).containsExactly(11L, 12L);

        when(messageRepository.findById(12L)).thenReturn(Optional.of(incoming));
        ControllerSecurityFixtures.teacher(messageController, 1L, 10L);
        messageController.markAsRead(12L);
        assertThat(incoming.getIsRead()).isTrue();

        incoming.setIsRead(false);
        messageController.markAllAsRead("Bearer user-1", 2L);
        assertThat(incoming.getIsRead()).isTrue();

        assertThatThrownBy(() -> {
            MessageController.SendMessageRequest bad = new MessageController.SendMessageRequest();
            bad.receiverId = 2L;
            bad.content = " ";
            messageController.sendMessage("Bearer user-1", bad);
        }).isInstanceOf(BusinessException.class);

        NotificationRepository notificationRepository = mock(NotificationRepository.class);
        NotificationController notificationController = new NotificationController(notificationRepository);
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> {
            Notification notification = invocation.getArgument(0);
            if (notification.getId() == null) {
                notification.setId(20L);
            }
            return notification;
        });

        NotificationController.CreateNotificationRequest createRequest = new NotificationController.CreateNotificationRequest();
        createRequest.userId = 1L;
        createRequest.title = " Task due ";
        createRequest.content = "Submit today";
        Map<String, Object> created = notificationController.createNotification(createRequest).getData();
        assertThat(created).containsEntry("id", 20L).containsEntry("title", "Task due").containsEntry("isRead", false);
        NotificationController.CreateNotificationRequest invalidCreateRequest = new NotificationController.CreateNotificationRequest();
        invalidCreateRequest.userId = 1L;
        invalidCreateRequest.title = " ";
        assertThatThrownBy(() -> notificationController.createNotification(invalidCreateRequest))
                .isInstanceOf(BusinessException.class);

        Notification notification = notification(20L, 1L, "Task due", false);
        when(notificationRepository.findByUserIdAndDeletedFalseOrderByCreatedAtDesc(1L)).thenReturn(List.of(notification));
        when(notificationRepository.countByUserIdAndIsReadFalseAndDeletedFalse(1L)).thenReturn(1L);
        assertThat(notificationController.getNotifications("Bearer user-1").getData()).hasSize(1);
        assertThat(notificationController.getUnreadCount("Bearer user-1").getData()).containsEntry("count", 1L);

        when(notificationRepository.findById(20L)).thenReturn(Optional.of(notification));
        ControllerSecurityFixtures.teacher(notificationController, 1L, 10L);
        notificationController.markAsRead(20L);
        assertThat(notification.getIsRead()).isTrue();

        notification.setIsRead(false);
        notificationController.markAllAsRead("Bearer user-1");
        assertThat(notification.getIsRead()).isTrue();
        assertThatThrownBy(() -> notificationController.getNotifications("bad-token"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void teacherDashboardAndGradeControllersAggregateStats() {
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        TaskSubmissionRepository taskSubmissionRepository = mock(TaskSubmissionRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        CourseResourceRepository courseResourceRepository = mock(CourseResourceRepository.class);
        TeacherDashboardController dashboardController = new TeacherDashboardController(
                teachingClassRepository,
                classStudentRepository,
                learningTaskRepository,
                taskSubmissionRepository,
                examAttemptRepository,
                courseResourceRepository
        );

        TeachingClass teachingClass = teachingClass(1L, "Class A", "{\"courseName\":\"Python\"}");
        TeachingClass invalidDashboardClass = teachingClass(2L, "Broken Dashboard", "{bad-json");
        ClassStudent firstStudent = relation(1L, 10L);
        ClassStudent secondStudent = relation(1L, 11L);
        LearningTask task = task(100L, 1L, "Homework", new BigDecimal("100"));
        task.setStatus("GRADED");
        task.setScoreComponent("Homework");
        TaskSubmission submission = submission(200L, 100L, 10L, new BigDecimal("75"));
        GradeItem firstGrade = new GradeItem();
        firstGrade.setTaskId(100L);
        firstGrade.setStudentId(10L);
        firstGrade.setScore(new BigDecimal("75"));
        GradeItem secondGrade = new GradeItem();
        secondGrade.setTaskId(100L);
        secondGrade.setStudentId(11L);
        secondGrade.setScore(new BigDecimal("75"));

        when(teachingClassRepository.findByTeacherIdAndDeletedFalse(7L)).thenReturn(List.of(teachingClass, invalidDashboardClass));
        when(classStudentRepository.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of(firstStudent, secondStudent));
        when(classStudentRepository.findByClassIdAndDeletedFalse(2L)).thenReturn(List.of());
        when(learningTaskRepository.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of(task));
        when(learningTaskRepository.findByClassIdAndDeletedFalse(2L)).thenReturn(List.of());
        when(taskSubmissionRepository.findByTaskIdAndDeletedFalse(100L)).thenReturn(List.of(submission));

        Map<String, Object> overview = dashboardController.getOverview("Bearer user-7").getData();
        assertThat((List<?>) overview.get("kpiCards")).hasSize(4);
        assertThat((List<?>) overview.get("recentTasks")).hasSize(1);
        assertThatThrownBy(() -> dashboardController.getOverview("bad-token"))
                .isInstanceOf(BusinessException.class);

        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository studentProfileRepository = mock(StudentProfileRepository.class);
        GradeItemRepository gradeItemRepository = mock(GradeItemRepository.class);
        KnowledgeNodeRepository knowledgeNodeRepository = mock(KnowledgeNodeRepository.class);
        AiLearningRecommendationService recommendationService = mock(AiLearningRecommendationService.class);
        TeacherGradeController gradeController = TeacherGradeControllerTest.adapter(teachingClassRepository,
                classStudentRepository,userRepository,learningTaskRepository,gradeItemRepository,recommendationService);
        for (var grade:List.of(firstGrade,secondGrade)) {
            grade.setClassId(1L);
            grade.setTotalScore(BigDecimal.valueOf(100));
        }
        when(gradeItemRepository.findByClassId(1L)).thenReturn(List.of(firstGrade, secondGrade));

        List<Map<String, Object>> classStats = gradeController.getClassStats("Bearer user-7").getData();
        assertThat(classStats).hasSize(1);
        assertThat(classStats.get(0)).containsEntry("studentCount", 2).containsEntry("taskCount", 1);
        assertThat(classStats.get(0)).containsEntry("averageScore", 75.0);

        User user = new User();
        user.setId(10L);
        user.setUsername("s010");
        user.setRealName("Alice");
        user.setUserType("STUDENT");
        StudentProfile profile = new StudentProfile();
        profile.setUserId(10L);
        profile.setStudentNo("s010");
        when(userRepository.findByIdAndDeletedFalse(10L)).thenReturn(Optional.of(user));
        when(userRepository.findByIdAndDeletedFalse(11L)).thenReturn(Optional.empty());
        when(studentProfileRepository.findByUserIdAndDeletedFalse(10L)).thenReturn(Optional.of(profile));
        when(taskSubmissionRepository.findByTaskIdAndStudentId(100L, 10L)).thenReturn(Optional.of(submission));

        when(classStudentRepository.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of(firstStudent));
        when(userRepository.findAllById(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(user));
        List<Map<String, Object>> studentStats = gradeController.getStudentStats("Bearer user-7", 1L).getData();
        assertThat(studentStats).hasSize(1);
        assertThat(studentStats.get(0)).containsEntry("studentNo", "s010").containsEntry("risk", "normal");

        List<Map<String, Object>> courseStats = gradeController.getCourseStats("Bearer user-7").getData();
        assertThat(courseStats).hasSize(2);
        assertThat(courseStats.get(0)).containsEntry("name", "Python").containsEntry("averageScore", 75.0);

        TeachingClass invalidGradeClass = teachingClass(3L, "Broken Grades", "{bad-json");
        when(teachingClassRepository.findByTeacherIdAndDeletedFalse(8L)).thenReturn(List.of(invalidGradeClass));
        when(classStudentRepository.findByClassIdAndDeletedFalse(3L)).thenReturn(List.of(relation(3L, 12L)));
        when(learningTaskRepository.findByClassIdAndDeletedFalse(3L)).thenReturn(List.of());
        assertThat(gradeController.getClassStats("Bearer user-8").getData()).hasSize(1);
        assertThat(gradeController.getCourseStats("Bearer user-8").getData().get(0))
                .containsEntry("name", "Broken Grades");
        assertThatThrownBy(() -> gradeController.getClassStats("bad-token"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void kingbaseControllersCoverUserAndTaskLifecycle() {
        KbUserRepository userRepository = mock(KbUserRepository.class);
        KbStudentProfileRepository studentProfileRepository = mock(KbStudentProfileRepository.class);
        KbTeacherProfileRepository teacherProfileRepository = mock(KbTeacherProfileRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        KbUserController userController = new KbUserController(
                userRepository,
                studentProfileRepository,
                teacherProfileRepository,
                passwordEncoder
        );

        when(userRepository.findByUsernameAndDeletedFalse("kb001")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("pw")).thenReturn("hash");
        when(userRepository.save(any(KbUser.class))).thenAnswer(invocation -> {
            KbUser user = invocation.getArgument(0);
            if (user.getId() == null) {
                user.setId(1L);
            }
            return user;
        });
        when(studentProfileRepository.save(any(KbStudentProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        KbUserController.RegisterRequest registerRequest = new KbUserController.RegisterRequest();
        registerRequest.username = "kb001";
        registerRequest.password = "pw";
        registerRequest.realName = "Kingbase User";
        registerRequest.userType = "STUDENT";
        registerRequest.school = "NEU";
        registerRequest.studentNo = "kb001";
        Map<String, Object> registered = userController.register(registerRequest).getData();
        assertThat(registered.get("token").toString()).hasSize(43);
        assertThatThrownBy(() -> {
            KbUserController.RegisterRequest bad = new KbUserController.RegisterRequest();
            bad.username = "kb-bad";
            bad.password = " ";
            bad.realName = "Bad";
            userController.register(bad);
        }).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> {
            KbUserController.RegisterRequest bad = new KbUserController.RegisterRequest();
            bad.username = "kb-bad";
            bad.password = "pw";
            bad.realName = " ";
            userController.register(bad);
        }).isInstanceOf(BusinessException.class);

        KbUser kbUser = new KbUser();
        kbUser.setId(1L);
        kbUser.setUsername("kb001");
        kbUser.setPasswordHash("hash");
        kbUser.setRealName("Kingbase User");
        kbUser.setUserType("STUDENT");
        kbUser.setStatus("ENABLED");
        KbStudentProfile kbProfile = new KbStudentProfile();
        kbProfile.setUserId(1L);
        kbProfile.setSchool("NEU");
        kbProfile.setStudentNo("kb001");
        when(userRepository.findByUsernameAndDeletedFalse("kb001")).thenReturn(Optional.of(kbUser));
        when(passwordEncoder.matches("pw", "hash")).thenReturn(true);
        when(studentProfileRepository.findByUserIdAndDeletedFalse(1L)).thenReturn(Optional.of(kbProfile));

        KbUserController.LoginRequest loginRequest = new KbUserController.LoginRequest();
        loginRequest.username = "kb001";
        loginRequest.password = "pw";
        assertThat(userController.login(loginRequest).getData()).containsKey("token").doesNotContainEntry("token",registered.get("token"));
        KbUserController.LoginRequest blankLogin = new KbUserController.LoginRequest();
        blankLogin.username = "";
        blankLogin.password = "";
        assertThatThrownBy(() -> userController.login(blankLogin)).isInstanceOf(BusinessException.class);

        when(userRepository.findById(1L)).thenReturn(Optional.of(kbUser));
        assertThat(userController.me("Bearer "+registered.get("token")).getData()).containsEntry("username", "kb001");

        KbUserController.UpdateProfileRequest updateRequest = new KbUserController.UpdateProfileRequest();
        updateRequest.realName = "Updated User";
        updateRequest.email = "kb@example.com";
        updateRequest.major = "CS";
        Map<String, Object> updated = userController.updateProfile("Bearer "+registered.get("token"), updateRequest).getData();
        assertThat(updated).containsEntry("realName", "Updated User").containsEntry("email", "kb@example.com");

        KbLearningTaskRepository taskRepository = mock(KbLearningTaskRepository.class);
        KbTaskSubmissionRepository submissionRepository = mock(KbTaskSubmissionRepository.class);
        var kbAccess = mock(com.smartcourse.backend.service.ClassAccess.class);
        var kbGroup = new com.smartcourse.backend.entity.TeachingClass();
        kbGroup.setTeacherId(2L);
        when(kbAccess.manage(1L)).thenReturn(kbGroup);
        when(kbAccess.read(1L)).thenReturn(kbGroup);
        when(kbAccess.isTeacher()).thenReturn(true);
        when(kbAccess.teacherId()).thenReturn(2L);
        when(kbAccess.classIds()).thenReturn(java.util.Set.of(1L));
        when(kbAccess.self(5L)).thenReturn(5L);
        KbTaskController taskController = new KbTaskController(taskRepository, submissionRepository, kbAccess);

        when(taskRepository.save(any(KbLearningTask.class))).thenAnswer(invocation -> {
            KbLearningTask task = invocation.getArgument(0);
            if (task.getId() == null) {
                task.setId(10L);
            }
            return task;
        });
        when(submissionRepository.save(any(KbTaskSubmission.class))).thenAnswer(invocation -> {
            KbTaskSubmission submission = invocation.getArgument(0);
            if (submission.getId() == null) {
                submission.setId(20L);
            }
            return submission;
        });

        KbLearningTask task = taskController.createTask(new com.smartcourse.backend.dto.ApiRequests.CreateTaskRequest(
                1L, null, 2L, "KB Task", "HOMEWORK", "desc", List.of(), List.of(), null,
                LocalDateTime.now(), LocalDateTime.now().plusDays(1), "TEXT",
                new BigDecimal("100"), "Homework", true, "PUBLISHED"
        )).getData();
        assertThat(task.getId()).isEqualTo(10L);

        KbLearningTask hidden = new KbLearningTask();
        hidden.setId(11L);
        hidden.setClassId(1L);
        hidden.setTaskType("HOMEWORK");
        hidden.setStatus("PUBLISHED");
        hidden.setDeleted(true);
        when(taskRepository.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of(task));
        assertThat(taskController.listTasks(1L, null, null).getData()).containsExactly(task);
        when(taskRepository.findAll()).thenReturn(List.of(task, hidden));
        assertThat(taskController.listTasks(null, "HOMEWORK", "PUBLISHED").getData()).containsExactly(task);

        when(taskRepository.findById(10L)).thenReturn(Optional.of(task));
        assertThat(taskController.getTask(10L).getData()).isSameAs(task);
        taskController.updateTask(10L, new com.smartcourse.backend.dto.ApiRequests.UpdateTaskRequest(
                null, "KB Task updated", "EXAM", "updated", List.of(), List.of(), null,
                LocalDateTime.now(), LocalDateTime.now().plusDays(2),
                "FILE", new BigDecimal("80"), "Exam", false, "CLOSED"
        ));
        assertThat(task.getTaskTitle()).isEqualTo("KB Task updated");

        assertThatThrownBy(() -> taskController.submitTask(10L, new com.smartcourse.backend.dto.ApiRequests.SubmitTaskRequest(
                5L, "answer", null, null))).isInstanceOf(com.smartcourse.backend.common.BusinessException.class);
        task.setStatus("PUBLISHED");
        task.setStartAt(LocalDateTime.now().minusSeconds(1));
        KbTaskSubmission submitted = taskController.submitTask(10L, new com.smartcourse.backend.dto.ApiRequests.SubmitTaskRequest(
                5L, "answer", "/uploads/users/5/2026/12/0123456789abcdef0123456789abcdef.txt", "a.txt"
        )).getData();
        assertThat(submitted.getStatus()).isEqualTo("SUBMITTED");

        when(submissionRepository.findByTaskIdAndDeletedFalse(10L)).thenReturn(List.of(submitted));
        assertThat(taskController.listSubmissions(10L).getData()).containsExactly(submitted);

        when(submissionRepository.findById(20L)).thenReturn(Optional.of(submitted));
        assertThatThrownBy(() -> taskController.gradeSubmission(20L,
                new com.smartcourse.backend.dto.ApiRequests.GradeSubmissionRequest(new BigDecimal("88"), "good", 2L)))
                .isInstanceOf(com.smartcourse.backend.common.BusinessException.class);
        taskController.gradeSubmission(20L, new com.smartcourse.backend.dto.ApiRequests.GradeSubmissionRequest(
                new BigDecimal("78"), "good", 2L
        ));
        assertThat(submitted.getStatus()).isEqualTo("GRADED");

        taskController.deleteTask(10L);
        assertThat(task.getDeleted()).isTrue();
    }

    @Test
    void servicesCoverVerificationCodeAiGuardrailsAndKnowledgeGraphDraftParsing() throws Exception {
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        VerificationCodeService verification = new VerificationCodeService(provider, false, "", "", 10, 0);
        verification.sendCode("USER@Example.com", "register");
        String code = storedCode(verification);
        verification.verifyAndConsume("user@example.com", "REGISTER", code);
        assertThatThrownBy(() -> verification.verifyAndConsume("user@example.com", "REGISTER", code))
                .isInstanceOf(BusinessException.class);

        VerificationCodeService throttled = new VerificationCodeService(provider, false, "", "", 10, 60);
        throttled.sendCode("again@example.com", "REGISTER");
        assertThatThrownBy(() -> throttled.sendCode("again@example.com", "REGISTER"))
                .isInstanceOf(BusinessException.class);

        VerificationCodeService mailMissing = new VerificationCodeService(provider, true, "", "", 10, 0);
        when(provider.getIfAvailable()).thenReturn(null);
        assertThatThrownBy(() -> mailMissing.sendCode("mail@example.com", "REGISTER"))
                .isInstanceOf(BusinessException.class);

        AiChatService aiChatService = new AiChatService(com.smartcourse.backend.service.TestAiRouter.router(mock(DifyGatewayService.class)));
        assertThatThrownBy(() -> aiChatService.chat("hello", null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> aiChatService.generateKnowledgeGraphDraft("context")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> aiChatService.chatStream("hello", null, chunk -> { })).isInstanceOf(BusinessException.class);

        AiChatService mockedAi = mock(AiChatService.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        CourseVideoRepository courseVideoRepository = mock(CourseVideoRepository.class);
        CourseResourceRepository courseResourceRepository = mock(CourseResourceRepository.class);
        LearningTaskRepository learningTaskRepository = mock(LearningTaskRepository.class);
        AiKnowledgeGraphService graphService = new AiKnowledgeGraphService(
                mockedAi,
                teachingClassRepository,
                courseVideoRepository,
                courseResourceRepository,
                learningTaskRepository
        );

        TeachingClass teachingClass = teachingClass(1L, "Class A", "{\"courseName\":\"Python\"}");
        CourseVideo video = new CourseVideo();
        video.setTitle("Variables");
        video.setChapterTitle("Chapter 1");
        CourseResource resource = new CourseResource();
        resource.setResourceTitle("Slides");
        resource.setResourceType("PDF");
        LearningTask task = task(10L, 1L, "Homework", new BigDecimal("100"));
        when(teachingClassRepository.findById(1L)).thenReturn(Optional.of(teachingClass));
        when(courseVideoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(1L)).thenReturn(List.of(video));
        when(courseResourceRepository.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of(resource));
        when(learningTaskRepository.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of(task));
        when(mockedAi.generateKnowledgeGraphDraft(any(String.class))).thenReturn("""
                ```json
                {
                  "nodes": [
                    {"name": "Root", "code": "N1", "description": "root", "difficulty": "UNKNOWN", "level": -1, "parentCode": ""},
                    {"name": "", "code": "N2", "description": "", "difficulty": "UNKNOWN", "level": 2, "parentCode": "N1"}
                  ],
                  "edges": [
                    {"sourceCode": "N1", "targetCode": "N2", "relationType": "BAD", "weight": 0},
                    {"sourceCode": "N1", "targetCode": "NOPE", "relationType": "RELATED", "weight": 1}
                  ]
                }
                ```
                """);

        assertThatThrownBy(()->graphService.generateDraft(1L)).isInstanceOf(BusinessException.class);
        when(mockedAi.generateKnowledgeGraphDraft(any(String.class))).thenReturn("""
                {"nodes":[{"name":"Root","code":"N1","description":"root","difficulty":"EASY","level":0,"parentCode":null},
                {"name":"Child","code":"N2","description":"child","difficulty":"MEDIUM","level":1,"parentCode":"N1"}],
                "edges":[{"sourceCode":"N1","targetCode":"N2","relationType":"RELATED","weight":1}]}
                """);
        AiKnowledgeGraphDraft draft = graphService.generateDraft(1L);
        assertThat(draft.nodes()).hasSize(2);
        assertThat(draft.nodes().get(0).level()).isZero();
        assertThat(draft.edges()).hasSize(1);
        assertThat(draft.edges().get(0).relationType()).isEqualTo("RELATED");
        assertThat(draft.edges().get(0).weight()).isEqualTo(1);

        when(courseVideoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(1L)).thenReturn(List.of());
        when(courseResourceRepository.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of());
        when(learningTaskRepository.findByClassIdAndDeletedFalse(1L)).thenReturn(List.of());
        when(mockedAi.generateKnowledgeGraphDraft(any(String.class))).thenReturn("{bad-json");
        assertThatThrownBy(() -> graphService.generateDraft(1L)).isInstanceOf(BusinessException.class);
    }

    private Message message(Long id, Long senderId, Long receiverId, String content, boolean read, LocalDateTime createdAt) {
        Message message = new Message();
        message.setId(id);
        message.setSenderId(senderId);
        message.setReceiverId(receiverId);
        message.setContent(content);
        message.setIsRead(read);
        message.setCreatedAt(createdAt);
        return message;
    }

    private Notification notification(Long id, Long userId, String title, boolean read) {
        Notification notification = new Notification();
        notification.setId(id);
        notification.setUserId(userId);
        notification.setTitle(title);
        notification.setContent("content");
        notification.setType("SYSTEM");
        notification.setLink("");
        notification.setIsRead(read);
        notification.setCreatedAt(LocalDateTime.now());
        return notification;
    }

    private TeachingClass teachingClass(Long id, String name, String courseInfoJson) {
        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(id);
        teachingClass.setTeacherId(7L);
        teachingClass.setClassName(name);
        teachingClass.setClassType("COURSE");
        teachingClass.setCourseInfoJson(courseInfoJson);
        return teachingClass;
    }

    private ClassStudent relation(Long classId, Long studentId) {
        ClassStudent relation = new ClassStudent();
        relation.setClassId(classId);
        relation.setStudentId(studentId);
        relation.setStatus("ACTIVE");
        return relation;
    }

    private LearningTask task(Long id, Long classId, String title, BigDecimal totalScore) {
        LearningTask task = new LearningTask();
        task.setId(id);
        task.setClassId(classId);
        task.setTaskTitle(title);
        task.setTaskType("HOMEWORK");
        task.setTotalScore(totalScore);
        task.setStatus("PUBLISHED");
        task.setCreatedAt(LocalDateTime.of(2026, 7, 1, 9, 0));
        task.setDeadlineAt(LocalDateTime.now().plusDays(1));
        return task;
    }

    private TaskSubmission submission(Long id, Long taskId, Long studentId, BigDecimal score) {
        TaskSubmission submission = new TaskSubmission();
        submission.setId(id);
        submission.setTaskId(taskId);
        submission.setStudentId(studentId);
        submission.setScore(score);
        submission.setStatus("GRADED");
        return submission;
    }

    private String storedCode(VerificationCodeService service) throws Exception {
        Field storeField = VerificationCodeService.class.getDeclaredField("codeStore");
        storeField.setAccessible(true);
        Map<?, ?> store = (Map<?, ?>) storeField.get(service);
        Object record = store.values().iterator().next();
        Method code = record.getClass().getDeclaredMethod("code");
        code.setAccessible(true);
        return (String) code.invoke(record);
    }
}
