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
  getCourseList: vi.fn(() => Promise.resolve({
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
      { path: '/task/detail/:taskNo', name: 'TaskDetail', component: { template: '<div/>' } },
      { path: '/lesson/:lessonNo', name: 'LessonDetail', component: { template: '<div/>' } },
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
        ScoreTrend: {
          name: 'ScoreTrend',
          props: ['trend'],
          emits: ['select-task'],
          template: '<button data-testid="trend-stub" @click="$emit(\'select-task\', \'502\')">trend</button>'
        },
        GuideGrades: { name: 'GuideGrades', props: ['studentNo', 'courseCode', 'taskNo'], template: '<div data-testid="grades-stub">grades:{{ taskNo }}</div>' },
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
    expect(wrapper.find('.home-board').exists()).toBe(true)
    expect(wrapper.find('[data-testid="home-metrics"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="guide-focus"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="urgent-tasks"]').exists()).toBe(true)
    const areas = wrapper.findAll('.home-grid > *')
    expect(areas.map(area => area.classes().find(c => c.startsWith('area-')))).toEqual([
      'area-metrics', 'area-trend', 'area-focus', 'area-urgent'
    ])
    const ability = wrapper.find('.home-ability')
    expect(ability.text()).toContain('课程能力雷达')
    expect(ability.text()).toContain('ABILITY MAP')
    wrapper.unmount()
    expect(guide.dispose).toHaveBeenCalled()
  })

  it('建议卡依据显示可读文案且不含裸 ID', async () => {
    guide.home.value = sampleHome()
    const { wrapper } = await mountCenter('/data-center?courseId=1&tab=home')
    const focus = wrapper.find('[data-testid="guide-focus"]')
    expect(focus.text()).toContain('成绩 · 切片测验')
    expect(focus.text()).toContain('待交任务 · 切片变式')
    const evidenceText = focus.find('.evidence-row').text()
    expect(evidenceText).not.toContain('grade:82')
    expect(evidenceText).not.toContain('task:503')
    wrapper.unmount()
  })

  it('指标卡导航到知识图谱、任务列表与成绩 tab', async () => {
    guide.home.value = sampleHome()
    const knowledgeMount = await mountCenter('/data-center?courseId=1&tab=home')
    await knowledgeMount.wrapper.find('.status-chip.status-weak').trigger('click')
    await flushPromises()
    expect(knowledgeMount.router.currentRoute.value.name).toBe('KnowledgeGraph')
    expect(knowledgeMount.router.currentRoute.value.path).toBe('/course/1/knowledge-graph')
    expect(knowledgeMount.router.currentRoute.value.params.code).toBe('1')
    expect(knowledgeMount.router.currentRoute.value.query.status).toBe('weak')
    expect(knowledgeMount.router.currentRoute.value.query.from).toBe('home')
    knowledgeMount.wrapper.unmount()

    const taskMount = await mountCenter('/data-center?courseId=1&tab=home')
    await taskMount.wrapper.findAll('.metric-card')[2].trigger('click')
    await flushPromises()
    expect(taskMount.router.currentRoute.value.name).toBe('TaskList')
    expect(taskMount.router.currentRoute.value.path).toBe('/task/1')
    expect(taskMount.router.currentRoute.value.params.courseCode).toBe('1')
    expect(taskMount.router.currentRoute.value.query.state).toBe('pending')
    expect(taskMount.router.currentRoute.value.query.from).toBe('home')
    taskMount.wrapper.unmount()

    const gradesMount = await mountCenter('/data-center?courseId=1&tab=home&taskNo=999')
    await gradesMount.wrapper.findAll('.metric-card')[1].trigger('click')
    await flushPromises()
    expect(gradesMount.router.currentRoute.value.query.tab).toBe('grades')
    expect(gradesMount.router.currentRoute.value.query.taskNo).toBeUndefined()
    expect(gradesMount.wrapper.find('[data-testid="grades-stub"]').text()).toBe('grades:')
    gradesMount.wrapper.unmount()
  })

  it('趋势点与到期任务跳转', async () => {
    guide.home.value = sampleHome()
    const trendMount = await mountCenter('/data-center?courseId=1&tab=home')
    await trendMount.wrapper.find('[data-testid="trend-stub"]').trigger('click')
    await flushPromises()
    expect(trendMount.router.currentRoute.value.query.tab).toBe('grades')
    expect(trendMount.router.currentRoute.value.query.taskNo).toBe('502')
    expect(trendMount.wrapper.find('[data-testid="grades-stub"]').text()).toBe('grades:502')
    trendMount.wrapper.unmount()

    guide.home.value = sampleHome()
    const urgentMount = await mountCenter('/data-center?courseId=1&tab=home')
    const urgent = urgentMount.wrapper.find('[data-testid="urgent-tasks"]')
    const doneButton = urgent.findAll('button').find(b => b.text().includes('去完成'))
    expect(doneButton).toBeTruthy()
    await doneButton.trigger('click')
    await flushPromises()
    expect(urgentMount.router.currentRoute.value.name).toBe('TaskDetail')
    expect(urgentMount.router.currentRoute.value.params.taskNo).toBe('503')
    expect(urgentMount.router.currentRoute.value.query.courseId).toBe('1')
    expect(urgentMount.router.currentRoute.value.query.from).toBe('home')
    urgentMount.wrapper.unmount()
  })

  it('继续远征与切换 tab', async () => {
    guide.home.value = sampleHome()
    guide.latestRun.value = { runId: 'R7', status: 'active', currentNodeId: 'N4', nodes: [{ nodeId: 'N4', kpId: '102', kpName: '列表切片' }] }
    const { wrapper, router } = await mountCenter('/data-center?courseId=1&tab=home')
    await wrapper.find('.expedition-button').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.name).toBe('TowerMap')
    expect(router.currentRoute.value.query.from).toBe('home')
    expect(router.currentRoute.value.query.courseId).toBe('1')
    expect(router.currentRoute.value.query.runId).toBe('R7')
    expect(router.currentRoute.value.query.nodeId).toBe('N4')
    expect(router.currentRoute.value.query.kpId).toBe('102')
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
    expect(wrapper.text()).toContain('课程推进与远征')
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
    expect(wrapper.text()).toContain('课程推进与远征')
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

  it('角色资料 tab 合法渲染并从角色卡一键进入（保留课程、清除 taskNo）', async () => {
    guide.home.value = sampleHome()
    const direct = await mountCenter('/data-center?courseId=1&tab=profile')
    expect(direct.wrapper.find('[data-testid="character-stub"]').text()).toBe('1')
    direct.wrapper.unmount()

    const { wrapper, router } = await mountCenter('/data-center?courseId=1&tab=home&taskNo=503')
    expect(wrapper.find('[data-testid="profile-entry"]').exists()).toBe(true)
    await wrapper.find('[data-testid="profile-entry"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query.tab).toBe('profile')
    expect(router.currentRoute.value.query.courseId).toBe('1')
    expect(router.currentRoute.value.query.taskNo).toBeUndefined()
    expect(wrapper.find('[data-testid="character-stub"]').exists()).toBe(true)
    wrapper.unmount()
  })

  it('首页接口失败时课程能力雷达仍独立展示', async () => {
    guide.home.value = null
    guide.homeError.value = '学习驾驶舱数据暂不可用'
    const { wrapper } = await mountCenter('/data-center?courseId=1&tab=home')
    expect(wrapper.find('.home-ability').exists()).toBe(true)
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
