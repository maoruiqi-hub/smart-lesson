import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import ElementPlus from 'element-plus'

vi.mock('../../api', () => ({
  getLessonDetail: vi.fn(),
  reportBehaviorLog: vi.fn(() => Promise.resolve())
}))
vi.mock('../../utils/authContext', () => ({
  getCurrentUser: () => ({ role: 'student', studentNo: '7701', id: '7701' }),
  getStudentId: () => '7701',
  getTeacherId: () => '1'
}))

import { getLessonDetail } from '../../api'
import LessonDetail from '../LessonDetail.vue'

const mountLesson = async path => {
  getLessonDetail.mockResolvedValue({
    data: {
      code: 200,
      data: {
        lessonNo: '701', lessonTitle: '切片基础', courseName: 'Python 程序设计', teacherName: '张老师',
        resourceType: 'video', resourceUrl: 'videos/slice.mp4', description: '视频课时'
      }
    }
  })
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/lesson/:lessonNo', name: 'LessonDetail', component: { template: '<div/>' } }]
  })
  await router.push(path)
  await router.isReady()
  const wrapper = mount(LessonDetail, { global: { plugins: [ElementPlus, router] } })
  await flushPromises()
  return { wrapper, router }
}

describe('LessonDetail 视频片段定位', () => {
  beforeEach(() => { vi.clearAllMocks() })

  it('带 startSec/endSec 时展示片段提示并在视频就绪时定位起点、到终点暂停', async () => {
    const { wrapper } = await mountLesson('/lesson/701?startSec=120&endSec=150')
    expect(wrapper.find('[data-testid="lesson-segment-hint"]').text()).toContain('02:00')
    expect(wrapper.find('[data-testid="lesson-segment-hint"]').text()).toContain('02:30')
    expect(wrapper.text()).toContain('重播片段')
    const video = wrapper.find('video').element
    let currentTime = 0
    Object.defineProperty(video, 'currentTime', {
      configurable: true,
      get: () => currentTime,
      set: value => { currentTime = value }
    })
    Object.defineProperty(video, 'duration', { configurable: true, value: 300 })
    Object.defineProperty(video, 'paused', { configurable: true, get: () => false })
    const pause = vi.fn()
    video.pause = pause
    await wrapper.find('video').trigger('loadedmetadata')
    expect(currentTime).toBe(120)
    currentTime = 150
    await wrapper.find('video').trigger('timeupdate')
    expect(pause).toHaveBeenCalled()
  })

  it('无片段参数时不显示片段提示', async () => {
    const { wrapper } = await mountLesson('/lesson/701')
    expect(wrapper.find('[data-testid="lesson-segment-hint"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('重播片段')
  })
})
