package com.smartcourse.backend.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.dto.WsMessage;
import com.smartcourse.backend.dto.WsMessage.MessageType;
import com.smartcourse.backend.repository.QaMeetingRepository;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

class WebSocketComponentTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void roomManagerCoversJoinBroadcastSendToOtherAndLeave() throws Exception {
        RoomManager manager = new RoomManager();
        WebSocketSession first = session("s1", true);
        WebSocketSession second = session("s2", true);
        WebSocketSession closed = session("s3", false);

        manager.joinRoom(1L, first, 10L, "STUDENT", "Alice");
        manager.joinRoom(1L, second, 20L, "TEACHER", "Bob");
        manager.joinRoom(1L, closed, 30L, "STUDENT", "Closed");

        assertThat(manager.getRoomSize(1L)).isEqualTo(3);
        assertThat(manager.getMeetingId(first)).isEqualTo(1L);
        assertThat(manager.getUserId(second)).isEqualTo(20L);
        assertThat(manager.getUserInfo(second)).isEqualTo("20:TEACHER:Bob");

        manager.broadcast(1L, "hello", first);
        verify(second).sendMessage(any(TextMessage.class));
        verify(first, never()).sendMessage(any(TextMessage.class));
        verify(closed, never()).sendMessage(any(TextMessage.class));

        manager.sendToOther(1L, "offer", first);
        verify(second, times(2)).sendMessage(any(TextMessage.class));

        WebSocketSession broken = session("s4", true);
        doThrow(new IOException("broken")).when(broken).sendMessage(any(TextMessage.class));
        manager.joinRoom(2L, broken, 40L, "STUDENT", "Broken");
        manager.broadcast(2L, "ignored");

        WebSocketSession sender = session("s5", true);
        WebSocketSession brokenOther = session("s6", true);
        doThrow(new IOException("broken other")).when(brokenOther).sendMessage(any(TextMessage.class));
        manager.joinRoom(3L, sender, 50L, "STUDENT", "Sender");
        manager.joinRoom(3L, brokenOther, 60L, "TEACHER", "Broken Other");
        manager.sendToOther(3L, "ignored", sender);

        manager.leaveRoom(first);
        assertThat(manager.getMeetingId(first)).isNull();
        assertThat(manager.getRoomSize(1L)).isEqualTo(2);

        manager.leaveRoom(second);
        manager.leaveRoom(closed);
        assertThat(manager.getRoomSize(1L)).isZero();
        manager.broadcast(99L, "no room");
        manager.sendToOther(99L, "no room", first);
    }

    @Test
    void handlerCoversJoinLeaveChatSignalingCloseAndTransportError() throws Exception {
        RoomManager roomManager = mock(RoomManager.class);
        QaMeetingRepository meetings = mock(QaMeetingRepository.class);
        var meeting = new com.smartcourse.backend.entity.QaMeeting();
        meeting.setStudentId(10L);
        when(meetings.findById(1L)).thenReturn(java.util.Optional.of(meeting));
        QaWebSocketHandler handler = new QaWebSocketHandler(roomManager, meetings);
        WebSocketSession session = session("ws-1", true);
        when(roomManager.getMeetingId(session)).thenReturn(null);
        when(session.getPrincipal()).thenReturn(() -> "10");

        handler.afterConnectionEstablished(session);
        handler.handleTextMessage(session, new TextMessage(json(WsMessage.join(1L, 10L, "STUDENT", "Alice"))));
        verify(roomManager).joinRoom(1L, session, 10L, "STUDENT", "Alice");
        ArgumentCaptor<String> joinJson = ArgumentCaptor.forClass(String.class);
        verify(roomManager).broadcast(eq(1L), joinJson.capture(), eq(session));
        assertThat(read(joinJson.getValue()).getType()).isEqualTo(MessageType.JOIN);

        when(roomManager.getMeetingId(session)).thenReturn(null);
        handler.handleTextMessage(session, new TextMessage(json(WsMessage.chat(1L, 10L, "STUDENT", "Alice", "not joined"))));
        verify(roomManager, never()).broadcast(eq(1L), eq("not joined"));

        when(roomManager.getMeetingId(session)).thenReturn(1L);
        when(roomManager.getUserId(session)).thenReturn(10L);
        when(roomManager.hasOtherParticipant(1L, session)).thenReturn(true);
        handler.handleTextMessage(session, new TextMessage(json(WsMessage.chat(1L, 999L, "STUDENT", "Alice", "hello"))));
        ArgumentCaptor<String> chatJson = ArgumentCaptor.forClass(String.class);
        verify(roomManager).broadcast(eq(1L), chatJson.capture());
        WsMessage chat = read(chatJson.getValue());
        assertThat(chat.getType()).isEqualTo(MessageType.CHAT);
        assertThat(chat.getSenderId()).isEqualTo(10L);

        for (MessageType type : new MessageType[] {MessageType.OFFER, MessageType.ANSWER, MessageType.ICE_CANDIDATE, MessageType.END}) {
            WsMessage signal = new WsMessage();
            signal.setType(type);
            signal.setMeetingId(1L);
            handler.handleTextMessage(session, new TextMessage(json(signal)));
        }
        verify(roomManager, times(4)).sendToOther(eq(1L), any(String.class), eq(session));

        handler.handleTextMessage(session, new TextMessage(json(WsMessage.leave(1L, 10L, "STUDENT", "Alice"))));
        verify(roomManager).leaveRoom(session);

        when(roomManager.getUserInfo(session)).thenReturn("10:STUDENT:Alice");
        handler.afterConnectionClosed(session, CloseStatus.NORMAL);
        verify(roomManager, org.mockito.Mockito.times(2)).leaveRoom(session);

        WebSocketSession errorSession = session("ws-err", true);
        handler.handleTransportError(errorSession, new IllegalStateException("network"));
        verify(errorSession).close();
    }

    @Test
    void handlerCoversBroadcastAndSignalingFailureBranches() throws Exception {
        RoomManager roomManager = mock(RoomManager.class);
        QaMeetingRepository meetings = mock(QaMeetingRepository.class);
        var meeting = new com.smartcourse.backend.entity.QaMeeting();
        meeting.setStudentId(10L);
        when(meetings.findById(1L)).thenReturn(java.util.Optional.of(meeting));
        QaWebSocketHandler handler = new QaWebSocketHandler(roomManager, meetings);
        WebSocketSession session = session("ws-fail", true);
        when(roomManager.getMeetingId(session)).thenReturn(null);
        when(session.getPrincipal()).thenReturn(() -> "10");

        doThrow(new IllegalStateException("join broadcast failed"))
                .when(roomManager).broadcast(eq(1L), any(String.class), eq(session));
        handler.handleTextMessage(session, new TextMessage(json(WsMessage.join(1L, 10L, "STUDENT", "Alice"))));

        when(roomManager.getMeetingId(session)).thenReturn(1L);
        when(roomManager.getUserId(session)).thenReturn(10L);
        handler.handleTextMessage(session, new TextMessage(json(WsMessage.leave(1L, 10L, "STUDENT", "Alice"))));

        when(roomManager.getUserInfo(session)).thenReturn("10");
        handler.afterConnectionClosed(session, CloseStatus.NORMAL);

        doThrow(new IllegalStateException("chat broadcast failed"))
                .when(roomManager).broadcast(eq(1L), any(String.class));
        handler.handleTextMessage(session, new TextMessage(json(WsMessage.chat(1L, 10L, "STUDENT", "Alice", "hello"))));

        doThrow(new IllegalStateException("send failed"))
                .when(roomManager).sendToOther(eq(1L), any(String.class), eq(session));
        when(roomManager.hasOtherParticipant(1L, session)).thenReturn(true);
        WsMessage offer = new WsMessage();
        offer.setType(MessageType.OFFER);
        offer.setMeetingId(1L);
        handler.handleTextMessage(session, new TextMessage(json(offer)));
        WsMessage end = new WsMessage();
        end.setType(MessageType.END);
        end.setMeetingId(1L);
        handler.handleTextMessage(session, new TextMessage(json(end)));
    }

    @Test
    void handlerIgnoresSignalingAndEndWhenSessionIsNotInRoom() throws Exception {
        RoomManager roomManager = mock(RoomManager.class);
        QaWebSocketHandler handler = new QaWebSocketHandler(roomManager, mock(QaMeetingRepository.class));
        WebSocketSession session = session("ws-no-room", true);
        when(roomManager.getMeetingId(session)).thenReturn(null);

        WsMessage answer = new WsMessage();
        answer.setType(MessageType.ANSWER);
        answer.setMeetingId(1L);
        handler.handleTextMessage(session, new TextMessage(json(answer)));

        WsMessage end = new WsMessage();
        end.setType(MessageType.END);
        end.setMeetingId(1L);
        handler.handleTextMessage(session, new TextMessage(json(end)));

        verify(roomManager, never()).sendToOther(eq(1L), any(String.class), eq(session));
    }

    @Test
    void handlerIgnoresMessagesWithoutType() throws Exception {
        RoomManager roomManager = mock(RoomManager.class);
        QaWebSocketHandler handler = new QaWebSocketHandler(roomManager, mock(QaMeetingRepository.class));
        WebSocketSession session = session("ws-missing-type", true);

        assertThatThrownBy(() -> handler.handleTextMessage(session, new TextMessage("{}")))
                .isInstanceOf(NullPointerException.class);

        verify(roomManager, never()).joinRoom(any(), any(), any(), any(), any());
        verify(roomManager, never()).broadcast(any(), any(String.class));
        verify(roomManager, never()).sendToOther(any(), any(String.class), any());
    }

    @Test
    void handlerDoesNotRequireSyntheticSwitchMapClass() {
        assertThat(QaWebSocketHandler.class.getResource("QaWebSocketHandler$1.class")).isNull();
    }

    private WebSocketSession session(String id, boolean open) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(open);
        return session;
    }

    private String json(WsMessage message) throws Exception {
        return objectMapper.writeValueAsString(message);
    }

    private WsMessage read(String json) throws Exception {
        return objectMapper.readValue(json, WsMessage.class);
    }
}
