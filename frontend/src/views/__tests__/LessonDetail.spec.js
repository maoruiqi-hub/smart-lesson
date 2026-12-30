import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import ElementPlus from 'element-plus'

const auth = vi.hoisted(() => ({ role: 'teacher' }))

vi.mock('../../api', () => ({
  getLessonDetail: vi.fn(),
  reportBehaviorLog: vi.fn(() => Promise.resolve())
}))
vi.mock('../../student/study/StudyPlayer.vue', () => ({
  default: { name: 'StudyPlayer', template: '<div data-testid="study-player" />' }
}))
vi.mock('../../utils/authContext', () => ({
  getCurrentUser: () => ({ role: auth.role, studentNo: '7701', id: '7701', teacherNo: '1' }),
  getStudentId: () => '7701',
  getTeacherId: () => '1'
}))

import { getLessonDetail, reportBehaviorLog } from '../../api'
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

const prepareVideo = (wrapper, { duration = 300, paused = false } = {}) => {
  const video = wrapper.find('video').element
  let currentTime = 0
  Object.defineProperty(video, 'currentTime', {
    configurable: true,
    get: () => currentTime,
    set: value => { currentTime = value }
  })
  Object.defineProperty(video, 'duration', { configurable: true, value: duration })
  Object.defineProperty(video, 'paused', { configurable: true, get: () => paused })
  const pause = vi.fn()
  const play = vi.fn(() => Promise.resolve())
  video.pause = pause
  video.play = play
  return {
    video,
    setCurrentTime: value => { currentTime = value },
    getCurrentTime: () => currentTime,
    pause,
    play
  }
}

describe('LessonDetail 旧入口视频片段定位', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    auth.role = 'teacher'
  })

  it('带 startSec/endSec 时展示片段提示并在视频就绪时定位起点、到终点暂停、可重播', async () => {
    const { wrapper } = await mountLesson('/lesson/701?startSec=120&endSec=150')
    expect(wrapper.find('[data-testid="lesson-segment-hint"]').text()).toContain('02:00')
    expect(wrapper.find('[data-testid="lesson-segment-hint"]').text()).toContain('02:30')
    expect(wrapper.text()).toContain('重播片段')
    const { setCurrentTime, getCurrentTime, pause, play } = prepareVideo(wrapper)
    await wrapper.find('video').trigger('loadedmetadata')
    expect(getCurrentTime()).toBe(120)
    setCurrentTime(150)
    await wrapper.find('video').trigger('timeupdate')
    expect(pause).toHaveBeenCalledTimes(1)
    await wrapper.findAll('button').find(b => b.text().includes('重播片段')).trigger('click')
    expect(getCurrentTime()).toBe(120)
    expect(play).toHaveBeenCalledTimes(1)
  })

  it('片段终点超过视频时长时在视频末尾暂停，未到终点不暂停', async () => {
    const { wrapper } = await mountLesson('/lesson/701?startSec=100&endSec=250')
    const { setCurrentTime, pause } = prepareVideo(wrapper, { duration: 180 })
    await wrapper.find('video').trigger('loadedmetadata')
    setCurrentTime(179)
    await wrapper.find('video').trigger('timeupdate')
    expect(pause).not.toHaveBeenCalled()
    setCurrentTime(180)
    await wrapper.find('video').trigger('timeupdate')
    expect(pause).toHaveBeenCalledTimes(1)
  })

  it('endSec 小于 startSec 时忽略终点，只定位起点且不按终点暂停', async () => {
    const { wrapper } = await mountLesson('/lesson/701?startSec=150&endSec=120')
    const hint = wrapper.find('[data-testid="lesson-segment-hint"]').text()
    expect(hint).toContain('02:30')
    expect(hint).toContain('结尾')
    const { setCurrentTime, getCurrentTime, pause } = prepareVideo(wrapper)
    await wrapper.find('video').trigger('loadedmetadata')
    expect(getCurrentTime()).toBe(150)
    setCurrentTime(160)
    await wrapper.find('video').trigger('timeupdate')
    expect(pause).not.toHaveBeenCalled()
  })

  it('非法片段参数不显示片段提示与重播入口', async () => {
    const { wrapper } = await mountLesson('/lesson/701?startSec=abc&endSec=xyz')
    expect(wrapper.find('[data-testid="lesson-segment-hint"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('重播片段')
  })

  it('无片段参数时不显示片段提示', async () => {
    const { wrapper } = await mountLesson('/lesson/701')
    expect(wrapper.find('[data-testid="lesson-segment-hint"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('重播片段')
  })

  it('学生端保持最新 StudyPlayer 入口，不加载旧详情页', async () => {
    auth.role = 'student'
    const { wrapper } = await mountLesson('/lesson/701?startSec=120&endSec=150')
    expect(wrapper.find('[data-testid="study-player"]').exists()).toBe(true)
    expect(wrapper.find('video').exists()).toBe(false)
    expect(getLessonDetail).not.toHaveBeenCalled()
  })
})
