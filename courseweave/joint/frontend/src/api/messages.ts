import request from './request'

export interface Message {
  id: number
  senderId: number
  receiverId: number
  content: string
  isRead: boolean
  createdAt: string
}

export interface Conversation {
  userId: number
  userName: string
  userType: string
  lastMessage: string
  lastTime: string
  unreadCount: number
}

export function sendMessage(data: { receiverId: number; content: string }) {
  return request.post<any, { code: number; data: Message }>('/api/messages', data)
}

export function getConversations() {
  return request.get<any, { code: number; data: Conversation[] }>('/api/messages')
}

export function getConversation(userId: number) {
  return request.get<any, { code: number; data: Message[] }>(`/api/messages/conversation/${userId}`)
}

export function markMessageAsRead(messageId: number) {
  return request.put<any, { code: number }>(`/api/messages/${messageId}/read`)
}

export function markConversationAsRead(userId: number) {
  return request.put<any, { code: number }>(`/api/messages/conversation/${userId}/read-all`)
}

export function deleteConversation(userId: number) {
  return request.delete<any, { code: number }>(`/api/messages/conversation/${userId}`)
}
