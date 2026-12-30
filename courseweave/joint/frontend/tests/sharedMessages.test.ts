import { afterEach, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import TeacherMessages from '../src/views/teacher/TeacherMessagesView.vue'
import StudentMessages from '../src/views/student/StudentMessagesView.vue'
import PrivateMessages from '../src/components/shared/PrivateMessages.vue'

const api = vi.hoisted(() => ({
  getTeachingRoster: vi.fn(),
  getStudentContacts: vi.fn(),
  getConversations: vi.fn(),
  getConversation: vi.fn(),
  markConversationAsRead: vi.fn(),
  deleteConversation: vi.fn(),
  sendMessage: vi.fn(),
}))
vi.mock('../src/api/teacherStudents', () => api)
vi.mock('../src/api/student', () => api)
vi.mock('../src/api/messages', () => api)
vi.mock('../src/stores/studentClass', () => ({ studentScope: { classId: 7 } }))
enableAutoUnmount(afterEach)
afterEach(() => vi.resetAllMocks())

it.each(['teacher', 'student'])('uses the shared inbox with %s contacts and actions', async role => {
  const teacher = role === 'teacher'
  const refreshUnreadCount = vi.fn()
  api.getTeachingRoster.mockResolvedValue([{ id: 2, name: '甲', studentNo: '002', className: '一班' }])
  api.getStudentContacts.mockResolvedValue({ data: [{ id: 3, name: '乙', className: '二班' }] })
  api.getConversations.mockResolvedValue({ data: [{ userId: 9, userName: '丙', unreadCount: 4 }] })
  api.getConversation.mockResolvedValue({ data: [] })
  const page = mount(teacher ? TeacherMessages : StudentMessages, {
    global: { plugins: [ElementPlus], provide: { refreshUnreadCount } },
  })
  await flushPromises()
  expect(page.findComponent(PrivateMessages).exists()).toBe(true)
  expect(page.find('.delete-btn').exists()).toBe(!teacher)
  expect(page.get('h2').text()).toBe(teacher ? '教师私信' : '学生私信')
  expect(api.getTeachingRoster).toHaveBeenCalledTimes(teacher ? 1 : 0)
  expect(api.getStudentContacts).toHaveBeenCalledTimes(teacher ? 0 : 1)
  if (!teacher) expect(api.getStudentContacts).toHaveBeenCalledWith(7)
  await page.get('.list-item').trigger('click')
  await flushPromises()
  expect(api.markConversationAsRead).toHaveBeenCalledWith(9)
  expect(refreshUnreadCount).toHaveBeenCalledOnce()
  expect(page.find('.item-badge').exists()).toBe(false)
  await page.get('.sidebar-tabs button:last-child').trigger('click')
  expect(page.get('.item-detail').text()).toBe(teacher ? '002 · 一班' : '二班')
  await page.get('.list-item').trigger('click')
  await flushPromises()
  expect(api.getConversation).toHaveBeenLastCalledWith(teacher ? 2 : 3)
  expect(page.get('.sidebar-tabs .active').text()).toContain('联系人')
  expect(page.get('.list-item.active .item-name').text()).toBe(teacher ? '甲' : '乙')
  await page.get('.to-contacts').trigger('click')
  expect(page.get('.sidebar-tabs .active').text()).toContain('联系人')
  await page.get('.list-item').trigger('keydown', { key: 'Enter' })
  expect(page.get('.sidebar-tabs .active').text()).toContain('联系人')
  expect(api.sendMessage).not.toHaveBeenCalled()
})

it('opens contacts for an empty inbox and keeps the tab after sending or returning', async () => {
  const contact = { id: 2, name: '甲', detail: '一班' }
  api.getConversations.mockResolvedValueOnce({ data: [] })
    .mockResolvedValue({ data: [{ userId: 2, userName: '甲', lastMessage: '你好' }] })
  api.getConversation.mockResolvedValueOnce({ data: [] }).mockRejectedValueOnce(new Error('offline'))
  api.sendMessage.mockResolvedValue({ data: { id: 5, content: '你好' } })
  const page = mount(PrivateMessages, {
    props: { title: '教师私信', fetchContacts: async () => [contact] },
    global: { plugins: [ElementPlus] },
  })
  await flushPromises()
  expect(page.get('.sidebar-tabs .active').text()).toContain('联系人')
  await page.get('.list-item').trigger('keydown.space')
  await page.get('textarea').setValue('你好')
  await page.get('textarea').trigger('keydown', { key: 'Enter' })
  await flushPromises()
  expect(api.sendMessage).toHaveBeenCalledWith({ receiverId: 2, content: '你好' })
  expect(page.get('.bubble-content').text()).toBe('你好')
  expect(page.get('.sidebar-tabs .active').text()).toContain('联系人')
  await page.get('.to-contacts').trigger('click')
  expect(page.get('.item-detail').text()).toBe('一班')
  await page.get('.sidebar-tabs button:first-child').trigger('click')
  expect(page.get('.item-last').text()).toBe('你好')
})

it('respects a manual tab choice while loading and keeps history if marking read fails', async () => {
  let resolve!: (value: { data: [] }) => void
  api.getConversations.mockReturnValue(new Promise(r => { resolve = r }))
  api.getConversation.mockResolvedValue({ data: [{ id: 1, senderId: 2, content: '已加载' }] })
  api.markConversationAsRead.mockRejectedValue(new Error('offline'))
  const page = mount(PrivateMessages, {
    props: { title: '教师私信', fetchContacts: async () => [{ id: 2, name: '甲', detail: '' }] },
    global: { plugins: [ElementPlus] },
  })
  await page.get('.sidebar-tabs button:last-child').trigger('click')
  await page.get('.sidebar-tabs button:first-child').trigger('click')
  resolve({ data: [] })
  await flushPromises()
  expect(page.get('.sidebar-tabs .active').text()).toContain('对话')
  await page.get('.sidebar-tabs button:last-child').trigger('click')
  await page.get('.list-item').trigger('click')
  await flushPromises()
  expect(page.get('.bubble-content').text()).toBe('已加载')
})
