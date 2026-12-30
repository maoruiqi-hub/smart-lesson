package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.CreateQaMeetingRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateQaMessageRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateQaQuestionRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateQaStatusRequest;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.QaMeeting;
import com.smartcourse.backend.entity.QaMessage;
import com.smartcourse.backend.entity.QaQuestion;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.QaMeetingRepository;
import com.smartcourse.backend.repository.QaMessageRepository;
import com.smartcourse.backend.repository.QaQuestionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class QaControllerBranchTest {

    @Test
    void listAndDetailEndpointsPopulateDisplayPayloads() {
        Fixture fixture = fixture();
        QaQuestion question = question(200L, "OPEN");
        QaMeeting meeting = meeting(300L, "SCHEDULED");
        QaMessage message = message(400L, "STUDENT");
        TeachingClass teachingClass = teachingClass();
        User student = user(1L, "Alice");
        User teacher = user(2L, "Teacher Bob");

        when(fixture.questionRepository.findByStudentIdAndDeletedFalse(1L)).thenReturn(List.of(question));
        when(fixture.questionRepository.findById(200L)).thenReturn(Optional.of(question));
        when(fixture.messageRepository.findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(200L)).thenReturn(List.of(message));
        when(fixture.meetingRepository.findFirstByQuestionIdAndDeletedFalseOrderByScheduledAtDesc(200L))
                .thenReturn(Optional.of(meeting));
        when(fixture.teachingClassRepository.findById(10L)).thenReturn(Optional.of(teachingClass));
        when(fixture.userRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(student));
        when(fixture.userRepository.findByIdAndDeletedFalse(2L)).thenReturn(Optional.of(teacher));

        List<QaQuestion> listed = fixture.controller.listStudentQuestions("Bearer user-1").getData();
        assertThat(listed).hasSize(1);
        assertThat(listed.get(0).getClassName()).isEqualTo("Class 10");
        assertThat(listed.get(0).getStudentName()).isEqualTo("Alice");
        assertThat(listed.get(0).getTeacherName()).isEqualTo("Teacher Bob");

        Map<String, Object> detail = fixture.controller.getQuestionDetail("Bearer user-1", 200L).getData();
        assertThat(detail.get("question")).isSameAs(question);
        assertThat(detail.get("messages")).isEqualTo(List.of(message));
        assertThat(detail.get("meeting")).isSameAs(meeting);
        assertThat(meeting.getClassName()).isEqualTo("Class 10");
        assertThat(meeting.getStudentName()).isEqualTo("Alice");
        assertThat(meeting.getTeacherName()).isEqualTo("Teacher Bob");
    }

    @Test
    void teacherQuestionMeetingDetailAndStartEndpointsAreCovered() {
        Fixture fixture = fixture();
        QaQuestion question = question(200L, "OPEN");
        QaMeeting meeting = meeting(300L, "SCHEDULED");
        QaMessage message = message(400L, "TEACHER");

        when(fixture.questionRepository.findByTeacherIdAndStatusAndDeletedFalse(2L, "OPEN"))
                .thenReturn(List.of(question));
        when(fixture.meetingRepository.findByTeacherIdAndDeletedFalseAndTeacherDeletedFalse(2L)).thenReturn(List.of(meeting));
        when(fixture.meetingRepository.findById(300L)).thenReturn(Optional.of(meeting));
        when(fixture.questionRepository.findById(200L)).thenReturn(Optional.of(question));
        when(fixture.messageRepository.findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(200L)).thenReturn(List.of(message));
        when(fixture.teachingClassRepository.findById(10L)).thenReturn(Optional.of(teachingClass()));
        when(fixture.userRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(user(1L, "Alice")));
        when(fixture.userRepository.findByIdAndDeletedFalse(2L)).thenReturn(Optional.of(user(2L, "Teacher Bob")));
        when(fixture.meetingRepository.save(any(QaMeeting.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(fixture.controller.listTeacherQuestions("Bearer user-2", "OPEN").getData())
                .containsExactly(question);
        assertThat(fixture.controller.listTeacherMeetings("Bearer user-2").getData())
                .containsExactly(meeting);

        Map<String, Object> detail = fixture.controller.getMeetingDetail("Bearer user-2", 300L).getData();
        assertThat(detail.get("question")).isSameAs(question);
        assertThat(detail.get("meeting")).isSameAs(meeting);
        assertThatThrownBy(() -> fixture.controller.endMeeting("Bearer user-1", 300L))
                .isInstanceOf(BusinessException.class);

        Map<String, Object> started = fixture.controller.startMeeting("Bearer user-2", 300L).getData();
        assertThat(((QaMeeting) started.get("meeting")).getStatus()).isEqualTo("IN_PROGRESS");

        meeting.setStatus("ENDED");
        fixture.controller.startMeeting("Bearer user-2", 300L);
        assertThat(meeting.getStatus()).isEqualTo("ENDED");
    }

    @Test
    void statusMessageAndQuestionGuardBranchesAreCovered() {
        Fixture fixture = fixture();
        QaQuestion question = question(200L, "OPEN");

        when(fixture.questionRepository.findById(200L)).thenReturn(Optional.of(question));
        when(fixture.questionRepository.save(any(QaQuestion.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(fixture.messageRepository.save(any(QaMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(fixture.messageRepository.findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(200L)).thenReturn(List.of());
        when(fixture.meetingRepository.findFirstByQuestionIdAndDeletedFalseOrderByScheduledAtDesc(200L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> fixture.controller.updateQuestionStatus(
                "Bearer user-2", 200L, new UpdateQaStatusRequest(" ")
        )).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> fixture.controller.updateQuestionStatus(
                "Bearer user-1", 200L, new UpdateQaStatusRequest("COMPLETED")
        )).isInstanceOf(BusinessException.class);

        QaQuestion updated = fixture.controller.updateQuestionStatus(
                "Bearer user-2", 200L, new UpdateQaStatusRequest("CLOSED")
        ).getData();
        assertThat(updated.getStatus()).isEqualTo("CLOSED");

        assertThatThrownBy(() -> fixture.controller.sendMessage(
                "Bearer user-1", 200L, new CreateQaMessageRequest(" ")
        )).isInstanceOf(BusinessException.class);

        question.setStatus("ANSWERED");
        QaMessage studentMessage = (QaMessage) fixture.controller.sendMessage(
                "Bearer user-1", 200L, new CreateQaMessageRequest("student follow-up")
        ).getData().get("message");
        assertThat(studentMessage.getSenderType()).isEqualTo("STUDENT");
        assertThat(question.getStatus()).isEqualTo("ANSWERED");

        assertThatThrownBy(() -> fixture.controller.sendMessage(
                "Bearer user-3", 200L, new CreateQaMessageRequest("intrude")
        )).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> fixture.controller.getQuestionDetail("Bearer user-3", 200L))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> fixture.controller.listStudentQuestions("bad-token"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> fixture.controller.createQuestion(
                "Bearer user-1", new CreateQaQuestionRequest(null, "title", "content")
        )).isInstanceOf(BusinessException.class);
        when(fixture.teachingClassRepository.findById(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> fixture.controller.createQuestion(
                "Bearer user-1", new CreateQaQuestionRequest(404L, "title", "content")
        )).isInstanceOf(BusinessException.class);
    }

    @Test
    void meetingCreationAndDeletionBranchesAreCovered() {
        Fixture fixture = fixture();
        QaQuestion question = question(200L, "ANSWERED");
        QaMeeting savedMeeting = meeting(300L, "SCHEDULED");
        QaMeeting latestMeeting = meeting(301L, "ENDED");

        when(fixture.questionRepository.findById(200L)).thenReturn(Optional.of(question));
        when(fixture.questionRepository.save(any(QaQuestion.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(fixture.meetingRepository.save(any(QaMeeting.class))).thenAnswer(invocation -> {
            QaMeeting meeting = invocation.getArgument(0);
            if (meeting.getId() == null) {
                meeting.setId(300L);
            }
            return meeting;
        });

        QaMeeting created = (QaMeeting) fixture.controller.createMeeting(
                "Bearer user-2",
                200L,
                new CreateQaMeetingRequest("  topic  ", " ", LocalDateTime.now().plusDays(1))
        ).getData().get("meeting");
        assertThat(created.getTopic()).isEqualTo("topic");
        assertThat(created.getDescription()).isNull();
        assertThat(question.getStatus()).isEqualTo("SCHEDULED");

        assertThatThrownBy(() -> fixture.controller.createMeeting(
                "Bearer user-1", 200L, new CreateQaMeetingRequest("topic", "desc", LocalDateTime.now().plusDays(1))
        )).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> fixture.controller.createMeeting(
                "Bearer user-2", 200L, new CreateQaMeetingRequest("", "desc", LocalDateTime.now().plusDays(1))
        )).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> fixture.controller.createMeeting(
                "Bearer user-2", 200L, new CreateQaMeetingRequest("topic", "desc", LocalDateTime.now().minusDays(1))
        )).isInstanceOf(BusinessException.class);

        when(fixture.meetingRepository.findById(300L)).thenReturn(Optional.of(savedMeeting));
        assertThatThrownBy(() -> fixture.controller.deleteMeeting("Bearer user-9", 300L))
                .isInstanceOf(BusinessException.class);
        when(fixture.meetingRepository.findFirstByQuestionIdAndDeletedFalseOrderByScheduledAtDesc(200L))
                .thenReturn(Optional.of(latestMeeting));
        Map<String, Object> deleted = fixture.controller.deleteMeeting("Bearer user-2", 300L).getData();
        assertThat(savedMeeting.getTeacherDeleted()).isTrue();
        assertThat(savedMeeting.getDeleted()).isFalse();
        assertThat(deleted.get("meeting")).isSameAs(savedMeeting);

        savedMeeting.setTeacherDeleted(false);
        savedMeeting.setStudentDeleted(true);
        deleted = fixture.controller.deleteMeeting("Bearer user-2", 300L).getData();
        assertThat(savedMeeting.getDeleted()).isTrue();
        assertThat(question.getStatus()).isEqualTo("COMPLETED");
        assertThat(deleted.get("meeting")).isSameAs(savedMeeting);

        savedMeeting.setDeleted(false);
        savedMeeting.setTeacherDeleted(false);
        savedMeeting.setStudentDeleted(false);
        savedMeeting.setStatus("IN_PROGRESS");
        assertThatThrownBy(() -> fixture.controller.deleteMeeting("Bearer user-2", 300L))
                .isInstanceOf(BusinessException.class);

        savedMeeting.setDeleted(false);
        savedMeeting.setTeacherDeleted(true);
        savedMeeting.setStudentDeleted(false);
        savedMeeting.setStatus("SCHEDULED");
        question.setStatus("SCHEDULED");
        QaMessage studentOnlyMessage = message(401L, "STUDENT");
        when(fixture.meetingRepository.findById(300L)).thenReturn(Optional.of(savedMeeting));
        when(fixture.meetingRepository.findFirstByQuestionIdAndDeletedFalseOrderByScheduledAtDesc(200L))
                .thenReturn(Optional.empty());
        when(fixture.messageRepository.findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(200L))
                .thenReturn(List.of(studentOnlyMessage));
        Map<String, Object> fallback = fixture.controller.deleteMeeting("Bearer user-1", 300L).getData();
        assertThat(savedMeeting.getDeleted()).isTrue();
        assertThat(question.getStatus()).isEqualTo("OPEN");
        assertThat(fallback.get("meeting")).isSameAs(savedMeeting);

        savedMeeting.setDeleted(false);
        savedMeeting.setTeacherDeleted(false);
        savedMeeting.setStudentDeleted(false);
        savedMeeting.setStatus("SCHEDULED");
        assertThatThrownBy(() -> fixture.controller.getMeetingDetail("Bearer user-9", 300L))
                .isInstanceOf(BusinessException.class);
        when(fixture.meetingRepository.findById(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> fixture.controller.getMeetingDetail("Bearer user-2", 404L))
                .isInstanceOf(BusinessException.class);
    }

    private Fixture fixture() {
        QaQuestionRepository questionRepository = mock(QaQuestionRepository.class);
        QaMessageRepository messageRepository = mock(QaMessageRepository.class);
        QaMeetingRepository meetingRepository = mock(QaMeetingRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        QaController controller = new QaController(
                questionRepository,
                messageRepository,
                meetingRepository,
                teachingClassRepository,
                classStudentRepository,
                userRepository
        );
        return new Fixture(
                questionRepository,
                messageRepository,
                meetingRepository,
                teachingClassRepository,
                classStudentRepository,
                userRepository,
                controller
        );
    }

    private QaQuestion question(Long id, String status) {
        QaQuestion question = new QaQuestion();
        question.setId(id);
        question.setClassId(10L);
        question.setStudentId(1L);
        question.setTeacherId(2L);
        question.setTitle("Question");
        question.setContent("Content");
        question.setStatus(status);
        return question;
    }

    private QaMeeting meeting(Long id, String status) {
        QaMeeting meeting = new QaMeeting();
        meeting.setId(id);
        meeting.setQuestionId(200L);
        meeting.setClassId(10L);
        meeting.setStudentId(1L);
        meeting.setTeacherId(2L);
        meeting.setTopic("Topic");
        meeting.setDescription("Description");
        meeting.setScheduledAt(LocalDateTime.now().plusDays(1));
        meeting.setStatus(status);
        return meeting;
    }

    private QaMessage message(Long id, String senderType) {
        QaMessage message = new QaMessage();
        message.setId(id);
        message.setQuestionId(200L);
        message.setSenderId("TEACHER".equals(senderType) ? 2L : 1L);
        message.setSenderType(senderType);
        message.setContent("Message");
        message.setCreatedAt(LocalDateTime.now());
        return message;
    }

    private TeachingClass teachingClass() {
        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(10L);
        teachingClass.setClassName("Class 10");
        return teachingClass;
    }

    private User user(Long id, String realName) {
        User user = new User();
        user.setId(id);
        user.setRealName(realName);
        return user;
    }

    private record Fixture(
            QaQuestionRepository questionRepository,
            QaMessageRepository messageRepository,
            QaMeetingRepository meetingRepository,
            TeachingClassRepository teachingClassRepository,
            ClassStudentRepository classStudentRepository,
            UserRepository userRepository,
            QaController controller
    ) {
    }
}
