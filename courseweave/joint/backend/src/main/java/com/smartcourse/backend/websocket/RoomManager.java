package com.smartcourse.backend.websocket;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

@Component
public class RoomManager {

    private static final Logger log = LoggerFactory.getLogger(RoomManager.class);

    // meetingId -> Set<WebSocketSession>
    private final Map<Long, Set<WebSocketSession>> rooms = new ConcurrentHashMap<>();
    // sessionId -> meetingId
    private final Map<String, Long> sessionMeetingMap = new ConcurrentHashMap<>();
    // sessionId -> userId
    private final Map<String, Long> sessionUserMap = new ConcurrentHashMap<>();
    // sessionId -> user info (senderId:senderType:senderName)
    private final Map<String, String> sessionInfoMap = new ConcurrentHashMap<>();

    public void joinRoom(Long meetingId, WebSocketSession session, Long userId, String senderType, String senderName) {
        String sessionId = session.getId();
        Set<WebSocketSession> roomSessions = rooms.computeIfAbsent(meetingId, k -> ConcurrentHashMap.newKeySet());

        // 同一用户重连时，先踢掉该房间里旧的会话，避免后续信令发到失效连接上。
        roomSessions.removeIf(existingSession -> {
            String existingSessionId = existingSession.getId();
            Long existingMeetingId = sessionMeetingMap.get(existingSessionId);
            Long existingUserId = sessionUserMap.get(existingSessionId);
            if (!meetingId.equals(existingMeetingId) || !userId.equals(existingUserId)) {
                return false;
            }

            sessionMeetingMap.remove(existingSessionId);
            sessionUserMap.remove(existingSessionId);
            sessionInfoMap.remove(existingSessionId);

            if (existingSession.isOpen()) {
                try {
                    existingSession.close();
                } catch (IOException e) {
                    log.warn("Failed to close stale session {}", existingSessionId, e);
                }
            }
            log.info("Removed stale session {} for user {} in meeting {}", existingSessionId, userId, meetingId);
            return true;
        });

        // 保存映射关系
        sessionMeetingMap.put(sessionId, meetingId);
        sessionUserMap.put(sessionId, userId);
        sessionInfoMap.put(sessionId, userId + ":" + senderType + ":" + senderName);

        // 加入房间
        roomSessions.add(session);

        log.info("User {} joined meeting {}, session: {}", userId, meetingId, sessionId);
    }

    public void leaveRoom(WebSocketSession session) {
        String sessionId = session.getId();
        Long meetingId = sessionMeetingMap.remove(sessionId);
        Long userId = sessionUserMap.remove(sessionId);
        sessionInfoMap.remove(sessionId);

        if (meetingId != null) {
            Set<WebSocketSession> roomSessions = rooms.get(meetingId);
            if (roomSessions != null) {
                roomSessions.remove(session);
                if (roomSessions.isEmpty()) {
                    rooms.remove(meetingId);
                }
            }
            log.info("User {} left meeting {}, session: {}", userId, meetingId, sessionId);
        }
    }

    public Long getMeetingId(WebSocketSession session) {
        return sessionMeetingMap.get(session.getId());
    }

    public Long getUserId(WebSocketSession session) {
        return sessionUserMap.get(session.getId());
    }

    public String getUserInfo(WebSocketSession session) {
        return sessionInfoMap.get(session.getId());
    }

    public void broadcast(Long meetingId, String message, WebSocketSession excludeSession) {
        Set<WebSocketSession> roomSessions = rooms.get(meetingId);
        if (roomSessions == null) {
            return;
        }

        for (WebSocketSession session : roomSessions) {
            if (session != excludeSession && session.isOpen()) {
                try {
                    synchronized (session) {
                        session.sendMessage(new TextMessage(message));
                    }
                } catch (IOException e) {
                    log.error("Failed to send message to session {}", session.getId(), e);
                    leaveRoom(session);
                }
            }
        }
    }

    public void broadcast(Long meetingId, String message) {
        broadcast(meetingId, message, null);
    }

    public void sendToOther(Long meetingId, String message, WebSocketSession senderSession) {
        Set<WebSocketSession> roomSessions = rooms.get(meetingId);
        if (roomSessions == null) {
            return;
        }

        Long senderUserId = sessionUserMap.get(senderSession.getId());

        for (WebSocketSession session : roomSessions) {
            if (session == senderSession || !session.isOpen()) {
                continue;
            }

            Long targetUserId = sessionUserMap.get(session.getId());
            if (senderUserId != null && senderUserId.equals(targetUserId)) {
                continue;
            }

            try {
                synchronized (session) {
                    session.sendMessage(new TextMessage(message));
                }
                return; // 1v1 模式，只需要发给对方
            } catch (IOException e) {
                log.error("Failed to send message to session {}", session.getId(), e);
                leaveRoom(session);
            }
        }
    }

    public boolean hasOtherParticipant(Long meetingId, WebSocketSession senderSession) {
        Set<WebSocketSession> roomSessions = rooms.get(meetingId);
        if (roomSessions == null) {
            return false;
        }

        Long senderUserId = sessionUserMap.get(senderSession.getId());
        for (WebSocketSession session : roomSessions) {
            if (session == senderSession || !session.isOpen()) {
                continue;
            }

            Long targetUserId = sessionUserMap.get(session.getId());
            if (senderUserId == null || !senderUserId.equals(targetUserId)) {
                return true;
            }
        }
        return false;
    }

    public int getRoomSize(Long meetingId) {
        Set<WebSocketSession> roomSessions = rooms.get(meetingId);
        return roomSessions != null ? roomSessions.size() : 0;
    }
}
