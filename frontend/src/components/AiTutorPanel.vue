<template>
  <el-drawer
    v-model="visible"
    :title="panelTitle"
    size="min(420px,100vw)"
    class="ai-tutor-drawer"
    append-to-body
  >
    <section class="ai-tutor">
      <header class="tutor-context">
        <small>{{ modeLabel }}</small>
        <strong>{{ knowledgePointName || knowledgePointId }}</strong>
      </header>

      <div ref="messageBox" class="message-list" role="log" aria-live="polite">
        <div v-if="!messages.length" class="hint">
          <p>{{ mode==='lecture'?'选择想深入了解的内容。':'你可以从这两个问题开始。' }}</p>
          <button v-for="text of prompts" :key="text" @click="draft=text">{{text}}</button>
        </div>
        <article
          v-for="(message, index) in messages"
          :key="`${message.role}-${index}`"
          class="message"
          :class="message.role"
        >
          <span>{{ message.role === 'user' ? '我' : message.role==='note'?'课程笔记':'AI 助教' }}</span>
          <p><template v-for="(part,i) of answerParts(message.content)" :key="i"><code v-if="part.code">{{part.text}}</code><strong v-else-if="part.bold">{{part.text}}</strong><template v-else>{{part.text}}</template></template></p>
          <slot v-if="message.role==='note'" name="materials" />
        </article>
        <small v-if="sending" class="thinking" role="status">助教正在整理回答…</small>
      </div>

      <el-alert
        v-if="errorMessage"
        class="error-alert"
        type="warning"
        :closable="false"
        :title="errorMessage"
      />

      <footer class="ask-bar">
        <el-input
          v-model="draft"
          type="textarea"
          :rows="3"
          resize="none"
          :placeholder="inputPlaceholder"
          :disabled="sending"
          @keydown.ctrl.enter.prevent="sendQuestion"
        />
        <div class="send-row">
          <small>Ctrl + Enter 发送</small>
          <el-button class="send-button" type="primary" :disabled="!draft.trim() && mode!=='lecture'" :loading="sending" @click="sendQuestion">发送</el-button>
        </div>
      </footer>
    </section>
  </el-drawer>
</template>

<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { askKnowledgePoint, explainKnowledgePoint } from '../api'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  knowledgePointId: { type: [String, Number], required: true },
  knowledgePointName: { type: String, default: '' },
  courseId: { type: [String, Number], default: '' },
  resourceId: { type: [String, Number], default: '' },
  mode: { type: String, default: 'qa' },
  pointNote: { type: String, default: '' },
  initialQuestion: { type: String, default: '' }
})

const emit = defineEmits(['update:modelValue'])

const visible = computed({
  get: () => props.modelValue,
  set: value => emit('update:modelValue', value)
})

// 只渲染文本、行内代码和加粗。模型输出不会作为 HTML 执行。
const answerParts = value => String(value ?? '').split(/(```[\s\S]*?```|`[^`\n]+`|\*\*[^*]+\*\*)/g).map(text => {
  if (text.startsWith('```') && text.endsWith('```')) return {code:true, text:text.slice(3,-3).replace(/^[a-zA-Z]+\n/,'').trim()}
  if (text.startsWith('`') && text.endsWith('`')) return {code:true,text:text.slice(1,-1)}
  if (text.startsWith('**') && text.endsWith('**')) return {bold:true,text:text.slice(2,-2)}
  return {text}
})
const draft = ref('')
const sending = ref(false)
const messages = ref([])
const errorMessage = ref('')
const messageBox = ref(null)

const panelTitle = computed(() => props.mode === 'lecture' ? 'AI 讲解' : 'AI 答疑')
const modeLabel = computed(() => props.mode === 'lecture' ? '课程讲解' : '当前知识点')
const inputPlaceholder = computed(() =>
  props.mode === 'lecture' ? '输入希望重点讲解的内容' : '输入你想追问的问题'
)

watch(() => [props.knowledgePointId, props.resourceId, props.mode], () => {
  messages.value = []
  draft.value = ''
  errorMessage.value = ''
})

watch(() => [props.modelValue, props.initialQuestion], ([open, question]) => {
  if (open && question) {
    draft.value = question
    nextTick(() => sendQuestion())
  }
})

const prompts = computed(() => [
  `能用一个例子讲讲「${props.knowledgePointName || '这个知识点'}」吗？`,
  '哪里最容易出错？给我一道题试试。'
])
const previousMessages = () => messages.value.filter(m=>m.role!=='note').slice(-6).map(message =>
  `${message.role === 'user' ? '学生' : 'AI'}：${message.content}`
)

const extractAnswer = response => {
  const result = response?.data || {}
  if (result.code && result.code !== 200) {
    throw new Error(result.msg || 'AI 服务暂不可用，请稍后重试')
  }
  const agentic = result.data || result
  if (agentic.success === false) {
    throw new Error(agentic.message || 'AI 服务暂不可用，请稍后重试')
  }
  const data = agentic.data || {}
  if (data.mock || data.fallback || data.source === 'local_fallback' || agentic.mock || /^mock response$/i.test(agentic.message || '')) return null
  if (typeof data === 'string') return data
  const text = data.answer ||
    data.content ||
    data.text ||
    data.result ||
    agentic.answer ||
    agentic.content ||
    agentic.text ||
    agentic.result
  if (text) return text

  const statusMessage = agentic.message || result.message || result.msg || ''
  if (statusMessage && !['ok', 'success'].includes(String(statusMessage).trim().toLowerCase())) {
    return statusMessage
  }
  return null
}

const scrollToBottom = async () => {
  await nextTick()
  if (messageBox.value) messageBox.value.scrollTop = messageBox.value.scrollHeight
}

const showNote = (question) => {
  errorMessage.value = 'AI 答疑暂未连接。已保留你的问题，可以稍后再问。'
  draft.value = question
  messages.value.push({role:'note', content:props.pointNote || '回到知识地图，可以查看先修知识和相关资料。'})
}
const sendQuestion = async () => {
  if (sending.value) return
  if (!props.knowledgePointId) {
    ElMessage.warning('缺少知识点')
    return
  }
  if (props.mode === 'lecture' && !props.resourceId) {
    errorMessage.value = '请选择 PPT 资源后再使用 AI 讲解'
    return
  }

  const question = String(draft.value || '').trim() ||
    (props.mode === 'lecture' ? '请讲解这个资源中与当前知识点相关的内容' : '')
  if (!question) {
    ElMessage.warning('请输入问题')
    return
  }

  const pointId = props.knowledgePointId
  const last = messages.value.at(-1)
  if (last?.role==='note' && messages.value.at(-2)?.content===question) messages.value.splice(-2)
  const history = previousMessages()
  messages.value.push({ role: 'user', content: question })
  draft.value = ''
  errorMessage.value = ''
  sending.value = true
  await scrollToBottom()

  try {
    const payload = {
      question,
      previousMessages: history
    }
    if (props.resourceId) payload.resourceId = props.resourceId

    const response = props.mode === 'lecture'
      ? await explainKnowledgePoint(props.knowledgePointId, payload)
      : await askKnowledgePoint(props.knowledgePointId, payload)

    if (props.knowledgePointId !== pointId) return
    const answer = extractAnswer(response)
    if (answer) messages.value.push({role:'assistant', content:answer})
    else showNote(question)
  } catch {
    if (props.knowledgePointId === pointId) showNote(question)
  } finally {
    sending.value = false
    await scrollToBottom()
  }
}
</script>

<style scoped>
.ai-tutor {
  display: grid;
  grid-template-rows: auto minmax(0, 1fr) auto auto;
  gap: 12px;
  height: calc(100dvh - 112px);
  --el-color-primary:#175c50;
}

.tutor-context {
  display: grid;
  gap: 5px;
  padding: 12px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #f8f5ec;
}

.tutor-context small {
  color: #64748b;
  font-size: 12px;
  font-weight: 800;
  text-transform: uppercase;
}

.tutor-context strong {
  overflow: hidden;
  color: #111827;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.message-list {
  display: grid;
  align-content: start;
  gap: 10px;
  overflow: auto;
  padding: 2px 2px 8px;
}

.message {
  display: grid;
  gap: 5px;
  max-width: 92%;
  padding: 10px 12px;
  border-radius: 8px;
  background: #f1f5f9;
}

.message.user {
  justify-self: end;
  color: #fff;
  background: #14594e;
}

.message.assistant {
  justify-self: start;
  background: #fff7ed;
}

.message span {
  font-size: 12px;
  font-weight: 800;
  opacity: .72;
}

.message p {
  margin: 0;
  line-height: 1.6;
  white-space: pre-wrap;
}

.error-alert {
  margin: 0;
}

.ask-bar {
  display: grid;
  gap: 10px;
}

.send-button {
  min-height: 40px;
  border-radius: 6px;
}
.hint {display:grid;gap:12px;color:#475f56}
.hint button {font:inherit;padding:12px;text-align:left;border:1px solid #dcd5bf;border-radius:6px;background:#fffbef;color:#334b42;cursor:pointer}
.hint button:hover {border-color:#a58148}
.message.note {background:#f5f2e4;line-height:1.65;overflow-wrap:anywhere}
.message.note :deep(a){color:#165d50;text-decoration:underline;text-underline-offset:3px}
.message-list {overflow-wrap:anywhere}
.message code {font-family:Consolas,monospace;background:#163d3210;color:#105648;border-radius:4px;padding:2px 4px;white-space:pre-wrap;overflow-wrap:anywhere}
.message.user code {background:#ffffff15;color:#fff9e2}
.message-list {min-height:0;min-width:0}
.message.assistant {border-left:3px solid #c3a66c;color:#252f29;background:#f6edd8}
.send-row {display:flex;justify-content:space-between;align-items:center;gap:10px;color:#687361}
.send-row .send-button {min-width:112px;background:#14594e;border:1px solid #14594e;color:#fff8df;transition:background .15s}
.send-row .send-button:hover {background:#0c4a40}
.send-row .send-button:disabled {opacity:.65}
.thinking {color:#365f56}
.ask-bar :deep(.el-textarea__inner) {background:#fffdf6;box-shadow:0 0 0 1px #d4c6a5 inset;font-size:15px;line-height:1.65}
.ask-bar :deep(.el-textarea__inner:focus) {box-shadow:0 0 0 1px #21685a inset}
.tutor-context {border-color:#dbcbad;background:#f4ecd8}
.tutor-context strong {font-family:'STZhongsong',SimSun,serif;font-size:20px;color:#21453e}
.hint button {line-height:1.55}
</style>
<style>
.ai-tutor-drawer.el-drawer {background:#fffdf7;--el-drawer-padding-primary:18px;color:#203c35}
.ai-tutor-drawer .el-drawer__header {background:#142824;color:#f7e6bc;margin-bottom:0;padding:18px 20px}
.ai-tutor-drawer .el-drawer__title {font:700 21px 'STZhongsong',SimSun,serif;letter-spacing:.05em}
.ai-tutor-drawer .el-drawer__body {padding:16px 18px}
.ai-tutor-drawer .ai-tutor {height:100%;grid-template-rows:auto minmax(0,1fr) auto}
.ai-tutor-drawer .ai-tutor:has(.error-alert) {grid-template-rows:auto minmax(0,1fr) auto auto}
</style>
