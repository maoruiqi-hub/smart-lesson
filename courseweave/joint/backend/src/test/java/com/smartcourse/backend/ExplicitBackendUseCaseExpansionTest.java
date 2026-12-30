package com.smartcourse.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.dto.ApiRequests.AddClassStudentRequest;
import com.smartcourse.backend.dto.ApiRequests.AiReviewRequest;
import com.smartcourse.backend.dto.ApiRequests.ChangePasswordRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateClassRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateKnowledgeEdgeRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateKnowledgeNodeRequest;
import com.smartcourse.backend.dto.ApiRequests.CreatePaperRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateQaMeetingRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateQaMessageRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateQaQuestionRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateQuestionRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateResourceRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateTaskRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateTeacherStudentRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateVideoLogRequest;
import com.smartcourse.backend.dto.ApiRequests.ExamAnswer;
import com.smartcourse.backend.dto.ApiRequests.FileUploadResponse;
import com.smartcourse.backend.dto.ApiRequests.GeneratePaperRequest;
import com.smartcourse.backend.dto.ApiRequests.GradeSubmissionRequest;
import com.smartcourse.backend.dto.ApiRequests.JoinClassRequest;
import com.smartcourse.backend.dto.ApiRequests.KnowledgeExtractRequest;
import com.smartcourse.backend.dto.ApiRequests.LoginRequest;
import com.smartcourse.backend.dto.ApiRequests.PaperQuestionItem;
import com.smartcourse.backend.dto.ApiRequests.RecommendationRequest;
import com.smartcourse.backend.dto.ApiRequests.RegisterRequest;
import com.smartcourse.backend.dto.ApiRequests.ResetPasswordRequest;
import com.smartcourse.backend.dto.ApiRequests.SendVerificationCodeRequest;
import com.smartcourse.backend.dto.ApiRequests.SubmitExamRequest;
import com.smartcourse.backend.dto.ApiRequests.SubmitTaskRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateClassRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateKnowledgeEdgeRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateKnowledgeNodeRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateProfileRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateQaStatusRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateQuestionRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateResourceRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateTaskRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateTeacherStudentRequest;
import com.smartcourse.backend.dto.WsMessage;
import com.smartcourse.backend.entity.AiResult;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.CourseResource;
import com.smartcourse.backend.entity.CourseVideo;
import com.smartcourse.backend.entity.ExamAttempt;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.entity.GradeItem;
import com.smartcourse.backend.entity.KnowledgeEdge;
import com.smartcourse.backend.entity.KnowledgeNode;
import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.entity.Message;
import com.smartcourse.backend.entity.Notification;
import com.smartcourse.backend.entity.QaMeeting;
import com.smartcourse.backend.entity.QaMessage;
import com.smartcourse.backend.entity.QaQuestion;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.entity.QuestionKnowledge;
import com.smartcourse.backend.entity.StudentProfile;
import com.smartcourse.backend.entity.TaskSubmission;
import com.smartcourse.backend.entity.TeacherProfile;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.entity.VideoLearningLog;
import com.smartcourse.backend.kingbase.entity.KbLearningTask;
import com.smartcourse.backend.kingbase.entity.KbStudentProfile;
import com.smartcourse.backend.kingbase.entity.KbTaskSubmission;
import com.smartcourse.backend.kingbase.entity.KbTeacherProfile;
import com.smartcourse.backend.kingbase.entity.KbUser;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExplicitBackendUseCaseExpansionTest {

    private static final LocalDate SAMPLE_DATE = LocalDate.of(2026, 7, 2);
    private static final LocalDateTime SAMPLE_TIME = LocalDateTime.of(2026, 7, 2, 9, 30);
    private static final BigDecimal SCORE = new BigDecimal("88.50");

    @Test
    void normalApiResponseSuccessWithData() {
        ApiResponse<String> response = ApiResponse.success("ok");

        assertThat(response.getCode()).isEqualTo(200);
        assertThat(response.getData()).isEqualTo("ok");
    }

    @Test
    void normalApiResponseSuccessWithoutData() {
        ApiResponse<Void> response = ApiResponse.success();

        assertThat(response.getCode()).isEqualTo(200);
        assertThat(response.getMessage()).isEqualTo("success");
    }

    @Test
    void exceptionApiResponseErrorCode() {
        ApiResponse<Void> response = ApiResponse.error(409, "duplicate");

        assertThat(response.getCode()).isEqualTo(409);
        assertThat(response.getMessage()).isEqualTo("duplicate");
    }

    @Test
    void boundaryApiResponseSuccessWithNullData() {
        ApiResponse<Object> response = ApiResponse.success(null);

        assertThat(response.getCode()).isEqualTo(200);
        assertThat(response.getData()).isNull();
    }

    @Test
    void normalPageResultConstructor() {
        PageResult<String> page = new PageResult<>(List.of("a"), 1, 10, 1L);

        assertThat(page.getRecords()).containsExactly("a");
        assertThat(page.getPage()).isEqualTo(1);
    }

    @Test
    void normalPageResultSetRecords() {
        PageResult<String> page = new PageResult<>(List.of(), 1, 10, 0L);

        page.setRecords(List.of("updated"));

        assertThat(page.getRecords()).containsExactly("updated");
    }

    @Test
    void normalPageResultSetPage() {
        PageResult<String> page = new PageResult<>(List.of(), 1, 10, 0L);

        page.setPage(3);

        assertThat(page.getPage()).isEqualTo(3);
    }

    @Test
    void normalPageResultSetPageSize() {
        PageResult<String> page = new PageResult<>(List.of(), 1, 10, 0L);

        page.setPageSize(50);

        assertThat(page.getPageSize()).isEqualTo(50);
    }

    @Test
    void normalPageResultSetTotal() {
        PageResult<String> page = new PageResult<>(List.of(), 1, 10, 0L);

        page.setTotal(99L);

        assertThat(page.getTotal()).isEqualTo(99L);
    }

    @Test
    void boundaryPageResultEmptyRecords() {
        PageResult<String> page = new PageResult<>(List.of(), 1, 10, 0L);

        assertThat(page.getRecords()).isEmpty();
        assertThat(page.getTotal()).isZero();
    }

    @Test
    void boundaryPageResultZeroPage() {
        PageResult<String> page = new PageResult<>(List.of(), 0, 0, 0L);

        assertThat(page.getPage()).isZero();
        assertThat(page.getPageSize()).isZero();
    }

    @Test
    void exceptionBusinessExceptionMessage() {
        BusinessException exception = new BusinessException(400, "bad request");

        assertThat(exception).hasMessage("bad request");
    }

    @Test
    void exceptionBusinessExceptionCode() {
        BusinessException exception = new BusinessException(422, "invalid");

        assertThat(exception.getCode()).isEqualTo(422);
    }

    @Test
    void normalWsJoinFactory() {
        WsMessage message = WsMessage.join(1L, 2L, "STUDENT", "Alice");

        assertThat(message.getType()).isEqualTo(WsMessage.MessageType.JOIN);
        assertThat(message.getSenderName()).isEqualTo("Alice");
    }

    @Test
    void normalWsLeaveFactory() {
        WsMessage message = WsMessage.leave(1L, 2L, "TEACHER", "Bob");

        assertThat(message.getType()).isEqualTo(WsMessage.MessageType.LEAVE);
        assertThat(message.getSenderType()).isEqualTo("TEACHER");
    }

    @Test
    void normalWsChatFactory() {
        WsMessage message = WsMessage.chat(1L, 2L, "STUDENT", "Alice", "hello");

        assertThat(message.getType()).isEqualTo(WsMessage.MessageType.CHAT);
        assertThat(message.getContent()).isEqualTo("hello");
    }

    @Test
    void normalWsEndFactory() {
        WsMessage message = WsMessage.end(1L);

        assertThat(message.getType()).isEqualTo(WsMessage.MessageType.END);
        assertThat(message.getMeetingId()).isEqualTo(1L);
    }

    @Test
    void boundaryWsManualData() {
        WsMessage message = new WsMessage();
        Map<String, Object> payload = Map.of("sdp", "offer");

        message.setData(payload);

        assertThat(message.getData()).isSameAs(payload);
    }

    @Test
    void boundaryWsManualTimestamp() {
        WsMessage message = new WsMessage();

        message.setTimestamp(0L);

        assertThat(message.getTimestamp()).isZero();
    }

    @Test
    void normalAiKnowledgeGraphDraftHoldsNodesAndEdges() {
        AiKnowledgeGraphDraft draft = new AiKnowledgeGraphDraft(
                List.of(new AiKnowledgeGraphDraft.Node("Root", "N1", "desc", "EASY", 1, null)),
                List.of(new AiKnowledgeGraphDraft.Edge("N1", "N2", "RELATED", 1))
        );

        assertThat(draft.nodes()).hasSize(1);
        assertThat(draft.edges()).hasSize(1);
    }

    @Test
    void normalAiKnowledgeGraphNodeFields() {
        AiKnowledgeGraphDraft.Node node = new AiKnowledgeGraphDraft.Node("Root", "N1", "desc", "EASY", 1, null);

        assertThat(node.name()).isEqualTo("Root");
        assertThat(node.parentCode()).isNull();
    }

    @Test
    void normalAiKnowledgeGraphEdgeFields() {
        AiKnowledgeGraphDraft.Edge edge = new AiKnowledgeGraphDraft.Edge("N1", "N2", "RELATED", 1);

        assertThat(edge.sourceCode()).isEqualTo("N1");
        assertThat(edge.weight()).isEqualTo(1);
    }

    @Test
    void normalSendVerificationCodeRequest() {
        SendVerificationCodeRequest request = new SendVerificationCodeRequest("a@example.com", "REGISTER");

        assertThat(request.email()).isEqualTo("a@example.com");
    }

    @Test
    void boundarySendVerificationCodeBlankPurpose() {
        SendVerificationCodeRequest request = new SendVerificationCodeRequest("a@example.com", "");

        assertThat(request.purpose()).isEmpty();
    }

    @Test
    void normalLoginRequest() {
        LoginRequest request = new LoginRequest("alice", "pw");

        assertThat(request.username()).isEqualTo("alice");
    }

    @Test
    void boundaryLoginRequestBlankPassword() {
        LoginRequest request = new LoginRequest("alice", "");

        assertThat(request.password()).isEmpty();
    }

    @Test
    void normalRegisterStudentRequest() {
        RegisterRequest request = new RegisterRequest("STUDENT", "NEU", "s001", null, "s@example.com", "482910", "pw", "pw", "Alice");

        assertThat(request.studentNo()).isEqualTo("s001");
        assertThat(request.teacherNo()).isNull();
    }

    @Test
    void normalRegisterTeacherRequest() {
        RegisterRequest request = new RegisterRequest("TEACHER", "NEU", null, "t001", "t@example.com", "482910", "pw", "pw", "Bob");

        assertThat(request.teacherNo()).isEqualTo("t001");
        assertThat(request.studentNo()).isNull();
    }

    @Test
    void boundaryRegisterRequestNullOptionalName() {
        RegisterRequest request = new RegisterRequest("STUDENT", "NEU", "s002", null, "s2@example.com", "482910", "pw", "pw", null);

        assertThat(request.realName()).isNull();
    }

    @Test
    void exceptionRegisterRequestMismatchedPasswordsCaptured() {
        RegisterRequest request = new RegisterRequest("STUDENT", "NEU", "s003", null, "s3@example.com", "482910", "pw", "other", null);

        assertThat(request.password()).isNotEqualTo(request.confirmPassword());
    }

    @Test
    void normalCreateClassRequest() {
        CreateClassRequest request = new CreateClassRequest(1L, "Class A", "2026", "Python", "C01", "Software", 3, 48, "Exam", "Teacher", "Java", "Book", "Desc", "/cover.png", SAMPLE_DATE, SAMPLE_DATE.plusDays(1));

        assertThat(request.className()).isEqualTo("Class A");
    }

    @Test
    void boundaryCreateClassRequestDates() {
        CreateClassRequest request = new CreateClassRequest(1L, "Class B", "2026", "Python", null, null, null, null, null, null, null, null, null, null, SAMPLE_DATE, SAMPLE_DATE);

        assertThat(request.startDate()).isEqualTo(request.endDate());
    }

    @Test
    void normalAddClassStudentRequest() {
        AddClassStudentRequest request = new AddClassStudentRequest(5L, null);

        assertThat(request.studentId()).isEqualTo(5L);
    }

    @Test
    void normalJoinClassRequest() {
        JoinClassRequest request = new JoinClassRequest("ABC123");

        assertThat(request.inviteCode()).isEqualTo("ABC123");
    }

    @Test
    void normalCreateQaQuestionRequest() {
        CreateQaQuestionRequest request = new CreateQaQuestionRequest(1L, "Title", "Content");

        assertThat(request.title()).isEqualTo("Title");
    }

    @Test
    void normalCreateQaMessageRequest() {
        CreateQaMessageRequest request = new CreateQaMessageRequest("answer");

        assertThat(request.content()).isEqualTo("answer");
    }

    @Test
    void normalCreateQaMeetingRequest() {
        CreateQaMeetingRequest request = new CreateQaMeetingRequest("Topic", "Desc", SAMPLE_TIME);

        assertThat(request.scheduledAt()).isEqualTo(SAMPLE_TIME);
    }

    @Test
    void boundaryCreateQaMeetingRequestNullDescription() {
        CreateQaMeetingRequest request = new CreateQaMeetingRequest("Topic", null, SAMPLE_TIME);

        assertThat(request.description()).isNull();
    }

    @Test
    void normalUpdateQaStatusRequest() {
        UpdateQaStatusRequest request = new UpdateQaStatusRequest("COMPLETED");

        assertThat(request.status()).isEqualTo("COMPLETED");
    }

    @Test
    void normalCreateResourceRequest() {
        CreateResourceRequest request = new CreateResourceRequest(1L, 2L, "Resource", "PDF", "/r.pdf", "r.pdf", 100L, "application/pdf", 60, List.of(1L), true);

        assertThat(request.knowledgeNodeIds()).containsExactly(1L);
    }

    @Test
    void boundaryCreateResourceRequestNoOptionalValues() {
        CreateResourceRequest request = new CreateResourceRequest(1L, 2L, "Resource", "LINK", "/r", "r", null, null, null, null, null);

        assertThat(request.fileSize()).isNull();
        assertThat(request.downloadEnabled()).isNull();
    }

    @Test
    void normalCreateVideoLogRequest() {
        CreateVideoLogRequest request = new CreateVideoLogRequest(1L, 2L, 0, 30, 30, "PLAY", "session");

        assertThat(request.watchedSeconds()).isEqualTo(30);
    }

    @Test
    void normalCreateTaskRequest() {
        CreateTaskRequest request = new CreateTaskRequest(1L, 3L, 2L, "Task", "HOMEWORK", "Desc", List.of(1L), List.of(2L), 4L, SAMPLE_TIME, SAMPLE_TIME.plusDays(1), "TEXT", SCORE, "Daily", true, "PUBLISHED");

        assertThat(request.resourceIds()).containsExactly(1L);
    }

    @Test
    void boundaryCreateTaskRequestDraftDefaults() {
        CreateTaskRequest request = new CreateTaskRequest(1L, null, 2L, "Task", "HOMEWORK", null, null, null, null, null, null, null, null, null, null, "DRAFT");

        assertThat(request.description()).isNull();
        assertThat(request.status()).isEqualTo("DRAFT");
    }

    @Test
    void normalSubmitTaskRequest() {
        SubmitTaskRequest request = new SubmitTaskRequest(2L, "answer", "/a.txt", "a.txt");

        assertThat(request.submitFileName()).isEqualTo("a.txt");
    }

    @Test
    void boundarySubmitTaskTextOnly() {
        SubmitTaskRequest request = new SubmitTaskRequest(2L, "answer", null, null);

        assertThat(request.submitFileUrl()).isNull();
    }

    @Test
    void normalGradeSubmissionRequest() {
        GradeSubmissionRequest request = new GradeSubmissionRequest(SCORE, "good", 1L);

        assertThat(request.score()).isEqualByComparingTo("88.50");
    }

    @Test
    void normalCreateQuestionRequest() {
        CreateQuestionRequest request = new CreateQuestionRequest(1L, 3L, "SINGLE", "1+1", List.of("A.2"), "A", "analysis", "EASY", new BigDecimal("5"), null, null, List.of(1L), 2L);

        assertThat(request.options()).containsExactly("A.2");
    }

    @Test
    void boundaryCreateQuestionCodingFields() {
        CreateQuestionRequest request = new CreateQuestionRequest(1L, null, "CODING", "print", null, "code", null, "HARD", new BigDecimal("10"), "python", "[]", List.of(), 2L);

        assertThat(request.options()).isNull();
        assertThat(request.knowledgeNodeIds()).isEmpty();
    }

    @Test
    void normalGeneratePaperRequest() {
        GeneratePaperRequest request = new GeneratePaperRequest(1L, "Paper", "RANDOM", new BigDecimal("100"), 60, 10, 5, 3, 2, 1, List.of(1L), new BigDecimal("0.4"), new BigDecimal("0.4"), new BigDecimal("0.2"), 2L);

        assertThat(request.singleCount()).isEqualTo(10);
    }

    @Test
    void boundaryGeneratePaperZeroCounts() {
        GeneratePaperRequest request = new GeneratePaperRequest(1L, "Paper", "RANDOM", BigDecimal.ZERO, 0, 0, 0, 0, 0, 0, List.of(), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 2L);

        assertThat(request.totalScore()).isEqualByComparingTo("0");
    }

    @Test
    void normalSubmitExamRequest() {
        SubmitExamRequest request = new SubmitExamRequest(1L, 2L, List.of(new ExamAnswer(3L, "A")));

        assertThat(request.answers()).hasSize(1);
    }

    @Test
    void normalExamAnswer() {
        ExamAnswer answer = new ExamAnswer(3L, "A");

        assertThat(answer.questionId()).isEqualTo(3L);
    }

    @Test
    void normalCreateKnowledgeNodeRequest() {
        CreateKnowledgeNodeRequest request = new CreateKnowledgeNodeRequest(1L, 2L, "Node", "N1", "Desc", "EASY", 1, null);

        assertThat(request.nodeCode()).isEqualTo("N1");
    }

    @Test
    void normalCreateKnowledgeEdgeRequest() {
        CreateKnowledgeEdgeRequest request = new CreateKnowledgeEdgeRequest(1L, 2L, "RELATED", BigDecimal.ONE);

        assertThat(request.weight()).isEqualByComparingTo("1");
    }

    @Test
    void normalKnowledgeExtractRequest() {
        KnowledgeExtractRequest request = new KnowledgeExtractRequest(10L);

        assertThat(request.resourceId()).isEqualTo(10L);
    }

    @Test
    void normalRecommendationRequest() {
        RecommendationRequest request = new RecommendationRequest(1L, 2L);

        assertThat(request.studentId()).isEqualTo(2L);
    }

    @Test
    void normalAiReviewRequest() {
        AiReviewRequest request = new AiReviewRequest("SUBMISSION", 9L);

        assertThat(request.targetId()).isEqualTo(9L);
    }

    @Test
    void normalChangePasswordRequest() {
        ChangePasswordRequest request = new ChangePasswordRequest("old", "new", "new");

        assertThat(request.newPassword()).isEqualTo(request.confirmPassword());
    }

    @Test
    void exceptionChangePasswordRequestMismatchCaptured() {
        ChangePasswordRequest request = new ChangePasswordRequest("old", "new", "other");

        assertThat(request.newPassword()).isNotEqualTo(request.confirmPassword());
    }

    @Test
    void normalResetPasswordRequest() {
        ResetPasswordRequest request = new ResetPasswordRequest("a@example.com", "482910", "new", "new");

        assertThat(request.email()).isEqualTo("a@example.com");
    }

    @Test
    void normalUpdateProfileRequest() {
        UpdateProfileRequest request = new UpdateProfileRequest("Alice", "a@example.com", "482910", "/a.png", "NEU", "Software", "2026");

        assertThat(request.realName()).isEqualTo("Alice");
    }

    @Test
    void normalUpdateTeacherStudentRequest() {
        UpdateTeacherStudentRequest request = new UpdateTeacherStudentRequest("Alice", "a@example.com", "NEU", "Software", "CS");

        assertThat(request.major()).isEqualTo("CS");
    }

    @Test
    void normalCreateTeacherStudentRequest() {
        CreateTeacherStudentRequest request = new CreateTeacherStudentRequest("Alice", "s001", "a@example.com", "NEU", "Software", "CS", 1L, "482910");

        assertThat(request.classId()).isEqualTo(1L);
    }

    @Test
    void normalUpdateClassRequest() {
        UpdateClassRequest request = new UpdateClassRequest("Class", "2026", "Python", "C01", "Software", 3, 48, "Exam", "Teacher", "Java", "Book", "Desc", "/cover.png", List.of(Map.of("id", 1)), SAMPLE_DATE, SAMPLE_DATE.plusDays(1));

        assertThat(request.catalogNodes()).hasSize(1);
    }

    @Test
    void normalUpdateResourceRequest() {
        UpdateResourceRequest request = new UpdateResourceRequest("Resource", "PDF", 3L, "/r.pdf", "r.pdf", 100L, "application/pdf", 30, List.of(1L), false);

        assertThat(request.downloadEnabled()).isFalse();
    }

    @Test
    void normalUpdateTaskRequest() {
        UpdateTaskRequest request = new UpdateTaskRequest(3L, "Task", "HOMEWORK", "Desc", List.of(1L), List.of(2L), 4L, SAMPLE_TIME, SAMPLE_TIME.plusDays(1), "TEXT", SCORE, "Daily", true, "PUBLISHED");

        assertThat(request.allowLateSubmit()).isTrue();
    }

    @Test
    void normalUpdateQuestionRequest() {
        UpdateQuestionRequest request = new UpdateQuestionRequest(3L, "SINGLE", "1+1", List.of("A.2"), "A", "Analysis", "EASY", new BigDecimal("5"), null, null, List.of(1L));

        assertThat(request.stem()).isEqualTo("1+1");
    }

    @Test
    void normalUpdateKnowledgeNodeRequest() {
        UpdateKnowledgeNodeRequest request = new UpdateKnowledgeNodeRequest(1L, 2L, "Node", "N1", "Desc", "EASY", 1, null);

        assertThat(request.nodeName()).isEqualTo("Node");
    }

    @Test
    void normalUpdateKnowledgeEdgeRequest() {
        UpdateKnowledgeEdgeRequest request = new UpdateKnowledgeEdgeRequest("RELATED", BigDecimal.ONE);

        assertThat(request.relationType()).isEqualTo("RELATED");
    }

    @Test
    void normalCreatePaperRequest() {
        CreatePaperRequest request = new CreatePaperRequest(1L, "Paper", new BigDecimal("100"), 60, "MANUAL", List.of(new PaperQuestionItem(1L, new BigDecimal("5"), 1)), 2L);

        assertThat(request.questions()).hasSize(1);
    }

    @Test
    void normalPaperQuestionItem() {
        PaperQuestionItem item = new PaperQuestionItem(1L, new BigDecimal("5"), 1);

        assertThat(item.sortOrder()).isEqualTo(1);
    }

    @Test
    void normalFileUploadResponse() {
        FileUploadResponse response = new FileUploadResponse("/file.pdf", "file.pdf", 100L, "application/pdf");

        assertThat(response.fileName()).isEqualTo("file.pdf");
    }

    @Test
    void normalUserUsernameProperty() {
        assertBeanProperty(User.class, "username", "student001");
    }

    @Test
    void normalUserPasswordHashProperty() {
        assertBeanProperty(User.class, "passwordHash", "hash");
    }

    @Test
    void normalUserRealNameProperty() {
        assertBeanProperty(User.class, "realName", "Alice");
    }

    @Test
    void normalUserUserTypeProperty() {
        assertBeanProperty(User.class, "userType", "STUDENT");
    }

    @Test
    void normalUserEmailProperty() {
        assertBeanProperty(User.class, "email", "student@example.com");
    }

    @Test
    void boundaryUserAvatarUrlBlankProperty() {
        assertBeanProperty(User.class, "avatarUrl", "");
    }

    @Test
    void normalUserStatusProperty() {
        assertBeanProperty(User.class, "status", "ENABLED");
    }

    @Test
    void normalUserLastLoginAtProperty() {
        assertBeanProperty(User.class, "lastLoginAt", SAMPLE_TIME);
    }

    @Test
    void normalUserIdProperty() {
        assertBeanProperty(User.class, "id", 1L);
    }

    @Test
    void boundaryUserDeletedFalseProperty() {
        assertBeanProperty(User.class, "deleted", false);
    }

    @Test
    void normalStudentProfileUserIdProperty() {
        assertBeanProperty(StudentProfile.class, "userId", 2L);
    }

    @Test
    void normalStudentProfileSchoolProperty() {
        assertBeanProperty(StudentProfile.class, "school", "NEU");
    }

    @Test
    void normalStudentProfileStudentNoProperty() {
        assertBeanProperty(StudentProfile.class, "studentNo", "s001");
    }

    @Test
    void normalStudentProfileDepartmentProperty() {
        assertBeanProperty(StudentProfile.class, "department", "Software");
    }

    @Test
    void boundaryStudentProfileGradeBlankProperty() {
        assertBeanProperty(StudentProfile.class, "grade", "");
    }

    @Test
    void normalStudentProfileMajorProperty() {
        assertBeanProperty(StudentProfile.class, "major", "CS");
    }

    @Test
    void normalTeacherProfileUserIdProperty() {
        assertBeanProperty(TeacherProfile.class, "userId", 3L);
    }

    @Test
    void normalTeacherProfileSchoolProperty() {
        assertBeanProperty(TeacherProfile.class, "school", "NEU");
    }

    @Test
    void normalTeacherProfileTeacherNoProperty() {
        assertBeanProperty(TeacherProfile.class, "teacherNo", "t001");
    }

    @Test
    void normalTeacherProfileDepartmentProperty() {
        assertBeanProperty(TeacherProfile.class, "department", "Software");
    }

    @Test
    void normalTeacherProfileTitleProperty() {
        assertBeanProperty(TeacherProfile.class, "title", "Professor");
    }

    @Test
    void normalTeachingClassTeacherIdProperty() {
        assertBeanProperty(TeachingClass.class, "teacherId", 3L);
    }

    @Test
    void normalTeachingClassClassNameProperty() {
        assertBeanProperty(TeachingClass.class, "className", "Class A");
    }

    @Test
    void normalTeachingClassSemesterProperty() {
        assertBeanProperty(TeachingClass.class, "semester", "2026 Spring");
    }

    @Test
    void normalTeachingClassCourseInfoJsonProperty() {
        assertBeanProperty(TeachingClass.class, "courseInfoJson", "{\"courseName\":\"Python\"}");
    }

    @Test
    void boundaryTeachingClassSameStartDateProperty() {
        assertBeanProperty(TeachingClass.class, "startDate", SAMPLE_DATE);
    }

    @Test
    void boundaryTeachingClassSameEndDateProperty() {
        assertBeanProperty(TeachingClass.class, "endDate", SAMPLE_DATE);
    }

    @Test
    void normalTeachingClassStatusProperty() {
        assertBeanProperty(TeachingClass.class, "status", "OPEN");
    }

    @Test
    void normalTeachingClassInviteCodeProperty() {
        assertBeanProperty(TeachingClass.class, "inviteCode", "ABC123");
    }

    @Test
    void normalTeachingClassClassTypeProperty() {
        assertBeanProperty(TeachingClass.class, "classType", "COURSE");
    }

    @Test
    void normalClassStudentClassIdProperty() {
        assertBeanProperty(ClassStudent.class, "classId", 1L);
    }

    @Test
    void normalClassStudentStudentIdProperty() {
        assertBeanProperty(ClassStudent.class, "studentId", 2L);
    }

    @Test
    void normalClassStudentJoinedAtProperty() {
        assertBeanProperty(ClassStudent.class, "joinedAt", SAMPLE_TIME);
    }

    @Test
    void normalClassStudentStatusProperty() {
        assertBeanProperty(ClassStudent.class, "status", "ACTIVE");
    }

    @Test
    void normalLearningTaskClassIdProperty() {
        assertBeanProperty(LearningTask.class, "classId", 1L);
    }

    @Test
    void normalLearningTaskCreatorIdProperty() {
        assertBeanProperty(LearningTask.class, "creatorId", 3L);
    }

    @Test
    void normalLearningTaskTitleProperty() {
        assertBeanProperty(LearningTask.class, "taskTitle", "Task");
    }

    @Test
    void normalLearningTaskTypeProperty() {
        assertBeanProperty(LearningTask.class, "taskType", "HOMEWORK");
    }

    @Test
    void boundaryLearningTaskDescriptionBlankProperty() {
        assertBeanProperty(LearningTask.class, "description", "");
    }

    @Test
    void normalLearningTaskResourceIdsJsonProperty() {
        assertBeanProperty(LearningTask.class, "resourceIdsJson", "[1,2]");
    }

    @Test
    void normalLearningTaskKnowledgeNodeIdsJsonProperty() {
        assertBeanProperty(LearningTask.class, "knowledgeNodeIdsJson", "[3,4]");
    }

    @Test
    void normalLearningTaskStartAtProperty() {
        assertBeanProperty(LearningTask.class, "startAt", SAMPLE_TIME);
    }

    @Test
    void normalLearningTaskDeadlineAtProperty() {
        assertBeanProperty(LearningTask.class, "deadlineAt", SAMPLE_TIME.plusDays(1));
    }

    @Test
    void normalLearningTaskSubmitMethodProperty() {
        assertBeanProperty(LearningTask.class, "submitMethod", "TEXT");
    }

    @Test
    void boundaryLearningTaskTotalScoreZeroProperty() {
        assertBeanProperty(LearningTask.class, "totalScore", BigDecimal.ZERO);
    }

    @Test
    void normalLearningTaskAllowLateSubmitProperty() {
        assertBeanProperty(LearningTask.class, "allowLateSubmit", true);
    }

    @Test
    void normalLearningTaskStatusProperty() {
        assertBeanProperty(LearningTask.class, "status", "PUBLISHED");
    }

    @Test
    void normalTaskSubmissionTaskIdProperty() {
        assertBeanProperty(TaskSubmission.class, "taskId", 1L);
    }

    @Test
    void normalTaskSubmissionStudentIdProperty() {
        assertBeanProperty(TaskSubmission.class, "studentId", 2L);
    }

    @Test
    void boundaryTaskSubmissionSubmitTextBlankProperty() {
        assertBeanProperty(TaskSubmission.class, "submitText", "");
    }

    @Test
    void normalTaskSubmissionSubmitFileUrlProperty() {
        assertBeanProperty(TaskSubmission.class, "submitFileUrl", "/a.txt");
    }

    @Test
    void normalTaskSubmissionSubmitFileNameProperty() {
        assertBeanProperty(TaskSubmission.class, "submitFileName", "a.txt");
    }

    @Test
    void normalTaskSubmissionExtraJsonProperty() {
        assertBeanProperty(TaskSubmission.class, "submitExtraJson", "{}");
    }

    @Test
    void normalTaskSubmissionSubmitAtProperty() {
        assertBeanProperty(TaskSubmission.class, "submitAt", SAMPLE_TIME);
    }

    @Test
    void normalTaskSubmissionStatusProperty() {
        assertBeanProperty(TaskSubmission.class, "status", "SUBMITTED");
    }

    @Test
    void boundaryTaskSubmissionScoreZeroProperty() {
        assertBeanProperty(TaskSubmission.class, "score", BigDecimal.ZERO);
    }

    @Test
    void normalTaskSubmissionTeacherCommentProperty() {
        assertBeanProperty(TaskSubmission.class, "teacherComment", "good");
    }

    @Test
    void normalTaskSubmissionGradedByProperty() {
        assertBeanProperty(TaskSubmission.class, "gradedBy", 3L);
    }

    @Test
    void normalTaskSubmissionAiResultIdProperty() {
        assertBeanProperty(TaskSubmission.class, "aiResultId", 9L);
    }

    @Test
    void normalCourseResourceClassIdProperty() {
        assertBeanProperty(CourseResource.class, "classId", 1L);
    }

    @Test
    void normalCourseResourceUploaderIdProperty() {
        assertBeanProperty(CourseResource.class, "uploaderId", 3L);
    }

    @Test
    void normalCourseResourceTitleProperty() {
        assertBeanProperty(CourseResource.class, "resourceTitle", "Guide");
    }

    @Test
    void normalCourseResourceTypeProperty() {
        assertBeanProperty(CourseResource.class, "resourceType", "PDF");
    }

    @Test
    void normalCourseResourceFileUrlProperty() {
        assertBeanProperty(CourseResource.class, "fileUrl", "/guide.pdf");
    }

    @Test
    void normalCourseResourceFileNameProperty() {
        assertBeanProperty(CourseResource.class, "fileName", "guide.pdf");
    }

    @Test
    void boundaryCourseResourceFileSizeZeroProperty() {
        assertBeanProperty(CourseResource.class, "fileSize", 0L);
    }

    @Test
    void normalCourseResourceMimeTypeProperty() {
        assertBeanProperty(CourseResource.class, "mimeType", "application/pdf");
    }

    @Test
    void boundaryCourseResourceDurationZeroProperty() {
        assertBeanProperty(CourseResource.class, "durationSeconds", 0);
    }

    @Test
    void normalCourseResourceKnowledgeNodeIdsJsonProperty() {
        assertBeanProperty(CourseResource.class, "knowledgeNodeIdsJson", "[1]");
    }

    @Test
    void normalCourseResourcePreviewStatusProperty() {
        assertBeanProperty(CourseResource.class, "previewStatus", "READY");
    }

    @Test
    void normalCourseResourceDownloadEnabledProperty() {
        assertBeanProperty(CourseResource.class, "downloadEnabled", true);
    }

    @Test
    void normalCourseResourceClassNameProperty() {
        assertBeanProperty(CourseResource.class, "className", "Class A");
    }

    @Test
    void normalCourseResourceUploaderNameProperty() {
        assertBeanProperty(CourseResource.class, "uploaderName", "Teacher");
    }

    @Test
    void normalCourseVideoClassIdProperty() {
        assertBeanProperty(CourseVideo.class, "classId", 1L);
    }

    @Test
    void normalCourseVideoUploaderIdProperty() {
        assertBeanProperty(CourseVideo.class, "uploaderId", 3L);
    }

    @Test
    void normalCourseVideoTitleProperty() {
        assertBeanProperty(CourseVideo.class, "title", "Video");
    }

    @Test
    void normalCourseVideoDescriptionProperty() {
        assertBeanProperty(CourseVideo.class, "description", "Desc");
    }

    @Test
    void normalCourseVideoChapterTitleProperty() {
        assertBeanProperty(CourseVideo.class, "chapterTitle", "Chapter");
    }

    @Test
    void normalCourseVideoFileUrlProperty() {
        assertBeanProperty(CourseVideo.class, "fileUrl", "/v.mp4");
    }

    @Test
    void normalCourseVideoFileNameProperty() {
        assertBeanProperty(CourseVideo.class, "fileName", "v.mp4");
    }

    @Test
    void boundaryCourseVideoFileSizeZeroProperty() {
        assertBeanProperty(CourseVideo.class, "fileSize", 0L);
    }

    @Test
    void normalCourseVideoMimeTypeProperty() {
        assertBeanProperty(CourseVideo.class, "mimeType", "video/mp4");
    }

    @Test
    void boundaryCourseVideoDurationZeroProperty() {
        assertBeanProperty(CourseVideo.class, "durationSeconds", 0);
    }

    @Test
    void normalCourseVideoKnowledgeNodeIdsJsonProperty() {
        assertBeanProperty(CourseVideo.class, "knowledgeNodeIdsJson", "[1]");
    }

    @Test
    void normalCourseVideoSortOrderProperty() {
        assertBeanProperty(CourseVideo.class, "sortOrder", 1);
    }

    @Test
    void normalQuestionClassIdProperty() {
        assertBeanProperty(Question.class, "classId", 1L);
    }

    @Test
    void normalQuestionTypeProperty() {
        assertBeanProperty(Question.class, "questionType", "SINGLE");
    }

    @Test
    void normalQuestionStemProperty() {
        assertBeanProperty(Question.class, "stem", "1+1");
    }

    @Test
    void normalQuestionOptionsJsonProperty() {
        assertBeanProperty(Question.class, "optionsJson", "[\"A\"]");
    }

    @Test
    void normalQuestionAnswerJsonProperty() {
        assertBeanProperty(Question.class, "answerJson", "\"A\"");
    }

    @Test
    void normalQuestionAnalysisProperty() {
        assertBeanProperty(Question.class, "analysis", "analysis");
    }

    @Test
    void normalQuestionDifficultyProperty() {
        assertBeanProperty(Question.class, "difficulty", "EASY");
    }

    @Test
    void boundaryQuestionScoreZeroProperty() {
        assertBeanProperty(Question.class, "score", BigDecimal.ZERO);
    }

    @Test
    void normalQuestionCodingLanguageProperty() {
        assertBeanProperty(Question.class, "codingLanguage", "python");
    }

    @Test
    void normalQuestionJudgeConfigJsonProperty() {
        assertBeanProperty(Question.class, "judgeConfigJson", "[]");
    }

    @Test
    void normalQuestionStatusProperty() {
        assertBeanProperty(Question.class, "status", "ENABLED");
    }

    @Test
    void normalQuestionCreatedByProperty() {
        assertBeanProperty(Question.class, "createdBy", 3L);
    }

    @Test
    void normalQuestionKnowledgeQuestionIdProperty() {
        assertBeanProperty(QuestionKnowledge.class, "questionId", 1L);
    }

    @Test
    void normalQuestionKnowledgeNodeIdProperty() {
        assertBeanProperty(QuestionKnowledge.class, "nodeId", 2L);
    }

    @Test
    void boundaryQuestionKnowledgeRelevanceZeroProperty() {
        assertBeanProperty(QuestionKnowledge.class, "relevance", BigDecimal.ZERO);
    }

    @Test
    void normalExamPaperClassIdProperty() {
        assertBeanProperty(ExamPaper.class, "classId", 1L);
    }

    @Test
    void normalExamPaperTitleProperty() {
        assertBeanProperty(ExamPaper.class, "paperTitle", "Paper");
    }

    @Test
    void normalExamPaperGenerateTypeProperty() {
        assertBeanProperty(ExamPaper.class, "generateType", "MANUAL");
    }

    @Test
    void boundaryExamPaperTotalScoreZeroProperty() {
        assertBeanProperty(ExamPaper.class, "totalScore", BigDecimal.ZERO);
    }

    @Test
    void boundaryExamPaperDurationZeroProperty() {
        assertBeanProperty(ExamPaper.class, "durationMinutes", 0);
    }

    @Test
    void normalExamPaperRuleJsonProperty() {
        assertBeanProperty(ExamPaper.class, "ruleJson", "{}");
    }

    @Test
    void normalExamPaperCreatedByProperty() {
        assertBeanProperty(ExamPaper.class, "createdBy", 3L);
    }

    @Test
    void normalExamPaperQuestionPaperIdProperty() {
        assertBeanProperty(ExamPaperQuestion.class, "paperId", 1L);
    }

    @Test
    void normalExamPaperQuestionQuestionIdProperty() {
        assertBeanProperty(ExamPaperQuestion.class, "questionId", 2L);
    }

    @Test
    void boundaryExamPaperQuestionScoreZeroProperty() {
        assertBeanProperty(ExamPaperQuestion.class, "questionScore", BigDecimal.ZERO);
    }

    @Test
    void normalExamPaperQuestionSortOrderProperty() {
        assertBeanProperty(ExamPaperQuestion.class, "sortOrder", 1);
    }

    @Test
    void normalExamAttemptTaskIdProperty() {
        assertBeanProperty(ExamAttempt.class, "taskId", 1L);
    }

    @Test
    void normalExamAttemptPaperIdProperty() {
        assertBeanProperty(ExamAttempt.class, "paperId", 2L);
    }

    @Test
    void normalExamAttemptStudentIdProperty() {
        assertBeanProperty(ExamAttempt.class, "studentId", 3L);
    }

    @Test
    void normalExamAttemptAnswerJsonProperty() {
        assertBeanProperty(ExamAttempt.class, "answerJson", "{}");
    }

    @Test
    void normalExamAttemptStartedAtProperty() {
        assertBeanProperty(ExamAttempt.class, "startedAt", SAMPLE_TIME);
    }

    @Test
    void normalExamAttemptSubmittedAtProperty() {
        assertBeanProperty(ExamAttempt.class, "submittedAt", SAMPLE_TIME.plusMinutes(30));
    }

    @Test
    void boundaryExamAttemptObjectiveScoreZeroProperty() {
        assertBeanProperty(ExamAttempt.class, "objectiveScore", BigDecimal.ZERO);
    }

    @Test
    void boundaryExamAttemptSubjectiveScoreZeroProperty() {
        assertBeanProperty(ExamAttempt.class, "subjectiveScore", BigDecimal.ZERO);
    }

    @Test
    void boundaryExamAttemptTotalScoreZeroProperty() {
        assertBeanProperty(ExamAttempt.class, "totalScore", BigDecimal.ZERO);
    }

    @Test
    void normalExamAttemptStatusProperty() {
        assertBeanProperty(ExamAttempt.class, "status", "SUBMITTED");
    }

    @Test
    void normalGradeItemClassIdProperty() {
        assertBeanProperty(GradeItem.class, "classId", 1L);
    }

    @Test
    void normalGradeItemStudentIdProperty() {
        assertBeanProperty(GradeItem.class, "studentId", 2L);
    }

    @Test
    void normalGradeItemTaskIdProperty() {
        assertBeanProperty(GradeItem.class, "taskId", 3L);
    }

    @Test
    void normalGradeItemSourceTypeProperty() {
        assertBeanProperty(GradeItem.class, "sourceType", "TASK");
    }

    @Test
    void normalGradeItemSourceIdProperty() {
        assertBeanProperty(GradeItem.class, "sourceId", 4L);
    }

    @Test
    void boundaryGradeItemScoreZeroProperty() {
        assertBeanProperty(GradeItem.class, "score", BigDecimal.ZERO);
    }

    @Test
    void boundaryGradeItemTotalScoreZeroProperty() {
        assertBeanProperty(GradeItem.class, "totalScore", BigDecimal.ZERO);
    }

    @Test
    void normalGradeItemWeightProperty() {
        assertBeanProperty(GradeItem.class, "weight", BigDecimal.ONE);
    }

    @Test
    void normalGradeItemGradedAtProperty() {
        assertBeanProperty(GradeItem.class, "gradedAt", SAMPLE_TIME);
    }

    @Test
    void normalKnowledgeNodeCourseIdProperty() {
        assertBeanProperty(KnowledgeNode.class, "courseId", 1L);
    }

    @Test
    void normalKnowledgeNodeCatalogNodeIdProperty() {
        assertBeanProperty(KnowledgeNode.class, "catalogNodeId", 2L);
    }

    @Test
    void normalKnowledgeNodeNameProperty() {
        assertBeanProperty(KnowledgeNode.class, "nodeName", "Node");
    }

    @Test
    void normalKnowledgeNodeCodeProperty() {
        assertBeanProperty(KnowledgeNode.class, "nodeCode", "N1");
    }

    @Test
    void normalKnowledgeNodeDescriptionProperty() {
        assertBeanProperty(KnowledgeNode.class, "description", "Desc");
    }

    @Test
    void normalKnowledgeNodeDifficultyProperty() {
        assertBeanProperty(KnowledgeNode.class, "difficulty", "EASY");
    }

    @Test
    void boundaryKnowledgeNodeLevelZeroProperty() {
        assertBeanProperty(KnowledgeNode.class, "level", 0);
    }

    @Test
    void boundaryKnowledgeNodeParentIdNullProperty() {
        assertBeanProperty(KnowledgeNode.class, "parentId", null);
    }

    @Test
    void normalKnowledgeNodeSourceTypeProperty() {
        assertBeanProperty(KnowledgeNode.class, "sourceType", "MANUAL");
    }

    @Test
    void normalKnowledgeNodeStatusProperty() {
        assertBeanProperty(KnowledgeNode.class, "status", "CONFIRMED");
    }

    @Test
    void normalKnowledgeEdgeSourceNodeIdProperty() {
        assertBeanProperty(KnowledgeEdge.class, "sourceNodeId", 1L);
    }

    @Test
    void normalKnowledgeEdgeTargetNodeIdProperty() {
        assertBeanProperty(KnowledgeEdge.class, "targetNodeId", 2L);
    }

    @Test
    void normalKnowledgeEdgeRelationTypeProperty() {
        assertBeanProperty(KnowledgeEdge.class, "relationType", "RELATED");
    }

    @Test
    void normalKnowledgeEdgeWeightProperty() {
        assertBeanProperty(KnowledgeEdge.class, "weight", BigDecimal.ONE);
    }

    @Test
    void normalKnowledgeEdgeSourceTypeProperty() {
        assertBeanProperty(KnowledgeEdge.class, "sourceType", "MANUAL");
    }

    @Test
    void normalQaQuestionClassIdProperty() {
        assertBeanProperty(QaQuestion.class, "classId", 1L);
    }

    @Test
    void normalQaQuestionStudentIdProperty() {
        assertBeanProperty(QaQuestion.class, "studentId", 2L);
    }

    @Test
    void normalQaQuestionTeacherIdProperty() {
        assertBeanProperty(QaQuestion.class, "teacherId", 3L);
    }

    @Test
    void normalQaQuestionTitleProperty() {
        assertBeanProperty(QaQuestion.class, "title", "Question");
    }

    @Test
    void normalQaQuestionContentProperty() {
        assertBeanProperty(QaQuestion.class, "content", "Content");
    }

    @Test
    void normalQaQuestionStatusProperty() {
        assertBeanProperty(QaQuestion.class, "status", "OPEN");
    }

    @Test
    void normalQaQuestionClassNameProperty() {
        assertBeanProperty(QaQuestion.class, "className", "Class A");
    }

    @Test
    void normalQaQuestionStudentNameProperty() {
        assertBeanProperty(QaQuestion.class, "studentName", "Alice");
    }

    @Test
    void normalQaQuestionTeacherNameProperty() {
        assertBeanProperty(QaQuestion.class, "teacherName", "Teacher");
    }

    @Test
    void normalQaMessageQuestionIdProperty() {
        assertBeanProperty(QaMessage.class, "questionId", 1L);
    }

    @Test
    void normalQaMessageSenderIdProperty() {
        assertBeanProperty(QaMessage.class, "senderId", 2L);
    }

    @Test
    void normalQaMessageSenderTypeProperty() {
        assertBeanProperty(QaMessage.class, "senderType", "STUDENT");
    }

    @Test
    void normalQaMessageContentProperty() {
        assertBeanProperty(QaMessage.class, "content", "answer");
    }

    @Test
    void normalQaMeetingQuestionIdProperty() {
        assertBeanProperty(QaMeeting.class, "questionId", 1L);
    }

    @Test
    void normalQaMeetingClassIdProperty() {
        assertBeanProperty(QaMeeting.class, "classId", 2L);
    }

    @Test
    void normalQaMeetingStudentIdProperty() {
        assertBeanProperty(QaMeeting.class, "studentId", 3L);
    }

    @Test
    void normalQaMeetingTeacherIdProperty() {
        assertBeanProperty(QaMeeting.class, "teacherId", 4L);
    }

    @Test
    void normalQaMeetingTopicProperty() {
        assertBeanProperty(QaMeeting.class, "topic", "Topic");
    }

    @Test
    void boundaryQaMeetingDescriptionBlankProperty() {
        assertBeanProperty(QaMeeting.class, "description", "");
    }

    @Test
    void normalQaMeetingScheduledAtProperty() {
        assertBeanProperty(QaMeeting.class, "scheduledAt", SAMPLE_TIME);
    }

    @Test
    void normalQaMeetingStatusProperty() {
        assertBeanProperty(QaMeeting.class, "status", "SCHEDULED");
    }

    @Test
    void normalQaMeetingClassNameProperty() {
        assertBeanProperty(QaMeeting.class, "className", "Class A");
    }

    @Test
    void normalQaMeetingStudentNameProperty() {
        assertBeanProperty(QaMeeting.class, "studentName", "Alice");
    }

    @Test
    void normalQaMeetingTeacherNameProperty() {
        assertBeanProperty(QaMeeting.class, "teacherName", "Teacher");
    }

    @Test
    void normalMessageSenderIdProperty() {
        assertBeanProperty(Message.class, "senderId", 1L);
    }

    @Test
    void normalMessageReceiverIdProperty() {
        assertBeanProperty(Message.class, "receiverId", 2L);
    }

    @Test
    void normalMessageContentProperty() {
        assertBeanProperty(Message.class, "content", "hello");
    }

    @Test
    void boundaryMessageIsReadFalseProperty() {
        assertBeanProperty(Message.class, "isRead", false);
    }

    @Test
    void normalNotificationUserIdProperty() {
        assertBeanProperty(Notification.class, "userId", 1L);
    }

    @Test
    void normalNotificationTitleProperty() {
        assertBeanProperty(Notification.class, "title", "Notice");
    }

    @Test
    void normalNotificationContentProperty() {
        assertBeanProperty(Notification.class, "content", "Content");
    }

    @Test
    void normalNotificationTypeProperty() {
        assertBeanProperty(Notification.class, "type", "TASK");
    }

    @Test
    void normalNotificationLinkProperty() {
        assertBeanProperty(Notification.class, "link", "/tasks/1");
    }

    @Test
    void boundaryNotificationIsReadFalseProperty() {
        assertBeanProperty(Notification.class, "isRead", false);
    }

    @Test
    void normalVideoLearningLogVideoIdProperty() {
        assertBeanProperty(VideoLearningLog.class, "videoId", 1L);
    }

    @Test
    void normalVideoLearningLogStudentIdProperty() {
        assertBeanProperty(VideoLearningLog.class, "studentId", 2L);
    }

    @Test
    void boundaryVideoLearningLogPlayStartZeroProperty() {
        assertBeanProperty(VideoLearningLog.class, "playStartSecond", 0);
    }

    @Test
    void normalVideoLearningLogPlayEndProperty() {
        assertBeanProperty(VideoLearningLog.class, "playEndSecond", 30);
    }

    @Test
    void normalVideoLearningLogWatchedSecondsProperty() {
        assertBeanProperty(VideoLearningLog.class, "watchedSeconds", 30);
    }

    @Test
    void normalVideoLearningLogActionTypeProperty() {
        assertBeanProperty(VideoLearningLog.class, "actionType", "PLAY");
    }

    @Test
    void normalVideoLearningLogEventAtProperty() {
        assertBeanProperty(VideoLearningLog.class, "eventAt", SAMPLE_TIME);
    }

    @Test
    void normalVideoLearningLogClientSessionIdProperty() {
        assertBeanProperty(VideoLearningLog.class, "clientSessionId", "session-1");
    }

    @Test
    void normalAiResultResultTypeProperty() {
        assertBeanProperty(AiResult.class, "resultType", "REVIEW");
    }

    @Test
    void normalAiResultClassIdProperty() {
        assertBeanProperty(AiResult.class, "classId", 1L);
    }

    @Test
    void normalAiResultStudentIdProperty() {
        assertBeanProperty(AiResult.class, "studentId", 2L);
    }

    @Test
    void normalAiResultTargetTypeProperty() {
        assertBeanProperty(AiResult.class, "targetType", "SUBMISSION");
    }

    @Test
    void normalAiResultTargetIdProperty() {
        assertBeanProperty(AiResult.class, "targetId", 3L);
    }

    @Test
    void normalAiResultResultJsonProperty() {
        assertBeanProperty(AiResult.class, "resultJson", "{}");
    }

    @Test
    void normalAiResultStatusProperty() {
        assertBeanProperty(AiResult.class, "status", "SUCCEEDED");
    }

    @Test
    void normalAiResultReviewedByProperty() {
        assertBeanProperty(AiResult.class, "reviewedBy", 4L);
    }

    @Test
    void normalAiResultReviewedAtProperty() {
        assertBeanProperty(AiResult.class, "reviewedAt", SAMPLE_TIME);
    }

    @Test
    void normalAiResultCreatedAtProperty() {
        assertBeanProperty(AiResult.class, "createdAt", SAMPLE_TIME);
    }

    @Test
    void normalAiResultUpdatedAtProperty() {
        assertBeanProperty(AiResult.class, "updatedAt", SAMPLE_TIME.plusMinutes(1));
    }

    @Test
    void normalKbUserUsernameProperty() {
        assertBeanProperty(KbUser.class, "username", "kb001");
    }

    @Test
    void normalKbUserPasswordHashProperty() {
        assertBeanProperty(KbUser.class, "passwordHash", "hash");
    }

    @Test
    void normalKbUserRealNameProperty() {
        assertBeanProperty(KbUser.class, "realName", "Kb User");
    }

    @Test
    void normalKbUserUserTypeProperty() {
        assertBeanProperty(KbUser.class, "userType", "TEACHER");
    }

    @Test
    void normalKbUserEmailProperty() {
        assertBeanProperty(KbUser.class, "email", "kb@example.com");
    }

    @Test
    void normalKbUserStatusProperty() {
        assertBeanProperty(KbUser.class, "status", "ENABLED");
    }

    @Test
    void normalKbStudentProfileUserIdProperty() {
        assertBeanProperty(KbStudentProfile.class, "userId", 1L);
    }

    @Test
    void normalKbStudentProfileStudentNoProperty() {
        assertBeanProperty(KbStudentProfile.class, "studentNo", "kbs001");
    }

    @Test
    void normalKbStudentProfileDepartmentProperty() {
        assertBeanProperty(KbStudentProfile.class, "department", "Software");
    }

    @Test
    void normalKbTeacherProfileUserIdProperty() {
        assertBeanProperty(KbTeacherProfile.class, "userId", 1L);
    }

    @Test
    void normalKbTeacherProfileTeacherNoProperty() {
        assertBeanProperty(KbTeacherProfile.class, "teacherNo", "kbt001");
    }

    @Test
    void normalKbTeacherProfileTitleProperty() {
        assertBeanProperty(KbTeacherProfile.class, "title", "Professor");
    }

    @Test
    void normalKbLearningTaskClassIdProperty() {
        assertBeanProperty(KbLearningTask.class, "classId", 1L);
    }

    @Test
    void normalKbLearningTaskCreatorIdProperty() {
        assertBeanProperty(KbLearningTask.class, "creatorId", 2L);
    }

    @Test
    void normalKbLearningTaskTitleProperty() {
        assertBeanProperty(KbLearningTask.class, "taskTitle", "Kb Task");
    }

    @Test
    void normalKbLearningTaskTypeProperty() {
        assertBeanProperty(KbLearningTask.class, "taskType", "HOMEWORK");
    }

    @Test
    void boundaryKbLearningTaskTotalScoreZeroProperty() {
        assertBeanProperty(KbLearningTask.class, "totalScore", BigDecimal.ZERO);
    }

    @Test
    void normalKbLearningTaskAllowLateSubmitProperty() {
        assertBeanProperty(KbLearningTask.class, "allowLateSubmit", true);
    }

    @Test
    void normalKbTaskSubmissionTaskIdProperty() {
        assertBeanProperty(KbTaskSubmission.class, "taskId", 1L);
    }

    @Test
    void normalKbTaskSubmissionStudentIdProperty() {
        assertBeanProperty(KbTaskSubmission.class, "studentId", 2L);
    }

    @Test
    void normalKbTaskSubmissionSubmitTextProperty() {
        assertBeanProperty(KbTaskSubmission.class, "submitText", "answer");
    }

    @Test
    void normalKbTaskSubmissionSubmitFileNameProperty() {
        assertBeanProperty(KbTaskSubmission.class, "submitFileName", "answer.txt");
    }

    @Test
    void boundaryKbTaskSubmissionScoreZeroProperty() {
        assertBeanProperty(KbTaskSubmission.class, "score", BigDecimal.ZERO);
    }

    @Test
    void exceptionBeanPropertyMissingNameFailsFast() {
        assertThatThrownBy(() -> assertBeanProperty(User.class, "missingProperty", "x"))
                .isInstanceOf(AssertionError.class);
    }

    private void assertBeanProperty(Class<?> type, String propertyName, Object value) {
        try {
            Object instance = type.getDeclaredConstructor().newInstance();
            PropertyDescriptor property = findProperty(type, propertyName);
            Method write = property.getWriteMethod();
            Method read = property.getReadMethod();

            assertThat(write)
                    .as(type.getSimpleName() + "." + propertyName + " write method")
                    .isNotNull();
            assertThat(read)
                    .as(type.getSimpleName() + "." + propertyName + " read method")
                    .isNotNull();

            write.invoke(instance, value);
            assertThat(read.invoke(instance))
                    .as(type.getSimpleName() + "." + propertyName)
                    .isEqualTo(value);
        } catch (AssertionError error) {
            throw error;
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private PropertyDescriptor findProperty(Class<?> type, String propertyName) throws Exception {
        for (PropertyDescriptor property : Introspector.getBeanInfo(type).getPropertyDescriptors()) {
            if (property.getName().equals(propertyName)) {
                return property;
            }
        }
        throw new AssertionError("Missing property " + propertyName + " on " + type.getName());
    }
}
