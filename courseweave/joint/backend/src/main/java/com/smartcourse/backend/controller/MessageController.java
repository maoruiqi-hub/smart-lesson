package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.Message;
import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.MessageRepository;
import com.smartcourse.backend.repository.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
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
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "消息管理")
@RestController
@RequestMapping("/api/messages")
public class MessageController {
    @org.springframework.beans.factory.annotation.Autowired private com.smartcourse.backend.service.ClassAccess access;

    private static final Comparator<Message> CHRONOLOGICAL = Comparator
            .comparing(Message::getCreatedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(Message::getId);

    private final MessageRepository messageRepository;
    private final UserRepository userRepository;

    public MessageController(MessageRepository messageRepository, UserRepository userRepository) {
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
    }

    @Operation(summary = "发送消息")
    @PostMapping
    public ApiResponse<Map<String, Object>> sendMessage(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody SendMessageRequest request
    ) {
        Long senderId = parseUserId(authorization);
        if (request.receiverId == null || request.content == null || request.content.isBlank()) {
            throw new BusinessException(400, "接收者和消息内容不能为空");
        }

        Message message = new Message();
        message.setSenderId(senderId);
        message.setReceiverId(request.receiverId);
        message.setContent(request.content.trim());
        message.setIsRead(false);
        message.setCreatedAt(LocalDateTime.now());
        message.setUpdatedAt(LocalDateTime.now());
        Message saved = messageRepository.save(message);

        return ApiResponse.success(formatMessage(saved));
    }

    @Operation(summary = "获取消息列表（按对话分组）")
    @GetMapping
    public ApiResponse<List<Map<String, Object>>> getConversations(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long userId = parseUserId(authorization);
        List<Message> sent = messageRepository.findBySenderIdAndDeletedFalseOrderByCreatedAtDesc(userId);
        List<Message> received = messageRepository.findByReceiverIdAndDeletedFalseOrderByCreatedAtDesc(userId);

        Map<Long, Long> unreadByUser = new HashMap<>();
        for (Message message : received) {
            if (!Boolean.TRUE.equals(message.getIsRead())) {
                unreadByUser.merge(message.getSenderId(), 1L, Long::sum);
            }
        }
        Map<Long, Message> latestByUser = new LinkedHashMap<>();
        java.util.stream.Stream.concat(sent.stream(), received.stream())
                .sorted(CHRONOLOGICAL.reversed())
                .forEachOrdered(message -> {
                    Long peer = userId.equals(message.getSenderId()) ? message.getReceiverId() : message.getSenderId();
                    latestByUser.putIfAbsent(peer, message);
                });

        List<Map<String, Object>> conversations = new ArrayList<>();
        for (Map.Entry<Long, Message> entry : latestByUser.entrySet()) {
            Long otherUserId = entry.getKey();
            Message latest = entry.getValue();
            User otherUser = userRepository.findByIdAndDeletedFalse(otherUserId).orElse(null);
            if (otherUser == null) continue;

            Map<String, Object> conv = new LinkedHashMap<>();
            conv.put("userId", otherUserId);
            conv.put("userName", otherUser.getRealName());
            conv.put("userType", otherUser.getUserType());
            conv.put("lastMessage", latest.getContent());
            conv.put("lastTime", latest.getCreatedAt());
            conv.put("unreadCount", unreadByUser.getOrDefault(otherUserId, 0L));
            conversations.add(conv);
        }

        return ApiResponse.success(conversations);
    }

    @Operation(summary = "获取与某用户的对话")
    @GetMapping("/conversation/{userId}")
    public ApiResponse<List<Map<String, Object>>> getConversation(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long userId
    ) {
        Long currentUserId = parseUserId(authorization);
        List<Message> messages1 = messageRepository.findBySenderIdAndReceiverIdAndDeletedFalseOrderByCreatedAtAsc(currentUserId, userId);
        List<Message> messages2 = messageRepository.findBySenderIdAndReceiverIdAndDeletedFalseOrderByCreatedAtAsc(userId, currentUserId);

        List<Message> allMessages = new ArrayList<>();
        allMessages.addAll(messages1);
        allMessages.addAll(messages2);
        allMessages.sort(CHRONOLOGICAL);

        List<Map<String, Object>> result = new ArrayList<>();
        for (Message m : allMessages) {
            result.add(formatMessage(m));
        }
        return ApiResponse.success(result);
    }

    @Operation(summary = "标记消息已读")
    @PutMapping("/{messageId}/read")
    public ApiResponse<Void> markAsRead(@PathVariable Long messageId) {
        Message message = messageRepository.findById(messageId)
                .filter(item -> access.userId().equals(item.getReceiverId()))
                .orElseThrow(() -> new BusinessException(404, "消息不存在"));
        message.setIsRead(true);
        message.setUpdatedAt(LocalDateTime.now());
        messageRepository.save(message);
        return ApiResponse.success();
    }

    @Operation(summary = "标记与某用户的消息已读")
    @PutMapping("/conversation/{userId}/read-all")
    public ApiResponse<Void> markAllAsRead(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long userId
    ) {
        Long currentUserId = parseUserId(authorization);
        List<Message> messages = messageRepository.findBySenderIdAndReceiverIdAndDeletedFalseOrderByCreatedAtAsc(userId, currentUserId);
        for (Message m : messages) {
            if (!Boolean.TRUE.equals(m.getIsRead())) {
                m.setIsRead(true);
                m.setUpdatedAt(LocalDateTime.now());
                messageRepository.save(m);
            }
        }
        return ApiResponse.success();
    }

    @Operation(summary = "删除与某用户的对话")
    @DeleteMapping("/conversation/{userId}")
    public ApiResponse<Void> deleteConversation(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long userId
    ) {
        Long currentUserId = parseUserId(authorization);
        List<Message> sent = messageRepository.findBySenderIdAndReceiverIdAndDeletedFalseOrderByCreatedAtAsc(currentUserId, userId);
        List<Message> received = messageRepository.findBySenderIdAndReceiverIdAndDeletedFalseOrderByCreatedAtAsc(userId, currentUserId);

        for (Message m : sent) {
            m.setDeleted(true);
            m.setUpdatedAt(LocalDateTime.now());
            messageRepository.save(m);
        }
        for (Message m : received) {
            m.setDeleted(true);
            m.setUpdatedAt(LocalDateTime.now());
            messageRepository.save(m);
        }
        return ApiResponse.success();
    }

    private Map<String, Object> formatMessage(Message m) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", m.getId());
        item.put("senderId", m.getSenderId());
        item.put("receiverId", m.getReceiverId());
        item.put("content", m.getContent());
        item.put("isRead", m.getIsRead());
        item.put("createdAt", m.getCreatedAt());
        return item;
    }

    private Long parseUserId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer user-")) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        return Long.valueOf(authorization.substring("Bearer user-".length()));
    }

    public static class SendMessageRequest {
        public Long receiverId;
        public String content;
    }
}
