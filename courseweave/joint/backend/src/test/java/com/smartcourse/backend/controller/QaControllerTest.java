package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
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
import java.util.List;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.QaMeetingRepository;
import com.smartcourse.backend.repository.QaMessageRepository;
import com.smartcourse.backend.repository.QaQuestionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class QaControllerTest {

    @Test
    void studentCanCreateQuestionForJoinedClass() {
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

        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(10L);
        teachingClass.setTeacherId(2L);
        teachingClass.setClassName("Python 1 班");
        ClassStudent relation = new ClassStudent();
        relation.setClassId(10L);
        relation.setStudentId(1L);
        relation.setStatus("ACTIVE");

        when(teachingClassRepository.findById(10L)).thenReturn(Optional.of(teachingClass));
        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(10L, 1L)).thenReturn(Optional.of(relation));
        when(questionRepository.save(any(QaQuestion.class))).thenAnswer(invocation -> {
            QaQuestion question = invocation.getArgument(0);
            question.setId(100L);
            return question;
        });
        when(messageRepository.save(any(QaMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ApiResponse<Map<String, Object>> response = controller.createQuestion(
                "Bearer user-1",
                new CreateQaQuestionRequest(10L, "循环变量问题", "for 循环里 i 的作用域怎么理解？")
        );

        Map<String, Object> data = response.getData();
        QaQuestion question = (QaQuestion) data.get("question");
        assertThat(question.getClassId()).isEqualTo(10L);
        assertThat(question.getStudentId()).isEqualTo(1L);
        assertThat(question.getTeacherId()).isEqualTo(2L);
        assertThat(question.getStatus()).isEqualTo("OPEN");
        assertThat(data.get("messages")).asList().hasSize(1);
    }

    @Test
    void studentCannotCreateQuestionForClassTheyDidNotJoin() {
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

        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(10L);
        teachingClass.setTeacherId(2L);

        when(teachingClassRepository.findById(10L)).thenReturn(Optional.of(teachingClass));
        when(classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(10L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> controller.createQuestion(
                "Bearer user-1",
                new CreateQaQuestionRequest(10L, "问题", "内容")
        ))
                .isInstanceOf(BusinessException.class)
                .hasMessage("只能向已加入班级的教师提问");
    }

    @Test
    void teacherReplyMarksOpenQuestionAsAnswered() {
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

        QaQuestion question = new QaQuestion();
        question.setId(200L);
        question.setClassId(10L);
        question.setStudentId(1L);
        question.setTeacherId(2L);
        question.setStatus("OPEN");

        when(questionRepository.findById(200L)).thenReturn(Optional.of(question));
        when(questionRepository.save(any(QaQuestion.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(messageRepository.save(any(QaMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ApiResponse<Map<String, Object>> response = controller.sendMessage(
                "Bearer user-2",
                200L,
                new com.smartcourse.backend.dto.ApiRequests.CreateQaMessageRequest("可以先画变量变化表。")
        );

        QaMessage message = (QaMessage) response.getData().get("message");
        QaQuestion updated = (QaQuestion) response.getData().get("question");
        assertThat(message.getSenderType()).isEqualTo("TEACHER");
        assertThat(message.getContent()).isEqualTo("可以先画变量变化表。");
        assertThat(updated.getStatus()).isEqualTo("ANSWERED");
    }

    @Test
    void teacherCanScheduleAndEndMeeting() {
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

        QaQuestion question = new QaQuestion();
        question.setId(200L);
        question.setClassId(10L);
        question.setStudentId(1L);
        question.setTeacherId(2L);
        question.setStatus("ANSWERED");

        when(questionRepository.findById(200L)).thenReturn(Optional.of(question));
        when(questionRepository.save(any(QaQuestion.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(meetingRepository.save(any(QaMeeting.class))).thenAnswer(invocation -> {
            QaMeeting meeting = invocation.getArgument(0);
            meeting.setId(300L);
            return meeting;
        });

        ApiResponse<Map<String, Object>> scheduled = controller.createMeeting(
                "Bearer user-2",
                200L,
                new com.smartcourse.backend.dto.ApiRequests.CreateQaMeetingRequest(
                        "循环变量答疑",
                        "讲解循环变量和作用域",
                        LocalDateTime.now().plusDays(1)
                )
        );

        QaMeeting meeting = (QaMeeting) scheduled.getData().get("meeting");
        assertThat(question.getStatus()).isEqualTo("SCHEDULED");
        assertThat(meeting.getStatus()).isEqualTo("SCHEDULED");

        when(meetingRepository.findById(300L)).thenReturn(Optional.of(meeting));
        when(questionRepository.findById(200L)).thenReturn(Optional.of(question));

        ApiResponse<Map<String, Object>> ended = controller.endMeeting("Bearer user-2", 300L);

        QaMeeting endedMeeting = (QaMeeting) ended.getData().get("meeting");
        QaQuestion endedQuestion = (QaQuestion) ended.getData().get("question");
        assertThat(endedMeeting.getStatus()).isEqualTo("ENDED");
        assertThat(endedQuestion.getStatus()).isEqualTo("COMPLETED");
    }

    @Test
    void teacherCanDeleteScheduledMeetingAndQuestionFallsBackToAnswered() {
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

        QaQuestion question = new QaQuestion();
        question.setId(200L);
        question.setClassId(10L);
        question.setStudentId(1L);
        question.setTeacherId(2L);
        question.setStatus("SCHEDULED");

        QaMeeting meeting = new QaMeeting();
        meeting.setId(300L);
        meeting.setQuestionId(200L);
        meeting.setClassId(10L);
        meeting.setStudentId(1L);
        meeting.setTeacherId(2L);
        meeting.setTopic("循环变量答疑");
        meeting.setStatus("SCHEDULED");
        meeting.setScheduledAt(LocalDateTime.now().plusDays(1));

        QaMessage teacherMessage = new QaMessage();
        teacherMessage.setId(400L);
        teacherMessage.setQuestionId(200L);
        teacherMessage.setSenderType("TEACHER");
        teacherMessage.setContent("可以先画变量变化表。");

        when(meetingRepository.findById(300L)).thenReturn(Optional.of(meeting));
        when(questionRepository.findById(200L)).thenReturn(Optional.of(question));
        when(messageRepository.findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(200L)).thenReturn(List.of(teacherMessage));
        when(meetingRepository.findFirstByQuestionIdAndDeletedFalseOrderByScheduledAtDesc(200L)).thenReturn(Optional.empty());
        when(meetingRepository.save(any(QaMeeting.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(questionRepository.save(any(QaQuestion.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ApiResponse<Map<String, Object>> response = controller.deleteMeeting("Bearer user-2", 300L);

        assertThat(meeting.getTeacherDeleted()).isTrue();
        assertThat(meeting.getDeleted()).isFalse();
        assertThat(response.getData().get("question")).isNull();
    }

    @Test
    void studentCanDeleteOwnScheduledMeeting() {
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

        QaQuestion question = new QaQuestion();
        question.setId(200L);
        question.setClassId(10L);
        question.setStudentId(1L);
        question.setTeacherId(2L);
        question.setStatus("SCHEDULED");

        QaMeeting meeting = new QaMeeting();
        meeting.setId(300L);
        meeting.setQuestionId(200L);
        meeting.setClassId(10L);
        meeting.setStudentId(1L);
        meeting.setTeacherId(2L);
        meeting.setTopic("循环变量答疑");
        meeting.setStatus("SCHEDULED");
        meeting.setScheduledAt(LocalDateTime.now().plusDays(1));

        QaMessage teacherMessage = new QaMessage();
        teacherMessage.setId(400L);
        teacherMessage.setQuestionId(200L);
        teacherMessage.setSenderType("TEACHER");
        teacherMessage.setContent("可以先画变量变化表。");

        when(meetingRepository.findById(300L)).thenReturn(Optional.of(meeting));
        when(questionRepository.findById(200L)).thenReturn(Optional.of(question));
        when(messageRepository.findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(200L)).thenReturn(List.of(teacherMessage));
        when(meetingRepository.findFirstByQuestionIdAndDeletedFalseOrderByScheduledAtDesc(200L)).thenReturn(Optional.empty());
        when(meetingRepository.save(any(QaMeeting.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(questionRepository.save(any(QaQuestion.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ApiResponse<Map<String, Object>> response = controller.deleteMeeting("Bearer user-1", 300L);

        assertThat(meeting.getStudentDeleted()).isTrue();
        assertThat(meeting.getDeleted()).isFalse();
        assertThat(response.getData().get("question")).isNull();
    }

    @Test
    void teacherQuestionListReturnsDisplayNames() {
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

        QaQuestion question = new QaQuestion();
        question.setId(200L);
        question.setClassId(10L);
        question.setStudentId(1L);
        question.setTeacherId(2L);
        question.setTitle("循环变量问题");
        question.setContent("i 的作用域怎么理解？");
        question.setStatus("OPEN");

        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(10L);
        teachingClass.setClassName("Python 智慧课程 1 班");

        User student = new User();
        student.setId(1L);
        student.setRealName("李明");

        User teacher = new User();
        teacher.setId(2L);
        teacher.setRealName("王老师");

        when(questionRepository.findByTeacherIdAndDeletedFalse(2L)).thenReturn(List.of(question));
        when(teachingClassRepository.findById(10L)).thenReturn(Optional.of(teachingClass));
        when(userRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(student));
        when(userRepository.findByIdAndDeletedFalse(2L)).thenReturn(Optional.of(teacher));

        ApiResponse<List<QaQuestion>> response = controller.listTeacherQuestions("Bearer user-2", null);

        QaQuestion item = response.getData().get(0);
        assertThat(item.getClassName()).isEqualTo("Python 智慧课程 1 班");
        assertThat(item.getStudentName()).isEqualTo("李明");
        assertThat(item.getTeacherName()).isEqualTo("王老师");
    }

    @Test
    void studentMeetingsReturnDisplayNames() {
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

        QaMeeting meeting = new QaMeeting();
        meeting.setId(300L);
        meeting.setQuestionId(200L);
        meeting.setClassId(10L);
        meeting.setStudentId(1L);
        meeting.setTeacherId(2L);
        meeting.setTopic("循环变量答疑");
        meeting.setStatus("SCHEDULED");
        meeting.setScheduledAt(LocalDateTime.now().plusDays(1));

        TeachingClass teachingClass = new TeachingClass();
        teachingClass.setId(10L);
        teachingClass.setClassName("Python 智慧课程 1 班");

        User student = new User();
        student.setId(1L);
        student.setRealName("李明");

        User teacher = new User();
        teacher.setId(2L);
        teacher.setRealName("王老师");

        when(meetingRepository.findByStudentIdAndDeletedFalseAndStudentDeletedFalse(1L)).thenReturn(List.of(meeting));
        when(teachingClassRepository.findById(10L)).thenReturn(Optional.of(teachingClass));
        when(userRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(student));
        when(userRepository.findByIdAndDeletedFalse(2L)).thenReturn(Optional.of(teacher));

        ApiResponse<List<QaMeeting>> response = controller.listStudentMeetings("Bearer user-1");

        QaMeeting item = response.getData().get(0);
        assertThat(item.getClassName()).isEqualTo("Python 智慧课程 1 班");
        assertThat(item.getStudentName()).isEqualTo("李明");
        assertThat(item.getTeacherName()).isEqualTo("王老师");
    }
}
