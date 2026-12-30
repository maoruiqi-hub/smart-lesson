<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Back, ChatDotRound, Microphone, SwitchButton, VideoCamera } from '@element-plus/icons-vue'
import { endQaMeeting, getQaMeetingDetail, startQaMeeting, type QaMeetingDetail } from '../../api/qa'
import { QaChatClient, type WsMessage } from '../../api/qaChat'
import { useWebRTC } from '../../composables/useWebRTC'
import { useUserStore } from '../../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const detail = ref<QaMeetingDetail | null>(null)
const loading = ref(false)
const ending = ref(false)
const meetingId = Number(route.params.id)

// 聊天相关
const chatMessages = ref<Array<{ senderType: string; senderName: string; content: string; timestamp: number }>>([])
const chatInput = ref('')
const chatClient = ref<QaChatClient | null>(null)

// 视频相关
const localVideoRef = ref<HTMLVideoElement | null>(null)
const remoteVideoRef = ref<HTMLVideoElement | null>(null)

const user = userStore.state.user
const isTeacher = true

// WebRTC
const {
  localStream,
  remoteStream,
  isConnected,
  videoEnabled,
  audioEnabled,
  error: rtcError,
  startLocalStream,
  createOffer,
  setupSignalingListeners,
  toggleVideo,
  toggleAudio,
  hangUp
} = useWebRTC(chatClient, isTeacher)

function formatTime(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 16) : '暂无时间'
}

function formatChatTime(timestamp: number) {
  const date = new Date(timestamp)
  return `${date.getHours().toString().padStart(2, '0')}:${date.getMinutes().toString().padStart(2, '0')}`
}

async function loadMeeting() {
  loading.value = true
  try {
    await startQaMeeting(meetingId)
    const res = await getQaMeetingDetail(meetingId)
    detail.value = res.data
    // 初始化 WebSocket 和 WebRTC
    await initChat()
  } catch (e) {
    ElMessage.error('加载会议失败')
    router.push('/teacher/qa')
  } finally {
    loading.value = false
  }
}

async function initChat() {
  const userId = user?.id || 0
  const userName = user?.realName || user?.username || '教师'

  // 创建 WebSocket 客户端
  chatClient.value = new QaChatClient(meetingId, userId, 'TEACHER', userName)

  // 先准备本地媒体和信令监听，再加入房间，确保发出的 Offer 带有教师媒体轨道。
  await startLocalStream()
  setupSignalingListeners()

  await nextTick()
  if (localVideoRef.value && localStream.value) {
    localVideoRef.value.srcObject = localStream.value
  }

  // 监听消息
  chatClient.value.on('JOIN', (msg: WsMessage) => {
    chatMessages.value.push({
      senderType: 'SYSTEM',
      senderName: '系统',
      content: `${msg.senderName || '用户'} 加入了答疑室`,
      timestamp: msg.timestamp
    })
    // 学生加入后，教师作为发起方创建 Offer
    if (msg.senderType === 'STUDENT') {
      setTimeout(() => createOffer(), 500)
    }
  })

  chatClient.value.on('READY', (msg: WsMessage) => {
    if (msg.senderType === 'STUDENT') {
      setTimeout(() => createOffer(), 300)
    }
  })

  chatClient.value.on('LEAVE', (msg: WsMessage) => {
    chatMessages.value.push({
      senderType: 'SYSTEM',
      senderName: '系统',
      content: `${msg.senderName || '用户'} 离开了答疑室`,
      timestamp: msg.timestamp
    })
    cleanupVideoCall()
    ElMessage.info('学生已退出，视频已挂断')
    if (chatClient.value) {
      chatClient.value.disconnect(false)
      chatClient.value = null
    }
    router.push('/teacher/qa')
  })

  chatClient.value.on('CHAT', (msg: WsMessage) => {
    chatMessages.value.push({
      senderType: msg.senderType,
      senderName: msg.senderName || (msg.senderType === 'TEACHER' ? '教师' : '学生'),
      content: msg.content || '',
      timestamp: msg.timestamp
    })
    scrollToBottom()
  })

  // 连接 WebSocket
  await chatClient.value.connect()
}

function scrollToBottom() {
  nextTick(() => {
    const container = document.querySelector('.chat-messages')
    if (container) {
      container.scrollTop = container.scrollHeight
    }
  })
}

function sendChatMessage() {
  if (!chatInput.value.trim() || !chatClient.value) return
  chatClient.value.sendChat(chatInput.value.trim())
  chatInput.value = ''
}

async function finishMeeting() {
  if (!confirm('确定要结束答疑吗？')) return
  ending.value = true
  try {
    // 通知对方会议结束
    if (chatClient.value) {
      chatClient.value.send('END')
    }
    await endQaMeeting(meetingId)
    if (chatClient.value) {
      chatClient.value.disconnect()
      chatClient.value = null
    }
    cleanupVideoCall()
    ElMessage.success('答疑已结束')
    router.push('/teacher/qa')
  } finally {
    ending.value = false
  }
}

function cleanupVideoCall() {
  hangUp()
  if (localVideoRef.value) {
    localVideoRef.value.srcObject = null
  }
  if (remoteVideoRef.value) {
    remoteVideoRef.value.srcObject = null
  }
}

// 监听远程流变化
function watchRemoteStream() {
  const checkStream = setInterval(() => {
    if (remoteStream.value && remoteVideoRef.value) {
      remoteVideoRef.value.srcObject = remoteStream.value
      clearInterval(checkStream)
    }
  }, 100)
}

onMounted(async () => {
  await loadMeeting()
  watchRemoteStream()
})

onBeforeUnmount(() => {
  if (chatClient.value) {
    chatClient.value.disconnect()
  }
  cleanupVideoCall()
})
</script>

<template>
  <section class="teacher-meeting" v-loading="loading">
    <header class="meeting-header">
      <button type="button" class="back-btn" @click="router.push('/teacher/qa')">
        <Back />
        返回
      </button>
      <div class="meeting-title">
        <h1>{{ detail?.meeting.topic || '答疑会议' }}</h1>
        <p>学生 {{ detail?.question.studentName || detail?.question.studentId || '-' }} · {{ formatTime(detail?.meeting.scheduledAt) }}</p>
      </div>
      <div class="header-actions">
        <span v-if="isConnected" class="status-badge connected">已连接</span>
        <span v-else class="status-badge waiting">等待连接</span>
        <button type="button" class="end-btn" :disabled="ending" @click="finishMeeting">
          <SwitchButton />
          结束答疑
        </button>
      </div>
    </header>

    <main class="meeting-body">
      <section class="video-section">
        <div class="video-grid">
          <!-- 本地视频（教师） -->
          <div class="video-card" :class="{ 'no-video': !videoEnabled }">
            <video
              ref="localVideoRef"
              autoplay
              muted
              playsinline
              class="video-element"
            />
            <div class="video-overlay">
              <span class="video-label">我 (教师)</span>
            </div>
            <div v-if="!videoEnabled" class="video-placeholder">
              <VideoCamera />
              <span>摄像头已关闭</span>
            </div>
          </div>

          <!-- 远程视频（学生） -->
          <div class="video-card">
            <video
              ref="remoteVideoRef"
              autoplay
              playsinline
              class="video-element"
            />
            <div class="video-overlay">
              <span class="video-label">学生</span>
            </div>
            <div v-if="!isConnected" class="video-placeholder">
              <VideoCamera />
              <span>等待学生加入...</span>
            </div>
          </div>
        </div>

        <!-- 视频控制栏 -->
        <div class="video-controls">
          <button
            type="button"
            class="control-btn"
            :class="{ active: audioEnabled, inactive: !audioEnabled }"
            @click="toggleAudio"
            :aria-label="audioEnabled ? '静音' : '取消静音'"
            :aria-pressed="!audioEnabled"
            :title="audioEnabled ? '静音' : '取消静音'"
          >
            <Microphone />
          </button>
          <button
            type="button"
            class="control-btn"
            :class="{ active: videoEnabled, inactive: !videoEnabled }"
            @click="toggleVideo"
            :aria-label="videoEnabled ? '关闭摄像头' : '开启摄像头'"
            :aria-pressed="!videoEnabled"
            :title="videoEnabled ? '关闭摄像头' : '开启摄像头'"
          >
            <VideoCamera />
          </button>
        </div>

        <!-- 错误提示 -->
        <div v-if="rtcError" class="error-message">
          {{ rtcError }}
        </div>
      </section>

      <aside class="side-card">
        <h2><ChatDotRound /> 实时聊天</h2>

        <!-- 问题摘要 -->
        <div class="question-summary">
          <strong>{{ detail?.question.title || '问题标题' }}</strong>
          <p>{{ detail?.question.content || '暂无问题内容' }}</p>
        </div>

        <!-- 聊天消息列表 -->
        <div class="chat-messages">
          <div
            v-for="(msg, index) in chatMessages"
            :key="index"
            class="chat-message"
            :class="[msg.senderType.toLowerCase(), { system: msg.senderType === 'SYSTEM' }]"
          >
            <div v-if="msg.senderType === 'SYSTEM'" class="system-message">
              {{ msg.content }}
            </div>
            <template v-else>
              <span class="sender-name">{{ msg.senderName }}</span>
              <div class="message-bubble">
                <span class="message-content">{{ msg.content }}</span>
                <span class="message-time">{{ formatChatTime(msg.timestamp) }}</span>
              </div>
            </template>
          </div>
          <div v-if="chatMessages.length === 0" class="empty-chat">
            <ChatDotRound />
            <span>开始答疑后消息会显示在这里</span>
          </div>
        </div>

        <!-- 输入框 -->
        <div class="chat-input-area">
          <input
            v-model="chatInput"
            type="text"
            placeholder="输入消息..."
            @keyup.enter="sendChatMessage"
          />
          <button type="button" @click="sendChatMessage" :disabled="!chatInput.trim()">
            发送
          </button>
        </div>
      </aside>
    </main>
  </section>
</template>

<style scoped>
.teacher-meeting {
  display: flex;
  height: 100%;
  flex-direction: column;
  gap: 16px;
  overflow: auto;
  box-sizing: border-box;
  padding: 24px;
  background: #f7f9fa;
}

.meeting-header,
.side-card {
  border: 1px solid #eef0f2;
  border-radius: 10px;
  background: #ffffff;
}

.meeting-header {
  display: flex;
  gap: 16px;
  align-items: center;
  padding: 16px 18px;
}

.meeting-title {
  flex: 1;
}

.meeting-title h1 {
  margin: 0;
  color: #2f3a43;
  font-size: 22px;
}

.meeting-title p {
  margin: 4px 0 0;
  color: #6b7580;
  font-size: 13px;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.status-badge {
  padding: 6px 12px;
  border-radius: 20px;
  font-size: 12px;
  font-weight: 600;
}

.status-badge.connected {
  background: #dcfce7;
  color: #166534;
}

.status-badge.waiting {
  background: #fef3c7;
  color: #92400e;
}

.back-btn,
.end-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  border: 0;
  border-radius: 8px;
  cursor: pointer;
  padding: 10px 14px;
  font: inherit;
}

.back-btn {
  background: #eef0f2;
  color: #4f5963;
}

.end-btn {
  background: #dc2626;
  color: #ffffff;
}

.end-btn:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.back-btn svg,
.end-btn svg {
  width: 18px;
  height: 18px;
}

.meeting-body {
  display: grid;
  min-height: 0;
  flex: 1;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 16px;
}

.video-section {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.video-grid {
  display: grid;
  grid-template-columns: 1.3fr 0.7fr;
  gap: 16px;
  flex: 1;
}

.video-card {
  position: relative;
  border-radius: 12px;
  background: #111827;
  overflow: hidden;
  min-height: 300px;
}

.video-element {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.video-overlay {
  position: absolute;
  bottom: 12px;
  left: 12px;
  z-index: 2;
}

.video-label {
  padding: 4px 10px;
  border-radius: 6px;
  background: rgba(0, 0, 0, 0.6);
  color: #fff;
  font-size: 12px;
  font-weight: 600;
}

.video-placeholder {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: #94a3b8;
  z-index: 1;
}

.video-placeholder svg {
  width: 48px;
  height: 48px;
  opacity: 0.5;
}

.video-placeholder span {
  font-size: 14px;
}

.video-card.no-video .video-element {
  display: none;
}

.video-controls {
  display: flex;
  justify-content: center;
  gap: 16px;
  padding: 12px;
  background: #fff;
  border-radius: 10px;
  border: 1px solid #eef0f2;
}

.control-btn {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  border: none;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.2s;
}

.control-btn svg {
  width: 22px;
  height: 22px;
}

.control-btn.active {
  background: #e0f2fe;
  color: #0369a1;
}

.control-btn.inactive {
  background: #fee2e2;
  color: #dc2626;
}

.control-btn:hover {
  transform: scale(1.05);
}

.error-message {
  padding: 10px 14px;
  background: #fef2f2;
  color: #dc2626;
  border-radius: 8px;
  font-size: 13px;
  text-align: center;
}

.side-card {
  display: flex;
  min-height: 0;
  flex-direction: column;
  gap: 12px;
  overflow: hidden;
  padding: 18px;
}

.side-card h2 {
  margin: 0;
  color: #2f3a43;
  font-size: 17px;
  display: flex;
  align-items: center;
  gap: 8px;
}

.side-card h2 svg {
  width: 18px;
  height: 18px;
  color: #0369a1;
}

.question-summary {
  border-radius: 8px;
  background: #f0f9f8;
  padding: 12px;
}

.question-summary strong {
  color: #2f3a43;
  font-size: 14px;
}

.question-summary p {
  margin: 6px 0 0;
  color: #394854;
  font-size: 13px;
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.chat-messages {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  overflow-y: auto;
  padding: 8px 0;
}

.chat-message {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.chat-message.teacher {
  align-items: flex-end;
}

.chat-message.student {
  align-items: flex-start;
}

.system-message {
  text-align: center;
  color: #94a3b8;
  font-size: 12px;
  padding: 4px 0;
}

.sender-name {
  font-size: 12px;
  color: #6b7580;
  font-weight: 600;
  padding: 0 4px;
}

.message-bubble {
  max-width: 80%;
  padding: 10px 14px;
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.teacher .message-bubble {
  background: #0369a1;
  color: #fff;
  border-bottom-right-radius: 4px;
}

.student .message-bubble {
  background: #f1f5f9;
  color: #1e293b;
  border-bottom-left-radius: 4px;
}

.message-content {
  font-size: 14px;
  line-height: 1.5;
  word-break: break-word;
}

.message-time {
  font-size: 10px;
  opacity: 0.7;
  align-self: flex-end;
}

.empty-chat {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #94a3b8;
}

.empty-chat svg {
  width: 32px;
  height: 32px;
  opacity: 0.5;
}

.empty-chat span {
  font-size: 13px;
}

.chat-input-area {
  display: flex;
  gap: 8px;
  padding-top: 12px;
  border-top: 1px solid #eef0f2;
}

.chat-input-area input {
  flex: 1;
  padding: 10px 14px;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  font-size: 14px;
  outline: none;
  transition: border-color 0.2s;
}

.chat-input-area input:focus {
  border-color: #0369a1;
}

.chat-input-area button {
  padding: 10px 20px;
  background: #0369a1;
  color: #fff;
  border: none;
  border-radius: 8px;
  cursor: pointer;
  font-weight: 600;
  transition: background 0.2s;
}

.chat-input-area button:hover {
  background: #0284c7;
}

.chat-input-area button:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

@media (max-width: 1080px) {
  .meeting-body {
    grid-template-columns: 1fr;
  }

  .video-grid {
    grid-template-columns: 1fr;
  }
}
</style>
