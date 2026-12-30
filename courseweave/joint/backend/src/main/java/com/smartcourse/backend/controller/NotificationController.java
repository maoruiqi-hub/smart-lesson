package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.Notification;
import com.smartcourse.backend.repository.NotificationRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "通知管理")
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    @org.springframework.beans.factory.annotation.Autowired private com.smartcourse.backend.service.ClassAccess access;

    private final NotificationRepository notificationRepository;

    public NotificationController(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Operation(summary = "获取通知列表")
    @GetMapping
    public ApiResponse<List<Map<String, Object>>> getNotifications(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long userId = parseUserId(authorization);
        List<Notification> notifications = notificationRepository.findByUserIdAndDeletedFalseOrderByCreatedAtDesc(userId);

        List<Map<String, Object>> result = new ArrayList<>();
        for (Notification n : notifications) {
            result.add(formatNotification(n));
        }
        return ApiResponse.success(result);
    }

    @Operation(summary = "获取未读通知数量")
    @GetMapping("/unread-count")
    public ApiResponse<Map<String, Object>> getUnreadCount(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long userId = parseUserId(authorization);
        long count = notificationRepository.countByUserIdAndIsReadFalseAndDeletedFalse(userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", count);
        return ApiResponse.success(result);
    }

    @Operation(summary = "创建通知")
    @PostMapping
    public ApiResponse<Map<String, Object>> createNotification(
            @RequestBody CreateNotificationRequest request
    ) {
        if (request.userId == null || request.title == null || request.title.isBlank()) {
            throw new BusinessException(400, "用户ID和标题不能为空");
        }

        Notification notification = new Notification();
        notification.setUserId(request.userId);
        notification.setTitle(request.title.trim());
        notification.setContent(request.content != null ? request.content : "");
        notification.setType(request.type != null ? request.type : "SYSTEM");
        notification.setLink(request.link != null ? request.link : "");
        notification.setIsRead(false);
        notification.setCreatedAt(LocalDateTime.now());
        notification.setUpdatedAt(LocalDateTime.now());
        Notification saved = notificationRepository.save(notification);

        return ApiResponse.success(formatNotification(saved));
    }

    @Operation(summary = "标记通知已读")
    @PutMapping("/{notificationId}/read")
    public ApiResponse<Void> markAsRead(@PathVariable Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .filter(item -> access.userId().equals(item.getUserId()))
                .orElseThrow(() -> new BusinessException(404, "通知不存在"));
        notification.setIsRead(true);
        notification.setUpdatedAt(LocalDateTime.now());
        notificationRepository.save(notification);
        return ApiResponse.success();
    }

    @Operation(summary = "标记所有通知已读")
    @PutMapping("/read-all")
    public ApiResponse<Void> markAllAsRead(
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        Long userId = parseUserId(authorization);
        List<Notification> notifications = notificationRepository.findByUserIdAndDeletedFalseOrderByCreatedAtDesc(userId);
        for (Notification n : notifications) {
            if (!Boolean.TRUE.equals(n.getIsRead())) {
                n.setIsRead(true);
                n.setUpdatedAt(LocalDateTime.now());
                notificationRepository.save(n);
            }
        }
        return ApiResponse.success();
    }

    private Map<String, Object> formatNotification(Notification n) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", n.getId());
        item.put("userId", n.getUserId());
        item.put("title", n.getTitle());
        item.put("content", n.getContent());
        item.put("type", n.getType());
        item.put("link", n.getLink());
        item.put("isRead", n.getIsRead());
        item.put("createdAt", n.getCreatedAt());
        return item;
    }

    private Long parseUserId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer user-")) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        return Long.valueOf(authorization.substring("Bearer user-".length()));
    }

    public static class CreateNotificationRequest {
        public Long userId;
        public String title;
        public String content;
        public String type;
        public String link;
    }
}
