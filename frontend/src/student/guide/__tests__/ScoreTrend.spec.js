import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus from 'element-plus'

const mockChart = vi.hoisted(() => ({
  on: vi.fn(),
  setOption: vi.fn(),
  resize: vi.fn(),
  dispose: vi.fn()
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
    const option = mockChart.setOption.mock.calls[0][0]
    expect(option.series[0].data).toEqual([80, 40])
    mockChart.on.mock.calls[0][1]({componentType:'series', dataIndex:1})
    await wrapper.find('.point-name').trigger('click')
    expect(wrapper.emitted('select')).toEqual([['502'],['501']])
    wrapper.unmount()
    expect(mockChart.dispose).toHaveBeenCalled()
  })

  it('单点不画线、不初始化图表', async () => {
    const wrapper = mountTrend([{ taskNo: '501', taskName: '索引练习', score: 16, maxScore: 20 }])
    await flushPromises()
    expect(mockInit).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('再有一次成绩')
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
