import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import ElementPlus from 'element-plus'

vi.mock('../useGuideData', async () => {
  const { ref } = await import('vue')
  const state = {
    loading: ref(false),
    home: ref(null),
    homeError: ref(''),
    latestRun: ref(null),
    latestRunError: ref(''),
    grades: ref(null),
    gradesError: ref(''),
    gradesLoading: ref(false),
    refreshing: ref(false),
    refreshTimedOut: ref(false),
    feedbackState: ref({}),
    loadHome: vi.fn(),
    loadGrades: vi.fn(),
    refresh: vi.fn(),
    sendFeedback: vi.fn(),
    updateFocus: vi.fn(),
    dispose: vi.fn()
  }
  return { useGuideData: () => state }
})

vi.mock('../../../api', () => ({
  searchCourse: vi.fn(() => Promise.resolve({
    data: { code: 200, data: [{ courseCode: '1', courseName: 'Python 程序设计' }] }
  }))
}))

vi.mock('../../../api/profile', () => ({
  getProfileSummary: vi.fn(() => Promise.resolve({
    data: { code: 200, data: { profile: { level: 2, atk: 80, def: 70, hp: 90 } } }
  }))
}))

vi.mock('../../../data/gameAssetManifest', () => ({
  gameBackgrounds: { mapAct1: '/bg.jpg' }
}))

import { useGuideData } from '../useGuideData'
import { getProfileSummary } from '../../../api/profile'
import DataCenter from '../../../views/DataCenter.vue'

const sampleHome = () => ({
  progress: {
    mastered: 1, total: 3, evidenced: 2,
    statusCounts: { mastered: 1, learning: 0, weak: 1, unknown: 1 }
  },
  taskCounts: { total: 3, done: 2, pending: 1, awaitingReview: 0, returned: 0, overdue: 0 },
  trend: [
    { taskNo: '501', taskName: '索引练习', score: 16, maxScore: 20, scorePct: 80, feedback: '索引不错' },
    { taskNo: '502', taskName: '切片测验', score: 8, maxScore: 20, scorePct: 40, feedback: '右边界要再看' }
  ],
  urgentTasks: [{ taskNo: '503', taskName: '切片变式', state: 'pending', canSubmit: true, deadline: '2026-12-19T20:00:00+08:00', kpIds: ['102'] }],
  focus: {
    recId: 'rec-1', kpId: '102', kpName: '列表切片', source: 'rule', modelStatus: 'mock',
    priority: 57.5, reason: '最近得分率为 40%', evidenceIds: ['grade:82'],
    steps: [{ stepId: 's0', type: 'resource', id: '701', startSec: 120, endSec: 150, kpId: '102', title: '切片右边界' }],
    alternative: null, check: '练完后确认掌握度'
  },
  sourceStatus: [{ source: 'model', status: 'mock' }],
  asOf: '2026-12-18T12:00:00+08:00',
  version: { key: 'e12|v9|g1|f0' }
})

const makeRouter = async path => {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/data-center', name: 'DataCenter', component: { template: '<div/>' } },
      { path: '/tower-map', name: 'TowerMap', component: { template: '<div/>' } },
      { path: '/course-resource/:resourceId/preview', name: 'CourseResourcePreview', component: { template: '<div/>' } },
      { path: '/knowledge-point/:knowledgePointId', name: 'KnowledgePointDetail', component: { template: '<div/>' } },
      { path: '/task/:courseCode', name: 'TaskList', component: { template: '<div/>' } },
      { path: '/course/:code/knowledge-graph', name: 'KnowledgeGraph', component: { template: '<div/>' } }
    ]
  })
  await router.push(path)
  await router.isReady()
  return router
}

const mountCenter = async path => {
  const router = await makeRouter(path)
  const wrapper = mount(DataCenter, {
    global: {
      plugins: [ElementPlus, router],
      stubs: {
        StudentAbilityMapPanel: { name: 'StudentAbilityMapPanel', props: ['studentNo', 'courseCode'], template: '<div data-testid="ability-stub" />' },
        ScoreTrend: { name: 'ScoreTrend', props: ['trend'], template: '<div data-testid="trend-stub" />' },
        GuideGrades: { name: 'GuideGrades', props: ['studentNo', 'courseCode', 'taskNo'], template: '<div data-testid="grades-stub">grades:{{ taskNo }}</div>' },
        GuideProfileSummary: { name: 'GuideProfileSummary', template: '<div />' }
      }
    }
  })
  await flushPromises()
  return { wrapper, router }
}

describe('DataCenter 学习驾驶舱', () => {
  let guide

  beforeEach(() => {
    vi.clearAllMocks()
    getProfileSummary.mockReset()
    getProfileSummary.mockResolvedValue({
      data: { code: 200, data: { profile: { level: 2, atk: 80, def: 70, hp: 90 } } }
    })
    localStorage.clear()
    localStorage.setItem('user', JSON.stringify({ role: 'student', studentNo: '7701' }))
    localStorage.setItem('courseId', '1')
    guide = useGuideData()
    guide.loading.value = false
    guide.home.value = null
    guide.homeError.value = ''
    guide.latestRun.value = null
    guide.latestRunError.value = ''
    guide.refreshing.value = false
    guide.refreshTimedOut.value = false
  })

  it('从战报进入角色资料后切换标签，仍可返回原局原战报', async () => {
    guide.home.value = sampleHome()
    const { wrapper, router } = await mountCenter('/data-center?courseId=1&tab=profile&from=report&runId=R7&reportId=E4')
    await wrapper.get('#tab-progress').trigger('click')
    await flushPromises()
    expect(wrapper.get('.back-button').text()).toContain('返回战报')
    await wrapper.get('.back-button').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.name).toBe('TowerMap')
    expect(router.currentRoute.value.query).toEqual({ courseId:'1', runId:'R7', reportId:'E4' })
    wrapper.unmount()
  })

  it('首页渲染三指标、推荐、最近到期任务与角色属性，不混入课程能力', async () => {
    guide.home.value = sampleHome()
    guide.latestRun.value = { runId: 'R7', status: 'active', currentNodeId: 'N4', nodes: [{ nodeId: 'N4', kpId: '102', kpName: '列表切片' }] }
    const { wrapper } = await mountCenter('/data-center?courseId=1&tab=home')
    expect(guide.loadHome).toHaveBeenCalled()
    expect(wrapper.text()).toContain('列表切片')
    expect(wrapper.text()).toContain('最近到期任务')
    expect(wrapper.text()).toContain('已完成 2/3')
    expect(wrapper.text()).toContain('继续第 1 关')
    expect(wrapper.find('[data-testid="role-card"]').text()).toContain('不参与课程能力')
    expect(wrapper.find('[data-testid="trend-stub"]').exists()).toBe(true)
    wrapper.unmount()
    expect(guide.dispose).toHaveBeenCalled()
  })

  it('route.query.tab=grades 与 taskNo 传给成绩页', async () => {
    guide.home.value = sampleHome()
    const { wrapper, router } = await mountCenter('/data-center?courseId=1&tab=grades&taskNo=502')
    expect(wrapper.find('[data-testid="grades-stub"]').text()).toBe('grades:502')
    expect(router.currentRoute.value.query.tab).toBe('grades')
    expect(router.currentRoute.value.query.taskNo).toBe('502')
  })

  it('route.query.tab=progress 展示进度与远征，不渲染能力雷达', async () => {
    guide.home.value = sampleHome()
    guide.latestRun.value = { runId: 'R7', status: 'active', currentNodeId: 'N4', nodes: [{ nodeId: 'N4', kpId: '102', kpName: '列表切片' }] }
    const { wrapper } = await mountCenter('/data-center?courseId=1&tab=progress')
    expect(wrapper.text()).toContain('课程与登塔进度')
    expect(wrapper.text()).toContain('继续第 1 关')
    expect(wrapper.find('[data-testid="ability-stub"]').exists()).toBe(false)
  })

  it('空数据不伪造 0 值，局部失败只在对应区块提示', async () => {
    guide.home.value = null
    guide.homeError.value = '学习驾驶舱数据暂不可用'
    guide.latestRun.value = null
    guide.latestRunError.value = '闯关进度暂未获取'
    const { wrapper } = await mountCenter('/data-center?courseId=1&tab=home')
    expect(wrapper.text()).toContain('学习驾驶舱数据暂不可用')
    expect(wrapper.text()).toContain('闯关进度暂未获取')
    expect(wrapper.text()).not.toContain('0%')
  })

  it('点击 tab 同步 route.query.tab（不刷新整页）', async () => {
    guide.home.value = sampleHome()
    const { wrapper, router } = await mountCenter('/data-center?courseId=1&tab=home')
    const progressTab = wrapper.find('#tab-progress')
    expect(progressTab.exists()).toBe(true)
    await progressTab.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query.tab).toBe('progress')
    expect(wrapper.text()).toContain('课程与登塔进度')
  })

  it('切课后旧课程的角色属性响应晚到不会覆盖新课程', async () => {
    const deferred = () => {
      let resolve
      const promise = new Promise(r => { resolve = r })
      return { promise, resolve }
    }
    const p1 = deferred()
    const p2 = deferred()
    getProfileSummary.mockImplementationOnce(() => p1.promise).mockImplementationOnce(() => p2.promise)
    const { wrapper, router } = await mountCenter('/data-center?courseId=1&tab=home')
    await flushPromises()
    expect(getProfileSummary).toHaveBeenNthCalledWith(1, '7701', '1')
    await router.push('/data-center?courseId=2&tab=home')
    await flushPromises()
    expect(getProfileSummary).toHaveBeenNthCalledWith(2, '7701', '2')
    p2.resolve({ data: { code: 200, data: { profile: { level: 5, atk: 88, def: 77, hp: 66 } } } })
    await flushPromises()
    const card = wrapper.find('[data-testid="role-card"]')
    expect(card.text()).toContain('Lv.5')
    expect(card.text()).toContain('88')
    p1.resolve({ data: { code: 200, data: { profile: { level: 9, atk: 11, def: 22, hp: 33 } } } })
    await flushPromises()
    expect(card.text()).toContain('Lv.5')
    expect(card.text()).toContain('88')
    expect(card.text()).not.toContain('Lv.9')
    expect(card.text()).not.toContain('11')
    wrapper.unmount()
  })
  it('使用本局生命金币，点击薄弱项后进入已筛选的本课地图', async () => {
    guide.home.value = sampleHome()
    guide.latestRun.value = { runId:'R', status:'active', currentNodeId:'n', nodes:[], battle:{life:65,coins:17,winStreak:3} }
    const {wrapper, router} = await mountCenter('/data-center?courseId=1&tab=progress')
    expect(wrapper.find('[data-testid="run-status"]').text()).toContain('65 / 100')
    expect(wrapper.find('[data-testid="run-status"]').text()).toContain('17')
    expect(wrapper.find('[data-testid="role-card"]').exists()).toBe(false)
    await wrapper.find('.state-tags .weak').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.name).toBe('KnowledgeGraph')
    expect(router.currentRoute.value.query).toEqual({courseId:'1',filter:'weak',from:'progress'})
  })
})
