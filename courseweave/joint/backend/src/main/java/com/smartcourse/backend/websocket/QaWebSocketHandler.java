package com.smartcourse.backend.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.dto.WsMessage;
import com.smartcourse.backend.dto.WsMessage.MessageType;
import com.smartcourse.backend.entity.QaMeeting;
import com.smartcourse.backend.repository.QaMeetingRepository;
import java.net.URI;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
public class QaWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(QaWebSocketHandler.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RoomManager roomManager;
    private final QaMeetingRepository qaMeetingRepository;

    public QaWebSocketHandler(RoomManager roomManager, QaMeetingRepository qaMeetingRepository) {
        this.roomManager = roomManager;
        this.qaMeetingRepository = qaMeetingRepository;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        log.info("WebSocket connection established: {}", session.getId());
        // 连接建立后等待客户端发送 JOIN 消息
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String payload = message.getPayload();
        WsMessage wsMessage = objectMapper.readValue(payload, WsMessage.class);

        log.debug("Received message: type={}, meetingId={}, senderId={}",
                wsMessage.getType(), wsMessage.getMeetingId(), wsMessage.getSenderId());

        MessageType type = wsMessage.getType();
        if (type == null) {
            throw new NullPointerException("message type is required");
        }
        if (type == MessageType.JOIN) {
            var principal = session.getPrincipal();
            Long meetingId = wsMessage.getMeetingId();
            QaMeeting meeting = meetingId == null ? null : qaMeetingRepository.findById(meetingId)
                    .filter(item -> !Boolean.TRUE.equals(item.getDeleted())).orElse(null);
            if (principal == null || meeting == null || roomManager.getMeetingId(session) != null) {
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }
            String user = principal.getName();
            if (meeting.getStudentId() != null && user.equals(meeting.getStudentId().toString())) {
                wsMessage.setSenderId(meeting.getStudentId());
                wsMessage.setSenderType("STUDENT");
            } else if (meeting.getTeacherId() != null && user.equals(meeting.getTeacherId().toString())) {
                wsMessage.setSenderId(meeting.getTeacherId());
                wsMessage.setSenderType("TEACHER");
            } else {
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }
            handleJoin(session, wsMessage);
        } else if (type == MessageType.LEAVE) {
            handleLeave(session, wsMessage);
        } else if (type == MessageType.CHAT) {
            handleChat(session, wsMessage);
        } else if (type == MessageType.READY
                || type == MessageType.OFFER
                || type == MessageType.ANSWER
                || type == MessageType.ICE_CANDIDATE) {
            handleSignaling(session, wsMessage);
        } else if (type == MessageType.END) {
            handleEnd(session, wsMessage);
        } else {
            log.warn("Unknown message type: {}", type);
        }
    }

    private void handleJoin(WebSocketSession session, WsMessage wsMessage) {
        Long meetingId = wsMessage.getMeetingId();
        Long senderId = wsMessage.getSenderId();
        String senderType = wsMessage.getSenderType();
        String senderName = wsMessage.getSenderName();

        // 加入房间
        roomManager.joinRoom(meetingId, session, senderId, senderType, senderName);

        // 通知房间内其他人
        WsMessage joinMsg = WsMessage.join(meetingId, senderId, senderType, senderName);
        try {
            String json = objectMapper.writeValueAsString(joinMsg);
            roomManager.broadcast(meetingId, json, session);
        } catch (Exception e) {
            log.error("Failed to broadcast join message", e);
        }
    }

    private void handleLeave(WebSocketSession session, WsMessage wsMessage) {
        Long meetingId = roomManager.getMeetingId(session);
        Long senderId = roomManager.getUserId(session);

        if (meetingId != null) {
            // 通知房间内其他人
            WsMessage leaveMsg = WsMessage.leave(meetingId, senderId,
                    wsMessage.getSenderType(), wsMessage.getSenderName());
            try {
                String json = objectMapper.writeValueAsString(leaveMsg);
                roomManager.broadcast(meetingId, json, session);
            } catch (Exception e) {
                log.error("Failed to broadcast leave message", e);
            }
        }

        // 离开房间
        roomManager.leaveRoom(session);
    }

    private void handleChat(WebSocketSession session, WsMessage wsMessage) {
        Long meetingId = roomManager.getMeetingId(session);
        if (meetingId == null) {
            log.warn("Session {} is not in any room", session.getId());
            return;
        }

        // 广播消息给房间内所有人（包括发送者）
        wsMessage.setSenderId(roomManager.getUserId(session));
        try {
            String json = objectMapper.writeValueAsString(wsMessage);
            roomManager.broadcast(meetingId, json);
        } catch (Exception e) {
            log.error("Failed to broadcast chat message", e);
        }
    }

    private void handleSignaling(WebSocketSession session, WsMessage wsMessage) {
        Long meetingId = roomManager.getMeetingId(session);
        if (meetingId == null) {
            log.warn("Session {} is not in any room", session.getId());
            return;
        }

        if (!roomManager.hasOtherParticipant(meetingId, session)) {
            log.info("No other participant available for signaling in meeting {}, session {}", meetingId, session.getId());
            return;
        }

        // 信令消息只转发给对方（1v1 模式）
        wsMessage.setSenderId(roomManager.getUserId(session));
        try {
            String json = objectMapper.writeValueAsString(wsMessage);
            roomManager.sendToOther(meetingId, json, session);
        } catch (Exception e) {
            log.error("Failed to send signaling message", e);
        }
    }

    private void handleEnd(WebSocketSession session, WsMessage wsMessage) {
        Long meetingId = roomManager.getMeetingId(session);
        if (meetingId == null) {
            log.warn("Session {} is not in any room", session.getId());
            return;
        }

        wsMessage.setSenderId(roomManager.getUserId(session));
        try {
            String json = objectMapper.writeValueAsString(wsMessage);
            roomManager.sendToOther(meetingId, json, session);
        } catch (Exception e) {
            log.error("Failed to send end message", e);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        Long meetingId = roomManager.getMeetingId(session);
        Long senderId = roomManager.getUserId(session);
        String userInfo = roomManager.getUserInfo(session);

        // 浏览器切后台、刷新或网络抖动也会触发 close；只有显式 LEAVE 才通知对方离开。
        roomManager.leaveRoom(session);
        log.info("WebSocket connection closed: {}", session.getId());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        log.error("WebSocket transport error for session {}", session.getId(), exception);
        if (session.isOpen()) {
            session.close();
        }
    }
}
