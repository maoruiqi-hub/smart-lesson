import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises, enableAutoUnmount } from '@vue/test-utils'
import { nextTick } from 'vue'
import ElementPlus, { ElSelect, ElOption, ElButton, ElInput } from 'element-plus'
import KnowledgeTagInput from '../src/components/teacher/KnowledgeTagInput.vue'
import PaperKnowledgeCoverage from '../src/components/teacher/PaperKnowledgeCoverage.vue'
import { getKnowledgeNodes, getKnowledgeNode, getKnowledgeAssociations, type KnowledgeNodeRecord } from '../src/api/knowledge'
import { appendQuestionKnowledge, getQuestionBank } from '../src/api/questions'
import { getTasks } from '../src/api/tasks'
import { getResources } from '../src/api/resources'
import { getPapers } from '../src/api/papers'
import { teaching } from '../src/stores/teaching'
import { authState, clearAuth } from '../src/stores/authStorage'
import {
  changedKnowledgeIds, clearKnowledge, matchesKnowledge, parseKnowledgeIds, queryKnowledgeIds, useCourseKnowledge,
} from '../src/stores/knowledgeHub'

const request = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn() }))
vi.mock('../src/api/request', () => ({ default: request }))
enableAutoUnmount(afterEach)
const hub = useCourseKnowledge()
const global = { plugins: [ElementPlus] }
const graphNode = (id: number, catalogNodeId: number, nodeName: string, status: KnowledgeNodeRecord['status'] = 'CONFIRMED') =>
  ({ id, catalogNodeId, nodeName, nodeCode: 'PY-' + id, courseId: 91, level: 1, status })
const nodes = [graphNode(13, 110, '循环'), graphNode(29, 210, '循环'), graphNode(47, 110, '函数'),
  graphNode(51, 110, '旧知识', 'DISABLED'), graphNode(71, 110, '备选', 'DRAFT')]
const graph = (records = nodes) => ({ data: { nodes: records, edges: [], counts: {} } })
beforeEach(() => {
  vi.resetAllMocks()
  clearKnowledge()
  teaching.course = {
    id: 91, courseName: 'Python', courseCode: 'P', revision: 2, canEdit: true,
    catalogNodes: [110, 210].map(id => ({
      id, courseId: 91, title: '章节' + id, nodeType: '章', parentId: null, code: 'C' + id, published: true, sortOrder: id,
    })),
  }
  request.get.mockResolvedValue(graph())
})
describe('database knowledge state', () => {
  it('shares simultaneous reads and discards late responses after logout', async () => {
    authState.token = 'test-ticket'
    let complete!: (value: ReturnType<typeof graph>) => void
    request.get.mockReturnValueOnce(new Promise(resolve => { complete = resolve }))
    const first = hub.loadKnowledge()
    const second = useCourseKnowledge().loadKnowledge()
    expect(hub.loading.value).toBe(true)
    expect(request.get).toHaveBeenCalledTimes(1)
    clearAuth()
    complete(graph())
    await Promise.all([first, second])
    expect(hub.nodes.value).toEqual([])
    expect(hub.loading.value).toBe(false)
  })

  it('recognizes disabled, renamed and deleted IDs after refresh', async () => {
    await hub.loadKnowledge()
    expect(hub.validKnowledge([13, 13, 29, 47, 51, 71])).toEqual([13, 29, 47])
    request.get.mockResolvedValueOnce(graph([graphNode(13, 110, '改名'), graphNode(29, 210, '循环', 'DISABLED')]))
    await hub.loadKnowledge()
    expect(hub.validKnowledge([13, 29, 47])).toEqual([13])
    expect(hub.knowledgeNames([13, 29, 47])).toEqual(['改名', '循环（停用）', '待核对知识点 #47'])
    authState.token = 'other-account'
    expect(hub.nodes.value).toEqual([])
  })

  it('keeps missing fields distinct from explicit empty or changed sets', () => {
    expect(changedKnowledgeIds([2, 7], [7, 2])).toBeUndefined()
    expect(changedKnowledgeIds([2, 7], [])).toEqual([])
    expect(changedKnowledgeIds([2, 7], [2, 2, 4])).toEqual([2, 4])
    expect(parseKnowledgeIds('[7, 7, 2]')).toEqual([7, 2])
    expect(parseKnowledgeIds(JSON.stringify('[7, 2]'))).toEqual([7, 2])
    for (const invalid of ['not json', '[7, "2"]', '[1, -2]', '{}']) expect(parseKnowledgeIds(invalid)).toEqual([])
    expect(queryKnowledgeIds('27')).toEqual([27])
    expect(queryKnowledgeIds('-27')).toEqual([])
    expect(matchesKnowledge([2, 3], [3, 7])).toBe(true)
    expect(matchesKnowledge([2, 3], [3, 7], 'all')).toBe(false)
    expect(matchesKnowledge([2, 3], [2, 3], 'all')).toBe(true)
  })
})

describe('knowledge selector', () => {
  it('retains cross-chapter and disabled values, filters by code and emits unique database IDs', async () => {
    await hub.loadKnowledge()
    const wrapper = mount(KnowledgeTagInput, { global, props: { chapterId: 110, modelValue: [29, 51] } })
    await flushPromises()
    const selects = wrapper.findAllComponents(ElSelect)
    const picker = selects[1]
    const options = () => picker.findAllComponents(ElOption).map(item => item.props('value'))
    expect(picker.props('modelValue')).toEqual([29, 51])
    expect(options()).toEqual(expect.arrayContaining([29, 51, 13, 47]))
    expect(options()).not.toContain(71)
    picker.props('filterMethod')!('py-47')
    await nextTick()
    expect(options()).not.toContain(13)
    expect(options()).toContain(47)
    picker.vm.$emit('update:modelValue', [29, 47, 47, 71, 999])
    expect(wrapper.emitted('update:modelValue')).toEqual([[[29, 47]]])
    await wrapper.setProps({ modelValue: [29, 47], chapterId: 210 })
    picker.props('filterMethod')!('')
    await nextTick()
    expect(options()).not.toContain(51)
    expect(options()).not.toContain(13)
    expect(options()).toContain(29)
  })

  it('disables creation for non-editors and retries an unavailable graph without fallback', async () => {
    teaching.course!.canEdit = false
    request.get.mockRejectedValueOnce(new Error('offline'))
    await hub.refreshKnowledge()
    const wrapper = mount(KnowledgeTagInput, { global, props: { modelValue: [] } })
    expect(wrapper.text()).toContain('加载失败')
    expect(hub.nodes.value).toEqual([])
    await wrapper.getComponent(ElButton).trigger('click')
    await flushPromises()
    expect(hub.nodes.value).toHaveLength(nodes.length)
    expect(wrapper.text()).not.toContain('新增知识点')
    expect(wrapper.text()).not.toContain('加载失败')
  })

  it('quick creation waits for a persisted identity and updates the graph', async () => {
    await hub.loadKnowledge()
    const added = graphNode(854, 110, '新知识')
    const wrapper = mount(KnowledgeTagInput, { global, props: { chapterId: 110, modelValue: [13] } })
    await wrapper.getComponent(ElButton).trigger('click')
    await flushPromises()
    wrapper.findAllComponents(ElInput).find(input => input.props('maxlength') === '100')!.vm.$emit('update:modelValue', '新知识')
    const submit = wrapper.findAllComponents(ElButton).find(button => button.text().includes('新增并选中'))!
    request.post.mockRejectedValueOnce(new Error('conflict'))
    await submit.trigger('click')
    await flushPromises()
    expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    request.post.mockResolvedValueOnce({ data: added })
    request.get.mockResolvedValueOnce(graph([...nodes, added]))
    await submit.trigger('click')
    await flushPromises()
    expect(request.post).toHaveBeenLastCalledWith('/api/knowledge/nodes',
      expect.objectContaining({ courseId: 91, nodeName: '新知识', catalogNodeId: 110, status: 'CONFIRMED' }))
    expect(request.post.mock.calls[1][1]).not.toHaveProperty('id')
    expect(wrapper.emitted('update:modelValue')).toEqual([[[13, 854]]])
    expect(hub.knowledgeNames([854])).toEqual(['新知识'])
  })
})

describe('knowledge HTTP contract', () => {
  it('uses official IDs and supports filtered, paginated reads and bulk additions', async () => {
    const params = { catalogNodeId: 110, keyword: '循环' }
    getKnowledgeNodes(params)
    expect(request.get).toHaveBeenLastCalledWith('/api/knowledge/nodes', { params })
    getKnowledgeNode(13)
    expect(request.get).toHaveBeenLastCalledWith('/api/knowledge/nodes/13')
    getKnowledgeAssociations(13)
    expect(request.get).toHaveBeenLastCalledWith('/api/knowledge/nodes/13/associations')
    appendQuestionKnowledge([12, 34], [13, 47])
    expect(request.put).toHaveBeenCalledWith('/api/questions/knowledge/batch', { questionIds: [12, 34], knowledgeNodeIds: [13, 47] })
    const filter = { knowledgeNodeIds: '13,47' }
    getResources(filter)
    expect(request.get).toHaveBeenLastCalledWith('/api/resources', { params: filter })
    getTasks(filter)
    expect(request.get).toHaveBeenLastCalledWith('/api/tasks', { params: filter })
    getPapers(filter)
    expect(request.get).toHaveBeenLastCalledWith('/api/papers', { params: filter })
    for (const id of [1, 2]) request.get.mockResolvedValueOnce({ data: { records: [{ id }], total: 2 } })
    expect(await getQuestionBank()).toEqual([{ id: 1 }, { id: 2 }])
  })

  it('groups coverage by chapter, filters knowledge and keeps old-paper warnings visible', async () => {
    request.get.mockResolvedValueOnce({ data: {
      hasSnapshot: false, knowledgeCount: 2, chapterIds: [110], unlinkedQuestionCount: 1,
      nodes: [{ ...nodes[0], questionCount: 3 }, { ...nodes[2], questionCount: 1 }],
    } })
    const view = mount(PaperKnowledgeCoverage, { global, props: { paperId: 21 } })
    await flushPromises()
    expect(request.get).toHaveBeenLastCalledWith('/api/papers/21/coverage')
    for (const label of ['2 个知识点', '未关联有效知识点 1 题', '另存新卷']) {
      expect(view.text()).toContain(label)
    }
    await view.get('.knowledge-link button').trigger('click')
    await flushPromises()
    expect(document.querySelector('.chapters h3')?.textContent).toContain('章节110')
    expect(Array.from(document.querySelectorAll('.chapters li'), li => li.textContent)).toEqual(['循环3 题', '函数1 题'])
    const search = view.findAllComponents(ElInput).find(input => input.props('placeholder') === '搜索章节或知识点')!
    await search.setValue('函数')
    expect(Array.from(document.querySelectorAll('.chapters li'), li => li.textContent)).toEqual(['函数1 题'])
    await search.setValue('不存在')
    expect(document.querySelector('.chapters')?.textContent).toContain('没有匹配')
  })
})
