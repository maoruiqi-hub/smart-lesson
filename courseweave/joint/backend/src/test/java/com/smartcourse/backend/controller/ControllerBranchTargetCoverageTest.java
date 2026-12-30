package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.dto.ApiRequests.ChangePasswordRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateClassRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateQuestionRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateTaskRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateTeacherStudentRequest;
import com.smartcourse.backend.dto.ApiRequests.ExamAnswer;
import com.smartcourse.backend.dto.ApiRequests.GeneratePaperRequest;
import com.smartcourse.backend.dto.ApiRequests.LoginRequest;
import com.smartcourse.backend.dto.ApiRequests.RegisterRequest;
import com.smartcourse.backend.dto.ApiRequests.ResetPasswordRequest;
import com.smartcourse.backend.dto.ApiRequests.SubmitExamRequest;
import com.smartcourse.backend.dto.ApiRequests.SubmitTaskRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateClassRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateProfileRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateQuestionRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateTaskRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateTeacherStudentRequest;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.CourseVideo;
import com.smartcourse.backend.entity.ExamAttempt;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.QaMessage;
import com.smartcourse.backend.entity.QaQuestion;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.entity.StudentProfile;
import com.smartcourse.backend.entity.TaskSubmission;
import com.smartcourse.backend.entity.TeacherProfile;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.entity.VideoLearningLog;
import com.smartcourse.backend.kingbase.controller.KbUserController;
import com.smartcourse.backend.kingbase.entity.KbStudentProfile;
import com.smartcourse.backend.kingbase.entity.KbTeacherProfile;
import com.smartcourse.backend.kingbase.entity.KbUser;
import com.smartcourse.backend.kingbase.repository.KbStudentProfileRepository;
import com.smartcourse.backend.kingbase.repository.KbTeacherProfileRepository;
import com.smartcourse.backend.kingbase.repository.KbUserRepository;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.CourseResourceRepository;
import com.smartcourse.backend.repository.CourseVideoRepository;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.ExamPaperQuestionRepository;
import com.smartcourse.backend.repository.ExamPaperRepository;
import com.smartcourse.backend.repository.GradeItemRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import com.smartcourse.backend.repository.QaMessageRepository;
import com.smartcourse.backend.repository.QaQuestionRepository;
import com.smartcourse.backend.repository.QuestionKnowledgeRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import com.smartcourse.backend.repository.StudentProfileRepository;
import com.smartcourse.backend.repository.TaskSubmissionRepository;
import com.smartcourse.backend.repository.TeacherProfileRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.repository.VideoLearningLogRepository;
import com.smartcourse.backend.repository.KnowledgeNodeRepository;
import com.smartcourse.backend.service.AiExamGradingService;
import com.smartcourse.backend.service.AiHomeworkGradingService;
import com.smartcourse.backend.service.AiLearningRecommendationService;
import com.smartcourse.backend.service.VerificationCodeService;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class ControllerBranchTargetCoverageTest {

    @Test
    void classControllerCoversNullDefaultsAndFallbackSummaries() {
        TeachingClassRepository classRepository = mock(TeachingClassRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository profileRepository = mock(StudentProfileRepository.class);
        var foundationData = mock(com.smartcourse.backend.service.FoundationDataService.class);
        var admin = new com.smartcourse.backend.entity.FoundationClass();
        when(foundationData.activeClasses()).thenReturn(List.of(admin, new com.smartcourse.backend.entity.FoundationClass(), new com.smartcourse.backend.entity.FoundationClass()));
        when(foundationData.classSummary(any())).thenReturn(Map.of("college","Software","major","CS"));
        ClassController controller = new ClassController(
                classRepository, classStudentRepository, userRepository, foundationData
        );

        TeachingClass course = teachingClass(1L, 7L, "Core Course", "COURSE");
        TeachingClass importedNoStudents = teachingClass(2L, 8L, "Imported Empty", "IMPORTED");
        TeachingClass importedNoProfile = teachingClass(3L, 8L, "Imported No Profile", "IMPORTED");
        TeachingClass importedNullProfile = teachingClass(4L, 8L, "Imported Null Profile", "IMPORTED");
        TeachingClass deletedImported = teachingClass(5L, 8L, "Deleted Imported", "IMPORTED");
        deletedImported.setDeleted(true);

        when(classRepository.save(any(TeachingClass.class))).thenAnswer(invocation -> {
            TeachingClass saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(99L);
            }
            return saved;
        });
        when(classRepository.findByTeacherIdAndDeletedFalse(7L)).thenReturn(List.of(course, importedNoStudents));
        when(classRepository.findAll()).thenReturn(List.of(deletedImported, importedNoStudents, importedNoProfile, importedNullProfile));
        when(classRepository.findById(1L)).thenReturn(Optional.of(course));
        when(classRepository.findById(6L)).thenReturn(Optional.of(deletedClass(6L, 8L)));
        when(classRepository.findById(7L)).thenReturn(Optional.of(teachingClass(7L, 77L, "Fallback Teacher", "COURSE")));
        when(classStudentRepository.findByClassIdAndDeletedFalse(any())).thenAnswer(invocation -> {
            Long classId = invocation.getArgument(0);
            if (Long.valueOf(3L).equals(classId)) {
                return List.of(relation(3L, 30L));
            }
            if (Long.valueOf(4L).equals(classId)) {
                return List.of(relation(4L, 31L));
            }
            return List.of();
        });
        when(userRepository.findByIdAndDeletedFalse(30L)).thenReturn(Optional.of(user(30L, "s030", "No Profile", "STUDENT")));
        when(userRepository.findByIdAndDeletedFalse(31L)).thenReturn(Optional.of(user(31L, "s031", "Null Profile", "STUDENT")));
        when(profileRepository.findByUserIdAndDeletedFalse(30L)).thenReturn(Optional.empty());
        when(profileRepository.findByUserIdAndDeletedFalse(31L)).thenReturn(Optional.of(profile(31L, "s031", null, null)));
        User fallbackTeacher = user(77L, "teacher77", null, "TEACHER");
        when(userRepository.findById(77L)).thenReturn(Optional.of(fallbackTeacher));

        PageResult<Map<String, Object>> page = controller.listClasses("Bearer user-7", null, null).getData();
        assertThat(page.getPage()).isEqualTo(1);
        assertThat(page.getPageSize()).isEqualTo(10);
        assertThat(page.getRecords()).hasSize(1);

        Map<String, Object> created = controller.createClass("Bearer user-7", new CreateClassRequest(
                null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null
        )).getData();
        assertThat(String.valueOf(created.get("courseInfoJson"))).isEqualTo("{}");

        String originalJson = course.getCourseInfoJson();
        Map<String, Object> unchanged = controller.updateClass("Bearer user-7", 1L, new UpdateClassRequest(
                null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null
        )).getData();
        assertThat(unchanged).containsEntry("className", "Core Course");
        assertThat(course.getCourseInfoJson()).isEqualTo(originalJson);

        List<Map<String, Object>> imported = controller.listImportedClasses().getData();
        assertThat(imported).hasSize(3);
        assertThat(imported).allSatisfy(item -> assertThat(item).containsKeys("college", "major"));

        ClassStudent deletedRelation = relation(1L, 5L);
        deletedRelation.setDeleted(true);
        when(classStudentRepository.findByStudentIdAndDeletedFalse(5L))
                .thenReturn(List.of(deletedRelation, relation(6L, 5L), relation(7L, 5L)));
        List<Map<String, Object>> studentClasses = controller.getStudentClasses("Bearer user-5").getData();
        assertThat(studentClasses).hasSize(1);
        assertThat(studentClasses.get(0)).containsEntry("teacherName", "teacher77");
    }

    @Test
    void teacherStudentControllerCoversNullDefaultsAndPrivateBranches() throws Exception {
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

        TeachingClass course = teachingClass(10L, 7L, "Branch Class", "COURSE");
        TeachingClass imported = teachingClass(11L, 7L, "Imported", "IMPORTED");
        ClassStudent relation = relation(10L, 50L);
        relation.setJoinedAt(null);
        User student = user(50L, "s050", "Branch Student", "STUDENT");
        student.setEmail(null);
        student.setLastLoginAt(null);

        when(classRepository.findByTeacherIdAndDeletedFalse(7L)).thenReturn(List.of(course, imported));
        when(classStudentRepository.findByClassIdAndDeletedFalse(10L)).thenReturn(List.of(relation));
        when(userRepository.findByIdAndDeletedFalse(50L)).thenReturn(Optional.of(student));
        when(profileRepository.findByUserIdAndDeletedFalse(50L)).thenReturn(Optional.empty());

        PageResult<Map<String, Object>> listed = controller.listStudents(
                "Bearer user-7", null, null, null, null, null
        ).getData();
        assertThat(listed.getPage()).isEqualTo(1);
        assertThat(listed.getPageSize()).isEqualTo(10);
        assertThat(listed.getRecords().get(0))
                .containsEntry("email", "")
                .containsEntry("joinedAt", "")
                .containsEntry("lastLogin", "");

        when(userRepository.findByUserTypeAndDeletedFalse("STUDENT")).thenReturn(List.of(student));
        assertThat(controller.searchAllStudents(null).getData()).hasSize(1);
        assertThat(controller.searchAllStudents("missing").getData()).isEmpty();

        when(profileRepository.findByStudentNoAndDeletedFalse("s051")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(org.mockito.ArgumentMatchers.anyString())).thenReturn("default-hash");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(51L);
            return saved;
        });
        when(profileRepository.save(any(StudentProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Map<String, Object> created = controller.createStudent("Bearer user-7", new CreateTeacherStudentRequest(
                "No Class", "s051", null, null, null, null, null, null
        )).getData();
        assertThat(created).containsEntry("email", "").containsEntry("school", "");
        String initial = (String) created.get("initialPassword");
        assertThat(initial).matches("[a-zA-Z0-9_-]{24}");
        verify(passwordEncoder).encode(initial);

        assertThatThrownBy(() -> controller.createStudent("Bearer user-7", new CreateTeacherStudentRequest(
                "Name", null, null, null, null, null, null, null
        ))).isInstanceOf(BusinessException.class);

        when(classRepository.findById(10L)).thenReturn(Optional.of(course));
        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(10L, 50L)).thenReturn(Optional.of(relation));
        StudentProfile existingProfile = profile(50L, "s050", "Dept", "Major");
        when(profileRepository.findByUserIdAndDeletedFalse(50L)).thenReturn(Optional.of(existingProfile));
        Map<String, Object> updated = controller.updateStudent("Bearer user-7", 50L, new UpdateTeacherStudentRequest(
                " ", null, null, null, null
        )).getData();
        assertThat(updated).containsEntry("name", "Branch Student").containsEntry("major", "Major");

        Map<String, Object> first = new LinkedHashMap<>();
        first.put("id", 50L);
        first.put("classId", 100L);
        first.put("className", "Branch Class");
        Map<String, Object> blankNext = new LinkedHashMap<>();
        blankNext.put("id", 50L);
        blankNext.put("classId", 100L);
        blankNext.put("className", "");
        Map<String, Object> duplicateNext = new LinkedHashMap<>();
        duplicateNext.put("id", 50L);
        duplicateNext.put("classId", 100L);
        duplicateNext.put("className", "Branch Class");
        Map<String, Object> newNext = new LinkedHashMap<>();
        newNext.put("id", 50L);
        newNext.put("classId", 101L);
        newNext.put("className", "Other Class");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> merged = (List<Map<String, Object>>) invokePrivate(
                controller,
                "deduplicateStudents",
                new Class<?>[]{List.class},
                List.of(first, blankNext, duplicateNext, newNext)
        );
        assertThat(merged).hasSize(2);
        assertThat(merged).extracting(row -> row.get("className")).containsExactly("Branch Class", "Other Class");

        assertThat((Boolean) invokePrivate(
                controller, "matchesFilters", new Class<?>[]{Map.class, String.class, String.class},
                merged.get(0), "absent", ""
        )).isFalse();
        assertThat((Boolean) invokePrivate(
                controller, "matchesFilters", new Class<?>[]{Map.class, String.class, String.class},
                merged.get(0), "", "Wrong Major"
        )).isFalse();
    }

    @Test
    void authControllerCoversShortCircuitValidationAndProfileDefaults() {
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

        assertThatThrownBy(() -> controller.login(new LoginRequest(null, "pw"))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.login(new LoginRequest(" ", "pw"))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.login(new LoginRequest("user", null))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.login(new LoginRequest("user", " "))).isInstanceOf(BusinessException.class);

        User teacher = user(7L, "t007", "Teacher", "TEACHER");
        teacher.setPasswordHash("hash");
        teacher.setEmail(null);
        teacher.setAvatarUrl(null);
        TeacherProfile teacherProfile = teacherProfile(7L, null, null);
        teacherProfile.setDepartment(null);
        when(userRepository.findById(7L)).thenReturn(Optional.of(teacher));
        when(teacherProfileRepository.findByUserIdAndDeletedFalse(7L)).thenReturn(Optional.of(teacherProfile));

        assertThatThrownBy(() -> controller.changePassword("Bearer user-7", new ChangePasswordRequest("old", null, null)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.resetPassword(new ResetPasswordRequest("mail@example.com", null, "pw", "pw")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.resetPassword(new ResetPasswordRequest("mail@example.com", "1", null, "pw")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.resetPassword(new ResetPasswordRequest("mail@example.com", "1", "pw", null)))
                .isInstanceOf(BusinessException.class);

        Map<String, Object> teacherData = controller.updateProfile("Bearer user-7", new UpdateProfileRequest(
                " ", " ", null, null, null, null, null
        )).getData();
        assertThat(teacherData).containsEntry("email", "").containsEntry("avatarUrl", "");
        @SuppressWarnings("unchecked")
        Map<String, Object> teacherProfileData = (Map<String, Object>) teacherData.get("profile");
        assertThat(teacherProfileData)
                .containsEntry("teacherNo", "")
                .containsEntry("department", "")
                .containsEntry("title", "");

        User student = user(8L, "s008", "Student", "STUDENT");
        student.setEmail(null);
        student.setAvatarUrl(null);
        StudentProfile studentProfile = profile(8L, "s008", null, null);
        studentProfile.setGrade(null);
        when(userRepository.findById(8L)).thenReturn(Optional.of(student));
        when(studentProfileRepository.findByUserIdAndDeletedFalse(8L)).thenReturn(Optional.of(studentProfile));
        Map<String, Object> studentData = controller.me("Bearer user-8").getData();
        @SuppressWarnings("unchecked")
        Map<String, Object> studentProfileData = (Map<String, Object>) studentData.get("profile");
        assertThat(studentProfileData)
                .containsEntry("department", "")
                .containsEntry("grade", "")
                .containsEntry("major", "")
                .containsEntry("title", "");

        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(77L);
            return saved;
        });
        when(userRepository.findByUsernameAndDeletedFalse("teacher@example.com")).thenReturn(Optional.empty());
        when(teacherProfileRepository.findByUserIdAndDeletedFalse(77L)).thenReturn(Optional.empty());
        when(passwordEncoder.encode("pw")).thenReturn("hash");
        assertThatThrownBy(() -> controller.register(new RegisterRequest(
                "TEACHER", "NEU", null, " ", "teacher@example.com", "482910", "pw", "pw", null
        ))).isInstanceOf(BusinessException.class);
        Map<String, Object> registered = controller.register(new RegisterRequest(
                "TEACHER", "NEU", null, "T077", "teacher@example.com", "482910", "pw", "pw", null
        )).getData();
        assertThat(registered.get("token").toString()).matches("[a-zA-Z0-9_-]{43}");
    }

    @Test
    void studentControllerCoversAdditionalLearningAndReminderEdges() {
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

        TeachingClass course = teachingClass(20L, null, "Edge Course", "COURSE");
        course.setCourseInfoJson(null);
        ClassStudent self = relation(20L, 60L);
        CourseVideo noDuration = video(201L, 20L, "No Duration", null, 1);
        CourseVideo todoVideo = video(202L, 20L, "Todo", 100, 2);
        VideoLearningLog nullVideoLog = videoLog(null, 60L, 40, null);
        CourseResource deletedResource = resource(301L, 20L, 7L, "Deleted Resource", "PDF");
        deletedResource.setDeleted(true);
        LearningTask openTask = task(401L, 20L, "Open", null);
        LearningTask closedTask = task(402L, 20L, "Closed", LocalDateTime.now().plusHours(6));
        closedTask.setStatus("CLOSED");
        LearningTask submittedTask = task(403L, 20L, "Already Submitted", LocalDateTime.now().plusHours(8));
        TaskSubmission deletedSubmission = submission(401L, 60L, "SUBMITTED", null);
        deletedSubmission.setDeleted(true);
        TaskSubmission submitted = submission(403L, 60L, "SUBMITTED", null);
        CourseResource oldResource = resource(302L, 20L, 7L, "Old Resource", "PDF");
        oldResource.setCreatedAt(LocalDateTime.now().minusDays(9));
        GradeItem invalidGrade = grade(20L, 60L, null, BigDecimal.ZERO);
        invalidGrade.setGradedAt(LocalDateTime.now().minusDays(9));
        QaQuestion question = new QaQuestion();
        question.setId(501L);
        question.setStudentId(60L);
        question.setClassId(20L);
        QaMessage longReply = new QaMessage();
        longReply.setContent("This teacher reply is intentionally longer than thirty characters.");
        longReply.setCreatedAt(LocalDateTime.now());

        when(classStudentRepository.findByStudentIdAndDeletedFalse(60L)).thenReturn(List.of(self));
        when(classRepository.findById(20L)).thenReturn(Optional.of(course));
        when(videoRepository.findByClassIdAndDeletedFalseOrderBySortOrderAsc(20L)).thenReturn(List.of(noDuration, todoVideo));
        when(logRepository.findByStudentId(60L)).thenReturn(List.of(nullVideoLog, videoLog(202L, 60L, 0, LocalDateTime.now())));
        when(logRepository.findByVideoIdAndStudentId(201L, 60L)).thenReturn(List.of(videoLog(201L, 60L, 25, LocalDateTime.now())));
        when(logRepository.findByVideoIdAndStudentId(202L, 60L)).thenReturn(List.of(videoLog(202L, 60L, 0, LocalDateTime.now())));
        when(resourceRepository.findByClassIdAndDeletedFalse(20L)).thenReturn(List.of(oldResource));
        when(resourceRepository.findById(301L)).thenReturn(Optional.of(deletedResource));
        when(taskRepository.findByClassIdAndDeletedFalse(20L)).thenReturn(List.of(openTask));
        when(taskRepository.findByClassIdInAndDeletedFalse(List.of(20L))).thenReturn(List.of(closedTask, submittedTask));
        when(submissionRepository.findByTaskIdAndStudentId(401L, 60L)).thenReturn(Optional.of(deletedSubmission));
        when(submissionRepository.findByTaskIdAndStudentId(403L, 60L)).thenReturn(Optional.of(submitted));
        when(submissionRepository.findByStudentIdAndDeletedFalse(60L)).thenReturn(List.of(submitted));
        when(gradeRepository.findByStudentId(60L)).thenReturn(List.of(invalidGrade));
        when(questionRepository.findByStudentIdAndDeletedFalse(60L)).thenReturn(List.of(question));
        when(messageRepository.findByQuestionIdInAndSenderTypeAndDeletedFalse(List.of(501L), "TEACHER"))
                .thenReturn(List.of(longReply));

        Map<String, Object> continueLearning = controller.getContinueLearning("Bearer user-60").getData();
        assertThat(continueLearning).containsEntry("videoId", 202L).containsEntry("progress", 25);

        Map<String, Object> outline = controller.getCourseOutline("Bearer user-60", 20L).getData();
        assertThat(outline.get("videos").toString()).contains("todo");
        assertThat(outline.get("tasks").toString()).contains("todo");

        assertThatThrownBy(() -> controller.getResourceDetail("Bearer user-60", 20L, 301L))
                .isInstanceOf(BusinessException.class);
        assertThat(controller.getWeeklyOverview("Bearer user-60").getData())
                .containsKeys("continuousStudyDays", "weeklyStudyHours");
        var book=mock(com.smartcourse.backend.service.GradebookService.class);
        when(book.studentSummary(20L,60L)).thenReturn(new com.smartcourse.backend.service.GradebookService.Summary(
                null,null,BigDecimal.ZERO,0));
        org.springframework.test.util.ReflectionTestUtils.setField(controller,"gradebook",book);
        assertThat(controller.getReport("Bearer user-60").getData())
                .containsEntry("totalTasks", 2)
                .containsEntry("completedTasks", 1);
        assertThat(controller.getReminders("Bearer user-60").getData())
                .extracting(item -> item.get("type"))
                .containsExactly("QA_REPLY");

        TeachingClass missingTeacherClass = teachingClass(21L, 70L, "Missing Teacher", "COURSE");
        TeachingClass duplicateTeacherClass = teachingClass(22L, 70L, "Duplicate Teacher", "COURSE");
        TeachingClass classmateClass = teachingClass(23L, 71L, "Classmates", "COURSE");
        when(classStudentRepository.findByStudentIdAndDeletedFalse(61L))
                .thenReturn(List.of(relation(21L, 61L), relation(22L, 61L), relation(23L, 61L)));
        when(classRepository.findById(21L)).thenReturn(Optional.of(missingTeacherClass));
        when(classRepository.findById(22L)).thenReturn(Optional.of(duplicateTeacherClass));
        when(classRepository.findById(23L)).thenReturn(Optional.of(classmateClass));
        when(userRepository.findByIdAndDeletedFalse(70L)).thenReturn(Optional.empty());
        when(userRepository.findByIdAndDeletedFalse(71L)).thenReturn(Optional.of(user(71L, "t071", "Teacher 71", "TEACHER")));
        when(classStudentRepository.findByClassIdAndDeletedFalse(21L)).thenReturn(List.of(relation(21L, 61L)));
        when(classStudentRepository.findByClassIdAndDeletedFalse(22L)).thenReturn(List.of(relation(22L, 62L)));
        when(classStudentRepository.findByClassIdAndDeletedFalse(23L))
                .thenReturn(List.of(relation(23L, 61L), relation(23L, 62L), relation(23L, 63L), relation(23L, 64L)));
        when(userRepository.findByIdAndDeletedFalse(62L)).thenReturn(Optional.empty());
        when(userRepository.findByIdAndDeletedFalse(63L)).thenReturn(Optional.of(user(63L, "t063", "Not Student", "TEACHER")));
        when(userRepository.findByIdAndDeletedFalse(64L)).thenReturn(Optional.of(user(64L, "s064", "Student 64", "STUDENT")));
        assertThat(controller.getContacts("Bearer user-61").getData())
                .extracting(item -> item.get("name"))
                .containsExactly("Teacher 71", "Student 64");
    }

    @Test
    void questionAndTaskControllersCoverNullableUpdateAndFilterBranches() {
        QuestionRepository questionRepository = mock(QuestionRepository.class);
        QuestionKnowledgeRepository questionKnowledgeRepository = mock(QuestionKnowledgeRepository.class);
        ExamPaperRepository examPaperRepository = mock(ExamPaperRepository.class);
        ExamPaperQuestionRepository examPaperQuestionRepository = mock(ExamPaperQuestionRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        LearningTaskRepository questionTaskRepository = mock(LearningTaskRepository.class);
        AiExamGradingService aiExamGradingService = mock(AiExamGradingService.class);
        QuestionController questionController = new QuestionController(
                questionRepository, questionKnowledgeRepository, examPaperRepository,
                examPaperQuestionRepository, examAttemptRepository, questionTaskRepository,
                aiExamGradingService
        );

        Question active = question(1L, 10L, "SINGLE", "EASY");
        active.setStatus("PUBLISHED");
        active.setOptionsJson("[\"A\",\"B\"]");
        active.setAnswerJson("\"A\"");
        Question deleted = question(2L, 10L, "MULTIPLE", "HARD");
        deleted.setDeleted(true);
        Question other = question(3L, 11L, "FILL", "MEDIUM");
        when(questionRepository.findAll()).thenReturn(List.of(active, deleted, other));
        when(questionRepository.save(any(Question.class))).thenAnswer(invocation -> {
            Question saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(9L);
            }
            return saved;
        });
        when(questionRepository.findById(1L)).thenReturn(Optional.of(active));
        when(questionRepository.findById(404L)).thenReturn(Optional.empty());

        ControllerSecurityFixtures.bindings(questionController, questionKnowledgeRepository);
        when(questionKnowledgeRepository.findByQuestionIdIn(List.of(1L)))
                .thenReturn(List.of(ControllerSecurityFixtures.link(1L, 11L)));
        assertThatThrownBy(() -> questionController.createQuestion(new CreateQuestionRequest(
                10L, null, "SINGLE", "Stem", List.of("是", "否"), "A", null, "EASY", BigDecimal.ONE,
                null, null, null, 7L
        ))).isInstanceOf(BusinessException.class).hasMessageContaining("请至少关联一个知识点");
        Question created = questionController.createQuestion(new CreateQuestionRequest(
                10L, null, "SINGLE", "Stem", List.of("是", "否"), "A", null, "EASY", BigDecimal.ONE,
                null, null, List.of(11L), 7L
        )).getData();
        assertThat(created.getId()).isEqualTo(9L);
        assertThat(questionController.listQuestions(1, 10, null, " ", null).getData().getRecords())
                .extracting(item -> item.get("id"))
                .contains(active.getId(), other.getId());
        assertThat(questionController.listQuestions(1, 10, 10L, "single", "easy").getData().getRecords())
                .extracting(item -> item.get("id"))
                .containsExactly(active.getId());
        assertThatThrownBy(() -> questionController.getQuestion(404L)).isInstanceOf(BusinessException.class);
        Question unchanged = questionController.updateQuestion(1L, new UpdateQuestionRequest(
                null, null, null, null, null, null, null, null, null, null, null
        )).getData();
        assertThat(unchanged).isSameAs(active);

        when(questionRepository.findAll()).thenReturn(List.of(active));
        when(examPaperRepository.save(any(ExamPaper.class))).thenAnswer(invocation -> {
            ExamPaper saved = invocation.getArgument(0);
            saved.setId(88L);
            return saved;
        });
        ExamPaper generated = questionController.generatePaper(new GeneratePaperRequest(
                10L, "Paper", "RANDOM", BigDecimal.TEN, 60,
                null, null, null, null, null, null, null, null, null, 7L
        )).getData();
        assertThat(generated.getId()).isEqualTo(88L);
        when(questionRepository.findAll()).thenReturn(List.of());
        assertThatThrownBy(() -> questionController.generatePaper(new GeneratePaperRequest(
                10L, "Empty", "RANDOM", BigDecimal.TEN, 60,
                null, null, null, null, null, null, null, null, null, 7L
        ))).isInstanceOf(BusinessException.class);

        when(examPaperRepository.findById(88L)).thenReturn(Optional.of(generated));
        when(examAttemptRepository.findByTaskIdAndStudentId(100L, 60L)).thenReturn(Optional.empty());
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(invocation -> invocation.getArgument(0));
        assertThat(questionController.submitExam(88L, new SubmitExamRequest(
                100L, 60L, List.of(new ExamAnswer(1L, "A"))
        )).getData().getStatus()).isEqualTo("SUBMITTED");
        when(examAttemptRepository.findByTaskIdAndStudentId(100L, 60L)).thenReturn(Optional.of(new ExamAttempt()));
        assertThatThrownBy(() -> questionController.submitExam(88L, new SubmitExamRequest(100L, 60L, List.of())))
                .isInstanceOf(BusinessException.class);

        LearningTaskRepository taskRepository = mock(LearningTaskRepository.class);
        TaskSubmissionRepository submissionRepository = mock(TaskSubmissionRepository.class);
        GradeItemRepository gradeRepository = mock(GradeItemRepository.class);
        ClassStudentRepository taskClassStudentRepository = mock(ClassStudentRepository.class);
        ExamAttemptRepository taskAttemptRepository = mock(ExamAttemptRepository.class);
        ExamPaperRepository taskPaperRepository = mock(ExamPaperRepository.class);
        ExamPaperQuestionRepository taskPaperQuestionRepository = mock(ExamPaperQuestionRepository.class);
        QuestionRepository taskQuestionRepository = mock(QuestionRepository.class);
        TeachingClassRepository taskClassRepository = mock(TeachingClassRepository.class);
        AiHomeworkGradingService aiHomeworkGradingService = mock(AiHomeworkGradingService.class);
        TaskController taskController = new TaskController(
                taskRepository, submissionRepository, gradeRepository,
                taskClassStudentRepository, taskAttemptRepository, taskPaperRepository,
                taskPaperQuestionRepository, taskQuestionRepository, taskClassRepository,
                aiHomeworkGradingService
        );

        ControllerSecurityFixtures.tasks(taskController, taskRepository, 7L, 60L);
        LearningTask plain = task(10L, 20L, "Plain Task", null);
        plain.setDescription(null);
        LearningTask deletedTask = task(11L, 20L, "Deleted Task", null);
        deletedTask.setDeleted(true);
        LearningTask described = task(12L, 21L, "Other Task", LocalDateTime.now().minusDays(1));
        described.setDescription("find me");
        described.setDeadlineAt(LocalDateTime.now().plusDays(1));
        when(taskRepository.findAll()).thenReturn(List.of(plain, deletedTask, described));
        when(taskRepository.findById(10L)).thenReturn(Optional.of(plain));
        when(taskRepository.findById(12L)).thenReturn(Optional.of(described));
        when(taskRepository.findById(404L)).thenReturn(Optional.empty());
        when(taskRepository.save(any(LearningTask.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(submissionRepository.save(any(TaskSubmission.class))).thenAnswer(invocation -> invocation.getArgument(0));

        LearningTask createdTask = taskController.createTask(new CreateTaskRequest(
                20L, null, 7L, "Created", "HOMEWORK", null, null, null, null, null,
                null, "TEXT", BigDecimal.TEN, null, null, "PUBLISHED"
        )).getData();
        assertThat(createdTask.getAllowLateSubmit()).isFalse();
        assertThat(taskController.listTasks(null, " ", " ", " ", 1, 10).getData().getRecords())
                .contains(plain, described);
        assertThat(taskController.listTasks(21L, "HOMEWORK", "PUBLISHED", "find", 1, 10).getData().getRecords())
                .containsExactly(described);
        assertThat(taskController.submitTask(10L, new SubmitTaskRequest(60L, "text", null, null)).getData().getStatus())
                .isEqualTo("SUBMITTED");
        described.setAllowLateSubmit(true);
        described.setDeadlineAt(LocalDateTime.now().minusDays(1));
        assertThat(taskController.submitTask(12L, new SubmitTaskRequest(60L, "late", null, null)).getData().getStatus())
                .isEqualTo("LATE");
        assertThat(taskController.updateTask(10L, new UpdateTaskRequest(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null
        )).getData()).isSameAs(plain);
        assertThatThrownBy(() -> taskController.getTask(404L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void kingbaseUserControllerCoversStudentDefaultsAndValidationShortCircuits() {
        KbUserRepository userRepository = mock(KbUserRepository.class);
        KbStudentProfileRepository studentProfileRepository = mock(KbStudentProfileRepository.class);
        KbTeacherProfileRepository teacherProfileRepository = mock(KbTeacherProfileRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        KbUserController controller = new KbUserController(
                userRepository, studentProfileRepository, teacherProfileRepository, passwordEncoder
        );

        assertThatThrownBy(() -> {
            KbUserController.RegisterRequest request = new KbUserController.RegisterRequest();
            request.username = " ";
            request.password = "pw";
            request.realName = "Name";
            controller.register(request);
        }).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> {
            KbUserController.RegisterRequest request = new KbUserController.RegisterRequest();
            request.username = "kb";
            request.password = " ";
            request.realName = "Name";
            controller.register(request);
        }).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> {
            KbUserController.RegisterRequest request = new KbUserController.RegisterRequest();
            request.username = "kb";
            request.password = "pw";
            request.realName = " ";
            controller.register(request);
        }).isInstanceOf(BusinessException.class);

        when(passwordEncoder.encode("pw")).thenReturn("hash");
        when(userRepository.save(any(KbUser.class))).thenAnswer(invocation -> {
            KbUser saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(90L);
            }
            return saved;
        });
        when(studentProfileRepository.save(any(KbStudentProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(studentProfileRepository.findByUserIdAndDeletedFalse(90L)).thenReturn(Optional.of(kbStudentProfile(90L)));

        KbUserController.RegisterRequest register = new KbUserController.RegisterRequest();
        register.username = "kb-student";
        register.password = "pw";
        register.realName = "KB Student";
        Map<String, Object> registered = controller.register(register).getData();
        assertThat(registered.get("token").toString()).hasSize(43);

        KbUser kbUser = kbUser(90L, "kb-student", "STUDENT");
        kbUser.setPasswordHash("hash");
        kbUser.setEmail(null);
        kbUser.setAvatarUrl(null);
        when(userRepository.findByUsernameAndDeletedFalse("kb-student")).thenReturn(Optional.of(kbUser));
        when(passwordEncoder.matches("pw", "hash")).thenReturn(true);
        assertThat(controller.login(login("kb-student", "pw")).getData()).containsKey("token").doesNotContainEntry("token",registered.get("token"));

        assertThatThrownBy(() -> controller.login(login(null, "pw"))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.login(login("kb-student", null))).isInstanceOf(BusinessException.class);

        KbStudentProfile profile = kbStudentProfile(90L);
        when(userRepository.findById(90L)).thenReturn(Optional.of(kbUser));
        when(studentProfileRepository.findByUserIdAndDeletedFalse(90L)).thenReturn(Optional.of(profile));
        KbUserController.UpdateProfileRequest update = new KbUserController.UpdateProfileRequest();
        update.realName = " ";
        update.email = null;
        Map<String, Object> updated = controller.updateProfile("Bearer "+registered.get("token"), update).getData();
        assertThat(updated).containsEntry("email", "").containsEntry("avatarUrl", "");
        @SuppressWarnings("unchecked")
        Map<String, Object> kbProfileData = (Map<String, Object>) updated.get("profile");
        assertThat(kbProfileData)
                .containsEntry("school", "")
                .containsEntry("studentNo", "")
                .containsEntry("department", "")
                .containsEntry("grade", "")
                .containsEntry("major", "");
    }

    @Test
    void teacherGradeControllerCoversEmptyAndRiskBranches() {
        TeachingClassRepository classRepository = mock(TeachingClassRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        StudentProfileRepository profileRepository = mock(StudentProfileRepository.class);
        LearningTaskRepository taskRepository = mock(LearningTaskRepository.class);
        TaskSubmissionRepository submissionRepository = mock(TaskSubmissionRepository.class);
        ExamAttemptRepository examAttemptRepository = mock(ExamAttemptRepository.class);
        GradeItemRepository gradeRepository = mock(GradeItemRepository.class);
        KnowledgeNodeRepository knowledgeNodeRepository = mock(KnowledgeNodeRepository.class);
        AiLearningRecommendationService recommendationService = mock(AiLearningRecommendationService.class);
        TeacherGradeController controller = TeacherGradeControllerTest.adapter(classRepository,
                classStudentRepository,userRepository,taskRepository,gradeRepository,recommendationService);

        TeachingClass imported = teachingClass(1L, 7L, "Imported", "IMPORTED");
        TeachingClass empty = teachingClass(2L, 7L, "Empty", "COURSE");
        TeachingClass invalidJson = teachingClass(3L, 7L, "Invalid", "COURSE");
        invalidJson.setCourseInfoJson("{bad-json");
        TeachingClass blankJson = teachingClass(4L, 7L, "Blank", "COURSE");
        blankJson.setCourseInfoJson(" ");
        when(classRepository.findByTeacherIdAndDeletedFalse(7L)).thenReturn(List.of(imported, empty, invalidJson, blankJson));
        when(classStudentRepository.findByClassIdAndDeletedFalse(2L)).thenReturn(List.of());
        when(classStudentRepository.findByClassIdAndDeletedFalse(3L)).thenReturn(List.of(relation(3L, 30L), relation(3L, 31L)));
        when(classStudentRepository.findByClassIdAndDeletedFalse(4L)).thenReturn(List.of(relation(4L, 31L)));
        LearningTask task = task(100L, 3L, "Grade Task", null);
        task.setStatus("GRADED");
        task.setTotalScore(BigDecimal.valueOf(100));
        task.setScoreComponent("作业");
        GradeItem released=new GradeItem();
        released.setClassId(3L);
        released.setTaskId(100L);
        released.setStudentId(31L);
        released.setScore(BigDecimal.valueOf(55));
        released.setTotalScore(BigDecimal.valueOf(100));
        when(gradeRepository.findByClassId(3L)).thenReturn(List.of(released));
        when(taskRepository.findByClassIdAndDeletedFalse(3L)).thenReturn(List.of(task));
        when(taskRepository.findByClassIdAndDeletedFalse(4L)).thenReturn(List.of());
        TaskSubmission noScore = submission(100L, 30L, "SUBMITTED", null);
        TaskSubmission riskScore = submission(100L, 31L, "GRADED", new BigDecimal("55"));
        when(submissionRepository.findByTaskIdAndDeletedFalse(100L)).thenReturn(List.of(noScore, riskScore));

        assertThat(controller.getClassStats("Bearer user-7").getData())
                .extracting(item -> item.get("name"))
                .contains("Invalid");

        User teacherAsStudent = user(30L, "t030", "Not Student", "TEACHER");
        User student = user(31L, "s031", "Risk Student", "STUDENT");
        when(userRepository.findByIdAndDeletedFalse(30L)).thenReturn(Optional.of(teacherAsStudent));
        when(userRepository.findByIdAndDeletedFalse(31L)).thenReturn(Optional.of(student));
        when(profileRepository.findByUserIdAndDeletedFalse(31L)).thenReturn(Optional.empty());
        when(submissionRepository.findByTaskIdAndStudentId(100L, 31L)).thenReturn(Optional.of(riskScore));
        when(classStudentRepository.findByClassIdAndDeletedFalse(3L)).thenReturn(List.of(relation(3L,31L)));
        when(userRepository.findAllById(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(student));
        List<Map<String, Object>> studentStats = controller.getStudentStats("Bearer user-7", 3L).getData();
        assertThat(studentStats).hasSize(1);
        assertThat(studentStats.get(0)).containsEntry("risk", "risk").containsEntry("studentNo", "s031");

        assertThatThrownBy(() -> controller.getCourseStats("bad-token")).isInstanceOf(BusinessException.class);
        assertThat(controller.getCourseStats("Bearer user-7").getData())
                .extracting(item -> item.get("name"))
                .contains("Blank", "Invalid");
    }

    private Object invokePrivate(Object target, String methodName, Class<?>[] parameterTypes, Object... args)
            throws Exception {
        Method method = target.getClass().getDeclaredMethod(methodName, parameterTypes);
        method.setAccessible(true);
        return method.invoke(target, args);
    }

    private TeachingClass teachingClass(Long id, Long teacherId, String name, String classType) {
        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(id);
        teachingClass.setTeacherId(teacherId);
        teachingClass.setClassName(name);
        teachingClass.setSemester("2026 Spring");
        teachingClass.setCourseInfoJson("{\"courseName\":\"Python\",\"courseCode\":\"PY101\"}");
        teachingClass.setStatus("OPEN");
        teachingClass.setInviteCode("ABC123");
        teachingClass.setClassType(classType);
        teachingClass.setCreatedAt(LocalDateTime.now());
        return teachingClass;
    }

    private TeachingClass deletedClass(Long id, Long teacherId) {
        TeachingClass teachingClass = teachingClass(id, teacherId, "Deleted", "COURSE");
        teachingClass.setDeleted(true);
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

    private CourseVideo video(Long id, Long classId, String title, Integer duration, Integer sortOrder) {
        CourseVideo video = new CourseVideo();
        video.setId(id);
        video.setClassId(classId);
        video.setTitle(title);
        video.setDescription(title + " description");
        video.setChapterTitle("Chapter");
        video.setFileUrl("/videos/" + id);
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
        task.setCreatorId(7L);
        task.setTaskTitle(title);
        task.setTaskType("HOMEWORK");
        task.setDescription(title + " description");
        task.setDeadlineAt(deadline);
        task.setSubmitMethod("TEXT");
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

    private Question question(Long id, Long classId, String type, String difficulty) {
        Question question = new Question();
        question.setId(id);
        question.setClassId(classId);
        question.setQuestionType(type);
        question.setDifficulty(difficulty);
        question.setStem("Stem " + id);
        question.setScore(BigDecimal.ONE);
        return question;
    }

    private KbUser kbUser(Long id, String username, String type) {
        KbUser user = new KbUser();
        user.setId(id);
        user.setUsername(username);
        user.setRealName(username);
        user.setUserType(type);
        user.setEmail(username + "@example.com");
        user.setAvatarUrl("");
        user.setStatus("ENABLED");
        return user;
    }

    private KbStudentProfile kbStudentProfile(Long userId) {
        KbStudentProfile profile = new KbStudentProfile();
        profile.setUserId(userId);
        profile.setSchool(null);
        profile.setStudentNo(null);
        profile.setDepartment(null);
        profile.setGrade(null);
        profile.setMajor(null);
        return profile;
    }

    private KbUserController.LoginRequest login(String username, String password) {
        KbUserController.LoginRequest request = new KbUserController.LoginRequest();
        request.username = username;
        request.password = password;
        return request;
    }
}
