import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus from 'element-plus'

vi.mock('../api', () => ({
  getGuideArchive: vi.fn()
}))

vi.mock('../../../api/profile', () => ({
  getLeaderboard: vi.fn()
}))

vi.mock('../../../utils/echarts', () => ({
  echarts: {
    init: vi.fn(() => ({
      setOption: vi.fn(),
      resize: vi.fn(),
      dispose: vi.fn()
    }))
  }
}))

import { getGuideArchive } from '../api'
import { getLeaderboard } from '../../../api/profile'
import CharacterProfile from '../components/CharacterProfile.vue'

const archivePayload = (overrides = {}) => ({
  code: 200,
  msg: 'success',
  data: {
    courseCode: '1',
    asOf: '2026-12-18T12:00:00+08:00',
    windowDays: 30,
    formulaVersion: 'archive-v1',
    role: { level: 2, levelName: '初级', title: '编程学徒', exp: 320, nextLevelExp: 500, coins: 120, hp: 90, atk: 72, def: 60, energy: 4, status: '正常学习' },
    summary: { overallScore: 63.4, coverage: 0.75, processWeight: 0.6, status: 'available', summaryText: '自律程度 80 · 学习投入 60', reason: null, effectiveWeights: { selfDiscipline: 0.4 } },
    dimensions: [
      { key: 'selfDiscipline', label: '自律程度', kind: 'process', score: 80, status: 'partial', weight: 0.3, effectiveWeight: 0.4, sampleCount: 5, summary: '按时提交 4 / 5', subMetrics: [
        { key: 'onTimeSubmitRate', label: '按时提交率', score: 80, display: '80%', raw: { onTime: 4, total: 5 }, status: 'available', explain: '按期首次交付 4 / 5' }
      ] },
      { key: 'engagement', label: '学习投入', kind: 'process', score: 60, status: 'available', weight: 0.25, sampleCount: 4, summary: '', subMetrics: [] },
      { key: 'growthMomentum', label: '成长势头', kind: 'change', score: null, status: 'unavailable', weight: 0.25, sampleCount: 0, summary: '数据不足：暂无掌握度变化记录', reason: '暂无掌握度变化记录', subMetrics: [
        { key: 'masteryGainScore', label: '掌握度提升', score: null, display: '—', raw: {}, status: 'unavailable', explain: '', reason: '暂无掌握度变化记录' }
      ] },
      { key: 'actualProficiency', label: '实际水平', kind: 'result', score: 70, status: 'available', weight: 0.2, sampleCount: 3, summary: '', subMetrics: [] }
    ],
    achievements: [{ id: 'ach-1', name: '连击王', description: '连续答对10题', earnedAt: '2026-12-16T10:00:00+08:00' }],
    timeline: [{ type: 'mastery_up', title: '索引 掌握度 50 → 70', detail: '练习后提升', occurredAt: '2026-12-17T10:00:00+08:00', dedupeKey: 'mastery:h1' }],
    growthHistory: [{ type: 'exp', amount: 40, source: 'quiz', createdAt: '2026-12-16T10:00:00+08:00' }],
    competencyHistory: [{ abilityPointId: 'A1', oldScore: 60, newScore: 75, changeReason: '专项练习', changedAt: '2026-12-16T10:00:00+08:00' }],
    sourceStatus: [
      { source: 'profile', status: 'ok' },
      { source: 'assessment', status: 'ok' },
      { source: 'learning', status: 'ok' }
    ],
    ...overrides
  }
})

const mountProfile = props => mount(CharacterProfile, {
  props: { studentNo: '7701', courseCode: '1', ...props },
  global: { plugins: [ElementPlus], stubs: { teleport: true } }
})

const deferred = () => {
  let resolve
  const promise = new Promise(res => { resolve = res })
  return { promise, resolve }
}

describe('CharacterProfile 角色资料', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('渲染角色头部、四维、子指标展开、轨迹、成就与折叠档案', async () => {
    getGuideArchive.mockResolvedValue({ data: archivePayload() })
    const wrapper = mountProfile()
    await flushPromises()
    expect(getGuideArchive).toHaveBeenCalledWith('1')
    const text = wrapper.text()
    expect(text).toContain('编程学徒')
    expect(text).toContain('Lv.2')
    expect(text).toContain('自律程度')
    expect(text).toContain('63.4')
    expect(text).toContain('连击王')
    expect(text).toContain('索引 掌握度 50 → 70')
    expect(text).toContain('成长流水（1）')
    expect(text).toContain('能力变化（1）')
    // 数据不足不显示 0
    const momentum = wrapper.find('[data-testid="dimension-growthMomentum"]')
    expect(momentum.text()).toContain('数据不足')
    expect(momentum.text()).not.toContain('0 分')
    // 展开子指标依据
    const sd = wrapper.find('[data-testid="dimension-selfDiscipline"]')
    expect(sd.text()).not.toContain('按期首次交付')
    const toggle = sd.findAll('button').find(b => b.text().includes('查看依据'))
    await toggle.trigger('click')
    expect(sd.text()).toContain('按时提交率')
    expect(sd.text()).toContain('按期首次交付 4 / 5')
    expect(sd.text()).toContain('80%')
  })

  it('角色档案为空和部分来源失败时显示降级提示而非假数据', async () => {
    getGuideArchive.mockResolvedValue({
      data: archivePayload({
        role: null,
        summary: { overallScore: null, coverage: 0, processWeight: null, status: 'insufficient', summaryText: '', reason: '过程证据不足，暂不生成总览分', effectiveWeights: {} },
        dimensions: [],
        achievements: [],
        timeline: [],
        growthHistory: [],
        competencyHistory: [],
        sourceStatus: [
          { source: 'profile', status: 'unavailable', message: '暂无角色档案' },
          { source: 'learning', status: 'unavailable', message: '部分学习数据暂不可用' }
        ]
      })
    })
    const wrapper = mountProfile()
    await flushPromises()
    const text = wrapper.text()
    expect(text).toContain('暂无角色档案')
    expect(text).toContain('数据不足')
    expect(text).toContain('过程证据不足，暂不生成总览分')
    expect(text).toContain('角色档案 · 数据不足')
    expect(text).toContain('学习证据 · 数据不足')
    expect(wrapper.find('[data-testid="timeline-list"]').text()).toContain('暂无成长事件')
    expect(wrapper.find('[data-testid="achievement-wall"]').text()).toContain('暂无成就')
  })

  it('切课请求乱序时旧课程档案不会覆盖新课程', async () => {
    const first = deferred()
    const second = deferred()
    getGuideArchive.mockImplementationOnce(() => first.promise).mockImplementationOnce(() => second.promise)
    const wrapper = mountProfile({ courseCode: '1' })
    await wrapper.setProps({ courseCode: '2' })
    second.resolve({ data: archivePayload({ courseCode: '2', role: { level: 5, title: '塔之征服者', levelName: '精通' } }) })
    await flushPromises()
    expect(wrapper.text()).toContain('塔之征服者')
    first.resolve({ data: archivePayload({ courseCode: '1', role: { level: 1, title: '初入塔境', levelName: '入门' } }) })
    await flushPromises()
    expect(wrapper.text()).toContain('塔之征服者')
    expect(wrapper.text()).not.toContain('初入塔境')
  })

  it('接口失败显示错误态并可重试', async () => {
    getGuideArchive.mockResolvedValueOnce({ data: { code: 500, msg: '成长档案暂不可用' } })
    getGuideArchive.mockResolvedValueOnce({ data: archivePayload() })
    const wrapper = mountProfile()
    await flushPromises()
    expect(wrapper.text()).toContain('成长档案暂不可用')
    const retry = wrapper.findAll('button').find(b => b.text().includes('重新加载'))
    await retry.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('编程学徒')
  })

  it('排行榜按需加载，不随首屏自动请求', async () => {
    getGuideArchive.mockResolvedValue({ data: archivePayload() })
    getLeaderboard.mockResolvedValue({ data: { code: 200, data: [{ rank: 1, studentNo: 7701, level: 2, exp: 320, badgeCount: 1 }] } })
    const wrapper = mountProfile()
    await flushPromises()
    expect(getLeaderboard).not.toHaveBeenCalled()
    const btn = wrapper.findAll('button').find(b => b.text().includes('加载排行榜'))
    await btn.trigger('click')
    await flushPromises()
    expect(getLeaderboard).toHaveBeenCalledWith('1', 'exp')
    expect(wrapper.find('[data-testid="leaderboard-section"]').text()).toContain('#1')
    expect(wrapper.find('[data-testid="leaderboard-section"]').text()).toContain('（我）')
  })
})
