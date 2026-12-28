import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import ElementPlus from 'element-plus'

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
vi.mock('../../utils/authContext', () => ({
  getCurrentUser: () => ({ role: 'student', studentNo: '7701' }),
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

const masteryRows = [
  { knowledgePointId: '101', masteryScore: 90 },
  { knowledgePointId: '102', masteryScore: 55 },
  { knowledgePointId: '103', masteryScore: 70 }
]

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

const chartNodeIds = () => {
  const last = chartMock.setOption.mock.calls[chartMock.setOption.mock.calls.length - 1][0]
  return last.series[0].data.map(n => n.id)
}

describe('KnowledgeGraph 状态筛选与选中知识点', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    initMock.mockReturnValue(chartMock)
    vi.stubGlobal('ResizeObserver', class {
      observe() {}
      disconnect() {}
    })
    getKnowledgeGraph.mockResolvedValue({ data: { code: 200, data: graph } })
    getKnowledgeMastery.mockResolvedValue({ data: { code: 200, data: masteryRows } })
  })

  it('带 status=weak 时按掌握度筛选节点与边', async () => {
    const { wrapper } = await mountGraph('/course/1/knowledge-graph?status=weak')
    expect(getKnowledgeMastery).toHaveBeenCalledWith('7701', '1')
    expect(wrapper.find('[data-testid="kg-filter-bar"]').text()).toContain('薄弱（1）')
    expect(chartNodeIds()).toEqual(['102'])
    const last = chartMock.setOption.mock.calls[0][0]
    expect(last.series[0].links).toEqual([])
    expect(wrapper.find('.kg-filter-warn').exists()).toBe(false)
  })

  it('带 kpId 时高亮选中节点；无 status 不请求掌握度', async () => {
    const { wrapper } = await mountGraph('/course/1/knowledge-graph?kpId=101')
    expect(getKnowledgeMastery).not.toHaveBeenCalled()
    expect(wrapper.find('[data-testid="kg-filter-bar"]').exists()).toBe(false)
    expect(chartNodeIds()).toEqual(['101', '102', '103', '104'])
    const last = chartMock.setOption.mock.calls[0][0]
    const selected = last.series[0].data.find(n => n.id === '101')
    expect(selected.itemStyle.borderWidth).toBe(4)
    expect(selected.symbolSize).toBeGreaterThan(30)
  })

  it('掌握度请求失败时保留全部节点并给出提示', async () => {
    getKnowledgeMastery.mockRejectedValue(new Error('down'))
    const { wrapper } = await mountGraph('/course/1/knowledge-graph?status=weak')
    expect(wrapper.find('.kg-filter-warn').text()).toContain('掌握度暂未获取')
    expect(chartNodeIds()).toEqual(['101', '102', '103', '104'])
  })

  it('同页从无筛选加上 status 会补取掌握度，切换课程重新加载图谱', async () => {
    const { wrapper, router } = await mountGraph('/course/1/knowledge-graph')
    expect(getKnowledgeMastery).not.toHaveBeenCalled()
    await router.replace('/course/1/knowledge-graph?status=weak')
    await flushPromises()
    await flushPromises()
    expect(getKnowledgeMastery).toHaveBeenCalledWith('7701', '1')
    expect(wrapper.find('[data-testid="kg-filter-bar"]').text()).toContain('薄弱（1）')
    expect(chartNodeIds()).toEqual(['102'])

    getKnowledgeGraph.mockResolvedValue({ data: { code: 200, data: { nodes: [
      { knowledgePointId: '201', name: '新课知识点', chapter: '第一章', importance: 2 }
    ], edges: [] } } })
    getKnowledgeMastery.mockResolvedValue({ data: { code: 200, data: [{ knowledgePointId: '201', masteryScore: 90 }] } })
    await router.replace('/course/2/knowledge-graph?status=mastered')
    await flushPromises()
    await flushPromises()
    expect(getKnowledgeGraph).toHaveBeenLastCalledWith('2')
    expect(getKnowledgeMastery).toHaveBeenLastCalledWith('7701', '2')
    expect(chartNodeIds()).toEqual(['201'])
  })

  it('tooltip 对节点名称与章节做 HTML 转义', async () => {
    getKnowledgeGraph.mockResolvedValue({ data: { code: 200, data: { nodes: [
      { knowledgePointId: '101', name: '<img src=x onerror=1>', chapter: '<b>章</b>', importance: 1 }
    ], edges: [] } } })
    await mountGraph('/course/1/knowledge-graph')
    const last = chartMock.setOption.mock.calls[chartMock.setOption.mock.calls.length - 1][0]
    const html = last.tooltip.formatter({ dataType: 'node', data: { name: '<img src=x onerror=1>', value: '<b>章</b>', knowledgeStatus: '' } })
    expect(html).toContain('&lt;img')
    expect(html).not.toContain('<img')
    expect(html).toContain('&lt;b&gt;')
  })
})
