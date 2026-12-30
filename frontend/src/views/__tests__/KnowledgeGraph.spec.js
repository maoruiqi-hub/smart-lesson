import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import ElementPlus from 'element-plus'

const auth = vi.hoisted(() => ({ role: 'teacher' }))
const chartMock = vi.hoisted(() => ({
  setOption: vi.fn(),
  on: vi.fn(),
  resize: vi.fn(),
  dispose: vi.fn()
}))
const initMock = vi.hoisted(() => vi.fn(() => chartMock))

vi.mock('../../utils/echarts', () => ({ echarts: { init: initMock } }))
vi.mock('../../api', () => ({
  getKnowledgeGraph: vi.fn(),
  getKnowledgeMastery: vi.fn()
}))
vi.mock('../../student/study/StudyMap.vue', () => ({
  default: { name: 'StudyMap', template: '<div data-testid="study-map" />' }
}))
vi.mock('../../utils/authContext', () => ({
  getCurrentUser: () => ({ role: auth.role, studentNo: '7701', teacherNo: '1', id: '7701' }),
  getStudentId: () => '7701'
}))

import { getKnowledgeGraph, getKnowledgeMastery } from '../../api'
import KnowledgeGraph from '../KnowledgeGraph.vue'

const graph = {
  nodes: [
    { knowledgePointId: '101', name: '索引', chapter: '第一章', importance: 3 },
    { knowledgePointId: '102', name: '列表切片', chapter: '第一章', importance: 3 },
    { knowledgePointId: '103', name: '列表推导式', chapter: '第二章', importance: 2 },
    { knowledgePointId: '104', name: '条件分支', chapter: '第二章', importance: 2 }
  ],
  edges: [
    { fromKnowledgePointId: '101', toKnowledgePointId: '102', relationType: 'prerequisite' },
    { fromKnowledgePointId: '102', toKnowledgePointId: '103', relationType: 'related' },
    { fromKnowledgePointId: '103', toKnowledgePointId: '104', relationType: 'hierarchy' }
  ]
}

const mountGraph = async path => {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/course/:code/knowledge-graph', name: 'KnowledgeGraph', component: { template: '<div/>' } },
      { path: '/knowledge-point/:knowledgePointId', name: 'KnowledgePointDetail', component: { template: '<div/>' } }
    ]
  })
  await router.push(path)
  await router.isReady()
  const wrapper = mount(KnowledgeGraph, { global: { plugins: [ElementPlus, router] } })
  await flushPromises()
  return { wrapper, router }
}

const lastChartOption = () => chartMock.setOption.mock.calls[chartMock.setOption.mock.calls.length - 1][0]

describe('KnowledgeGraph 旧教师图谱与最新学生地图入口', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    auth.role = 'teacher'
    initMock.mockReturnValue(chartMock)
    vi.stubGlobal('ResizeObserver', class {
      observe() {}
      disconnect() {}
    })
    getKnowledgeGraph.mockResolvedValue({ data: { code: 200, data: graph } })
    getKnowledgeMastery.mockResolvedValue({ data: { code: 200, data: [{ knowledgePointId: '102', masteryScore: 55 }] } })
  })

  it('教师旧图谱加载节点、高亮 kpId 并转义 tooltip HTML', async () => {
    getKnowledgeGraph.mockResolvedValue({ data: { code: 200, data: {
      nodes: [
        { knowledgePointId: '101', name: '<img src=x onerror=1>', chapter: '<b>章</b>', importance: 1, masteryStatus: 'weak' },
        { knowledgePointId: '102', name: '切片', chapter: '第一章', importance: 2 }
      ],
      edges: [{ fromKnowledgePointId: '101', toKnowledgePointId: '102', relationType: 'prerequisite' }]
    } } })
    const { wrapper } = await mountGraph('/course/1/knowledge-graph?kpId=101')
    expect(getKnowledgeGraph).toHaveBeenCalledWith('1')
    expect(getKnowledgeMastery).not.toHaveBeenCalled()
    expect(wrapper.find('[data-testid="study-map"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="kg-filter-bar"]').exists()).toBe(false)
    const option = lastChartOption()
    expect(option.series[0].data.map(n => n.id)).toEqual(['101', '102'])
    const selected = option.series[0].data.find(n => n.id === '101')
    expect(selected.itemStyle.borderWidth).toBe(4)
    expect(selected.symbolSize).toBeGreaterThan(30)
    const html = option.tooltip.formatter({
      dataType: 'node',
      data: { name: '<img src=x onerror=1>', value: '<b>章</b>', knowledgeStatus: 'weak' }
    })
    expect(html).toContain('&lt;img')
    expect(html).not.toContain('<img')
    expect(html).toContain('&lt;b&gt;')
    expect(html).toContain('薄弱')
    expect(option.tooltip.formatter({ dataType: 'edge', data: { relationType: 'prerequisite' } })).toBe('前置')
  })

  it('非学生旧图谱带 status 时不请求学生掌握度，保留全部节点并提示未应用筛选', async () => {
    const { wrapper } = await mountGraph('/course/1/knowledge-graph?status=weak')
    expect(getKnowledgeMastery).not.toHaveBeenCalled()
    expect(wrapper.find('[data-testid="kg-filter-bar"]').text()).toContain('薄弱（4）')
    expect(wrapper.find('.kg-filter-warn').text()).toContain('掌握度暂未获取')
    expect(lastChartOption().series[0].data.map(n => n.id)).toEqual(['101', '102', '103', '104'])
  })

  it('无节点时不初始化图表并展示空态', async () => {
    getKnowledgeGraph.mockResolvedValue({ data: { code: 200, data: { nodes: [], edges: [] } } })
    const { wrapper } = await mountGraph('/course/1/knowledge-graph')
    expect(initMock).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('暂无知识点')
  })

  it('同组件切换课程时重新加载对应图谱', async () => {
    const { router } = await mountGraph('/course/1/knowledge-graph')
    expect(getKnowledgeGraph).toHaveBeenLastCalledWith('1')
    getKnowledgeGraph.mockResolvedValue({ data: { code: 200, data: { nodes: [
      { knowledgePointId: '201', name: '新课知识点', chapter: '第一章', importance: 2 }
    ], edges: [] } } })
    await router.replace('/course/2/knowledge-graph')
    await flushPromises()
    await flushPromises()
    expect(getKnowledgeGraph).toHaveBeenLastCalledWith('2')
    expect(lastChartOption().series[0].data.map(n => n.id)).toEqual(['201'])
  })

  it('学生入口保持最新 StudyMap，不调用旧图谱接口', async () => {
    auth.role = 'student'
    const { wrapper } = await mountGraph('/course/1/knowledge-graph?status=weak')
    expect(wrapper.find('[data-testid="study-map"]').exists()).toBe(true)
    expect(getKnowledgeGraph).not.toHaveBeenCalled()
    expect(getKnowledgeMastery).not.toHaveBeenCalled()
  })
})
