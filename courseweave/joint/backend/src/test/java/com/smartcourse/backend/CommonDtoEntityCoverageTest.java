package com.smartcourse.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.common.GlobalExceptionHandler;
import com.smartcourse.backend.common.PageResult;
import com.smartcourse.backend.dto.AiKnowledgeGraphDraft;
import com.smartcourse.backend.dto.ApiRequests;
import com.smartcourse.backend.dto.WsMessage;
import com.smartcourse.backend.entity.AiResult;
import com.smartcourse.backend.entity.BaseEntity;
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
import com.smartcourse.backend.kingbase.entity.KbBaseEntity;
import com.smartcourse.backend.kingbase.entity.KbLearningTask;
import com.smartcourse.backend.kingbase.entity.KbStudentProfile;
import com.smartcourse.backend.kingbase.entity.KbTaskSubmission;
import com.smartcourse.backend.kingbase.entity.KbTeacherProfile;
import com.smartcourse.backend.kingbase.entity.KbUser;
import java.beans.Introspector;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class CommonDtoEntityCoverageTest {

    @Test
    void apiResponsePageResultAndBusinessExceptionExposeExpectedState() {
        ApiResponse<String> success = ApiResponse.success("ok");
        assertThat(success.getCode()).isEqualTo(200);
        assertThat(success.getMessage()).isEqualTo("success");
        assertThat(success.getData()).isEqualTo("ok");

        ApiResponse<Void> emptySuccess = ApiResponse.success();
        assertThat(emptySuccess.getCode()).isEqualTo(200);
        assertThat(emptySuccess.getMessage()).isEqualTo("success");

        ApiResponse<Void> error = ApiResponse.error(409, "duplicate");
        assertThat(error.getCode()).isEqualTo(409);
        assertThat(error.getMessage()).isEqualTo("duplicate");

        PageResult<String> page = new PageResult<>(List.of("a"), 1, 10, 1L);
        page.setRecords(List.of("b"));
        page.setPage(2);
        page.setPageSize(20);
        page.setTotal(3L);
        assertThat(page.getRecords()).containsExactly("b");
        assertThat(page.getPage()).isEqualTo(2);
        assertThat(page.getPageSize()).isEqualTo(20);
        assertThat(page.getTotal()).isEqualTo(3L);

        BusinessException exception = new BusinessException(400, "bad");
        assertThat(exception.getCode()).isEqualTo(400);
        assertThat(exception).hasMessage("bad");
    }

    @Test
    void globalExceptionHandlerMapsKnownExceptions() throws Exception {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        assertThat(handler.handleBusinessException(new BusinessException(422, "invalid")).getCode())
                .isEqualTo(422);
        assertThat(handler.handleNotFoundException(mock(NoResourceFoundException.class)).getCode())
                .isEqualTo(404);
        assertThat(handler.handleMethodNotAllowed(new HttpRequestMethodNotSupportedException("POST")).getCode())
                .isEqualTo(405);
        PrintStream originalErr = System.err;
        try {
            System.setErr(new PrintStream(new ByteArrayOutputStream()));
            assertThat(handler.handleException(new IllegalStateException("boom")).getCode())
                    .isEqualTo(500);
        } finally {
            System.setErr(originalErr);
        }

        Method method = SampleValidationTarget.class.getDeclaredMethod("run", String.class);
        MethodParameter parameter = new MethodParameter(method, 0);
        BindingResult bindingResult = mock(BindingResult.class);
        when(bindingResult.getFieldErrors()).thenReturn(List.of(new FieldError("sample", "name", "name required")));
        MethodArgumentNotValidException validationException = new MethodArgumentNotValidException(parameter, bindingResult);

        ApiResponse<Void> validation = handler.handleValidationException(validationException);
        assertThat(validation.getCode()).isEqualTo(400);
        assertThat(validation.getMessage()).isEqualTo("name required");

        BindingResult emptyBindingResult = mock(BindingResult.class);
        when(emptyBindingResult.getFieldErrors()).thenReturn(List.of());
        ApiResponse<Void> defaultValidation = handler.handleValidationException(
                new MethodArgumentNotValidException(parameter, emptyBindingResult)
        );
        assertThat(defaultValidation.getCode()).isEqualTo(400);
        assertThat(defaultValidation.getMessage()).isNotBlank();
    }

    @Test
    void entityAccessorsRoundTripThroughJavaBeans() throws Exception {
        List<Class<?>> entityTypes = List.of(
                AiResult.class,
                ClassStudent.class,
                CourseResource.class,
                CourseVideo.class,
                ExamAttempt.class,
                ExamPaper.class,
                ExamPaperQuestion.class,
                GradeItem.class,
                KnowledgeEdge.class,
                KnowledgeNode.class,
                LearningTask.class,
                Message.class,
                Notification.class,
                QaMeeting.class,
                QaMessage.class,
                QaQuestion.class,
                Question.class,
                QuestionKnowledge.class,
                StudentProfile.class,
                TaskSubmission.class,
                TeacherProfile.class,
                TeachingClass.class,
                User.class,
                VideoLearningLog.class,
                KbLearningTask.class,
                KbStudentProfile.class,
                KbTaskSubmission.class,
                KbTeacherProfile.class,
                KbUser.class,
                WsMessage.class
        );

        for (Class<?> type : entityTypes) {
            Object instance = type.getDeclaredConstructor().newInstance();
            roundTripBeanProperties(type, instance);
        }
    }

    @Test
    void baseEntityLifecycleCallbacksSetTimestampsAndDeletedDefaults() {
        TestBaseEntity entity = new TestBaseEntity();
        entity.setDeleted(null);
        entity.create();
        assertThat(entity.getCreatedAt()).isNotNull();
        assertThat(entity.getUpdatedAt()).isNotNull();
        assertThat(entity.getDeleted()).isFalse();

        entity.update();
        assertThat(entity.getUpdatedAt()).isNotNull();

        TestBaseEntity alreadyDeleted = new TestBaseEntity();
        alreadyDeleted.setDeleted(true);
        alreadyDeleted.create();
        assertThat(alreadyDeleted.getDeleted()).isTrue();

        TestKbBaseEntity kbEntity = new TestKbBaseEntity();
        kbEntity.setDeleted(null);
        kbEntity.create();
        assertThat(kbEntity.getCreatedAt()).isNotNull();
        assertThat(kbEntity.getUpdatedAt()).isNotNull();
        assertThat(kbEntity.getDeleted()).isFalse();

        kbEntity.update();
        assertThat(kbEntity.getUpdatedAt()).isNotNull();

        TestKbBaseEntity kbAlreadyDeleted = new TestKbBaseEntity();
        kbAlreadyDeleted.setDeleted(true);
        kbAlreadyDeleted.create();
        assertThat(kbAlreadyDeleted.getDeleted()).isTrue();
    }

    @Test
    void apiRequestRecordsRoundTripThroughAccessors() throws Exception {
        for (Class<?> nestedType : ApiRequests.class.getDeclaredClasses()) {
            if (nestedType.isRecord()) {
                roundTripRecord(nestedType);
            }
        }
        roundTripRecord(AiKnowledgeGraphDraft.class);
        roundTripRecord(AiKnowledgeGraphDraft.Node.class);
        roundTripRecord(AiKnowledgeGraphDraft.Edge.class);
    }

    @Test
    void wsMessageFactoriesPopulateExpectedFields() {
        WsMessage join = WsMessage.join(1L, 2L, "STUDENT", "Alice");
        assertThat(join.getType()).isEqualTo(WsMessage.MessageType.JOIN);
        assertThat(join.getMeetingId()).isEqualTo(1L);
        assertThat(join.getSenderId()).isEqualTo(2L);
        assertThat(join.getSenderType()).isEqualTo("STUDENT");
        assertThat(join.getSenderName()).isEqualTo("Alice");

        WsMessage leave = WsMessage.leave(1L, 2L, "STUDENT", "Alice");
        assertThat(leave.getType()).isEqualTo(WsMessage.MessageType.LEAVE);

        WsMessage chat = WsMessage.chat(1L, 2L, "TEACHER", "Bob", "hello");
        assertThat(chat.getType()).isEqualTo(WsMessage.MessageType.CHAT);
        assertThat(chat.getContent()).isEqualTo("hello");

        WsMessage end = WsMessage.end(1L);
        assertThat(end.getType()).isEqualTo(WsMessage.MessageType.END);
        assertThat(end.getMeetingId()).isEqualTo(1L);
    }

    private void roundTripBeanProperties(Class<?> type, Object instance) throws Exception {
        Arrays.stream(Introspector.getBeanInfo(type).getPropertyDescriptors())
                .filter(property -> property.getReadMethod() != null)
                .filter(property -> property.getWriteMethod() != null)
                .forEach(property -> {
                    try {
                        Method write = property.getWriteMethod();
                        Method read = property.getReadMethod();
                        Object value = sampleValue(property.getPropertyType(), property.getName());
                        write.invoke(instance, value);
                        assertThat(read.invoke(instance))
                                .as(type.getSimpleName() + "." + property.getName())
                                .isEqualTo(value);
                    } catch (ReflectiveOperationException ex) {
                        throw new AssertionError(ex);
                    }
                });
    }

    private void roundTripRecord(Class<?> recordType) throws Exception {
        RecordComponent[] components = recordType.getRecordComponents();
        Object[] values = Arrays.stream(components)
                .map(component -> sampleValue(component.getType(), component.getName()))
                .toArray();

        Constructor<?> constructor = recordType.getDeclaredConstructor(
                Arrays.stream(components).map(RecordComponent::getType).toArray(Class[]::new)
        );
        Object record = constructor.newInstance(values);

        for (int i = 0; i < components.length; i++) {
            assertThat(components[i].getAccessor().invoke(record))
                    .as(recordType.getSimpleName() + "." + components[i].getName())
                    .isEqualTo(values[i]);
        }
    }

    private Object sampleValue(Class<?> type, String name) {
        if (type == String.class) {
            return name + "-value";
        }
        if (type == Long.class || type == long.class) {
            return 123L;
        }
        if (type == Integer.class || type == int.class) {
            return 7;
        }
        if (type == Boolean.class || type == boolean.class) {
            return true;
        }
        if (type == BigDecimal.class) {
            return new BigDecimal("88.50");
        }
        if (type == LocalDateTime.class) {
            return LocalDateTime.of(2026, 7, 1, 9, 30);
        }
        if (type == LocalDate.class) {
            return LocalDate.of(2026, 7, 1);
        }
        if (List.class.isAssignableFrom(type)) {
            return List.of(1L, 2L);
        }
        if (Map.class.isAssignableFrom(type)) {
            return Map.of("key", "value");
        }
        if (type == Object.class) {
            return Map.of("payload", "value");
        }
        if (type.isEnum()) {
            return type.getEnumConstants()[0];
        }
        throw new AssertionError("No sample value for " + type.getName());
    }

    static class TestBaseEntity extends BaseEntity {
        void create() {
            onCreate();
        }

        void update() {
            onUpdate();
        }
    }

    static class TestKbBaseEntity extends KbBaseEntity {
        void create() {
            onCreate();
        }

        void update() {
            onUpdate();
        }
    }

    static class SampleValidationTarget {
        void run(String name) {
        }
    }
}
