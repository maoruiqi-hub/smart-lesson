package com.smartcourse.backend.controller;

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
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.QaMeetingRepository;
import com.smartcourse.backend.repository.QaMessageRepository;
import com.smartcourse.backend.repository.QaQuestionRepository;
import com.smartcourse.backend.repository.TeachingClassRepository;
import com.smartcourse.backend.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
        ClassStudent relation = classStudentRepository.findByClassIdAndStudentIdAndDeletedFalse(request.classId(), studentId)
                .filter(item -> "ACTIVE".equals(item.getStatus()))
                .orElseThrow(() -> new BusinessException(403, "只能向已加入班级的教师提问"));

        QaQuestion question = new QaQuestion();
        question.setClassId(relation.getClassId());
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

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("question", savedQuestion);
        data.put("messages", List.of(savedMessage));
        data.put("meeting", null);
        return ApiResponse.success(data);
    }

    @GetMapping("/questions/student")
    public ApiResponse<List<QaQuestion>> listStudentQuestions(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long studentId = parseUserId(authorization);
        return ApiResponse.success(questionRepository.findByStudentIdAndDeletedFalse(studentId).stream()
                .peek(this::fillQuestionDisplayNames)
                .toList());
    }

    @GetMapping("/questions/teacher")
    public ApiResponse<List<QaQuestion>> listTeacherQuestions(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String status
    ) {
        Long teacherId = parseUserId(authorization);
        if (!isBlank(status)) {
            return ApiResponse.success(questionRepository.findByTeacherIdAndStatusAndDeletedFalse(teacherId, status).stream()
                    .peek(this::fillQuestionDisplayNames)
                    .toList());
        }
        return ApiResponse.success(questionRepository.findByTeacherIdAndDeletedFalse(teacherId).stream()
                .peek(this::fillQuestionDisplayNames)
                .toList());
    }

    @GetMapping("/questions/{questionId}")
    public ApiResponse<Map<String, Object>> getQuestionDetail(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long questionId
    ) {
        Long userId = parseUserId(authorization);
        QaQuestion question = findVisibleQuestion(questionId, userId);
        return ApiResponse.success(buildQuestionPayload(question));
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

        String senderType = resolveSenderType(question, userId);
        QaMessage message = new QaMessage();
        message.setQuestionId(question.getId());
        message.setSenderId(userId);
        message.setSenderType(senderType);
        message.setContent(request.content().trim());
        QaMessage saved = messageRepository.save(message);

        if ("TEACHER".equals(senderType) && "OPEN".equals(question.getStatus())) {
            question.setStatus("ANSWERED");
            questionRepository.save(question);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("question", question);
        data.put("message", saved);
        data.put("messages", messageRepository.findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(questionId));
        data.put("meeting", meetingRepository.findFirstByQuestionIdAndDeletedFalseOrderByScheduledAtDesc(questionId).orElse(null));
        return ApiResponse.success(data);
    }

    @PutMapping("/questions/{questionId}/status")
    public ApiResponse<QaQuestion> updateQuestionStatus(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long questionId,
            @RequestBody UpdateQaStatusRequest request
    ) {
        Long userId = parseUserId(authorization);
        QaQuestion question = findVisibleQuestion(questionId, userId);
        if (isBlank(request.status())) {
            throw new BusinessException(400, "状态不能为空");
        }
        if (!question.getTeacherId().equals(userId)) {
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
        if (!question.getTeacherId().equals(teacherId)) {
            throw new BusinessException(403, "只有授课教师可以预约答疑");
        }
        if (isBlank(request.topic()) || request.scheduledAt() == null) {
            throw new BusinessException(400, "会议主题和预约时间不能为空");
        }
        if (request.scheduledAt().isBefore(LocalDateTime.now())) {
            throw new BusinessException(400, "预约时间不能早于当前时间");
        }

        QaMeeting meeting = new QaMeeting();
        meeting.setQuestionId(question.getId());
        meeting.setClassId(question.getClassId());
        meeting.setStudentId(question.getStudentId());
        meeting.setTeacherId(question.getTeacherId());
        meeting.setTopic(request.topic().trim());
        meeting.setDescription(isBlank(request.description()) ? null : request.description().trim());
        meeting.setScheduledAt(request.scheduledAt());
        meeting.setStatus("SCHEDULED");
        QaMeeting saved = meetingRepository.save(meeting);

        question.setStatus("SCHEDULED");
        questionRepository.save(question);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("question", question);
        data.put("meeting", saved);
        return ApiResponse.success(data);
    }

    @GetMapping("/meetings/student")
    public ApiResponse<List<QaMeeting>> listStudentMeetings(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long studentId = parseUserId(authorization);
        return ApiResponse.success(meetingRepository.findByStudentIdAndDeletedFalseAndStudentDeletedFalse(studentId).stream()
                .peek(this::fillMeetingDisplayNames)
                .toList());
    }

    @GetMapping("/meetings/teacher")
    public ApiResponse<List<QaMeeting>> listTeacherMeetings(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long teacherId = parseUserId(authorization);
        return ApiResponse.success(meetingRepository.findByTeacherIdAndDeletedFalseAndTeacherDeletedFalse(teacherId).stream()
                .peek(this::fillMeetingDisplayNames)
                .toList());
    }

    @GetMapping("/meetings/{meetingId}")
    public ApiResponse<Map<String, Object>> getMeetingDetail(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long meetingId
    ) {
        Long userId = parseUserId(authorization);
        QaMeeting meeting = findVisibleMeeting(meetingId, userId);
        QaQuestion question = findQuestion(meeting.getQuestionId());
        return ApiResponse.success(buildMeetingPayload(question, meeting));
    }

    @PutMapping("/meetings/{meetingId}/start")
    public ApiResponse<Map<String, Object>> startMeeting(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long meetingId
    ) {
        Long userId = parseUserId(authorization);
        QaMeeting meeting = findVisibleMeeting(meetingId, userId);
        QaQuestion question = findQuestion(meeting.getQuestionId());
        if (!"ENDED".equals(meeting.getStatus())) {
            meeting.setStatus("IN_PROGRESS");
            meetingRepository.save(meeting);
        }
        return ApiResponse.success(buildMeetingPayload(question, meeting));
    }

    @PutMapping("/meetings/{meetingId}/end")
    public ApiResponse<Map<String, Object>> endMeeting(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long meetingId
    ) {
        Long teacherId = parseUserId(authorization);
        QaMeeting meeting = findVisibleMeeting(meetingId, teacherId);
        if (!meeting.getTeacherId().equals(teacherId)) {
            throw new BusinessException(403, "只有教师可以结束答疑");
        }
        QaQuestion question = findQuestion(meeting.getQuestionId());
        meeting.setStatus("ENDED");
        meetingRepository.save(meeting);
        question.setStatus("COMPLETED");
        questionRepository.save(question);
        return ApiResponse.success(buildMeetingPayload(question, meeting));
    }

    @DeleteMapping("/meetings/{meetingId}")
    public ApiResponse<Map<String, Object>> deleteMeeting(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long meetingId
    ) {
        Long userId = parseUserId(authorization);
        QaMeeting meeting = findVisibleMeeting(meetingId, userId);
        if (!meeting.getTeacherId().equals(userId) && !meeting.getStudentId().equals(userId)) {
            throw new BusinessException(403, "只有答疑双方可以删除答疑记录");
        }
        if ("IN_PROGRESS".equals(meeting.getStatus())) {
            throw new BusinessException(400, "进行中的答疑会议不能删除，请先结束答疑");
        }

        // 单向删除：教师删除只对教师隐藏，学生删除只对学生隐藏
        if (meeting.getTeacherId().equals(userId)) {
            meeting.setTeacherDeleted(true);
        } else {
            meeting.setStudentDeleted(true);
        }
        meetingRepository.save(meeting);

        // 如果双方都删除了，才真正删除整条记录
        if (Boolean.TRUE.equals(meeting.getTeacherDeleted()) && Boolean.TRUE.equals(meeting.getStudentDeleted())) {
            QaQuestion question = findQuestion(meeting.getQuestionId());
            meeting.setDeleted(true);
            meetingRepository.save(meeting);

            QaMeeting latestMeeting = meetingRepository.findFirstByQuestionIdAndDeletedFalseOrderByScheduledAtDesc(question.getId())
                    .orElse(null);
            if (latestMeeting != null) {
                question.setStatus(latestMeeting.getStatus().equals("ENDED") ? "COMPLETED" : "SCHEDULED");
            } else if (!"COMPLETED".equals(question.getStatus())) {
                question.setStatus(resolveQuestionStatusAfterMeetingDelete(question.getId()));
            }
            questionRepository.save(question);
        }

        return ApiResponse.success(Map.of("meeting", meeting));
    }

    private Map<String, Object> buildQuestionPayload(QaQuestion question) {
        fillQuestionDisplayNames(question);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("question", question);
        data.put("messages", messageRepository.findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(question.getId()));
        data.put("meeting", meetingRepository.findFirstByQuestionIdAndDeletedFalseOrderByScheduledAtDesc(question.getId())
                .map(meeting -> {
                    fillMeetingDisplayNames(meeting);
                    return meeting;
                })
                .orElse(null));
        return data;
    }

    private Map<String, Object> buildMeetingPayload(QaQuestion question, QaMeeting meeting) {
        fillQuestionDisplayNames(question);
        fillMeetingDisplayNames(meeting);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("question", question);
        data.put("meeting", meeting);
        data.put("messages", messageRepository.findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(question.getId()));
        return data;
    }

    private QaQuestion findQuestion(Long questionId) {
        return questionRepository.findById(questionId)
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "答疑记录不存在"));
    }

    private QaQuestion findVisibleQuestion(Long questionId, Long userId) {
        QaQuestion question = findQuestion(questionId);
        if (question.getStudentId().equals(userId) || question.getTeacherId().equals(userId)) {
            return question;
        }
        throw new BusinessException(403, "无权查看该问题");
    }

    private QaMeeting findVisibleMeeting(Long meetingId, Long userId) {
        QaMeeting meeting = meetingRepository.findById(meetingId)
                .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                .orElseThrow(() -> new BusinessException(404, "会议不存在"));
        if (meeting.getStudentId().equals(userId) || meeting.getTeacherId().equals(userId)) {
            return meeting;
        }
        throw new BusinessException(403, "无权查看该会议");
    }

    private String resolveSenderType(QaQuestion question, Long userId) {
        if (question.getTeacherId().equals(userId)) {
            return "TEACHER";
        }
        if (question.getStudentId().equals(userId)) {
            return "STUDENT";
        }
        throw new BusinessException(403, "无权回复该问题");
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

    private void fillQuestionDisplayNames(QaQuestion question) {
        if (question.getClassId() != null) {
            teachingClassRepository.findById(question.getClassId())
                    .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                    .ifPresent(item -> question.setClassName(item.getClassName()));
        }
        if (question.getStudentId() != null) {
            userRepository.findByIdAndDeletedFalse(question.getStudentId())
                    .ifPresent(item -> question.setStudentName(item.getRealName()));
        }
        if (question.getTeacherId() != null) {
            userRepository.findByIdAndDeletedFalse(question.getTeacherId())
                    .ifPresent(item -> question.setTeacherName(item.getRealName()));
        }
    }

    private void fillMeetingDisplayNames(QaMeeting meeting) {
        if (meeting.getClassId() != null) {
            teachingClassRepository.findById(meeting.getClassId())
                    .filter(item -> !Boolean.TRUE.equals(item.getDeleted()))
                    .ifPresent(item -> meeting.setClassName(item.getClassName()));
        }
        if (meeting.getStudentId() != null) {
            userRepository.findByIdAndDeletedFalse(meeting.getStudentId())
                    .ifPresent(item -> meeting.setStudentName(item.getRealName()));
        }
        if (meeting.getTeacherId() != null) {
            userRepository.findByIdAndDeletedFalse(meeting.getTeacherId())
                    .ifPresent(item -> meeting.setTeacherName(item.getRealName()));
        }
    }

    private String resolveQuestionStatusAfterMeetingDelete(Long questionId) {
        List<QaMessage> messages = messageRepository.findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(questionId);
        boolean teacherReplied = messages.stream().anyMatch(item -> "TEACHER".equals(item.getSenderType()));
        return teacherReplied ? "ANSWERED" : "OPEN";
    }
}
