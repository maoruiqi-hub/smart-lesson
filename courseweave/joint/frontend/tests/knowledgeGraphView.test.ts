import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import ElementPlus, { ElSelect } from 'element-plus'
import { nextTick } from 'vue'
import TeacherKnowledgeGraphView from '../src/views/teacher/TeacherKnowledgeGraphView.vue'
import NodeEditor from '../src/components/teacher/knowledge/NodeEditor.vue'
import { teaching } from '../src/stores/teaching'
import { clearKnowledge } from '../src/stores/knowledgeHub'
import {
  initializeKnowledge, getKnowledgeGraph, getKnowledgeAssociations, updateKnowledgeNode, deleteKnowledgeNode, type KnowledgeGraphData,
} from '../src/api/knowledge'

vi.mock('../src/api/knowledge', () => ({
  initializeKnowledge: vi.fn(), getKnowledgeGraph: vi.fn(), getKnowledgeAssociations: vi.fn(), updateKnowledgeNode: vi.fn(), deleteKnowledgeNode: vi.fn(),
}))
vi.mock('../src/utils/confirm', () => ({
  confirmPrimary: (_: string, confirm: () => Promise<void>) => confirm(),
  confirmDanger: (_: string, confirm: () => Promise<void>) => confirm(),
}))

const graph: KnowledgeGraphData = {
  nodes: [
    { id: 81, courseId: 42, catalogNodeId: 7, nodeCode: 'PY-03-08', nodeName: 'for循环', difficulty: '基础', level: 1, status: 'CONFIRMED' },
    { id: 84, courseId: 42, catalogNodeId: 8, nodeCode: 'PY-04-05', nodeName: '列表推导式', difficulty: '基础', level: 1, status: 'CONFIRMED' },
    { id: 85, courseId: 42, catalogNodeId: 7, nodeName: '待确认节点', level: 1, status: 'DRAFT' },
  ],
  edges: [{ id: 1, sourceNodeId: 81, targetNodeId: 84, relationType: 'PREREQUISITE' }],
  counts: { 81: { questions: 1, resources: 0, papers: 0, tasks: 0 } },
}
let wrapper: VueWrapper
const router = createRouter({
  history: createMemoryHistory(),
  routes: [
    { path: '/teacher/knowledge-graph', component: TeacherKnowledgeGraphView },
    { path: '/teacher/exams', name: 'teacher-exams', component: { template: '<div />' } },
  ],
})
async function render(editable = true, stubMastery = false) {
  teaching.course = {
    id: 42, courseName: 'Python 编程', courseCode: 'PY', canEdit: editable, revision: 1,
    catalogNodes: [7, 8].map((id, i) => ({
      id, courseId: 42, title: i ? '容器' : '控制结构', code: String(id), published: true, parentId: null, nodeType: '章', sortOrder: i,
    })),
  }
  await router.push('/teacher/knowledge-graph')
  wrapper = mount(TeacherKnowledgeGraphView, { global: { plugins: [router, ElementPlus], stubs: { MasteryPanel: stubMastery } }, attachTo: document.body })
  await flushPromises()
}

beforeEach(() => {
  clearKnowledge()
  vi.clearAllMocks()
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(getKnowledgeGraph).mockResolvedValue({ code: 200, data: graph })
  vi.mocked(getKnowledgeAssociations).mockResolvedValue({ code: 200, data: {
    questions: [{ id: 38, title: '遍历序列' }], resources: [], papers: [], tasks: [],
  } })
})
afterEach(() => {
  wrapper?.unmount()
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

describe('teacher graph interactions', () => {
  it('initializes only on explicit confirmation and refreshes the database graph', async () => {
    vi.mocked(initializeKnowledge).mockResolvedValue({ data: { addedNodes: 120, addedEdges: 242, version: 1 } })
    await render()
    expect(initializeKnowledge).not.toHaveBeenCalled()
    await wrapper.findAll('button').find(b => b.text() === '初始化知识体系')!.trigger('click')
    await flushPromises()
    expect(initializeKnowledge).toHaveBeenCalledTimes(1)
    expect(getKnowledgeGraph).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).not.toContain('初始化知识体系')
  })

  it('opens a foldable mind map by default and can still show all chapter relations', async () => {
    vi.mocked(getKnowledgeGraph).mockResolvedValueOnce({ code: 200, data: {
      ...graph,
      nodes: [...graph.nodes, { ...graph.nodes[0]!, id: 86, nodeName: '循环变量', parentId: 81 }],
      edges: [...graph.edges, { id: 2, sourceNodeId: 81, targetNodeId: 86, relationType: 'PREREQUISITE' }],
    } })
    await render()
    await wrapper.get('[data-graph-chapter="7"]').trigger('click')
    expect(wrapper.get('.chapter-root').text()).toBe('控制结构')
    expect(wrapper.findAll('.map-node')).toHaveLength(2)
    expect(wrapper.find('.PREREQUISITE').exists()).toBe(false)
    await wrapper.get('.fold-branch').trigger('click')
    expect(wrapper.get('.fold-branch').attributes('aria-expanded')).toBe('false')
    expect(wrapper.find('[data-node-id="86"]').exists()).toBe(false)
    expect(getKnowledgeAssociations).not.toHaveBeenCalled()
    await wrapper.get('.fold-branch').trigger('click')
    expect(wrapper.find('[data-node-id="86"]').exists()).toBe(true)
    await wrapper.get('.map-switch button:last-child').trigger('click')
    expect(wrapper.findAll('.PREREQUISITE')).toHaveLength(1)
    await wrapper.get('.map-switch button:first-child').trigger('click')
    expect(wrapper.findAll('.map-node')).toHaveLength(2)
  })

  it('drills into one chapter, follows a cross-chapter edge, and applies the relationship filter', async () => {
    await render()
    expect(getKnowledgeGraph).toHaveBeenCalledTimes(1)
    expect(getKnowledgeAssociations).not.toHaveBeenCalled()
    expect(wrapper.findAll('[data-graph-chapter]')).toHaveLength(2)
    await wrapper.get('[data-chapter-id="7"]').trigger('click')
    expect(wrapper.findAll('.graph-node')).toHaveLength(1)
    await wrapper.get('[data-node-id="81"]').trigger('click')
    await flushPromises()
    expect(getKnowledgeAssociations).toHaveBeenCalledWith(81)
    expect(wrapper.get('.node-detail').text()).toContain('列表推导式')
    expect(wrapper.findAll('.graph-node')).toHaveLength(2)
    await wrapper.get('[data-relation="PREREQUISITE"]').trigger('click')
    expect(wrapper.findAll('.graph-node')).toHaveLength(1)
    await wrapper.get('[title="恢复初始视图"]').trigger('click')
    expect(wrapper.findAll('[data-graph-chapter]')).toHaveLength(2)
    expect(wrapper.find('.node-detail').exists()).toBe(false)
  })

  it('locates a node by code and preserves its ID and filters when navigating to exam papers', async () => {
    await render(false)
    expect(wrapper.text()).not.toContain('新增知识点')
    const input = wrapper.get('input[placeholder="搜索知识点名称或编码"]')
    await input.setValue('py-04-05')
    await input.trigger('keyup.enter')
    await flushPromises()
    expect(wrapper.get('.node-detail h2').text()).toBe('列表推导式')
    expect(wrapper.find('.node-detail footer').exists()).toBe(false)
    await wrapper.get('[data-jump="papers"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query).toEqual({ knowledgeNodeId: '84', tab: 'papers' })
    router.back()
    await flushPromises()
    expect(router.currentRoute.value.query).toMatchObject({ knowledgeNodeId: '84', chapter: '8', q: 'py-04-05' })
  })

  it('zooms, pans and expands the canvas, and returns to the original view', async () => {
    await render()
    const canvas = wrapper.get('.graph-canvas')
    await canvas.trigger('wheel', { deltaY: -100 })
    expect(wrapper.get('.zoom output').text()).not.toBe('100%')
    const start = wrapper.get('.plane').attributes('style')
    const root = canvas.element as HTMLElement
    root.setPointerCapture = vi.fn()
    for (const [event, x] of [['pointerdown', 5], ['pointermove', 65], ['pointerup', 65]] as const) {
      root.dispatchEvent(new PointerEvent(event, { bubbles: true, isPrimary: true, buttons: 1, clientX: x, pointerId: 1 }))
    }
    await nextTick()
    expect(wrapper.get('.plane').attributes('style')).not.toBe(start)
    await wrapper.get('[title="扩大查看"]').trigger('click')
    expect(wrapper.classes()).toContain('expanded')
    await wrapper.get('[title="退出全屏"]').trigger('click')
    expect(wrapper.classes()).not.toContain('expanded')
  })

  it('reloads after disabling a node and never deletes if association verification fails', async () => {
    await render()
    await wrapper.get('[data-chapter-id="7"]').trigger('click')
    await wrapper.get('[data-node-id="81"]').trigger('click')
    await flushPromises()
    vi.mocked(getKnowledgeAssociations).mockRejectedValueOnce(new Error('offline'))
    function action(name: string) {
      return wrapper.findAll('.node-detail footer button').find(b => b.text() === name)!.trigger('click')
    }
    await action('删除')
    await flushPromises()
    expect(deleteKnowledgeNode).not.toHaveBeenCalled()
    vi.mocked(getKnowledgeGraph).mockResolvedValueOnce({ code: 200, data: { ...graph, nodes: [graph.nodes[1]!] } })
    await action('停用')
    await flushPromises()
    expect(updateKnowledgeNode).toHaveBeenCalledWith(81, { status: 'DISABLED' })
    expect(getKnowledgeGraph).toHaveBeenCalledTimes(2)
    expect(wrapper.find('[data-node-id="81"]').exists()).toBe(false)
    expect(wrapper.find('.node-detail').exists()).toBe(false)
  })

  it('prefills edit fields and omits unchanged relationships when only a name changes', async () => {
    await render()
    await wrapper.get('[data-chapter-id="8"]').trigger('click')
    await wrapper.get('[data-node-id="84"]').trigger('click')
    await flushPromises()
    await wrapper.findAll('.node-detail footer button').find(b => b.text() === '编辑知识点')!.trigger('click')
    await flushPromises()
    const editor = wrapper.getComponent(NodeEditor)
    const name = editor.get<HTMLInputElement>('input[placeholder="请输入知识点名称"]')
    expect(name.element.value).toBe('列表推导式')
    expect(editor.text()).toContain('PY-03-08')
    const changed = { ...graph.nodes[1]!, nodeName: '列表推导' }
    vi.mocked(updateKnowledgeNode).mockResolvedValueOnce({ code: 200, data: changed })
    vi.mocked(getKnowledgeGraph).mockResolvedValueOnce({ code: 200, data: { ...graph, nodes: [graph.nodes[0]!, changed] } })
    await name.setValue(changed.nodeName)
    await editor.findAll('button').find(b => b.text() === '保存修改')!.trigger('click')
    await flushPromises()
    expect(updateKnowledgeNode).toHaveBeenCalledWith(84, expect.objectContaining({
      catalogNodeId: 8, courseId: 42, nodeName: '列表推导', prerequisiteIds: undefined, relatedIds: undefined,
    }))
    expect(wrapper.get('.node-detail h2').text()).toBe(changed.nodeName)
    expect(wrapper.get('.node-detail').text()).toContain('for循环')
  })

  it('checks live references before confirming deletion and reloads both graph and list', async () => {
    await render()
    await wrapper.get('[data-chapter-id="8"]').trigger('click')
    await wrapper.get('[data-node-id="84"]').trigger('click')
    await flushPromises()
    vi.mocked(getKnowledgeAssociations).mockResolvedValueOnce({ code: 200, data: { questions: [], resources: [], papers: [], tasks: [] } })
    vi.mocked(getKnowledgeGraph).mockResolvedValueOnce({ code: 200, data: { ...graph, nodes: [graph.nodes[0]!], edges: [] } })
    await wrapper.findAll('.node-detail footer button').find(b => b.text() === '删除')!.trigger('click')
    await flushPromises()
    expect(getKnowledgeAssociations).toHaveBeenCalledTimes(2)
    expect(deleteKnowledgeNode).toHaveBeenCalledWith(84)
    expect(getKnowledgeGraph).toHaveBeenCalledTimes(2)
    expect(wrapper.find('.node-detail').exists()).toBe(false)
    await wrapper.get('[data-chapter-id="7"]').trigger('click')
    await wrapper.findAll('.view-switch button').find(b => b.text() === '列表')!.trigger('click')
    await flushPromises()
    expect(wrapper.get('.node-table').text()).toContain('for循环')
    expect(wrapper.get('.node-table').text()).not.toContain('列表推导式')
  })
})

it('filters report classes by semester without changing the global teaching scope', async () => {
  const saved = {classes:teaching.classes, semester:teaching.semester, classId:teaching.classId}
  const common = {teacherId:1, courseInfoJson:'{}',startDate:'', endDate:'',status:'OPEN',inviteCode:'',createdAt:''}
  try {
    teaching.classes = [
      {...common,id:10,semester:'2026-1',className:'Python 01 班'},
      {...common,id:11,semester:'2026-2',className:'Python 01 班'},
    ]
    teaching.semester='2026-1'
    teaching.classId=10
    await render(true, true)
    await wrapper.findAll('.view-switch button').find(b=>b.text()==='掌握情况')!.trigger('click')
    const [term, group] = wrapper.get('.report-scope').findAllComponents(ElSelect)
    expect(group!.props('modelValue')).toBe(10)
    expect(group!.text()).not.toContain('2026-1')
    term!.vm.$emit('update:modelValue','2026-2')
    await flushPromises()
    expect(group!.props('modelValue')).toBeUndefined()
    expect(teaching.classId).toBe(10)
    expect(teaching.semester).toBe('2026-1')
  } finally {
    Object.assign(teaching,saved)
  }
})
