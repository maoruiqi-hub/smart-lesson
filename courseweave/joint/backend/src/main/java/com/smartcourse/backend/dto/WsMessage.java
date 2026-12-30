package com.smartcourse.backend.dto;

public class WsMessage {

    public enum MessageType {
        JOIN, LEAVE, CHAT, READY, OFFER, ANSWER, ICE_CANDIDATE, END
    }

    private MessageType type;
    private Long meetingId;
    private Long senderId;
    private String senderType;  // STUDENT, TEACHER
    private String senderName;
    private String content;
    private Object data;        // WebRTC SDP 或 ICE Candidate
    private long timestamp;

    public WsMessage() {
        this.timestamp = System.currentTimeMillis();
    }

    public static WsMessage join(Long meetingId, Long senderId, String senderType, String senderName) {
        WsMessage msg = new WsMessage();
        msg.setType(MessageType.JOIN);
        msg.setMeetingId(meetingId);
        msg.setSenderId(senderId);
        msg.setSenderType(senderType);
        msg.setSenderName(senderName);
        return msg;
    }

    public static WsMessage leave(Long meetingId, Long senderId, String senderType, String senderName) {
        WsMessage msg = new WsMessage();
        msg.setType(MessageType.LEAVE);
        msg.setMeetingId(meetingId);
        msg.setSenderId(senderId);
        msg.setSenderType(senderType);
        msg.setSenderName(senderName);
        return msg;
    }

    public static WsMessage chat(Long meetingId, Long senderId, String senderType, String senderName, String content) {
        WsMessage msg = new WsMessage();
        msg.setType(MessageType.CHAT);
        msg.setMeetingId(meetingId);
        msg.setSenderId(senderId);
        msg.setSenderType(senderType);
        msg.setSenderName(senderName);
        msg.setContent(content);
        return msg;
    }

    public static WsMessage end(Long meetingId) {
        WsMessage msg = new WsMessage();
        msg.setType(MessageType.END);
        msg.setMeetingId(meetingId);
        return msg;
    }

    public MessageType getType() {
        return type;
    }

    public void setType(MessageType type) {
        this.type = type;
    }

    public Long getMeetingId() {
        return meetingId;
    }

    public void setMeetingId(Long meetingId) {
        this.meetingId = meetingId;
    }

    public Long getSenderId() {
        return senderId;
    }

    public void setSenderId(Long senderId) {
        this.senderId = senderId;
    }

    public String getSenderType() {
        return senderType;
    }

    public void setSenderType(String senderType) {
        this.senderType = senderType;
    }

    public String getSenderName() {
        return senderName;
    }

    public void setSenderName(String senderName) {
        this.senderName = senderName;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public Object getData() {
        return data;
    }

    public void setData(Object data) {
        this.data = data;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}
