import request from './request'

export interface Notification {
  id: number
  userId: number
  title: string
  content: string
  type: string
  link: string
  isRead: boolean
  createdAt: string
}

export function getNotifications() {
  return request.get<any, { code: number; data: Notification[] }>('/api/notifications')
}

export function getUnreadCount() {
  return request.get<any, { code: number; data: { count: number } }>('/api/notifications/unread-count')
}

export function createNotification(data: {
  userId: number
  title: string
  content?: string
  type?: string
  link?: string
}) {
  return request.post<any, { code: number; data: Notification }>('/api/notifications', data)
}

export function markNotificationAsRead(notificationId: number) {
  return request.put<any, { code: number }>(`/api/notifications/${notificationId}/read`)
}

export function markAllNotificationsAsRead() {
  return request.put<any, { code: number }>('/api/notifications/read-all')
}
