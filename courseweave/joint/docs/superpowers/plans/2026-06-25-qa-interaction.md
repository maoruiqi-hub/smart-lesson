# Interactive QA Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a front/back-end closed-loop interactive Q&A demo where students ask course questions, teachers reply, teachers schedule placeholder meetings, and both sides can enter a non-SDK meeting room.

**Architecture:** Follow the existing simple Spring Boot MVC + Vue pattern. Add three backend entities with repositories and one focused controller under `/api/qa`, then add typed frontend API helpers, routes, sidebar entries, list/detail pages, and placeholder meeting pages.

**Tech Stack:** Spring Boot 4.1, Spring Data JPA, JUnit 5 + Mockito, Vue 3 script setup, TypeScript, Element Plus, Vue Router.

---

## File Structure

Backend files:

- Create `backend/src/main/java/com/smartcourse/backend/entity/QaQuestion.java`: question aggregate fields and status.
- Create `backend/src/main/java/com/smartcourse/backend/entity/QaMessage.java`: message records for student/teacher text exchanges.
- Create `backend/src/main/java/com/smartcourse/backend/entity/QaMeeting.java`: scheduled placeholder meeting records.
- Create `backend/src/main/java/com/smartcourse/backend/repository/QaQuestionRepository.java`: query questions by student, teacher, class, and status.
- Create `backend/src/main/java/com/smartcourse/backend/repository/QaMessageRepository.java`: query messages by question.
- Create `backend/src/main/java/com/smartcourse/backend/repository/QaMeetingRepository.java`: query meetings by question, student, and teacher.
- Modify `backend/src/main/java/com/smartcourse/backend/dto/ApiRequests.java`: add request records for Q&A creation, messages, meeting creation, and status updates.
- Create `backend/src/main/java/com/smartcourse/backend/controller/QaController.java`: own all `/api/qa` endpoints and lightweight authorization checks.
- Create `backend/src/test/java/com/smartcourse/backend/controller/QaControllerTest.java`: direct controller unit tests with mocked repositories.

Frontend files:

- Create `frontend/src/api/qa.ts`: typed Q&A API functions.
- Modify `frontend/src/router/student.ts`: add `/student/qa` and `/student/qa/meetings/:id`.
- Modify `frontend/src/router/teacher.ts`: add `/teacher/qa` and `/teacher/qa/meetings/:id`.
- Modify `frontend/src/views/student/StudentLayout.vue`: add student sidebar entry.
- Modify `frontend/src/views/teacher/TeacherLayout.vue`: add teacher sidebar entry and SVG branch.
- Create `frontend/src/views/student/StudentQaView.vue`: student ask/list/detail page.
- Create `frontend/src/views/student/StudentQaMeetingView.vue`: student placeholder meeting room.
- Create `frontend/src/views/teacher/TeacherQaView.vue`: teacher inbox/reply/schedule page.
- Create `frontend/src/views/teacher/TeacherQaMeetingView.vue`: teacher placeholder meeting room.

---

### Task 1: Backend Question Creation

**Files:**
- Create: `backend/src/test/java/com/smartcourse/backend/controller/QaControllerTest.java`
- Create: `backend/src/main/java/com/smartcourse/backend/entity/QaQuestion.java`
- Create: `backend/src/main/java/com/smartcourse/backend/entity/QaMessage.java`
- Create: `backend/src/main/java/com/smartcourse/backend/entity/QaMeeting.java`
- Create: `backend/src/main/java/com/smartcourse/backend/repository/QaQuestionRepository.java`
- Create: `backend/src/main/java/com/smartcourse/backend/repository/QaMessageRepository.java`
- Create: `backend/src/main/java/com/smartcourse/backend/repository/QaMeetingRepository.java`
- Modify: `backend/src/main/java/com/smartcourse/backend/dto/ApiRequests.java`
- Create: `backend/src/main/java/com/smartcourse/backend/controller/QaController.java`

- [ ] **Step 1: Write failing tests for student question creation**

Create `QaControllerTest.java` with these two tests first:

```java
package com.smartcourse.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.CreateQaQuestionRequest;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.QaMessage;
import com.smartcourse.backend.entity.QaQuestion;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.QaMeetingRepository;
import com.smartcourse.backend.repository.QaMessageRepository;
import com.smartcourse.backend.repository.QaQuestionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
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
        when(classStudentRepository.findByClassIdAndStudentId(10L, 1L)).thenReturn(Optional.of(relation));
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
        when(classStudentRepository.findByClassIdAndStudentId(10L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> controller.createQuestion(
                "Bearer user-1",
                new CreateQaQuestionRequest(10L, "问题", "内容")
        ))
                .isInstanceOf(BusinessException.class)
                .hasMessage("只能向已加入班级的教师提问");
    }
}
```

- [ ] **Step 2: Run the failing test**

Run:

```powershell
.\mvnw.cmd -Dtest=QaControllerTest test
```

Expected: compilation fails because `QaController`, `QaQuestion`, `QaMessage`, `QaMeeting`, repositories, and `CreateQaQuestionRequest` do not exist.

- [ ] **Step 3: Add DTO records**

Modify `ApiRequests.java` inside `public final class ApiRequests`:

```java
    public record CreateQaQuestionRequest(
            @Schema(description = "班级 ID") Long classId,
            @Schema(description = "问题标题") String title,
            @Schema(description = "问题内容") String content
    ) {
    }

    public record CreateQaMessageRequest(
            @Schema(description = "消息内容") String content
    ) {
    }

    public record CreateQaMeetingRequest(
            @Schema(description = "会议主题") String topic,
            @Schema(description = "会议说明") String description,
            @Schema(description = "预约时间，格式 yyyy-MM-ddTHH:mm:ss") java.time.LocalDateTime scheduledAt
    ) {
    }

    public record UpdateQaStatusRequest(
            @Schema(description = "状态") String status
    ) {
    }
```

- [ ] **Step 4: Add entities**

Create `QaQuestion.java`:

```java
package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "qa_question")
public class QaQuestion extends BaseEntity {
    @Column(name = "class_id", nullable = false)
    private Long classId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "teacher_id", nullable = false)
    private Long teacherId;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "content", nullable = false, length = 2000)
    private String content;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    public Long getClassId() { return classId; }
    public void setClassId(Long classId) { this.classId = classId; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public Long getTeacherId() { return teacherId; }
    public void setTeacherId(Long teacherId) { this.teacherId = teacherId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
```

Create `QaMessage.java`:

```java
package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "qa_message")
public class QaMessage extends BaseEntity {
    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "sender_id", nullable = false)
    private Long senderId;

    @Column(name = "sender_type", nullable = false, length = 32)
    private String senderType;

    @Column(name = "content", nullable = false, length = 2000)
    private String content;

    public Long getQuestionId() { return questionId; }
    public void setQuestionId(Long questionId) { this.questionId = questionId; }
    public Long getSenderId() { return senderId; }
    public void setSenderId(Long senderId) { this.senderId = senderId; }
    public String getSenderType() { return senderType; }
    public void setSenderType(String senderType) { this.senderType = senderType; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
}
```

Create `QaMeeting.java`:

```java
package com.smartcourse.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "qa_meeting")
public class QaMeeting extends BaseEntity {
    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "class_id", nullable = false)
    private Long classId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "teacher_id", nullable = false)
    private Long teacherId;

    @Column(name = "topic", nullable = false, length = 160)
    private String topic;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "scheduled_at", nullable = false)
    private LocalDateTime scheduledAt;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    public Long getQuestionId() { return questionId; }
    public void setQuestionId(Long questionId) { this.questionId = questionId; }
    public Long getClassId() { return classId; }
    public void setClassId(Long classId) { this.classId = classId; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public Long getTeacherId() { return teacherId; }
    public void setTeacherId(Long teacherId) { this.teacherId = teacherId; }
    public String getTopic() { return topic; }
    public void setTopic(String topic) { this.topic = topic; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(LocalDateTime scheduledAt) { this.scheduledAt = scheduledAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
```

- [ ] **Step 5: Add repositories**

Create `QaQuestionRepository.java`:

```java
package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.QaQuestion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QaQuestionRepository extends JpaRepository<QaQuestion, Long> {
    List<QaQuestion> findByStudentIdAndDeletedFalse(Long studentId);
    List<QaQuestion> findByTeacherIdAndDeletedFalse(Long teacherId);
    List<QaQuestion> findByTeacherIdAndStatusAndDeletedFalse(Long teacherId, String status);
}
```

Create `QaMessageRepository.java`:

```java
package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.QaMessage;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QaMessageRepository extends JpaRepository<QaMessage, Long> {
    List<QaMessage> findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(Long questionId);
}
```

Create `QaMeetingRepository.java`:

```java
package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.QaMeeting;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QaMeetingRepository extends JpaRepository<QaMeeting, Long> {
    Optional<QaMeeting> findFirstByQuestionIdAndDeletedFalseOrderByScheduledAtDesc(Long questionId);
    List<QaMeeting> findByStudentIdAndDeletedFalse(Long studentId);
    List<QaMeeting> findByTeacherIdAndDeletedFalse(Long teacherId);
}
```

- [ ] **Step 6: Add minimal controller for creation and detail payloads**

Create `QaController.java`:

```java
package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.CreateQaQuestionRequest;
import com.smartcourse.backend.entity.ClassStudent;
import com.smartcourse.backend.entity.QaMessage;
import com.smartcourse.backend.entity.QaQuestion;
import com.smartcourse.backend.entity.TeachingClass;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.QaMeetingRepository;
import com.smartcourse.backend.repository.QaMessageRepository;
import com.smartcourse.backend.repository.QaQuestionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/qa")
public class QaController {
    private final QaQuestionRepository questionRepository;
    private final QaMessageRepository messageRepository;
    private final QaMeetingRepository meetingRepository;
    private final TeachingClassRepository teachingClassRepository;
    private final ClassStudentRepository classStudentRepository;
    private final UserRepository userRepository;

    public QaController(
            QaQuestionRepository questionRepository,
            QaMessageRepository messageRepository,
            QaMeetingRepository meetingRepository,
            TeachingClassRepository teachingClassRepository,
            ClassStudentRepository classStudentRepository,
            UserRepository userRepository
    ) {
        this.questionRepository = questionRepository;
        this.messageRepository = messageRepository;
        this.meetingRepository = meetingRepository;
        this.teachingClassRepository = teachingClassRepository;
        this.classStudentRepository = classStudentRepository;
        this.userRepository = userRepository;
    }

    @PostMapping("/questions")
    public ApiResponse<Map<String, Object>> createQuestion(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody CreateQaQuestionRequest request
    ) {
        Long studentId = parseUserId(authorization);
        if (request.classId() == null || isBlank(request.title()) || isBlank(request.content())) {
            throw new BusinessException(400, "班级、标题和问题内容不能为空");
        }
        TeachingClass teachingClass = teachingClassRepository.findById(request.classId())
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "班级不存在"));
        ClassStudent relation = classStudentRepository.findByClassIdAndStudentId(request.classId(), studentId)
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .orElseThrow(() -> new BusinessException(403, "只能向已加入班级的教师提问"));
        if (!"ACTIVE".equals(relation.getStatus())) {
            throw new BusinessException(403, "只能向已加入班级的教师提问");
        }

        QaQuestion question = new QaQuestion();
        question.setClassId(teachingClass.getId());
        question.setStudentId(studentId);
        question.setTeacherId(teachingClass.getTeacherId());
        question.setTitle(request.title().trim());
        question.setContent(request.content().trim());
        question.setStatus("OPEN");
        QaQuestion savedQuestion = questionRepository.save(question);

        QaMessage message = new QaMessage();
        message.setQuestionId(savedQuestion.getId());
        message.setSenderId(studentId);
        message.setSenderType("STUDENT");
        message.setContent(request.content().trim());
        QaMessage savedMessage = messageRepository.save(message);

        return ApiResponse.success(Map.of(
                "question", savedQuestion,
                "messages", List.of(savedMessage)
        ));
    }

    private Long parseUserId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer user-")) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        return Long.valueOf(authorization.substring("Bearer user-".length()));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
```

- [ ] **Step 7: Run tests and commit**

Run:

```powershell
.\mvnw.cmd -Dtest=QaControllerTest test
```

Expected: `Tests run: 2, Failures: 0, Errors: 0`.

Commit:

```powershell
git add backend/src/test/java/com/smartcourse/backend/controller/QaControllerTest.java backend/src/main/java/com/smartcourse/backend/entity/QaQuestion.java backend/src/main/java/com/smartcourse/backend/entity/QaMessage.java backend/src/main/java/com/smartcourse/backend/entity/QaMeeting.java backend/src/main/java/com/smartcourse/backend/repository/QaQuestionRepository.java backend/src/main/java/com/smartcourse/backend/repository/QaMessageRepository.java backend/src/main/java/com/smartcourse/backend/repository/QaMeetingRepository.java backend/src/main/java/com/smartcourse/backend/dto/ApiRequests.java backend/src/main/java/com/smartcourse/backend/controller/QaController.java
git commit -m "feat: add qa question creation backend"
```

---

### Task 2: Backend Reply, Listing, and Meeting Flow

**Files:**
- Modify: `backend/src/test/java/com/smartcourse/backend/controller/QaControllerTest.java`
- Modify: `backend/src/main/java/com/smartcourse/backend/controller/QaController.java`

- [ ] **Step 1: Add failing tests for reply and meeting completion**

Append these tests to `QaControllerTest.java`:

```java
    @Test
    void teacherReplyChangesOpenQuestionToAnswered() {
        QaQuestionRepository questionRepository = mock(QaQuestionRepository.class);
        QaMessageRepository messageRepository = mock(QaMessageRepository.class);
        QaMeetingRepository meetingRepository = mock(QaMeetingRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        QaController controller = new QaController(questionRepository, messageRepository, meetingRepository, teachingClassRepository, classStudentRepository, userRepository);

        QaQuestion question = new QaQuestion();
        question.setId(100L);
        question.setClassId(10L);
        question.setStudentId(1L);
        question.setTeacherId(2L);
        question.setStatus("OPEN");

        when(questionRepository.findById(100L)).thenReturn(Optional.of(question));
        when(questionRepository.save(any(QaQuestion.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(messageRepository.save(any(QaMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ApiResponse<Map<String, Object>> response = controller.sendMessage(
                "Bearer user-2",
                100L,
                new com.smartcourse.backend.dto.ApiRequests.CreateQaMessageRequest("可以先画变量变化表。")
        );

        assertThat(question.getStatus()).isEqualTo("ANSWERED");
        QaMessage message = (QaMessage) response.getData().get("message");
        assertThat(message.getSenderType()).isEqualTo("TEACHER");
    }

    @Test
    void teacherCanScheduleAndEndMeeting() {
        QaQuestionRepository questionRepository = mock(QaQuestionRepository.class);
        QaMessageRepository messageRepository = mock(QaMessageRepository.class);
        QaMeetingRepository meetingRepository = mock(QaMeetingRepository.class);
        TeachingClassRepository teachingClassRepository = mock(TeachingClassRepository.class);
        ClassStudentRepository classStudentRepository = mock(ClassStudentRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        QaController controller = new QaController(questionRepository, messageRepository, meetingRepository, teachingClassRepository, classStudentRepository, userRepository);

        QaQuestion question = new QaQuestion();
        question.setId(100L);
        question.setClassId(10L);
        question.setStudentId(1L);
        question.setTeacherId(2L);
        question.setStatus("ANSWERED");

        when(questionRepository.findById(100L)).thenReturn(Optional.of(question));
        when(questionRepository.save(any(QaQuestion.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(meetingRepository.save(any(com.smartcourse.backend.entity.QaMeeting.class))).thenAnswer(invocation -> {
            com.smartcourse.backend.entity.QaMeeting meeting = invocation.getArgument(0);
            meeting.setId(300L);
            return meeting;
        });

        ApiResponse<Map<String, Object>> scheduled = controller.createMeeting(
                "Bearer user-2",
                100L,
                new com.smartcourse.backend.dto.ApiRequests.CreateQaMeetingRequest(
                        "循环变量答疑",
                        "重点讲 for 循环和作用域",
                        java.time.LocalDateTime.now().plusDays(1)
                )
        );
        com.smartcourse.backend.entity.QaMeeting meeting = (com.smartcourse.backend.entity.QaMeeting) scheduled.getData().get("meeting");
        assertThat(question.getStatus()).isEqualTo("SCHEDULED");
        assertThat(meeting.getStatus()).isEqualTo("SCHEDULED");

        when(meetingRepository.findById(300L)).thenReturn(Optional.of(meeting));
        ApiResponse<Map<String, Object>> ended = controller.endMeeting("Bearer user-2", 300L);
        com.smartcourse.backend.entity.QaMeeting endedMeeting = (com.smartcourse.backend.entity.QaMeeting) ended.getData().get("meeting");
        assertThat(endedMeeting.getStatus()).isEqualTo("ENDED");
        assertThat(question.getStatus()).isEqualTo("COMPLETED");
    }
```

- [ ] **Step 2: Run tests and verify failure**

Run:

```powershell
.\mvnw.cmd -Dtest=QaControllerTest test
```

Expected: compilation fails because `sendMessage`, `createMeeting`, and `endMeeting` are missing.

- [ ] **Step 3: Implement listing, detail, reply, meeting, start, and end endpoints**

Add imports to `QaController.java`:

```java
import com.smartcourse.backend.dto.ApiRequests.CreateQaMeetingRequest;
import com.smartcourse.backend.dto.ApiRequests.CreateQaMessageRequest;
import com.smartcourse.backend.dto.ApiRequests.UpdateQaStatusRequest;
import com.smartcourse.backend.entity.QaMeeting;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
```

Add these methods before `parseUserId`:

```java
    @GetMapping("/questions/student")
    public ApiResponse<List<QaQuestion>> listStudentQuestions(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long studentId = parseUserId(authorization);
        return ApiResponse.success(questionRepository.findByStudentIdAndDeletedFalse(studentId));
    }

    @GetMapping("/questions/teacher")
    public ApiResponse<List<QaQuestion>> listTeacherQuestions(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String status
    ) {
        Long teacherId = parseUserId(authorization);
        if (status != null && !status.isBlank()) {
            return ApiResponse.success(questionRepository.findByTeacherIdAndStatusAndDeletedFalse(teacherId, status));
        }
        return ApiResponse.success(questionRepository.findByTeacherIdAndDeletedFalse(teacherId));
    }

    @GetMapping("/questions/{questionId}")
    public ApiResponse<Map<String, Object>> getQuestionDetail(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long questionId
    ) {
        Long userId = parseUserId(authorization);
        QaQuestion question = findVisibleQuestion(questionId, userId);
        List<QaMessage> messages = messageRepository.findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(questionId);
        return ApiResponse.success(Map.of(
                "question", question,
                "messages", messages,
                "meeting", meetingRepository.findFirstByQuestionIdAndDeletedFalseOrderByScheduledAtDesc(questionId).orElse(null)
        ));
    }

    @PostMapping("/questions/{questionId}/messages")
    public ApiResponse<Map<String, Object>> sendMessage(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long questionId,
            @RequestBody CreateQaMessageRequest request
    ) {
        Long userId = parseUserId(authorization);
        if (isBlank(request.content())) {
            throw new BusinessException(400, "消息内容不能为空");
        }
        QaQuestion question = findVisibleQuestion(questionId, userId);
        String senderType = userId.equals(question.getTeacherId()) ? "TEACHER" : "STUDENT";
        QaMessage message = new QaMessage();
        message.setQuestionId(questionId);
        message.setSenderId(userId);
        message.setSenderType(senderType);
        message.setContent(request.content().trim());
        QaMessage saved = messageRepository.save(message);
        if ("TEACHER".equals(senderType) && "OPEN".equals(question.getStatus())) {
            question.setStatus("ANSWERED");
            questionRepository.save(question);
        }
        return ApiResponse.success(Map.of("question", question, "message", saved));
    }

    @PutMapping("/questions/{questionId}/status")
    public ApiResponse<QaQuestion> updateQuestionStatus(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long questionId,
            @RequestBody UpdateQaStatusRequest request
    ) {
        Long userId = parseUserId(authorization);
        QaQuestion question = findVisibleQuestion(questionId, userId);
        if (!userId.equals(question.getTeacherId())) {
            throw new BusinessException(403, "只有教师可以更新答疑状态");
        }
        question.setStatus(request.status());
        return ApiResponse.success(questionRepository.save(question));
    }

    @PostMapping("/questions/{questionId}/meetings")
    public ApiResponse<Map<String, Object>> createMeeting(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long questionId,
            @RequestBody CreateQaMeetingRequest request
    ) {
        Long teacherId = parseUserId(authorization);
        QaQuestion question = findQuestion(questionId);
        if (!teacherId.equals(question.getTeacherId())) {
            throw new BusinessException(403, "只有授课教师可以预约答疑");
        }
        if (isBlank(request.topic()) || request.scheduledAt() == null) {
            throw new BusinessException(400, "会议主题和预约时间不能为空");
        }
        if (request.scheduledAt().isBefore(java.time.LocalDateTime.now())) {
            throw new BusinessException(400, "预约时间不能早于当前时间");
        }
        QaMeeting meeting = new QaMeeting();
        meeting.setQuestionId(question.getId());
        meeting.setClassId(question.getClassId());
        meeting.setStudentId(question.getStudentId());
        meeting.setTeacherId(question.getTeacherId());
        meeting.setTopic(request.topic().trim());
        meeting.setDescription(request.description() == null ? "" : request.description().trim());
        meeting.setScheduledAt(request.scheduledAt());
        meeting.setStatus("SCHEDULED");
        QaMeeting savedMeeting = meetingRepository.save(meeting);
        question.setStatus("SCHEDULED");
        questionRepository.save(question);
        return ApiResponse.success(Map.of("question", question, "meeting", savedMeeting));
    }

    @GetMapping("/meetings/student")
    public ApiResponse<List<QaMeeting>> listStudentMeetings(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        return ApiResponse.success(meetingRepository.findByStudentIdAndDeletedFalse(parseUserId(authorization)));
    }

    @GetMapping("/meetings/teacher")
    public ApiResponse<List<QaMeeting>> listTeacherMeetings(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        return ApiResponse.success(meetingRepository.findByTeacherIdAndDeletedFalse(parseUserId(authorization)));
    }

    @GetMapping("/meetings/{meetingId}")
    public ApiResponse<Map<String, Object>> getMeeting(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long meetingId
    ) {
        Long userId = parseUserId(authorization);
        QaMeeting meeting = findVisibleMeeting(meetingId, userId);
        QaQuestion question = findQuestion(meeting.getQuestionId());
        List<QaMessage> messages = messageRepository.findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(question.getId());
        return ApiResponse.success(Map.of("meeting", meeting, "question", question, "messages", messages));
    }

    @PutMapping("/meetings/{meetingId}/start")
    public ApiResponse<Map<String, Object>> startMeeting(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long meetingId
    ) {
        Long userId = parseUserId(authorization);
        QaMeeting meeting = findVisibleMeeting(meetingId, userId);
        if ("SCHEDULED".equals(meeting.getStatus())) {
            meeting.setStatus("IN_PROGRESS");
            meetingRepository.save(meeting);
        }
        return ApiResponse.success(Map.of("meeting", meeting, "question", findQuestion(meeting.getQuestionId())));
    }

    @PutMapping("/meetings/{meetingId}/end")
    public ApiResponse<Map<String, Object>> endMeeting(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long meetingId
    ) {
        Long teacherId = parseUserId(authorization);
        QaMeeting meeting = findVisibleMeeting(meetingId, teacherId);
        if (!teacherId.equals(meeting.getTeacherId())) {
            throw new BusinessException(403, "只有教师可以结束答疑");
        }
        meeting.setStatus("ENDED");
        meetingRepository.save(meeting);
        QaQuestion question = findQuestion(meeting.getQuestionId());
        question.setStatus("COMPLETED");
        questionRepository.save(question);
        return ApiResponse.success(Map.of("meeting", meeting, "question", question));
    }
```

Add helper methods before `isBlank`:

```java
    private QaQuestion findQuestion(Long questionId) {
        return questionRepository.findById(questionId)
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "答疑记录不存在"));
    }

    private QaQuestion findVisibleQuestion(Long questionId, Long userId) {
        QaQuestion question = findQuestion(questionId);
        if (!userId.equals(question.getStudentId()) && !userId.equals(question.getTeacherId())) {
            throw new BusinessException(403, "无权查看该问题");
        }
        return question;
    }

    private QaMeeting findVisibleMeeting(Long meetingId, Long userId) {
        QaMeeting meeting = meetingRepository.findById(meetingId)
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "会议不存在"));
        if (!userId.equals(meeting.getStudentId()) && !userId.equals(meeting.getTeacherId())) {
            throw new BusinessException(403, "无权查看该会议");
        }
        return meeting;
    }
```

- [ ] **Step 4: Run tests and full backend test suite**

Run:

```powershell
.\mvnw.cmd -Dtest=QaControllerTest test
.\mvnw.cmd test
```

Expected: all backend tests pass.

- [ ] **Step 5: Commit**

```powershell
git add backend/src/test/java/com/smartcourse/backend/controller/QaControllerTest.java backend/src/main/java/com/smartcourse/backend/controller/QaController.java
git commit -m "feat: add qa replies and meetings backend"
```

---

### Task 3: Frontend API, Routes, and Sidebar Entries

**Files:**
- Create: `frontend/src/api/qa.ts`
- Modify: `frontend/src/router/student.ts`
- Modify: `frontend/src/router/teacher.ts`
- Modify: `frontend/src/views/student/StudentLayout.vue`
- Modify: `frontend/src/views/teacher/TeacherLayout.vue`

- [ ] **Step 1: Create typed QA API helper**

Create `frontend/src/api/qa.ts`:

```ts
import request from './request'

export type QaQuestionStatus = 'OPEN' | 'ANSWERED' | 'SCHEDULED' | 'COMPLETED'
export type QaMeetingStatus = 'SCHEDULED' | 'IN_PROGRESS' | 'ENDED'

export interface QaQuestion {
  id: number
  classId: number
  studentId: number
  teacherId: number
  title: string
  content: string
  status: QaQuestionStatus
  createdAt: string
  updatedAt: string
}

export interface QaMessage {
  id: number
  questionId: number
  senderId: number
  senderType: 'STUDENT' | 'TEACHER'
  content: string
  createdAt: string
}

export interface QaMeeting {
  id: number
  questionId: number
  classId: number
  studentId: number
  teacherId: number
  topic: string
  description: string
  scheduledAt: string
  status: QaMeetingStatus
  createdAt: string
  updatedAt: string
}

export interface QaDetail {
  question: QaQuestion
  messages: QaMessage[]
  meeting?: QaMeeting | null
}

export interface QaMeetingDetail {
  meeting: QaMeeting
  question: QaQuestion
  messages: QaMessage[]
}

export function createQaQuestion(data: { classId: number; title: string; content: string }) {
  return request.post<any, { code: number; data: QaDetail }>('/api/qa/questions', data)
}

export function getStudentQaQuestions() {
  return request.get<any, { code: number; data: QaQuestion[] }>('/api/qa/questions/student')
}

export function getTeacherQaQuestions(params?: { status?: QaQuestionStatus | '' }) {
  return request.get<any, { code: number; data: QaQuestion[] }>('/api/qa/questions/teacher', { params })
}

export function getQaQuestionDetail(questionId: number) {
  return request.get<any, { code: number; data: QaDetail }>(`/api/qa/questions/${questionId}`)
}

export function sendQaMessage(questionId: number, content: string) {
  return request.post<any, { code: number; data: { question: QaQuestion; message: QaMessage } }>(`/api/qa/questions/${questionId}/messages`, { content })
}

export function createQaMeeting(questionId: number, data: { topic: string; description?: string; scheduledAt: string }) {
  return request.post<any, { code: number; data: { question: QaQuestion; meeting: QaMeeting } }>(`/api/qa/questions/${questionId}/meetings`, data)
}

export function getStudentQaMeetings() {
  return request.get<any, { code: number; data: QaMeeting[] }>('/api/qa/meetings/student')
}

export function getTeacherQaMeetings() {
  return request.get<any, { code: number; data: QaMeeting[] }>('/api/qa/meetings/teacher')
}

export function getQaMeetingDetail(meetingId: number) {
  return request.get<any, { code: number; data: QaMeetingDetail }>(`/api/qa/meetings/${meetingId}`)
}

export function startQaMeeting(meetingId: number) {
  return request.put<any, { code: number; data: { meeting: QaMeeting; question: QaQuestion } }>(`/api/qa/meetings/${meetingId}/start`)
}

export function endQaMeeting(meetingId: number) {
  return request.put<any, { code: number; data: { meeting: QaMeeting; question: QaQuestion } }>(`/api/qa/meetings/${meetingId}/end`)
}
```

- [ ] **Step 2: Add student routes**

Modify `frontend/src/router/student.ts` by inserting children after `reports` and before `settings`:

```ts
      {
        path: 'qa',
        name: 'student-qa',
        component: () => import('../views/student/StudentQaView.vue'),
      },
      {
        path: 'qa/meetings/:id',
        name: 'student-qa-meeting',
        component: () => import('../views/student/StudentQaMeetingView.vue'),
      },
```

- [ ] **Step 3: Add teacher routes**

Add lazy imports:

```ts
const teacherQa = () => import('../views/teacher/TeacherQaView.vue')
const teacherQaMeeting = () => import('../views/teacher/TeacherQaMeetingView.vue')
```

Insert children before `ai-assistant`:

```ts
      {
        path: 'qa',
        name: 'teacher-qa',
        component: teacherQa,
        meta: { section: 'qa' },
      },
      {
        path: 'qa/meetings/:id',
        name: 'teacher-qa-meeting',
        component: teacherQaMeeting,
        meta: { section: 'qa' },
      },
```

- [ ] **Step 4: Add student sidebar item**

Modify imports in `StudentLayout.vue` to include `ChatDotRound` from `@element-plus/icons-vue`, then add to `navItems` before settings:

```ts
  { path: '/student/qa', label: '互动答疑', icon: ChatDotRound },
```

- [ ] **Step 5: Add teacher sidebar item and icon branch**

Add to `menuItems` before `AI助教`:

```ts
  { label: '互动答疑', icon: 'qa', path: '/teacher/qa' },
```

Add an SVG branch near the existing `spark` branch:

```vue
              <svg v-else-if="item.icon === 'qa'" viewBox="0 0 24 24">
                <path d="M5 5h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-7l-4 4v-4H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2Z" />
                <path d="M8 9h8M8 13h5" />
              </svg>
```

- [ ] **Step 6: Run frontend build to catch missing pages**

Run:

```powershell
npm.cmd run build
```

Expected: fails because `StudentQaView.vue`, `StudentQaMeetingView.vue`, `TeacherQaView.vue`, and `TeacherQaMeetingView.vue` do not exist.

Do not commit until Task 4 and Task 5 add the pages.

---

### Task 4: Student Q&A Pages

**Files:**
- Create: `frontend/src/views/student/StudentQaView.vue`
- Create: `frontend/src/views/student/StudentQaMeetingView.vue`

- [ ] **Step 1: Create student Q&A page**

Create `StudentQaView.vue`:

```vue
<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ChatDotRound, Clock, Plus, Refresh, VideoCamera } from '@element-plus/icons-vue'
import { getStudentClasses, type TeachingClass } from '../../api/classes'
import {
  createQaQuestion,
  getQaQuestionDetail,
  getStudentQaMeetings,
  getStudentQaQuestions,
  type QaDetail,
  type QaMeeting,
  type QaQuestion,
  type QaQuestionStatus,
} from '../../api/qa'

const router = useRouter()
const loading = ref(false)
const submitting = ref(false)
const classes = ref<TeachingClass[]>([])
const questions = ref<QaQuestion[]>([])
const meetings = ref<QaMeeting[]>([])
const selectedDetail = ref<QaDetail | null>(null)
const form = reactive({ classId: undefined as number | undefined, title: '', content: '' })

const selectedClass = computed(() => classes.value.find((item) => item.id === form.classId))
const stats = computed(() => ({
  open: questions.value.filter((item) => item.status === 'OPEN').length,
  scheduled: questions.value.filter((item) => item.status === 'SCHEDULED').length,
  answered: questions.value.filter((item) => item.status === 'ANSWERED').length,
}))

const statusText: Record<QaQuestionStatus, string> = {
  OPEN: '待回复',
  ANSWERED: '已回复',
  SCHEDULED: '已预约',
  COMPLETED: '已完成',
}

async function loadData() {
  loading.value = true
  try {
    const [classRes, questionRes, meetingRes] = await Promise.all([
      getStudentClasses(),
      getStudentQaQuestions(),
      getStudentQaMeetings(),
    ])
    classes.value = classRes.data
    questions.value = questionRes.data
    meetings.value = meetingRes.data
    if (!form.classId && classes.value[0]) form.classId = classes.value[0].id
    if (!selectedDetail.value && questions.value[0]) await selectQuestion(questions.value[0])
  } catch {
    // handled by interceptor
  } finally {
    loading.value = false
  }
}

async function submitQuestion() {
  if (!form.classId || !form.title.trim() || !form.content.trim()) {
    ElMessage.warning('请选择班级并填写问题标题和内容')
    return
  }
  submitting.value = true
  try {
    const res = await createQaQuestion({
      classId: form.classId,
      title: form.title.trim(),
      content: form.content.trim(),
    })
    form.title = ''
    form.content = ''
    ElMessage.success('问题已发送给老师')
    await loadData()
    selectedDetail.value = res.data
  } catch {
    // handled by interceptor
  } finally {
    submitting.value = false
  }
}

async function selectQuestion(question: QaQuestion) {
  const res = await getQaQuestionDetail(question.id)
  selectedDetail.value = res.data
}

function enterMeeting(meetingId: number) {
  router.push(`/student/qa/meetings/${meetingId}`)
}

onMounted(loadData)
</script>

<template>
  <section class="qa-page">
    <header class="qa-header">
      <div>
        <h1>互动答疑</h1>
        <p>围绕课程问题向授课教师提问，查看回复和预约答疑。</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="loadData">刷新</el-button>
    </header>

    <div class="qa-stats">
      <div><strong>{{ stats.open }}</strong><span>待回复</span></div>
      <div><strong>{{ stats.answered }}</strong><span>已回复</span></div>
      <div><strong>{{ stats.scheduled }}</strong><span>已预约</span></div>
    </div>

    <div class="qa-grid">
      <article class="qa-panel ask-panel">
        <h2><el-icon><Plus /></el-icon> 提交疑问</h2>
        <el-select v-model="form.classId" placeholder="选择课程班级" class="full">
          <el-option v-for="cls in classes" :key="cls.id" :label="cls.className" :value="cls.id" />
        </el-select>
        <p class="teacher-line">授课教师 ID：{{ selectedClass?.teacherId || '选择班级后显示' }}</p>
        <el-input v-model="form.title" placeholder="问题标题" />
        <el-input v-model="form.content" type="textarea" :rows="5" placeholder="描述你的疑问，例如卡在哪一步、希望老师解释什么" />
        <el-button type="primary" :loading="submitting" @click="submitQuestion">发送给老师</el-button>
      </article>

      <article class="qa-panel list-panel">
        <h2><el-icon><ChatDotRound /></el-icon> 我的提问</h2>
        <button v-for="question in questions" :key="question.id" class="question-item" type="button" @click="selectQuestion(question)">
          <strong>{{ question.title }}</strong>
          <span>{{ statusText[question.status] }} · 班级 {{ question.classId }}</span>
        </button>
      </article>

      <article class="qa-panel detail-panel">
        <h2>答疑详情</h2>
        <template v-if="selectedDetail">
          <h3>{{ selectedDetail.question.title }}</h3>
          <p class="question-content">{{ selectedDetail.question.content }}</p>
          <div class="messages">
            <div v-for="message in selectedDetail.messages" :key="message.id" class="message" :class="message.senderType.toLowerCase()">
              <span>{{ message.senderType === 'TEACHER' ? '教师' : '我' }}</span>
              <p>{{ message.content }}</p>
            </div>
          </div>
          <div v-if="selectedDetail.meeting" class="meeting-card">
            <el-icon><VideoCamera /></el-icon>
            <div>
              <strong>{{ selectedDetail.meeting.topic }}</strong>
              <p>{{ selectedDetail.meeting.scheduledAt?.replace('T', ' ').substring(0, 16) }}</p>
            </div>
            <el-button size="small" @click="enterMeeting(selectedDetail.meeting.id)">进入答疑室</el-button>
          </div>
        </template>
        <p v-else class="empty">选择一个问题查看详情。</p>
      </article>

      <article class="qa-panel meeting-panel">
        <h2><el-icon><Clock /></el-icon> 预约答疑</h2>
        <div v-for="meeting in meetings" :key="meeting.id" class="meeting-row">
          <strong>{{ meeting.topic }}</strong>
          <span>{{ meeting.scheduledAt?.replace('T', ' ').substring(0, 16) }}</span>
          <el-button size="small" @click="enterMeeting(meeting.id)">进入</el-button>
        </div>
      </article>
    </div>
  </section>
</template>

<style scoped>
.qa-page { display: flex; flex-direction: column; gap: 18px; min-height: 100%; }
.qa-header, .qa-panel, .qa-stats { background: #fff; border: 1px solid #e5e7eb; border-radius: 14px; box-shadow: 0 4px 16px rgba(15, 23, 42, 0.04); }
.qa-header { display: flex; justify-content: space-between; align-items: center; padding: 22px 24px; }
.qa-header h1, .qa-panel h2, .detail-panel h3 { margin: 0; }
.qa-header p { margin: 6px 0 0; color: #64748b; }
.qa-stats { display: grid; grid-template-columns: repeat(3, 1fr); padding: 16px; }
.qa-stats div { display: flex; flex-direction: column; gap: 4px; align-items: center; }
.qa-stats strong { color: #2563eb; font-size: 24px; }
.qa-stats span, .teacher-line, .question-item span, .meeting-row span, .empty { color: #64748b; font-size: 13px; }
.qa-grid { display: grid; grid-template-columns: 360px minmax(280px, 1fr) minmax(360px, 1.2fr); gap: 18px; align-items: start; }
.qa-panel { padding: 20px; }
.qa-panel h2 { display: flex; align-items: center; gap: 8px; margin-bottom: 16px; font-size: 18px; }
.ask-panel { display: flex; flex-direction: column; gap: 12px; }
.full { width: 100%; }
.list-panel, .meeting-panel { display: flex; flex-direction: column; gap: 10px; }
.question-item, .meeting-row { width: 100%; border: 1px solid #e5e7eb; background: #f8fafc; border-radius: 10px; padding: 12px; text-align: left; cursor: pointer; }
.question-item { display: flex; flex-direction: column; gap: 6px; }
.detail-panel { min-height: 420px; }
.question-content { color: #334155; line-height: 1.7; }
.messages { display: flex; flex-direction: column; gap: 10px; margin-top: 16px; }
.message { padding: 12px; border-radius: 10px; background: #f8fafc; }
.message.teacher { background: #eef6ff; }
.message span { display: block; margin-bottom: 4px; color: #2563eb; font-size: 12px; font-weight: 700; }
.message p { margin: 0; color: #1f2937; }
.meeting-card, .meeting-row { display: flex; align-items: center; gap: 12px; justify-content: space-between; }
.meeting-card { margin-top: 16px; padding: 14px; border-radius: 12px; background: #f0fdf4; color: #166534; }
@media (max-width: 1180px) { .qa-grid { grid-template-columns: 1fr; } }
</style>
```

- [ ] **Step 2: Create student meeting room**

Create `StudentQaMeetingView.vue`:

```vue
<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Back, ChatDotRound, VideoCamera } from '@element-plus/icons-vue'
import { getQaMeetingDetail, startQaMeeting, type QaMeetingDetail } from '../../api/qa'

const route = useRoute()
const router = useRouter()
const detail = ref<QaMeetingDetail | null>(null)
const loading = ref(false)

async function loadMeeting() {
  loading.value = true
  try {
    const id = Number(route.params.id)
    await startQaMeeting(id)
    const res = await getQaMeetingDetail(id)
    detail.value = res.data
  } finally {
    loading.value = false
  }
}

onMounted(loadMeeting)
</script>

<template>
  <section class="meeting-room" v-loading="loading">
    <header class="meeting-header">
      <el-button :icon="Back" @click="router.push('/student/qa')">返回答疑</el-button>
      <div>
        <h1>{{ detail?.meeting.topic || '答疑会议' }}</h1>
        <p>{{ detail?.meeting.scheduledAt?.replace('T', ' ').substring(0, 16) }}</p>
      </div>
      <el-tag>{{ detail?.meeting.status === 'ENDED' ? '已结束' : '答疑中' }}</el-tag>
    </header>
    <main class="meeting-layout">
      <div class="video-stage">
        <div class="video-card teacher"><el-icon><VideoCamera /></el-icon><span>教师画面占位</span></div>
        <div class="video-card student"><el-icon><VideoCamera /></el-icon><span>我的画面占位</span></div>
      </div>
      <aside class="meeting-side">
        <h2><el-icon><ChatDotRound /></el-icon> 文字记录</h2>
        <div v-for="message in detail?.messages || []" :key="message.id" class="message">
          <strong>{{ message.senderType === 'TEACHER' ? '教师' : '学生' }}</strong>
          <p>{{ message.content }}</p>
        </div>
        <el-button type="primary" plain @click="router.push('/student/qa')">退出答疑室</el-button>
      </aside>
    </main>
  </section>
</template>

<style scoped>
.meeting-room { min-height: 100%; display: flex; flex-direction: column; gap: 16px; }
.meeting-header, .meeting-side, .video-card { background: #fff; border: 1px solid #e5e7eb; border-radius: 14px; }
.meeting-header { display: flex; align-items: center; justify-content: space-between; padding: 18px 20px; }
.meeting-header h1 { margin: 0; font-size: 22px; }
.meeting-header p { margin: 4px 0 0; color: #64748b; }
.meeting-layout { flex: 1; display: grid; grid-template-columns: minmax(0, 1fr) 340px; gap: 16px; }
.video-stage { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; min-height: 540px; }
.video-card { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 12px; color: #e2e8f0; background: #0f172a; font-size: 16px; }
.video-card .el-icon { font-size: 42px; }
.meeting-side { display: flex; flex-direction: column; gap: 12px; padding: 18px; }
.meeting-side h2 { display: flex; align-items: center; gap: 8px; margin: 0; font-size: 18px; }
.message { padding: 12px; border-radius: 10px; background: #f8fafc; }
.message p { margin: 6px 0 0; color: #334155; }
@media (max-width: 980px) { .meeting-layout, .video-stage { grid-template-columns: 1fr; } }
</style>
```

- [ ] **Step 3: Run frontend build**

Run:

```powershell
npm.cmd run build
```

Expected: still fails because teacher pages do not exist, but student pages compile.

Do not commit until Task 5 adds teacher pages.

---

### Task 5: Teacher Q&A Pages

**Files:**
- Create: `frontend/src/views/teacher/TeacherQaView.vue`
- Create: `frontend/src/views/teacher/TeacherQaMeetingView.vue`

- [ ] **Step 1: Create teacher Q&A inbox page**

Create `TeacherQaView.vue`:

```vue
<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Calendar, ChatLineRound, Refresh, VideoCamera } from '@element-plus/icons-vue'
import {
  createQaMeeting,
  getQaQuestionDetail,
  getTeacherQaQuestions,
  sendQaMessage,
  type QaDetail,
  type QaQuestion,
  type QaQuestionStatus,
} from '../../api/qa'

const router = useRouter()
const loading = ref(false)
const replying = ref(false)
const scheduling = ref(false)
const statusFilter = ref<QaQuestionStatus | ''>('')
const questions = ref<QaQuestion[]>([])
const detail = ref<QaDetail | null>(null)
const replyContent = ref('')
const meetingForm = reactive({ topic: '', description: '', scheduledAt: '' })

const stats = computed(() => ({
  open: questions.value.filter((item) => item.status === 'OPEN').length,
  scheduled: questions.value.filter((item) => item.status === 'SCHEDULED').length,
  completed: questions.value.filter((item) => item.status === 'COMPLETED').length,
}))

const statusText: Record<QaQuestionStatus, string> = {
  OPEN: '待回复',
  ANSWERED: '已回复',
  SCHEDULED: '已预约',
  COMPLETED: '已完成',
}

async function loadQuestions() {
  loading.value = true
  try {
    const res = await getTeacherQaQuestions({ status: statusFilter.value })
    questions.value = res.data
    if (!detail.value && questions.value[0]) await selectQuestion(questions.value[0])
  } catch {
    // handled by interceptor
  } finally {
    loading.value = false
  }
}

async function selectQuestion(question: QaQuestion) {
  const res = await getQaQuestionDetail(question.id)
  detail.value = res.data
  meetingForm.topic = `${question.title} 答疑`
  meetingForm.description = ''
}

async function submitReply() {
  if (!detail.value || !replyContent.value.trim()) {
    ElMessage.warning('请先选择问题并填写回复内容')
    return
  }
  replying.value = true
  try {
    await sendQaMessage(detail.value.question.id, replyContent.value.trim())
    replyContent.value = ''
    ElMessage.success('回复已发送')
    await selectQuestion(detail.value.question)
    await loadQuestions()
  } finally {
    replying.value = false
  }
}

async function submitMeeting() {
  if (!detail.value || !meetingForm.topic.trim() || !meetingForm.scheduledAt) {
    ElMessage.warning('请填写会议主题和预约时间')
    return
  }
  scheduling.value = true
  try {
    const res = await createQaMeeting(detail.value.question.id, {
      topic: meetingForm.topic.trim(),
      description: meetingForm.description.trim(),
      scheduledAt: meetingForm.scheduledAt,
    })
    ElMessage.success('预约已发送给学生')
    await loadQuestions()
    await selectQuestion(res.data.question)
  } finally {
    scheduling.value = false
  }
}

function enterMeeting(meetingId: number) {
  router.push(`/teacher/qa/meetings/${meetingId}`)
}

onMounted(loadQuestions)
</script>

<template>
  <section class="teacher-qa">
    <header class="qa-header">
      <div>
        <h1>互动答疑</h1>
        <p>集中处理学生疑问，回复后可预约一次在线答疑。</p>
      </div>
      <button type="button" class="refresh-btn" @click="loadQuestions"><Refresh />刷新</button>
    </header>

    <div class="stats">
      <div><strong>{{ stats.open }}</strong><span>待回复</span></div>
      <div><strong>{{ stats.scheduled }}</strong><span>已预约</span></div>
      <div><strong>{{ stats.completed }}</strong><span>已完成</span></div>
    </div>

    <div class="workspace">
      <aside class="question-list">
        <div class="filter-row">
          <el-select v-model="statusFilter" placeholder="全部状态" clearable @change="loadQuestions">
            <el-option label="待回复" value="OPEN" />
            <el-option label="已回复" value="ANSWERED" />
            <el-option label="已预约" value="SCHEDULED" />
            <el-option label="已完成" value="COMPLETED" />
          </el-select>
        </div>
        <button v-for="question in questions" :key="question.id" class="question-card" type="button" @click="selectQuestion(question)">
          <span>{{ statusText[question.status] }}</span>
          <strong>{{ question.title }}</strong>
          <small>学生 {{ question.studentId }} · 班级 {{ question.classId }}</small>
        </button>
      </aside>

      <main class="detail-panel">
        <template v-if="detail">
          <section class="question-detail">
            <h2>{{ detail.question.title }}</h2>
            <p>{{ detail.question.content }}</p>
          </section>
          <section class="messages">
            <h3><ChatLineRound />消息记录</h3>
            <div v-for="message in detail.messages" :key="message.id" class="message" :class="message.senderType.toLowerCase()">
              <strong>{{ message.senderType === 'TEACHER' ? '我' : '学生' }}</strong>
              <p>{{ message.content }}</p>
            </div>
          </section>
          <section class="reply-box">
            <el-input v-model="replyContent" type="textarea" :rows="4" placeholder="输入给学生的单独回复" />
            <el-button type="primary" :loading="replying" @click="submitReply">发送回复</el-button>
          </section>
          <section class="meeting-box">
            <h3><Calendar />预约答疑会议</h3>
            <el-input v-model="meetingForm.topic" placeholder="会议主题" />
            <el-date-picker v-model="meetingForm.scheduledAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" placeholder="选择预约时间" />
            <el-input v-model="meetingForm.description" type="textarea" :rows="3" placeholder="会议说明" />
            <div class="meeting-actions">
              <el-button type="success" :loading="scheduling" @click="submitMeeting">发送预约</el-button>
              <el-button v-if="detail.meeting" :icon="VideoCamera" @click="enterMeeting(detail.meeting.id)">进入答疑室</el-button>
            </div>
          </section>
        </template>
        <p v-else class="empty">选择左侧问题开始处理。</p>
      </main>
    </div>
  </section>
</template>

<style scoped>
.teacher-qa { height: 100%; overflow: auto; padding: 24px; box-sizing: border-box; display: flex; flex-direction: column; gap: 18px; }
.qa-header, .stats, .question-list, .detail-panel { background: #fff; border: 1px solid #eef0f2; border-radius: 10px; box-shadow: 0 4px 16px rgba(32, 42, 52, 0.04); }
.qa-header { display: flex; align-items: center; justify-content: space-between; padding: 22px 24px; }
.qa-header h1 { margin: 0; font-size: 24px; }
.qa-header p { margin: 6px 0 0; color: #7b8794; }
.refresh-btn { display: inline-flex; align-items: center; gap: 8px; border: 0; border-radius: 8px; padding: 10px 14px; background: #f0f9f8; color: #31a99b; cursor: pointer; }
.stats { display: grid; grid-template-columns: repeat(3, 1fr); padding: 16px; }
.stats div { display: flex; flex-direction: column; align-items: center; gap: 4px; }
.stats strong { color: #31a99b; font-size: 24px; }
.stats span { color: #7b8794; font-size: 13px; }
.workspace { min-height: 0; display: grid; grid-template-columns: 330px minmax(0, 1fr); gap: 18px; }
.question-list { padding: 16px; display: flex; flex-direction: column; gap: 10px; }
.filter-row { margin-bottom: 6px; }
.question-card { display: flex; flex-direction: column; gap: 8px; border: 1px solid #eef0f2; background: #f8fbfb; border-radius: 8px; padding: 14px; text-align: left; cursor: pointer; }
.question-card span { color: #31a99b; font-size: 12px; font-weight: 700; }
.question-card small, .empty { color: #7b8794; }
.detail-panel { padding: 22px; overflow: auto; }
.question-detail h2, .messages h3, .meeting-box h3 { margin: 0 0 12px; }
.question-detail p { color: #394854; line-height: 1.7; }
.messages, .reply-box, .meeting-box { display: flex; flex-direction: column; gap: 12px; margin-top: 18px; }
.message { padding: 12px; border-radius: 8px; background: #f7f9fa; }
.message.teacher { background: #f0f9f8; }
.message p { margin: 6px 0 0; }
.meeting-actions { display: flex; gap: 10px; }
@media (max-width: 1080px) { .workspace { grid-template-columns: 1fr; } }
</style>
```

- [ ] **Step 2: Create teacher meeting room**

Create `TeacherQaMeetingView.vue`:

```vue
<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Back, SwitchButton, VideoCamera } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { endQaMeeting, getQaMeetingDetail, startQaMeeting, type QaMeetingDetail } from '../../api/qa'

const route = useRoute()
const router = useRouter()
const detail = ref<QaMeetingDetail | null>(null)
const loading = ref(false)
const ending = ref(false)

async function loadMeeting() {
  loading.value = true
  try {
    const id = Number(route.params.id)
    await startQaMeeting(id)
    const res = await getQaMeetingDetail(id)
    detail.value = res.data
  } finally {
    loading.value = false
  }
}

async function finishMeeting() {
  const id = Number(route.params.id)
  ending.value = true
  try {
    await endQaMeeting(id)
    ElMessage.success('答疑已结束')
    router.push('/teacher/qa')
  } finally {
    ending.value = false
  }
}

onMounted(loadMeeting)
</script>

<template>
  <section class="teacher-meeting" v-loading="loading">
    <header class="meeting-header">
      <button type="button" class="back-btn" @click="router.push('/teacher/qa')"><Back />返回</button>
      <div>
        <h1>{{ detail?.meeting.topic || '答疑会议' }}</h1>
        <p>学生 {{ detail?.question.studentId }} · {{ detail?.meeting.scheduledAt?.replace('T', ' ').substring(0, 16) }}</p>
      </div>
      <button type="button" class="end-btn" :disabled="ending" @click="finishMeeting"><SwitchButton />结束答疑</button>
    </header>
    <main class="meeting-body">
      <section class="video-grid">
        <div class="video-card main"><VideoCamera /><strong>教师画面占位</strong></div>
        <div class="video-card"><VideoCamera /><strong>学生画面占位</strong></div>
      </section>
      <aside class="side-card">
        <h2>答疑记录</h2>
        <div v-for="message in detail?.messages || []" :key="message.id" class="message">
          <span>{{ message.senderType === 'TEACHER' ? '教师' : '学生' }}</span>
          <p>{{ message.content }}</p>
        </div>
      </aside>
    </main>
  </section>
</template>

<style scoped>
.teacher-meeting { height: 100%; display: flex; flex-direction: column; gap: 16px; padding: 24px; box-sizing: border-box; background: #f7f9fa; }
.meeting-header, .side-card { background: #fff; border: 1px solid #eef0f2; border-radius: 10px; }
.meeting-header { display: flex; align-items: center; justify-content: space-between; padding: 18px 20px; }
.meeting-header h1 { margin: 0; font-size: 22px; }
.meeting-header p { margin: 4px 0 0; color: #7b8794; }
.back-btn, .end-btn { display: inline-flex; align-items: center; gap: 8px; border: 0; border-radius: 8px; padding: 10px 14px; cursor: pointer; }
.back-btn { background: #eef0f2; color: #4f5963; }
.end-btn { background: #ef4444; color: #fff; }
.meeting-body { min-height: 0; flex: 1; display: grid; grid-template-columns: minmax(0, 1fr) 340px; gap: 16px; }
.video-grid { display: grid; grid-template-columns: 1.3fr 0.7fr; gap: 16px; }
.video-card { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 12px; border-radius: 14px; color: #e2e8f0; background: #111827; min-height: 300px; }
.video-card.main { min-height: 560px; }
.video-card svg { width: 44px; height: 44px; }
.side-card { padding: 18px; overflow: auto; }
.side-card h2 { margin: 0 0 12px; }
.message { margin-bottom: 10px; padding: 12px; border-radius: 8px; background: #f7f9fa; }
.message span { color: #31a99b; font-size: 12px; font-weight: 700; }
.message p { margin: 6px 0 0; }
@media (max-width: 1080px) { .meeting-body, .video-grid { grid-template-columns: 1fr; } }
</style>
```

- [ ] **Step 3: Run frontend build and commit frontend shell**

Run:

```powershell
npm.cmd run build
```

Expected: build passes.

Commit:

```powershell
git add frontend/src/api/qa.ts frontend/src/router/student.ts frontend/src/router/teacher.ts frontend/src/views/student/StudentLayout.vue frontend/src/views/teacher/TeacherLayout.vue frontend/src/views/student/StudentQaView.vue frontend/src/views/student/StudentQaMeetingView.vue frontend/src/views/teacher/TeacherQaView.vue frontend/src/views/teacher/TeacherQaMeetingView.vue
git commit -m "feat: add qa interaction pages"
```

---

### Task 6: End-to-End Verification and Polish

**Files:**
- Modify only files touched in Tasks 1-5 if verification finds compile or runtime issues.

- [ ] **Step 1: Run backend tests**

Run:

```powershell
.\mvnw.cmd test
```

Expected: build success and all backend tests pass.

- [ ] **Step 2: Run frontend build**

Run:

```powershell
npm.cmd run build
```

Expected: TypeScript and Vite build pass.

- [ ] **Step 3: Start backend and frontend for manual smoke test**

Run backend:

```powershell
.\mvnw.cmd spring-boot:run
```

Run frontend in another terminal:

```powershell
npm.cmd run dev
```

Manual checks:

- Student sidebar shows `互动答疑` and opens `/student/qa`.
- Teacher sidebar shows `互动答疑` and opens `/teacher/qa`.
- Student can submit a question for a joined class.
- Teacher can see and reply to the question.
- Teacher can schedule a meeting.
- Student can enter `/student/qa/meetings/:id`.
- Teacher can enter `/teacher/qa/meetings/:id`.
- Teacher can end the meeting and return to `/teacher/qa`.

- [ ] **Step 4: Commit verification fixes if any**

If code changes were needed during verification:

```powershell
git add backend/src/main/java/com/smartcourse/backend frontend/src
git commit -m "fix: polish qa interaction flow"
```

If no code changes were needed, do not create an empty commit.
