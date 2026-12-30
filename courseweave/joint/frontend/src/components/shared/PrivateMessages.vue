<script setup lang="ts">
import { computed, inject, nextTick, onMounted, ref } from 'vue'
import { getConversations, getConversation, sendMessage, markConversationAsRead } from '../../api/messages'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { Conversation, Message } from '../../api/messages'

interface Contact {
  id: number
  name: string
  detail: string
}

const props = defineProps<{
  title: string
  fetchContacts: () => Promise<Contact[]>
  removeConversation?: (userId: number) => Promise<unknown>
}>()

const conversations = ref<Conversation[]>([])
const contacts = ref<Contact[]>([])
function contactInfo(id:number){
  return contacts.value.find(c=>c.id===id)?.detail
}
const search = ref('')
const matches = computed(() => {
  const term = search.value.trim().toLowerCase()
  return term ? contacts.value.filter(c => [c.name, c.detail].some(s => s?.toLowerCase().includes(term))) : contacts.value
})
function initials(name: string) {
  return name?.match(/^学生(\d+)号?$/)?.[1] || name?.charAt(0) || '?'
}
const loading = ref(false)
const selectedUserId = ref<number | null>(null)
const selectedUserName = ref('')
const messages = ref<Message[]>([])
const newMessage = ref('')
const messagesContainer = ref<HTMLElement | null>(null)
const activeTab = ref<'conversations' | 'contacts' | null>(null)
const sending = ref(false)
let threadRequest = 0

// 从父组件获取刷新未读数的函数
const refreshUnreadCount = inject<() => void>('refreshUnreadCount', () => {})

async function loadConversations() {
  loading.value = true
  try {
    const res = await getConversations()
    conversations.value = res.data || []
    // Only choose an initial tab if the user has not already chosen one.
    activeTab.value ??= conversations.value.length ? 'conversations' : 'contacts'
  } catch {
    // Keep the existing list if refreshing it fails.
  } finally {
    loading.value = false
  }
}

async function loadContacts() {
  try {
    contacts.value = await props.fetchContacts()
  } catch {
    contacts.value = []
  }
}

async function openConversation(userId: number, userName: string) {
  const request = ++threadRequest
  if (selectedUserId.value !== userId) {
    messages.value = []
    newMessage.value = ''
  }
  selectedUserId.value = userId
  selectedUserName.value = userName
  try {
    const res = await getConversation(userId)
    if (request !== threadRequest || selectedUserId.value !== userId) return
    messages.value = res.data || []
    await nextTick()
    if (request !== threadRequest || selectedUserId.value !== userId) return
    scrollToBottom()
    await markConversationAsRead(userId)
    // 刷新未读数
    refreshUnreadCount()
    const conversation = conversations.value.find(item => item.userId === userId)
    if (conversation) conversation.unreadCount = 0
  } catch {
    // The request interceptor reports errors. A failed read receipt must not erase history.
  }
}

async function handleDeleteConversation(userId: number, userName: string) {
  if (!props.removeConversation) return
  try {
    await ElMessageBox.confirm(
      `确定删除与 ${userName} 的对话吗？删除后将无法恢复。`,
      '删除对话',
      {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
      }
    )
    await props.removeConversation(userId)
    ElMessage.success('对话已删除')
    if (selectedUserId.value === userId) {
      selectedUserId.value = null
      selectedUserName.value = ''
      messages.value = []
    }
    await loadConversations()
    refreshUnreadCount()
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('删除失败')
    }
  }
}

async function handleSend() {
  const receiverId = selectedUserId.value
  const content = newMessage.value.trim()
  if (!content || !receiverId || sending.value) return
  sending.value = true
  try {
    const { data: sent } = await sendMessage({ receiverId, content })
    if (selectedUserId.value === receiverId) {
      if (newMessage.value.trim() === content) newMessage.value = ''
      if (!messages.value.some(item => item.id === sent.id)) messages.value.push(sent)
      // Refresh the thread for any replies that arrived while composing.
      await openConversation(receiverId, selectedUserName.value)
    }
    await loadConversations()
  } catch {
    // The interceptor reports the send error. Keep the draft for a manual retry.
  } finally {
    sending.value = false
  }
}

function scrollToBottom() {
  if (messagesContainer.value) {
    messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight
  }
}

function formatTime(time: string): string {
  if (!time) return ''
  const d = new Date(time)
  const now = new Date()
  const isToday = d.toDateString() === now.toDateString()
  if (isToday) {
    return `${d.getHours().toString().padStart(2, '0')}:${d.getMinutes().toString().padStart(2, '0')}`
  }
  return `${(d.getMonth() + 1).toString().padStart(2, '0')}-${d.getDate().toString().padStart(2, '0')} ${d.getHours().toString().padStart(2, '0')}:${d.getMinutes().toString().padStart(2, '0')}`
}

function handleKeydown(e: KeyboardEvent) {
  if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
    e.preventDefault()
    handleSend()
  }
}

onMounted(() => {
  loadConversations()
  loadContacts()
})
</script>

<template>
  <div class="messages-page" :class="{chatting:!!selectedUserId}">
    <div class="messages-sidebar">
      <div class="sidebar-header">
        <h2>{{ title }}</h2>
      </div>

      <div class="sidebar-tabs">
        <button :class="{ active: activeTab !== 'contacts' }" @click="activeTab = 'conversations'">
          对话
          <span v-if="conversations.length" class="tab-count">{{ conversations.length }}</span>
        </button>
        <button :class="{ active: activeTab === 'contacts' }" @click="activeTab = 'contacts'">
          联系人
          <span v-if="contacts.length" class="tab-count">{{ contacts.length }}</span>
        </button>
      </div>

      <div v-if="activeTab === 'contacts' && contacts.length" class="contact-search">
        <el-input v-model="search" clearable placeholder="搜索姓名或班级" aria-label="搜索联系人" />
      </div>
      <div class="sidebar-list">
        <template v-if="activeTab !== 'contacts'">
          <div v-if="loading" class="loading-state">加载中...</div>
          <div v-else-if="conversations.length === 0" class="empty-state">暂无对话</div>
          <div
            v-for="conv in conversations"
            :key="conv.userId"
            class="list-item"
            tabindex="0"
            @keydown.enter.self="openConversation(conv.userId, conv.userName)"
            @keydown.space.self.prevent="openConversation(conv.userId, conv.userName)"
            :class="{ active: selectedUserId === conv.userId }"
            @click="openConversation(conv.userId, conv.userName)"
          >
            <div class="item-avatar">{{ initials(conv.userName) }}</div>
            <div class="item-info">
              <div class="item-name" :title="conv.userName">{{ conv.userName }}</div>
              <div class="item-detail" :title="contactInfo(conv.userId)">{{contactInfo(conv.userId)}}</div>
              <div class="item-last">{{ conv.lastMessage }}</div>
            </div>
            <div class="item-meta">
              <div class="item-time">{{ formatTime(conv.lastTime) }}</div>
              <div v-if="conv.unreadCount > 0" class="item-badge">{{ conv.unreadCount }}</div>
            </div>
            <button
              v-if="removeConversation"
              class="delete-btn"
              @click.stop="handleDeleteConversation(conv.userId, conv.userName)"
              title="删除对话"
            >
              ×
            </button>
          </div>
        </template>

        <template v-else>
          <div v-if="contacts.length === 0" class="empty-state">暂无联系人</div>
          <div v-else-if="!matches.length" class="empty-state">没有匹配的联系人</div>
          <div
            v-for="contact in matches"
            :key="contact.id + '-' + contact.detail"
            class="list-item"
            role="button" tabindex="0"
            @keydown.enter="openConversation(contact.id, contact.name)"
            @keydown.space.prevent="openConversation(contact.id, contact.name)"
            :class="{ active: selectedUserId === contact.id }"
            @click="openConversation(contact.id, contact.name)"
          >
            <div class="item-avatar">
              {{ initials(contact.name) }}
            </div>
            <div class="item-info">
              <div class="item-name" :title="contact.name">{{ contact.name }}</div>
              <div class="item-detail" :title="contact.detail">{{ contact.detail }}</div>
            </div>
          </div>
        </template>
      </div>
    </div>

    <div class="messages-main">
      <div v-if="!selectedUserId" class="no-chat">
        <div class="no-chat-icon">💬</div>
        <p>选择一个对话开始聊天</p>
      </div>
      <template v-else>
        <div class="chat-header">
          <el-button class="to-contacts" link type="primary" @click="selectedUserId=null">‹ 返回列表</el-button>
          <div><h3>{{ selectedUserName }}</h3><small>{{ contactInfo(selectedUserId) }}</small></div>
        </div>
        <div ref="messagesContainer" class="chat-messages">
          <div
            v-for="msg in messages"
            :key="msg.id"
            class="message-bubble"
            :class="msg.senderId === selectedUserId ? 'received' : 'sent'"
          >
            <div class="bubble-content">{{ msg.content }}</div>
            <div class="bubble-time">{{ formatTime(msg.createdAt) }}</div>
          </div>
        </div>
        <div class="chat-input">
          <el-input
            v-model="newMessage"
            type="textarea"
            :rows="2"
            placeholder="输入消息..."
            @keydown="handleKeydown"
          />
          <el-button type="primary" @click="handleSend" :disabled="sending || !newMessage.trim()">发送</el-button>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.messages-page {
  display: flex;
  --primary-color: var(--el-color-primary);
  flex: 1;
  min-height: 0;
  overflow: hidden;
  border-radius: 10px;
  border: 1px solid #dfebe9;
  background: white;
  box-shadow: 0 1px 3px rgba(24, 63, 60, 0.05);
}

.messages-sidebar {
  width: clamp(218px, 28%, 320px);
  background: white;
  border-right: 1px solid #ebeef5;
  display: flex;
  flex-direction: column;
}

.sidebar-header {
  padding: 16px 20px;
  border-bottom: 1px solid #ebeef5;
}

.sidebar-header h2 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}

.contact-search { padding:10px 12px 0 }
.sidebar-tabs {
  display: flex;
  border-bottom: 1px solid #ebeef5;
}

.sidebar-tabs button {
  flex: 1;
  padding: 12px;
  border: none;
  background: none;
  font-size: 14px;
  font-weight: 500;
  color: #617087;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  border-bottom: 2px solid transparent;
  transition: all 0.2s;
}

.sidebar-tabs button.active {
  color: var(--primary-color);
  border-bottom-color: var(--primary-color);
}

.tab-count {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 10px;
  background: #f0f0f0;
  color: #64748b;
}

.sidebar-tabs button.active .tab-count {
  background: #edf3ff;
  color: var(--primary-color);
}

.sidebar-list {
  flex: 1;
  overflow-y: auto;
}

.list-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 20px;
  cursor: pointer;
  border-bottom: 1px solid #f5f5f5;
  transition: background 0.2s;
}

.list-item:hover {
  background: #f8fafc;
}

.list-item.active {
  background: #edf3ff;
}

.item-avatar {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: var(--primary-color);
  color: white;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  font-weight: 600;
  flex-shrink: 0;
}

.item-info {
  flex: 1;
  min-width: 0;
}

.item-name {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  font-size: 14px;
  font-weight: 600;
  color: #1d2129;
}

.item-last {
  font-size: 12px;
  color: #617087;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  margin-top: 2px;
}

.item-detail {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  font-size: 12px;
  color: #617087;
  margin-top: 2px;
}

.item-meta {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
}

.item-time {
  font-size: 11px;
  color: #c0c4cc;
}

.item-badge {
  background: #f56c6c;
  color: white;
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 10px;
  min-width: 18px;
  text-align: center;
}

.delete-btn {
  display: none;
  width: 24px;
  height: 24px;
  border: none;
  background: #f56c6c;
  color: white;
  border-radius: 50%;
  font-size: 16px;
  cursor: pointer;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  transition: background 0.2s;
}

.list-item:focus-visible { outline-offset: -2px }
.list-item:focus-within .delete-btn,
.list-item:hover .delete-btn {
  display: flex;
}

.delete-btn:hover {
  background: #e74c3c;
}

.messages-main {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
}

.no-chat {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #c0c4cc;
}

.no-chat-icon {
  font-size: 48px;
  margin-bottom: 12px;
}

.chat-header {
  padding: 14px 20px;
  background: white;
  border-bottom: 1px solid #ebeef5;
}

.chat-header h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.message-bubble {
  max-width: 70%;
  display: flex;
  flex-direction: column;
}

.message-bubble.sent {
  align-self: flex-end;
}

.message-bubble.received {
  align-self: flex-start;
}

.bubble-content {
  padding: 10px 14px;
  border-radius: 12px;
  font-size: 14px;
  line-height: 1.5;
  word-break: break-word;
}

.message-bubble.sent .bubble-content {
  background: var(--primary-color);
  color: white;
  border-bottom-right-radius: 4px;
}

.message-bubble.received .bubble-content {
  background: #f0f0f0;
  color: #1d2129;
  border-bottom-left-radius: 4px;
}

.bubble-time {
  font-size: 11px;
  color: #c0c4cc;
  margin-top: 4px;
}

.message-bubble.sent .bubble-time {
  text-align: right;
}

.chat-input {
  display: flex;
  gap: 12px;
  padding: 16px 20px;
  background: white;
  border-top: 1px solid #ebeef5;
  align-items: flex-end;
}

.chat-input .el-textarea {
  flex: 1;
}

.loading-state,
.empty-state {
  padding: 40px 20px;
  text-align: center;
  color: #c0c4cc;
  font-size: 14px;
}

.to-contacts{display:none}
.chat-header{gap:10px}
@media(max-width:760px){
 .messages-page .messages-sidebar{width:100%;flex:1 1 100%;min-width:0}
 .messages-page:not(.chatting) .messages-main,.messages-page.chatting .messages-sidebar{display:none}
 .messages-page .to-contacts{display:inline-flex}
 .chat-header{padding:12px;flex-wrap:wrap}
 .chat-input{padding:10px;flex-wrap:wrap}
}
</style>
