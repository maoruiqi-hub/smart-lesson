<script setup lang="ts">
import { removalTrace } from './listTrace'
import { studentScope } from '../../stores/studentClass'
import { computed, watch, nextTick, onMounted, onBeforeUnmount, ref, reactive, shallowRef } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { MagicStick, ChatDotRound, Promotion, Star, Document, Reading } from '@element-plus/icons-vue'
import { aiChatStream } from '../../api/ai'
import { getMyCourses, getStudentReport, type StudentReport } from '../../api/student'

interface ChatMessage {
  id: number
  role: 'user' | 'assistant'
  content: string
  time: string
  trace?:string
  typing?: boolean
}

interface ConversationItem {
  id: number
  title: string
  time: string
  messages: ChatMessage[]
}

interface CourseInfo {
  id: number
  className: string
  semester: string
  courseInfo: Record<string, unknown>
  status: string
  resourceCount: number
  taskCount: number
  completedTasks: number
  courseName?: string
  teacherName?: string
}

const chatInput = ref('')
const chatMessages = ref<ChatMessage[]>([])
const conversationHistory = ref<ConversationItem[]>([])
const isTyping = ref(false)
const chatContainerRef = ref<HTMLElement | null>(null)
const route = useRoute()
const router = useRouter()
const aiHomeReplyKey = 'student-home-ai-reply'

// 上下文数据
const courses = ref<CourseInfo[]>([])
const reportData = ref<StudentReport | null>(null)

const quickQuestions = [
  { label: '分析学习情况', prompt: '根据本班报告，给我一道五分钟的 Python 复习练习。只给出练习目标、输入和要求，不重复或推断成绩、进度和提交状态。', icon: Star, color: '#8b5cf6', contextKey: 'report' },
  { label: '推荐学习资源', prompt: '推荐学习资源', icon: Reading, color: '#3b82f6', contextKey: 'courses' },
  { label: '复习知识点', prompt: '帮我复习知识点', icon: Document, color: '#10b981', contextKey: 'courses' },
  { label: '课程答疑', prompt: '解答课程问题', icon: ChatDotRound, color: '#f59e0b', contextKey: 'courses' },
]

function formatTime(date: Date): string {
  return `${date.getHours().toString().padStart(2, '0')}:${date.getMinutes().toString().padStart(2, '0')}`
}

const loadingReport = ref(false)
const reportFacts = computed(() => {
  const r=reportData.value
  if (!r) return ''
  return [
    r.totalTasks ? `已完成 ${r.completedTasks}/${r.totalTasks} 项任务` : '暂无任务',
    r.gradedCount ? `已计入报告 ${r.gradedCount} 项，平均 ${r.averageScore} 分` : '暂无可用成绩'
  ].join(' · ')
})

let contextVersion=0
async function fetchContextData() {
  if (loadingReport.value) return
  const version=++contextVersion
  loadingReport.value = true
  try {
    const [courseRes, reportRes] = await Promise.allSettled([
      getMyCourses(), getStudentReport(studentScope.classId)
    ])
    if(version!==contextVersion)return
    courses.value = courseRes.status === 'fulfilled'
      ? (courseRes.value.data || []).filter(item => item.id === studentScope.classId) : []
    reportData.value = reportRes.status === 'fulfilled' ? reportRes.value.data : null
  } finally {
    if(version===contextVersion)loadingReport.value = false
  }
}

// 构建上下文字符串
function buildContext(contextKey?: string): string | undefined {
  if (!contextKey) return undefined

  if (contextKey === 'courses' && courses.value.length > 0) {
    const courseList = courses.value.map(c =>
      `- ${c.courseName || c.className}（任务：${c.completedTasks}/${c.taskCount}）`
    ).join('\n')
    return `学生加入的课程：\n${courseList}`
  }

  if (contextKey === 'report' && reportData.value) {
    return [
      '本班学习报告（当前统计）' + reportFacts.value,
      '完成数与计入成绩数是两个指标。未计入成绩不代表欠交。建议只给具体复习练习，不安排提交或审核，不推断薄弱章节或学习时长。',
      reportData.value.totalTasks > 0 && reportData.value.completedTasks === reportData.value.totalTasks
        ? '所有任务均已完成，无需再次提交。' : ''
    ].join('\n')
  }

  return undefined
}

function scrollToBottom() {
  nextTick(() => {
    if (chatContainerRef.value) {
      chatContainerRef.value.scrollTop = chatContainerRef.value.scrollHeight
    }
  })
}

function wait(ms: number) {
  return new Promise((resolve) => window.setTimeout(resolve, ms))
}

async function streamTextToMessage(message: ChatMessage, content: string) {
  message.content = ''
  // 用渐进式批次模拟流式，每批一段话而非逐字
  const batchSize = Math.max(1, Math.floor(content.length / 8))
  let pos = 0
  while (pos < content.length) {
    const end = Math.min(pos + batchSize, content.length)
    // 尽量在标点后断句
    let breakAt = end
    if (end < content.length) {
      const afterEnd = content.slice(end, end + 6)
      const punctIndex = afterEnd.search(/[。！？\n.!?]/)
      if (punctIndex >= 0) breakAt = end + punctIndex + 1
    }
    message.content = content.slice(0, breakAt)
    pos = breakAt
    scrollToBottom()
    await wait(30)
  }
  message.content = content
}

const activeRequest = shallowRef<AbortController>()
onBeforeUnmount(() => activeRequest.value?.abort())

const unavailable = ref(false)
async function handleSend(message?: string, context?: string) {
  const text = message || chatInput.value.trim()
  if (!text || isTyping.value || unavailable.value) return

  const recent = chatMessages.value.slice(-4).filter(m => !m.typing)
    .map(m => (m.role === 'user' ? '学生' : '助教') + ' ' + m.content.slice(-360)).join('\n')
  const questionContext = context?.startsWith('本班学习报告') ? context : [recent, context].filter(Boolean).join('\n')
  const userMsg: ChatMessage = {
    id: Date.now(),
    role: 'user',
    content: text,
    trace: removalTrace(text),
    time: formatTime(new Date()),
  }
  chatMessages.value.push(userMsg)
  chatInput.value = ''
  scrollToBottom()

  isTyping.value = true

  const typingMsg = reactive<ChatMessage>({
    id: Date.now() + 1,
    role: 'assistant',
    content: '',
    time: formatTime(new Date()),
    typing: true,
  })
  chatMessages.value.push(typingMsg)
  scrollToBottom()

  const controller = new AbortController()
  activeRequest.value = controller
  const timer = window.setTimeout(() => controller.abort('timeout'), 195000)
  try {
    if (text === quickQuestions[0]!.prompt && questionContext) typingMsg.content = reportFacts.value + '\n\n'
    await aiChatStream(text, chunk => {
      if(activeRequest.value!==controller)return
      typingMsg.content += chunk
      scrollToBottom()
    }, questionContext, controller.signal)
  } catch (error) {
    if(activeRequest.value!==controller)return
    const reason = controller.signal.aborted
      ? controller.signal.reason === 'timeout' ? '请求超时，请稍后再试。' : '已停止生成。'
      : error instanceof Error && !(error instanceof TypeError) ? error.message : '暂时无法回答，请稍后再试。'
    if (/暂未启用|服务暂不可用|未配置/.test(reason)) unavailable.value = true
    typingMsg.content += (typingMsg.content ? '\n' : '') + reason
  } finally {
    window.clearTimeout(timer)
    if(activeRequest.value===controller){
      activeRequest.value = undefined
      typingMsg.typing = false
      isTyping.value = false
      scrollToBottom()
    }
  }
}

async function sendInitialQuestionFromRoute() {
  const question = typeof route.query.question === 'string' ? route.query.question.trim() : ''
  const { studentQuestionDraft, ...navigationState } = window.history.state ?? {}
  if (typeof studentQuestionDraft === 'string') {
    window.history.replaceState(navigationState, '')
    if (!question) chatInput.value = studentQuestionDraft
  }
  if (!question) return

  const homeReply = sessionStorage.getItem(aiHomeReplyKey) || ''
  sessionStorage.removeItem(aiHomeReplyKey)
  if (homeReply.trim()) {
    const userMsg: ChatMessage = {
      id: Date.now(),
      role: 'user',
      content: question,
      time: formatTime(new Date()),
    }
    const assistantMsg: ChatMessage = {
      id: Date.now() + 1,
      role: 'assistant',
      content: '',
      time: formatTime(new Date()),
      typing: true,
    }
    chatMessages.value = [
      userMsg,
      assistantMsg,
    ]
    scrollToBottom()
    isTyping.value = true
    const version=conversationVersion
    await streamTextToMessage(assistantMsg, homeReply)
    if(version!==conversationVersion)return
    assistantMsg.typing = false
    isTyping.value = false
  } else {
    chatInput.value = question
  }

  await router.replace({ path: route.path })
}

function handleQuickQuestion(question: string, contextKey?: string) {
  if (contextKey === 'report' && !reportFacts.value) {
    void fetchContextData()
    return
  }
  const context = buildContext(contextKey)
  handleSend(question, context)
}

function handleKeydown(e: KeyboardEvent) {
  if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
    e.preventDefault()
    handleSend()
  }
}

function clearChat() {
  chatMessages.value = []
  scrollToBottom()
}

function cloneMessages(messages: ChatMessage[]): ChatMessage[] {
  return messages.map((item) => ({ ...item }))
}

function getConversationTitle(messages: ChatMessage[]): string {
  const firstUserMessage = messages.find((item) => item.role === 'user')?.content || '新对话'
  return firstUserMessage.length > 16 ? `${firstUserMessage.slice(0, 16)}...` : firstUserMessage
}

let conversationVersion=0
function interruptConversation(){
  conversationVersion++
  activeRequest.value?.abort()
  activeRequest.value=undefined
  isTyping.value=false
  for(const msg of chatMessages.value)if(msg.typing){
    msg.typing=false
    msg.content+='\n已停止生成。'
  }
  chatInput.value=''
}
watch(()=>studentScope.classId,()=>{
  interruptConversation()
  clearChat()
  conversationHistory.value=[]
  reportData.value=null
  courses.value=[]
  loadingReport.value=false
  void fetchContextData()
})
function startNewConversation() {
  interruptConversation()
  if (chatMessages.value.length > 0) {
    conversationHistory.value.unshift({
      id: Date.now(),
      title: getConversationTitle(chatMessages.value),
      time: formatTime(new Date()),
      messages: cloneMessages(chatMessages.value),
    })
    conversationHistory.value = conversationHistory.value.slice(0, 12)
  }
  clearChat()
}

function restoreConversation(item: ConversationItem) {
  interruptConversation()
  chatMessages.value = cloneMessages(item.messages)
  scrollToBottom()
}

onMounted(() => {
  fetchContextData()
  sendInitialQuestionFromRoute()
})
</script>

<template>
  <div class="ai-assistant-page">
    <div class="assistant-shell">
      <aside class="prompt-panel">
        <div class="panel-heading">
          <span>快速提问</span>
          <button class="new-chat-btn" type="button" aria-label="新增对话" @click="startNewConversation">+</button>
        </div>
        <button
          v-for="q in quickQuestions"
          :key="q.label"
          class="quick-card"
          type="button"
          :disabled="unavailable || isTyping || (q.contextKey==='report' && (loadingReport || !reportFacts))"
          @click="handleQuickQuestion(q.prompt, q.contextKey)"
        >
          <div class="quick-icon" :style="{ background: q.color + '15', color: q.color }">
            <el-icon><component :is="q.icon" /></el-icon>
          </div>
          <div class="quick-copy">
            <span>{{ q.label }}</span>
          </div>
        </button>

        <div class="history-section">
          <div class="history-title">历史对话</div>
          <button
            v-for="item in conversationHistory"
            :key="item.id"
            class="history-item"
            type="button"
            @click="restoreConversation(item)"
          >
            <span>{{ item.title }}</span>
            <small>{{ item.time }}</small>
          </button>
          <div v-if="conversationHistory.length === 0" class="history-empty">暂无历史对话</div>
        </div>
      </aside>

      <div class="chat-workspace">
        <div class="report-strip" aria-live="polite">
          <div><b>本班学习报告</b><span>{{ reportFacts || (loadingReport ? '读取中…' : '报告暂不可用，你仍可以提问。') }}</span></div>
          <el-button v-if="reportFacts" type="primary" plain :disabled="unavailable || isTyping"
            @click="handleQuickQuestion(quickQuestions[0]!.prompt,'report')">用 AI 分析</el-button>
          <el-button v-else :loading="loadingReport" @click="fetchContextData">重试</el-button>
        </div>
        <div class="chat-container" ref="chatContainerRef">
          <div v-if="chatMessages.length === 0" class="empty-brand">
            <span class="empty-brand-mark" aria-hidden="true">
              <svg viewBox="0 0 24 24">
                <path d="M7 7.5c1.4-2.1 3.8-1.7 5 .1 1.2-1.8 3.6-2.2 5-.1 1.6 2.3-.1 5.2-5 8.5-4.9-3.3-6.6-6.2-5-8.5Z" />
              </svg>
            </span>
            <div class="empty-title">文枢 AI 学习助理</div>
            <button class="try-example" type="button" @click="chatInput='[10, 20, 30, 40][1:3] 为什么不包含 40？'">试问一个切片问题 ↘</button>
          </div>

          <div v-else class="messages-wrapper">
            <div
              v-for="msg in chatMessages"
              :key="msg.id"
              class="message-row"
              :class="msg.role"
            >
              <div v-if="msg.role === 'assistant'" class="msg-avatar assistant-avatar">
                <el-icon><MagicStick /></el-icon>
              </div>
              <div class="msg-bubble" :class="msg.role">
                <div v-if="msg.content" class="msg-content" style="white-space: pre-wrap; overflow-wrap: anywhere">{{ msg.content }}</div>
                <pre v-if="msg.trace" class="trace">{{ msg.trace }}</pre>
                <span v-if="msg.typing && msg.content" class="stream-cursor" aria-hidden="true"></span>
                <div v-else-if="msg.typing" class="typing-indicator" aria-label="AI 正在思考">
                  <span></span><span></span><span></span>
                </div>
                <span class="msg-time">{{ msg.time }}</span>
              </div>
            </div>
          </div>
        </div>

        <div class="input-area">
          <p v-if="unavailable" class="verify-hint" role="status">AI 暂不可用，可前往 <RouterLink to="/student/qa">互动答疑</RouterLink>。
            <el-button link type="primary" @click="unavailable = false">恢复手动提问</el-button>
          </p>
          <p v-else class="verify-hint">问题和相关学习摘要将发送至教学服务。AI 可能出错，请自行验证示例代码。</p>
          <div class="input-wrapper">
            <el-input
              v-model="chatInput"
              title="Enter 发送，Shift + Enter 换行"
              type="textarea"
              :rows="1"
              :autosize="{ minRows: 1, maxRows: 6 }"
              aria-label="向 AI 助理提问"
              placeholder="输入课程问题、作业要求或复习目标..."
              @keydown="handleKeydown"
            />
            <el-button v-if="activeRequest" class="stop-request" plain @click="activeRequest.abort()">停止生成</el-button>
            <el-button v-else
              type="primary" aria-label="发送问题"
              :icon="Promotion"
              :loading="isTyping"
              :disabled="unavailable || !chatInput.trim() || isTyping"
              @click="handleSend()"
            />
          </div>
        </div>
      </div>
    </div>
  </div>
</template>



<style scoped>
.trace{white-space:pre-wrap;overflow-wrap:anywhere;font:inherit;line-height:1.65;border-top:1px solid currentColor;padding-top:8px}
.verify-hint { color: #546674; font-size: 12px; line-height: 1.6; margin: 0 0 6px; }
.ai-assistant-page {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  color: #1d2129;
}

.assistant-shell {
  flex: 1;
  min-height: 0;
  display: flex;
  gap: 18px;
  overflow: hidden;
}

.prompt-panel {
  width: 248px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 16px;
  border: 1px solid #e5e7eb;
  border-radius: 14px;
  background: #ffffff;
  overflow-y: auto;
}

.panel-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.panel-heading span {
  color: #1f2937;
  font-size: 15px;
  font-weight: 600;
}

.new-chat-btn {
  width: 28px;
  height: 28px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  background: #ffffff;
  color: #4c6fff;
  cursor: pointer;
  font-size: 18px;
  font-weight: 600;
  line-height: 1;
  transition: background-color 0.18s ease, border-color 0.18s ease, color 0.18s ease;
}

.new-chat-btn:hover {
  border-color: #4c6fff;
  background: #f1f5ff;
}

.new-chat-btn:focus-visible {
  outline: 3px solid rgba(76, 111, 255, 0.18);
  outline-offset: 2px;
}

.quick-card {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 46px;
  padding: 8px 10px;
  border: 1px solid transparent;
  border-radius: 10px;
  background: transparent;
  text-align: left;
  cursor: pointer;
  transition: background-color 0.18s ease, border-color 0.18s ease, transform 0.18s ease;
}

.quick-card:hover:not(:disabled) {
  border-color: #e9d5ff;
  background: #faf7ff;
}

.quick-card:focus-visible {
  outline: 3px solid rgba(124, 58, 237, 0.2);
  outline-offset: 2px;
}

.quick-card:disabled {
  cursor: not-allowed;
  opacity: 0.58;
}

.quick-icon {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  font-size: 17px;
}

.quick-copy {
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.quick-copy span {
  color: #1f2937;
  font-size: 13px;
  font-weight: 600;
}

.history-section {
  margin-top: 14px;
  padding-top: 14px;
  border-top: 1px solid #eef2f7;
}

.history-title {
  margin-bottom: 8px;
  color: #6b7280;
  font-size: 12px;
  font-weight: 600;
}

.history-item {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-height: 36px;
  padding: 7px 9px;
  border: 1px solid transparent;
  border-radius: 9px;
  background: transparent;
  color: #334155;
  text-align: left;
  cursor: pointer;
}

.history-item:hover {
  border-color: #e5e7eb;
  background: #f8fafc;
}

.history-item span {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  font-weight: 500;
}

.history-item small {
  flex-shrink: 0;
  color: #9ca3af;
  font-size: 11px;
}

.history-empty {
  padding: 8px 9px;
  color: #9ca3af;
  font-size: 12px;
}

.report-strip {
  display:flex; flex-wrap:wrap; gap:10px; align-items:center; justify-content:space-between;
  padding:15px 20px; background:#f3f7ff; color:#1e386b; border-bottom:1px solid #dce5ff;
}
.report-strip b,.report-strip span { display:block; font-size:14px; line-height:1.65 }
.report-strip span { color:#475569; font-size:13px; font-variant-numeric:tabular-nums }
.try-example { font:inherit; color:var(--el-color-primary-dark-2); border:1px solid var(--el-color-primary-light-7); padding:7px 14px; background:white; border-radius:8px; cursor:pointer }
.try-example:hover { background:var(--el-color-primary-light-9) }
.chat-workspace {
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  border: 1px solid #e5e7eb;
  border-radius: 14px;
  background: #ffffff;
  overflow: hidden;
}

.chat-container {
  flex: 1;
  overflow-y: auto;
  padding: 24px;
  background:
    linear-gradient(#ffffff 0 0) padding-box,
    linear-gradient(180deg, #ffffff, #f8fafc) border-box;
}

.empty-brand {
  min-height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
  color: #111827;
  transform: translateY(-24px);
}

.empty-brand-mark {
  width: 64px;
  height: 64px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 16px;
  background: var(--primary-color, #4c6fff);
  box-shadow: inset 0 0 0 1px rgba(255, 255, 255, 0.42);
}

.empty-brand-mark svg {
  width: 42px;
  height: 42px;
  fill: #ffffff;
}

.empty-title {
  font-size: 28px;
  font-weight: 700;
  letter-spacing: 0;
}

.messages-wrapper {
  max-width: 880px;
  min-height: 100%;
  display: flex;
  flex-direction: column;
  gap: 18px;
  margin: 0 auto;
}

.message-row {
  display: flex;
  gap: 12px;
  max-width: min(760px, 86%);
}

.message-row.user {
  align-self: flex-end;
  flex-direction: row-reverse;
}

.message-row.assistant {
  align-self: flex-start;
}

.msg-avatar {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  font-size: 14px;
  font-weight: 600;
}

.assistant-avatar {
  background: #ede9fe;
  color: #6d28d9;
  font-size: 18px;
}

.msg-bubble {
  min-width: 0;
  padding: 13px 16px;
  border-radius: 14px;
  line-height: 1.7;
  font-size: 14px;
}

.msg-bubble.assistant {
  background: #ffffff;
  color: #1d2129;
  border: 1px solid #e5e7eb;
  border-top-left-radius: 5px;
}

.msg-bubble.user {
  background: #2563eb;
  color: white;
  border-top-right-radius: 5px;
}

.msg-content {
  word-break: break-word;
}

.stream-cursor {
  display: inline-block;
  width: 7px;
  height: 16px;
  margin-left: 2px;
  border-radius: 999px;
  background: #8b5cf6;
  vertical-align: -2px;
  animation: cursor-blink 0.9s infinite;
}

.msg-content :deep(strong) {
  font-weight: 650;
}

.msg-content :deep(code) {
  padding: 2px 6px;
  border-radius: 5px;
  background: #f1f5f9;
  color: #0f172a;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 13px;
}

.msg-bubble.user .msg-content :deep(code) {
  background: rgba(255, 255, 255, 0.18);
  color: #ffffff;
}

.msg-content :deep(pre) {
  max-width: 100%;
  margin: 10px 0;
  padding: 14px;
  overflow-x: auto;
  border-radius: 10px;
  background: #0f172a;
  color: #e2e8f0;
}

.msg-content :deep(pre code) {
  padding: 0;
  background: none;
  color: inherit;
}

.msg-time {
  display: block;
  margin-top: 7px;
  color: #9ca3af;
  font-size: 11px;
}

.msg-bubble.user .msg-time {
  color: rgba(255, 255, 255, 0.72);
}

.typing-indicator {
  display: flex;
  gap: 6px;
  min-width: 46px;
  padding: 6px 0;
}

.typing-indicator span {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #a78bfa;
  animation: typing 1.2s infinite both;
}

.typing-indicator span:nth-child(2) {
  animation-delay: 0.16s;
}

.typing-indicator span:nth-child(3) {
  animation-delay: 0.32s;
}

@keyframes typing {
  0%, 80%, 100% {
    transform: scale(0.62);
    opacity: 0.45;
  }
  40% {
    transform: scale(1);
    opacity: 1;
  }
}

@keyframes cursor-blink {
  0%, 45% {
    opacity: 1;
  }
  46%, 100% {
    opacity: 0;
  }
}

.input-area {
  flex-shrink: 0;
  padding: 14px 18px 12px;
  border-top: 1px solid #e5e7eb;
  background: #ffffff;
}

.input-wrapper {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  max-width: 880px;
  margin: 0 auto;
}

.input-wrapper .el-textarea {
  flex: 1;
}

.input-wrapper .el-textarea :deep(.el-textarea__inner) {
  min-height: 44px !important;
  max-height: 132px;
  padding: 11px 14px;
  resize: none;
  border-radius: 12px;
  border-color: #d1d5db;
  color: #111827;
  line-height: 1.55;
  box-shadow: none;
}

.input-wrapper .el-textarea :deep(.el-textarea__inner:focus) {
  border-color: #7c3aed;
  box-shadow: 0 0 0 3px rgba(124, 58, 237, 0.12);
}

.input-wrapper .el-button {
  width: 44px;
  height: 44px;
  flex-shrink: 0;
  border-radius: 12px;
  background: #7c3aed;
  border-color: #7c3aed;
}

.input-wrapper .el-button:not(.is-disabled):hover {
  background: #6d28d9;
  border-color: #6d28d9;
}

.input-wrapper .el-button.is-disabled {
  background: #ddd6fe;
  border-color: #ddd6fe;
  color: #8b5cf6;
}


@media (prefers-reduced-motion: reduce) {
  .quick-card,
  .typing-indicator span,
  .stream-cursor {
    transition: none;
    animation: none;
  }
}

@media (max-width: 760px) {
  .assistant-shell {
    flex-direction: column;
    overflow-y: auto;
  }

  .prompt-panel {
    width: auto;
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    max-height: 25dvh;
    overflow-y: auto;
    overscroll-behavior: contain;
  }

  .panel-heading {
    grid-column: 1 / -1;
  }

  .chat-workspace {
    min-height: 0;
  }
}

@media (max-height: 540px) {
  .report-strip { padding:4px 10px; gap:4px }
  .report-strip b { display:none }
  .input-area { padding:5px 10px }
  .verify-hint { margin:0; font-size:12px }
  .chat-container { min-height:0; padding:6px 10px }
  .prompt-panel { max-height:100%; padding:6px }
}
@media (max-width:760px) and (max-height:540px) {
  .prompt-panel { max-height:58px }
  .assistant-shell { gap:4px }
}
@media (max-width: 640px) {

  .assistant-shell {
    gap: 12px;
    padding: 0;
  }

  .prompt-panel {
    grid-template-columns: repeat(2,minmax(0,1fr));
    padding: 10px;
    gap: 4px;
  }

  .history-section { grid-column:1/-1 }
  .quick-card { gap:5px; padding:4px; min-height:42px }
  .quick-copy span { font-size:12px }
  .report-strip { padding:12px }
  .empty-title { font-size:21px }
  .empty-brand { transform:none }
  .chat-container {
    padding: 16px 12px;
  }

  .message-row {
    max-width: 94%;
    gap: 8px;
  }

  .msg-avatar {
    width: 30px;
    height: 30px;
    border-radius: 9px;
  }

  .msg-bubble {
    padding: 11px 13px;
  }

  .input-area {
    padding: 12px;
  }

}
.input-area :deep(.stop-request), .stop-request {
  width: auto !important;
  color: #6d28d9 !important;
  background: #f5f3ff !important;
  border-color: #c4b5fd !important;
  padding-inline: 14px !important;
}
</style>
