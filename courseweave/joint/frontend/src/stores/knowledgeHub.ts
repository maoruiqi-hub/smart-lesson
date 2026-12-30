import { computed, ref, watch } from 'vue'
import {
  createKnowledgeNode, getKnowledgeGraph, type KnowledgeCounts, type KnowledgeEdgeRecord,
  type KnowledgeInput, type KnowledgeNodeRecord,
} from '../api/knowledge'
import { authState } from './authStorage'
import { teaching } from './teaching'

export function chapterTitle(id?: number | null) {
  return teaching.course?.catalogNodes.find(node => node.id === id)?.title ?? '整门课程'
}

export function parseKnowledgeIds(json?: string | null): number[] {
  try {
    let value: unknown = JSON.parse(json || '[]')
    if (typeof value === 'string') value = JSON.parse(value)
    if (Array.isArray(value) && value.every(id => Number.isSafeInteger(id) && id > 0)) {
      return [...new Set<number>(value)]
    }
  } catch { /* Keep malformed history unchanged unless explicitly edited. */ }
  return []
}

export function queryKnowledgeIds(value: unknown): number[] {
  const id = Number(value)
  return Number.isSafeInteger(id) && id > 0 ? [id] : []
}

export function matchesKnowledge(ids: number[], selected: number[], match: 'any' | 'all' = 'any') {
  if (!selected.length) return true
  return match === 'all' ? selected.every(id => ids.includes(id)) : selected.some(id => ids.includes(id))
}

export function changedKnowledgeIds(original: number[] | undefined, selected: number[]) {
  const unique = [...new Set(selected)]
  return original && unique.length === original.length && unique.every(id => original.includes(id)) ? undefined : unique
}

const nodes = ref<KnowledgeNodeRecord[]>([])
const edges = ref<KnowledgeEdgeRecord[]>([])
const counts = ref<Record<number, KnowledgeCounts>>({})
const loading = ref(false)
const error = ref('')
const byId = computed(() => new Map(nodes.value.map(node => [node.id, node])))
const confirmed = computed(() => nodes.value.filter(node =>
  node.status === 'CONFIRMED' && node.courseId === teaching.course?.id && node.catalogNodeId != null))
const validIds = computed(() => new Set(confirmed.value.map(node => node.id)))
const validKnowledge = (ids: number[]) => [...new Set(ids)].filter(id => validIds.value.has(id))
const knowledgeOptions = computed(() => nodes.value.map(node => ({
  id: node.id, label: node.nodeName, chapter: chapterTitle(node.catalogNodeId), catalogNodeId: node.catalogNodeId,
})))
const knowledgeNames = (ids: number[]) => ids.map(id => {
  const node = byId.value.get(id)
  if (!node) return '待核对知识点 #' + id
  return node.nodeName + (node.status === 'DISABLED' ? '（停用）' : node.status === 'DRAFT' ? '（待确认）' : '')
})

let epoch = 0
let pending: Promise<void> | undefined

function emptyGraph() {
  nodes.value = []
  edges.value = []
  counts.value = {}
}

export function clearKnowledge() {
  epoch++
  pending = undefined
  loading.value = false
  error.value = ''
  emptyGraph()
}

// Discard in-flight reads as well as visible data on logout, account or course switch.
watch([() => authState.token, () => authState.user?.id, () => teaching.course?.id], clearKnowledge, { flush: 'sync' })

function loadKnowledge() {
  if (pending) return pending
  const courseId = teaching.course?.id
  if (!courseId) {
    clearKnowledge()
    error.value = '课程尚未加载'
    return Promise.resolve()
  }
  const ticket = ++epoch
  loading.value = true
  error.value = ''
  pending = getKnowledgeGraph(courseId).then(({ data }) => {
    if (ticket !== epoch) return
    nodes.value = data.nodes
    edges.value = data.edges
    counts.value = data.counts ?? {}
  }).catch(reason => {
    if (ticket !== epoch) return
    emptyGraph()
    error.value = '知识点加载失败'
    throw reason
  }).finally(() => {
    if (ticket === epoch) {
      loading.value = false
      pending = undefined
    }
  })
  return pending
}

function refreshKnowledge() {
  return loadKnowledge().catch(() => undefined)
}

async function addKnowledge(input: KnowledgeInput) {
  const token = authState.token
  const { data } = await createKnowledgeNode(input)
  if (authState.token !== token || teaching.course?.id !== data.courseId || data.status !== 'CONFIRMED'
      || !Number.isSafeInteger(data.id) || data.id <= 0) throw new Error('请刷新图谱后核对新增结果')
  // A read started before the POST must not overwrite its result.
  epoch++
  pending = undefined
  nodes.value = [...nodes.value.filter(node => node.id !== data.id), data]
  await refreshKnowledge()
  return data
}

export function useCourseKnowledge() {
  return {
    nodes, edges, counts, byId, confirmed, loading, error, knowledgeOptions, knowledgeNames,
    validKnowledge, loadKnowledge, refreshKnowledge, addKnowledge,
  }
}
