# WebSocket 实时答疑系统实现计划

## Context

当前 QA 系统使用 REST API + 前端轮询，会议室页面是占位实现。需要添加 WebSocket 实时通信 + WebRTC 音视频功能，实现教师与学生的 1v1 实时答疑。

**需求确认：**
- 部署环境：局域网（校园网），不需要 TURN 服务器
- 音视频：原生 WebRTC，720p 分辨率
- 房间模式：1v1（教师-学生）
- 消息持久化：仅内存，不存数据库
- 屏幕共享：不需要

## 技术架构

```
前端 (Vue 3)                          后端 (Spring Boot)
┌─────────────────┐                  ┌─────────────────┐
│ WebSocket Client│◄── ws://host ──►│ WebSocket Server│
│ + WebRTC P2P    │    /ws/qa       │ (信令转发)       │
└─────────────────┘                  └─────────────────┘
```

## 实现步骤

### Phase 1: 后端 WebSocket 基础

#### 1.1 添加 Maven 依赖
**文件**: `backend/pom.xml`
- 添加 `spring-boot-starter-websocket`

#### 1.2 WebSocket 配置类
**新建**: `backend/src/main/java/com/smartcourse/backend/config/WebSocketConfig.java`
- 实现 `WebSocketConfigurer`
- 注册 Handler 到 `/ws/qa` 端点
- 允许跨域

#### 1.3 消息模型
**新建**: `backend/src/main/java/com/smartcourse/backend/dto/WsMessage.java`
```java
public class WsMessage {
    private String type;      // JOIN, LEAVE, CHAT, OFFER, ANSWER, ICE_CANDIDATE, END
    private Long meetingId;
    private Long senderId;
    private String senderType; // STUDENT, TEACHER
    private String senderName;
    private String content;
    private Object data;       // WebRTC SDP/ICE
    private long timestamp;
}
```

#### 1.4 房间管理器
**新建**: `backend/src/main/java/com/smartcourse/backend/websocket/RoomManager.java`
- 维护 meetingId -> Set<WebSocketSession> 映射
- 维护 sessionId -> userId, meetingId 映射
- 提供 joinRoom, leaveRoom, broadcast, sendToOther 方法

#### 1.5 WebSocket 消息处理器
**新建**: `backend/src/main/java/com/smartcourse/backend/websocket/QaWebSocketHandler.java`
- 继承 `TextWebSocketHandler`
- `afterConnectionEstablished`: 解析 token，验证用户
- `handleTextMessage`: 根据 type 分发消息
  - JOIN/LEAVE: 更新房间状态，广播
  - CHAT: 广播给房间内所有人
  - OFFER/ANSWER/ICE_CANDIDATE: 转发给对方
- `afterConnectionClosed`: 清理房间

---

### Phase 2: 前端 WebSocket 客户端

#### 2.1 WebSocket 客户端封装
**新建**: `frontend/src/api/qaChat.ts`
```typescript
export class QaChatClient {
  private ws: WebSocket | null = null
  private callbacks: Map<string, Function[]> = new Map()

  connect(meetingId: number): Promise<void>
  send(message: WsMessage): void
  on(type: string, callback: Function): void
  disconnect(): void
}
```

#### 2.2 WebRTC Composable
**新建**: `frontend/src/composables/useWebRTC.ts`
```typescript
export function useWebRTC(chatClient: QaChatClient) {
  // 状态
  const localStream = ref<MediaStream | null>(null)
  const remoteStream = ref<MediaStream | null>(null)
  const isConnected = ref(false)
  const videoEnabled = ref(true)
  const audioEnabled = ref(true)

  // STUN 配置（局域网可简化）
  const pcConfig = {
    iceServers: [{ urls: 'stun:stun.l.google.com:19302' }]
  }

  // 方法
  async function startLocalStream(): Promise<void>  // 获取摄像头/麦克风
  async function createOffer(): Promise<void>        // 创建并发送 Offer
  async function handleOffer(sdp): Promise<void>     // 处理收到的 Offer
  async function handleAnswer(sdp): Promise<void>    // 处理收到的 Answer
  async function handleIceCandidate(candidate): void // 处理 ICE Candidate
  function toggleVideo(): void
  function toggleAudio(): void
  function hangUp(): void

  return { localStream, remoteStream, isConnected, videoEnabled, audioEnabled, ... }
}
```

---

### Phase 3: 改造会议室页面

#### 3.1 教师会议室页面
**修改**: `frontend/src/views/teacher/TeacherQaMeetingView.vue`
- 导入 QaChatClient 和 useWebRTC
- 进入页面时：
  1. 调用 `startQaMeeting` API
  2. 建立 WebSocket 连接
  3. 获取本地流
  4. 发送 JOIN 消息
- 收到学生 JOIN 时：
  1. 调用 `createOffer` 开始 WebRTC 握手
- UI 改造：
  - 左侧：本地视频 + 远程视频
  - 右侧：文字聊天区
  - 底部：控制按钮（静音、挂断）

#### 3.2 学生会议室页面
**修改**: `frontend/src/views/student/StudentQaMeetingView.vue`
- 与教师页面类似，但：
  - 不需要 `createOffer`，只需响应 Offer
  - 没有"结束答疑"按钮

---

### Phase 4: 完善与测试

#### 4.1 消息广播优化
- JOIN 时通知房间内其他人
- LEAVE 时通知房间内其他人
- END 时强制断开所有人连接

#### 4.2 错误处理
- WebSocket 断线重连
- WebRTC 连接失败提示
- 摄像头/麦克风权限拒绝提示

#### 4.3 UI 优化
- 视频加载中的占位状态
- 聊天消息时间戳显示
- 连接状态指示器

---

## 验证方式

1. **单元测试**: RoomManager 的房间管理逻辑
2. **集成测试**:
   - 教师创建会议 → 进入会议室
   - 学生进入会议室
   - 验证 WebSocket 连接建立
   - 验证文字消息收发
   - 验证 WebRTC 音视频连接
   - 教师结束会议 → 双方断开

3. **手动测试**:
   - 两个浏览器窗口（教师 + 学生）
   - 测试完整流程：预约 → 进入 → 音视频 + 聊天 → 结束

---

## 文件清单

### 新增文件
| 文件 | 说明 |
|------|------|
| `backend/.../config/WebSocketConfig.java` | WebSocket 配置 |
| `backend/.../websocket/QaWebSocketHandler.java` | 消息处理器 |
| `backend/.../websocket/RoomManager.java` | 房间管理 |
| `backend/.../dto/WsMessage.java` | 消息模型 |
| `frontend/src/api/qaChat.ts` | WebSocket 客户端 |
| `frontend/src/composables/useWebRTC.ts` | WebRTC 逻辑 |

### 修改文件
| 文件 | 修改内容 |
|------|----------|
| `backend/pom.xml` | 添加 websocket 依赖 |
| `frontend/src/views/teacher/TeacherQaMeetingView.vue` | 集成实时功能 |
| `frontend/src/views/student/StudentQaMeetingView.vue` | 集成实时功能 |
