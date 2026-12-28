import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import ElementPlus from 'element-plus'

const chartMock = vi.hoisted(() => ({
  setOption: vi.fn(),
  resize: vi.fn(),
  dispose: vi.fn()
}))
const initMock = vi.hoisted(() => vi.fn(() => chartMock))

vi.mock('../../../utils/echarts', () => ({
  echarts: { init: initMock }
}))

vi.mock('../../../api', () => ({
  getTrueCompetency: vi.fn(),
  getAbilityMap: vi.fn(),
  getAbilityRadar: vi.fn(),
  getKnowledgeGraph: vi.fn(),
  getKnowledgeMastery: vi.fn()
}))

import {
  getTrueCompetency,
  getAbilityMap,
  getAbilityRadar,
  getKnowledgeGraph,
  getKnowledgeMastery
} from '../../../api'
import StudentAbilityMapPanel from '../../../components/StudentAbilityMapPanel.vue'

const panelData = ({ threeDims = false } = {}) => {
  const abilityPoints = threeDims
    ? [
        { abilityPointId: 'A1', name: '序列操作', description: '索引与切片' },
        { abilityPointId: 'A2', name: '流程控制', description: '循环与分支' },
        { abilityPointId: 'A3', name: '函数封装', description: '函数与参数' }
      ]
    : [{ abilityPointId: 'A1', name: '序列操作', description: '索引与切片' }]
  const mappings = threeDims
    ? [
        { abilityPointId: 'A1', knowledgePointId: '101' },
        { abilityPointId: 'A2', knowledgePointId: '102' },
        { abilityPointId: 'A3', knowledgePointId: '103' }
      ]
    : [
        { abilityPointId: 'A1', knowledgePointId: '101' },
        { abilityPointId: 'A1', knowledgePointId: '102' },
        { abilityPointId: 'A1', knowledgePointId: '103' }
      ]
  const masteryRows = threeDims
    ? [
        { knowledgePointId: '101', masteryScore: 90, sourceType: 'quiz' },
        { knowledgePointId: '102', masteryScore: 55, sourceType: 'quiz' },
        { knowledgePointId: '103', masteryScore: 40, sourceType: 'quiz' }
      ]
    : [
        { knowledgePointId: '101', masteryScore: 90, sourceType: 'quiz', updatedAt: '2026-12-17T10:00:00' },
        { knowledgePointId: '102', masteryScore: 55, sourceType: 'quiz' }
      ]
  return {
    abilityPoints,
    mappings,
    masteryRows,
    nodes: [
      { knowledgePointId: '101', name: '索引', importance: 3 },
      { knowledgePointId: '102', name: '列表切片', importance: 3 },
      { knowledgePointId: '103', name: '列表推导式', importance: 2 }
    ]
  }
}

const mockApis = (data, radar = null, trueComp = []) => {
  getAbilityMap.mockResolvedValue({ data: { code: 200, data: { abilityPoints: data.abilityPoints, mappings: data.mappings } } })
  getKnowledgeGraph.mockResolvedValue({ data: { code: 200, data: { nodes: data.nodes } } })
  getKnowledgeMastery.mockResolvedValue({ data: { code: 200, data: data.masteryRows } })
  getTrueCompetency.mockResolvedValue({ data: { code: 200, data: trueComp } })
  getAbilityRadar.mockResolvedValue({ data: { code: 200, data: radar } })
}

const makeRouter = async () => {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/data-center', name: 'DataCenter', component: { template: '<div/>' } },
      { path: '/knowledge-point/:knowledgePointId', name: 'KnowledgePointDetail', component: { template: '<div/>' } }
    ]
  })
  await router.push('/data-center?courseId=1')
  await router.isReady()
  return router
}

const mountPanel = async props => {
  const router = await makeRouter()
  const pushSpy = vi.spyOn(router, 'push').mockImplementation(() => Promise.resolve())
  const wrapper = mount(StudentAbilityMapPanel, {
    props: { studentNo: '7701', courseCode: '1', ...props },
    global: { plugins: [ElementPlus, router] }
  })
  await flushPromises()
  return { wrapper, router, pushSpy }
}

describe('StudentAbilityMapPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    initMock.mockReturnValue(chartMock)
  })

  it('回退加权平均 72.5、覆盖 2/3、无证据显示未评估，维度可点击并跳转去练', async () => {
    mockApis(panelData())
    const { wrapper, pushSpy } = await mountPanel()
    expect(wrapper.text()).toContain('72.5%')
    expect(wrapper.text()).toContain('2/3')
    expect(wrapper.text()).not.toMatch(/(?:^|[^\d.])0%/)
    expect(initMock).not.toHaveBeenCalled() // 有效维度 1 个 < 3，改横条列表
    expect(wrapper.find('.bar-list').exists()).toBe(true)

    await wrapper.find('.dimension-button').trigger('click')
    const detail = wrapper.find('.dimension-detail')
    expect(detail.exists()).toBe(true)
    expect(detail.text()).toContain('索引')
    expect(detail.text()).toContain('90%')
    expect(detail.text()).toContain('列表切片')
    expect(detail.text()).toContain('55%')
    expect(detail.text()).toContain('列表推导式')
    expect(detail.text()).toContain('未评估')
    expect(detail.text()).toContain('最近证据')

    const practice = wrapper.findAll('button').filter(b => b.text() === '去练')
    expect(practice.length).toBe(3)
    await practice[0].trigger('click')
    expect(pushSpy).toHaveBeenCalledWith({
      name: 'KnowledgePointDetail',
      params: { knowledgePointId: '101' },
      query: { courseId: '1', mode: 'drill', from: 'home' }
    })
  })

  it('3 个有效维度使用雷达图，卸载时销毁 ECharts 与 ResizeObserver', async () => {
    const disconnect = vi.fn()
    const observe = vi.fn()
    vi.stubGlobal('ResizeObserver', class { constructor() { this.disconnect = disconnect; this.observe = observe } })
    mockApis(panelData({ threeDims: true }))
    const { wrapper } = await mountPanel()
    expect(initMock).toHaveBeenCalledTimes(1)
    expect(chartMock.setOption).toHaveBeenCalled()
    expect(wrapper.find('.radar-chart').exists()).toBe(true)
    wrapper.unmount()
    expect(chartMock.dispose).toHaveBeenCalled()
    expect(disconnect).toHaveBeenCalled()
    vi.unstubAllGlobals()
  })

  it('theme=game 时附加 theme-game 类并切换雷达图配色', async () => {
    vi.stubGlobal('ResizeObserver', class { constructor() { this.disconnect = vi.fn(); this.observe = vi.fn() } })
    mockApis(panelData({ threeDims: true }))
    const { wrapper } = await mountPanel({ theme: 'game' })
    expect(wrapper.find('.student-ability-map').classes()).toContain('theme-game')
    expect(chartMock.setOption).toHaveBeenCalled()
    const option = chartMock.setOption.mock.calls[chartMock.setOption.mock.calls.length - 1][0]
    expect(option.color).toEqual(['#e8b85b'])
    expect(option.radar.axisName.color).toBe('#cdb58e')
    expect(option.radar.splitArea.areaStyle.color).toEqual(['rgba(232, 184, 91, .06)', 'rgba(0, 0, 0, 0)'])
    wrapper.unmount()
    vi.unstubAllGlobals()
  })

  it('默认主题不附加 theme-game 类', async () => {
    mockApis(panelData())
    const { wrapper } = await mountPanel()
    expect(wrapper.find('.student-ability-map').classes()).not.toContain('theme-game')
  })

  it('节点模式只展示后端评价前后快照，不拿当前累计分冒充', async () => {
    mockApis(panelData(), {
      mode: 'node',
      dimensions: [{ abilityPointId: 'A1', name: '序列操作', beforeScore: 80, afterScore: 88.8, delta: 8.8 }]
    })
    const { wrapper } = await mountPanel({ runId: 'R7', nodeId: 'N4' })
    expect(getAbilityRadar).toHaveBeenCalledWith('7701', '1', 'R7', 'N4')
    expect(wrapper.text()).toContain('88.8%')
    expect(wrapper.text()).toContain('80%')
    expect(wrapper.text()).toContain('评价前')
    expect(wrapper.text()).toContain('评价后')
  })

  it('节点模式没有后端快照时全部未评估', async () => {
    mockApis(panelData(), { mode: 'current', dimensions: [{ abilityPointId: 'A1', afterScore: 72.5 }] })
    const { wrapper } = await mountPanel({ runId: 'R7', nodeId: 'N4' })
    expect(wrapper.text()).toContain('未评估')
    expect(wrapper.text()).not.toContain('72.5%')
  })

  it('compact 和 FloorView 既有 props 保持可用', async () => {
    mockApis(panelData(), { mode: 'node', dimensions: [{ abilityPointId: 'A1', beforeScore: 50, afterScore: 60 }] })
    const { wrapper } = await mountPanel({ compact: true, runId: 'R7', nodeId: 'N4' })
    expect(wrapper.find('.summary-row').exists()).toBe(false)
    expect(wrapper.text()).toContain('课程能力')
  })
})
