import { beforeEach, describe, expect, it, vi } from 'vitest'
import { chapterTitle, useCourseKnowledge } from '../src/stores/knowledgeHub'
import { teaching } from '../src/stores/teaching'
import { getKnowledgeGraph } from '../src/api/knowledge'

const nodeStorageKey = 'smart-course-knowledge-nodes-v1'
const associationStorageKey = 'smart-course-knowledge-associations-v1'

vi.mock('../src/api/knowledge', () => ({ getKnowledgeGraph: vi.fn() }))
vi.mock('../src/stores/teaching', () => ({
  teaching: {
    course: {
      id: 181,
      catalogNodes: [{ id: 11, title: '序列' }, { id: 27, title: '序列' }],
    },
  },
}))

describe('knowledgeHub store helpers', () => {
  beforeEach(() => {
    localStorage.clear()
    vi.resetAllMocks()
  })

  // TASK-01 将节点和关联统一到正式课程号和章节号，旧种子和关联缓存不能覆盖服务端图谱。
  it('ignores legacy fallback data and filters knowledge nodes by chapter ID', async () => {
    localStorage.setItem(nodeStorageKey, '{bad-json')
    vi.mocked(getKnowledgeGraph).mockResolvedValue({
      code: 200, data: { nodes: [
        { id: 201, nodeName: '列表', catalogNodeId: 11 },
        { id: 202, nodeName: '元组', catalogNodeId: 27 },
      ], edges: [] },
    } as Awaited<ReturnType<typeof getKnowledgeGraph>>)
    const hub = useCourseKnowledge()
    expect(hub.knowledgeOptions.value).toEqual([])
    await hub.loadKnowledge()
    expect(getKnowledgeGraph).toHaveBeenCalledWith(teaching.course!.id)
    expect(chapterTitle(11)).toEqual(chapterTitle(27))
    expect(hub.knowledgeOptions.value.filter(n => n.catalogNodeId === 11)).toEqual([
      { id: 201, catalogNodeId: 11, chapter: '序列', label: '列表' },
    ])
    expect(hub.knowledgeNames([202, 201])).toEqual(['元组', '列表'])
    expect(hub.knowledgeNames([-1])).toEqual(['待核对知识点 #-1'])
  })

  it('deduplicates refreshed nodes and keeps authoritative associations across reloads', async () => {
    localStorage.setItem(associationStorageKey, JSON.stringify([{ nodeIds: [404] }]))
    const graph = (catalogNodeId: number) => ({
      code: 200, data: { nodes: [{ id: 313, nodeName: '字典', catalogNodeId }], edges: [] },
    } as Awaited<ReturnType<typeof getKnowledgeGraph>>)
    vi.mocked(getKnowledgeGraph).mockResolvedValueOnce(graph(11)).mockResolvedValue(graph(27))
    const hub = useCourseKnowledge()
    await hub.loadKnowledge()
    expect(hub.knowledgeOptions.value[0]?.catalogNodeId).toBe(11)
    await hub.loadKnowledge()
    await hub.loadKnowledge()
    expect(hub.knowledgeOptions.value).toHaveLength(1)
    expect(hub.knowledgeOptions.value[0]).toMatchObject({ id: 313, catalogNodeId: 27 })
    const refreshed = useCourseKnowledge()
    await refreshed.loadKnowledge()
    expect(refreshed.knowledgeOptions.value).toEqual(hub.knowledgeOptions.value)
    expect(localStorage.getItem(nodeStorageKey)).toBeNull()
    expect(localStorage.getItem(associationStorageKey)).toEqual(JSON.stringify([{ nodeIds: [404] }]))
  })

  it('reports an unavailable API without substituting artificial nodes', async () => {
    vi.mocked(getKnowledgeGraph).mockRejectedValue(new Error('offline'))
    const hub = useCourseKnowledge()
    await expect(hub.loadKnowledge()).rejects.toThrow('offline')
    expect(hub.knowledgeOptions.value).toEqual([])
  })
})
