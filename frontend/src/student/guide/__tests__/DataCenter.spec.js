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
    reset: vi.fn(),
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
import StudentProfilePanel from '../components/StudentProfilePanel.vue'
import DataCenter from '../../../views/DataCenter.vue'

const sampleHome = () => ({
  progress: {
    mastered: 1, total: 3, evidenced: 2,
    statusCounts: { mastered: 1, learning: 0, weak: 1, unknown: 1 }
  },
  taskCounts: { total: 3, done: 2, pending: 1, awaitingReview: 0, returned: 0, overdue: 0 },
  trend: [
    { taskNo: '501', taskName: '索引练习', score: 16, maxScore: 20, scorePct: 80, feedback: '索引不错' },
    { taskNo: '502', taskName: '切片测验', score: 8, maxScore: 20, scorePct: 40, submissionId: '82', gradedAt: '2026-12-18T10:00:00+08:00', kpIds: ['102'], feedback: '右边界要再看' }
  ],
  urgentTasks: [{ taskNo: '503', taskName: '切片变式', state: 'pending', canSubmit: true, deadline: '2026-12-19T20:00:00+08:00', kpIds: ['102'] }],
  focus: {
    recId: 'rec-1', kpId: '102', kpName: '列表切片', source: 'rule', modelStatus: 'mock',
    priority: 57.5, reason: '最近得分率为 40%', evidenceIds: ['grade:82', 'task:503'],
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

const mountCenter = async (path, modal = false) => {
  const router = await makeRouter(path)
  const wrapper = mount(modal ? StudentProfilePanel : DataCenter, {
    props: modal ? { mode: 'modal' } : {},
    global: {
      plugins: [ElementPlus, router],
      stubs: {
        StudentAbilityMapPanel: { name: 'StudentAbilityMapPanel', props: ['studentNo', 'courseCode'], template: '<div data-testid="ability-stub" />' },
        ScoreTrend: { name: 'ScoreTrend', props: ['trend'], template: '<div data-testid="trend-stub" />' },
        GuideGrades: { name: 'GuideGrades', props: ['studentNo', 'courseCode', 'taskNo'], template: '<div data-testid="grades-stub">grades:{{ taskNo }}</div>' },
        GuideProfileSummary: { name: 'GuideProfileSummary', template: '<div />' },
        CharacterProfile: { name: 'CharacterProfile', props: ['studentNo', 'courseCode'], template: '<div data-testid="character-stub">{{ courseCode }}</div>' }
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

  it('从战报进入个人资料后切换标签，仍可返回原局原战报', async () => {
    guide.home.value = sampleHome()
    const { wrapper, router } = await mountCenter('/data-center?courseId=1&tab=profile&from=report&runId=R7&reportId=E4')
    await wrapper.get('#tab-ability').trigger('click')
    await flushPromises()
    expect(wrapper.get('h1').text()).toBe('个人资料')
    expect(wrapper.get('.back-button').text()).toContain('返回战报')
    await wrapper.get('.back-button').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.name).toBe('TowerMap')
    expect(router.currentRoute.value.query).toEqual({ courseId:'1', runId:'R7', reportId:'E4' })
    wrapper.unmount()
  })

  it('学习建议仅保留推荐和关键待办', async () => {
    guide.home.value = sampleHome()
    guide.latestRun.value = { runId: 'R7', status: 'active', currentNodeId: 'N4', nodes: [{ nodeId: 'N4', kpId: '102', kpName: '列表切片' }] }
    const { wrapper } = await mountCenter('/data-center?courseId=1&tab=home')
    expect(guide.loadHome).toHaveBeenCalled()
    expect(wrapper.text()).toContain('列表切片')
    expect(wrapper.text()).toContain('最近到期任务')
    expect(wrapper.find('.role-card, .area-metrics, [data-testid="trend-stub"]').exists()).toBe(false)
    expect(getProfileSummary).not.toHaveBeenCalled()
    wrapper.unmount()
    expect(guide.dispose).toHaveBeenCalled()
  })

  it('建议卡依据显示可读文案且不含裸 ID', async () => {
    guide.home.value = sampleHome()
    const { wrapper } = await mountCenter('/data-center?courseId=1&tab=home')
    const focus = wrapper.find('[data-testid="guide-focus"]')
    expect(focus.text()).toContain('成绩 · 切片测验（8/20，得分率 40%）')
    expect(focus.text()).toContain('待交任务 · 切片变式')
    const evidenceText = focus.find('.evidence-row').text()
    expect(evidenceText).not.toContain('grade:82')
    expect(evidenceText).not.toContain('task:503')
    wrapper.unmount()
  })

  it('成长足迹展示角色成长档案并保留学习复盘与战报入口', async () => {
    guide.home.value = sampleHome()
    const { wrapper } = await mountCenter('/data-center?courseId=1&tab=profile')
    expect(wrapper.find('[data-testid="character-stub"]').text()).toBe('1')
    expect(wrapper.text()).toContain('翻阅历次战报')
    wrapper.unmount()
  })

  it('route.query.tab=grades 与 taskNo 传给成绩页', async () => {
    guide.home.value = sampleHome()
    const { wrapper, router } = await mountCenter('/data-center?courseId=1&tab=grades&taskNo=502')
    expect(wrapper.find('[data-testid="grades-stub"]').text()).toBe('grades:502')
    expect(router.currentRoute.value.query.tab).toBe('grades')
    expect(router.currentRoute.value.query.taskNo).toBe('502')
  })

  it('route.query.tab=progress 兼容成长足迹，不渲染能力雷达', async () => {
    guide.home.value = sampleHome()
    guide.latestRun.value = { runId: 'R7', status: 'active', currentNodeId: 'N4', nodes: [{ nodeId: 'N4', kpId: '102', kpName: '列表切片' }] }
    const { wrapper } = await mountCenter('/data-center?courseId=1&tab=progress')
    expect(wrapper.text()).toContain('翻阅历次战报')
    expect(wrapper.get('#tab-profile').attributes('aria-selected')).toBe('true')
    expect(wrapper.find('[data-testid="ability-stub"]').exists()).toBe(false)
  })

  it('空数据不伪造 0 值，局部失败只在对应区块提示', async () => {
    guide.home.value = null
    guide.homeError.value = '学习驾驶舱数据暂不可用'
    guide.latestRun.value = null
    guide.latestRunError.value = '闯关进度暂未获取'
    const { wrapper } = await mountCenter('/data-center?courseId=1&tab=home')
    expect(wrapper.text()).toContain('学习驾驶舱数据暂不可用')
    expect(wrapper.text()).not.toContain('闯关进度暂未获取')
    expect(wrapper.text()).not.toContain('0%')
  })

  it('点击 tab 同步 route.query.tab（不刷新整页）', async () => {
    guide.home.value = sampleHome()
    const { wrapper, router } = await mountCenter('/data-center?courseId=1&tab=home')
    const progressTab = wrapper.find('#tab-ability')
    expect(progressTab.exists()).toBe(true)
    await progressTab.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query.tab).toBe('ability')
    expect(wrapper.findAll('[data-testid="ability-stub"]')).toHaveLength(1)
  })

  it('弹窗四栏互斥，选择和清空成绩均不写大厅路由，切课只带课程号', async () => {
    guide.home.value = sampleHome()
    const { wrapper, router } = await mountCenter('/data-center?courseId=1', true)
    const replace = vi.spyOn(router, 'replace')
    expect(wrapper.findAll('[role="tab"]').map(t => t.text())).toEqual(['成长足迹','学习建议','成绩反馈','课程能力雷达'])
    expect(wrapper.text()).not.toMatch(/成就|历史角色|勋章/)
    const select = wrapper.getComponent({ name:'ElSelect' })
    expect(select.props('teleported')).toBe(false)
    await wrapper.get('#tab-grades').trigger('click')
    await flushPromises()
    expect(wrapper.findAll('[data-testid="trend-stub"]')).toHaveLength(1)
    wrapper.getComponent({ name:'ScoreTrend' }).vm.$emit('select', '502')
    await flushPromises()
    const grades = wrapper.getComponent({ name:'GuideGrades' })
    expect(grades.props('taskNo')).toBe('502')
    grades.vm.$emit('clear')
    await flushPromises()
    expect(grades.props('taskNo')).toBe('')
    expect(replace).not.toHaveBeenCalled()
    select.vm.$emit('change', '2')
    await flushPromises()
    expect(replace).toHaveBeenCalledWith({ name:'DataCenter', query:{courseId:'2'} })
    wrapper.unmount()
  })

  it('首页接口失败时课程能力雷达仍独立可用', async () => {
    guide.home.value = null
    guide.homeError.value = '学习驾驶舱数据暂不可用'
    const { wrapper } = await mountCenter('/data-center?courseId=1&tab=home')
    expect(wrapper.text()).toContain('学习驾驶舱数据暂不可用')
    await wrapper.get('#tab-ability').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="ability-stub"]').exists()).toBe(true)
    wrapper.unmount()
  })

  it('切换课程时先同步清空旧上下文再重载', async () => {
    guide.home.value = sampleHome()
    const { wrapper, router } = await mountCenter('/data-center?courseId=1&tab=home')
    const resetCallsBefore = guide.reset.mock.calls.length
    await router.push('/data-center?courseId=2&tab=home')
    await flushPromises()
    expect(guide.reset.mock.calls.length).toBeGreaterThan(resetCallsBefore)
    expect(guide.reset.mock.invocationCallOrder.at(-1)).toBeLessThan(guide.loadHome.mock.invocationCallOrder.at(-1))
    wrapper.unmount()
  })
})
