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

vi.mock('../../study/api', () => ({ snapshot: vi.fn(), abilityAdvice: vi.fn() }))
import { snapshot, abilityAdvice } from '../../study/api'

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

const makeRouter = async (path = '/data-center?courseId=1') => {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/data-center', name: 'DataCenter', component: { template: '<div/>' } },
      { path: '/knowledge-point/:knowledgePointId', name: 'KnowledgePointDetail', component: { template: '<div/>' } }
    ]
  })
  await router.push(path)
  await router.isReady()
  return router
}

const mountPanel = async (props, path) => {
  const router = await makeRouter(path)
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
    snapshot.mockResolvedValue({source: 'local'})
    initMock.mockReturnValue(chartMock)
  })

  it('评估不足时按有记录的知识点加权，基础建议也能定位到最需要巩固的知识点', async () => {
    mockApis(panelData())
    abilityAdvice.mockRejectedValueOnce(new Error('offline'))
    const { wrapper, pushSpy } = await mountPanel()
    expect(wrapper.text()).toContain('72.5%')
    expect(wrapper.text()).toContain('2/3')
    expect(initMock).not.toHaveBeenCalled()
    expect(wrapper.find('.bar-list').exists()).toBe(true)
    expect(wrapper.get('.dimension-detail').text()).toContain('基础练习建议')
    await wrapper.get('.locate').trigger('click')
    expect(pushSpy).toHaveBeenCalledWith({name:'KnowledgeGraph',params:{code:'1'},
      query:{courseId:'1',from:'ability-radar',abilityId:'A1',kpId:'102',radarKpId:'102'}})
  })

  it('切换维度不串用旧建议，模型给出其他维度的知识点时回退', async () => {
    mockApis(panelData({threeDims:true}))
    let finish
    abilityAdvice.mockReturnValueOnce(new Promise(resolve => { finish = resolve }))
      .mockResolvedValueOnce({abilityId:'A1',kpId:'101',source:'ai',strategy:'先练正负索引',challenge:'怎样取倒数第二项？'})
      .mockResolvedValueOnce({abilityId:'A2',kpId:'101',source:'ai',strategy:'错误建议'})
    const {wrapper} = await mountPanel()
    await wrapper.get('select').setValue('A1')
    finish({abilityId:'A3',kpId:'103',source:'ai',strategy:'旧建议'})
    await flushPromises()
    expect(wrapper.text()).toContain('先练正负索引')
    expect(wrapper.get('.challenge').text()).toContain('怎样取倒数第二项？')
    expect(wrapper.text()).not.toContain('旧建议')
    await wrapper.get('select').setValue('A2')
    await flushPromises()
    expect(wrapper.text()).not.toContain('错误建议')
    expect(wrapper.find('.challenge').exists()).toBe(false)
    expect(wrapper.get('.locate').text()).toContain('列表切片')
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
  it('回访保留所选维度，失效维度回到有记录的最低一项', async () => {
    mockApis(panelData({threeDims:true}))
    const kept = await mountPanel({}, '/data-center?courseId=1&tab=ability&abilityId=A1')
    expect(kept.wrapper.find('.dimension-detail').text()).toContain('序列操作')
    const unknown = await mountPanel({}, '/data-center?courseId=1&tab=ability&abilityId=bad')
    expect(unknown.wrapper.find('.dimension-detail').text()).toContain('函数封装')
  })

  it('外部能力和图谱使用同一批知识点并排除无效与重复关联', async () => {
    snapshot.mockResolvedValue({source:'curriculum-api', nodes:[
      {kpId:'A', name:'有记录', mastery:70, importance:3}, {kpId:'B', name:'还没练', mastery:null}
    ], abilities:[{abilityId:'9', name:'按位操作', kpIds:['A','B','A','C']}]})
    const {wrapper} = await mountPanel()
    expect(wrapper.text()).toContain('按位操作')
    expect(wrapper.find('.dimension-detail').text()).toContain('70%')
    expect(wrapper.find('.dimension-detail').text()).toContain('1/2')
    expect(wrapper.get('.locate').text()).toContain('有记录')
    expect(getAbilityRadar).not.toHaveBeenCalled()
    expect(getKnowledgeGraph).not.toHaveBeenCalled()
  })

  it('映射异常时可重试，不展示另一门课的记录', async () => {
    snapshot.mockResolvedValue({source:'curriculum-api', unavailable:['abilities']})
    const {wrapper} = await mountPanel()
    expect(wrapper.text()).toContain('重新读取')
    expect(getAbilityRadar).not.toHaveBeenCalled()
    expect(wrapper.find('.radar-chart').exists()).toBe(false)
  })
})
