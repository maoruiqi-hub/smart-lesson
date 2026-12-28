import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus from 'element-plus'

const mockChart = vi.hoisted(() => ({
  setOption: vi.fn(),
  resize: vi.fn(),
  dispose: vi.fn(),
  on: vi.fn()
}))
const mockInit = vi.hoisted(() => vi.fn(() => mockChart))

vi.mock('../../../utils/echarts', () => ({
  echarts: { init: mockInit }
}))

import ScoreTrend from '../components/ScoreTrend.vue'

const mountTrend = trend => mount(ScoreTrend, {
  props: { trend },
  global: { plugins: [ElementPlus] }
})

describe('ScoreTrend', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockInit.mockReturnValue(mockChart)
  })

  it('至少两条有效百分比才初始化折线，并在卸载时 dispose', async () => {
    const wrapper = mountTrend([
      { taskNo: '501', taskName: '索引练习', score: 16, maxScore: 20, scorePct: 80 },
      { taskNo: '502', taskName: '切片测验', score: 8, maxScore: 20, scorePct: 40 }
    ])
    await flushPromises()
    expect(mockInit).toHaveBeenCalledTimes(1)
    expect(mockChart.on).toHaveBeenCalledWith('click', expect.any(Function))
    const option = mockChart.setOption.mock.calls[0][0]
    expect(option.series[0].data).toEqual([80, 40])
    const clickHandler = mockChart.on.mock.calls[0][1]
    clickHandler({ dataIndex: 1 })
    expect(wrapper.emitted('select-task')).toContainEqual(['502'])
    wrapper.unmount()
    expect(mockChart.dispose).toHaveBeenCalled()
  })

  it('单点不画线、不初始化图表', async () => {
    const wrapper = mountTrend([{ taskNo: '501', taskName: '索引练习', score: 16, maxScore: 20 }])
    await flushPromises()
    expect(mockInit).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('不生成虚假折线')
    const single = wrapper.find('.single-point')
    expect(single.exists()).toBe(true)
    await single.trigger('click')
    expect(wrapper.emitted('select-task')).toEqual([['501']])
  })

  it('点击点位、键盘操作与最近失分点展示', async () => {
    const wrapper = mountTrend([
      { taskNo: '501', taskName: '索引练习', score: 16, maxScore: 20, scorePct: 80, gradedAt: '2026-12-17T10:00:00+08:00', feedback: '索引不错' },
      { taskNo: '502', taskName: '切片测验', score: 8, maxScore: 20, scorePct: 40, gradedAt: '2026-12-18T10:00:00+08:00', kpIds: [102], feedback: '右边界要再看' }
    ])
    await flushPromises()

    const recentLoss = wrapper.find('[data-testid="recent-loss"]')
    expect(recentLoss.exists()).toBe(true)
    expect(recentLoss.text()).toContain('切片测验')
    expect(recentLoss.text()).toContain('关联知识点 102')
    expect(recentLoss.text()).toContain('得分率 40%')
    expect(recentLoss.text()).toContain('8/20')

    const chips = wrapper.findAll('.point-chip')
    expect(chips).toHaveLength(2)
    await chips[0].trigger('click')
    expect(wrapper.emitted('select-task')).toEqual([['501']])
    await chips[1].trigger('keydown.enter')
    expect(wrapper.emitted('select-task')).toEqual([['501'], ['502']])
    await chips[1].trigger('keydown.space')
    expect(wrapper.emitted('select-task')).toEqual([['501'], ['502'], ['502']])

    expect(wrapper.find('.el-collapse').exists()).toBe(true)
  })

  it('本地注册的折叠组件不依赖全局 ElementPlus', async () => {
    const warnings = []
    const wrapper = mount(ScoreTrend, {
      props: {
        trend: [
          { taskNo: '501', taskName: '索引练习', score: 16, maxScore: 20, scorePct: 80, feedback: '索引不错' },
          { taskNo: '502', taskName: '切片测验', score: 8, maxScore: 20, scorePct: 40, feedback: '右边界要再看' }
        ]
      },
      global: { config: { warnHandler: msg => warnings.push(String(msg)) } }
    })
    await flushPromises()
    expect(wrapper.text()).toContain('展开成绩反馈')
    expect(warnings.some(w => w.includes('ElCollapse') || w.includes('el-collapse'))).toBe(false)
  })

  it('缺少满分不显示 0 百分比；空数据展示空态', async () => {
    const missing = mountTrend([{ taskNo: '1', taskName: '异常任务', score: 10, maxScore: null, scorePct: null }])
    await flushPromises()
    expect(missing.text()).toContain('无百分比')
    expect(missing.text()).not.toContain('0%')

    const empty = mountTrend([])
    await flushPromises()
    expect(empty.text()).toContain('暂无已发布成绩')
  })
})
