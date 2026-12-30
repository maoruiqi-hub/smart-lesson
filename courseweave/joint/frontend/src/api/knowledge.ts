import request from './request'

export type KnowledgeStatus = 'CONFIRMED' | 'DRAFT' | 'DISABLED'
export type KnowledgeCounts = Record<'questions' | 'resources' | 'tasks' | 'papers', number>
export type KnowledgeAssociations = Record<keyof KnowledgeCounts, { id: number; title: string; kind?: string; classId?: number | null }[]>
export interface KnowledgeFilter {
  catalogNodeId?: number
  keyword?: string
  status?: KnowledgeStatus
  difficulty?: string
}

export interface KnowledgeNodeRecord {
  id: number
  courseId: number
  catalogNodeId?: number | null
  nodeName: string
  nodeCode?: string
  description?: string
  difficulty?: string
  level: number
  parentId?: number | null
  sourceType?: string
  status: KnowledgeStatus
}

export interface KnowledgeEdgeRecord {
  id: number
  sourceNodeId: number
  targetNodeId: number
  relationType: string
  weight?: number
  sourceType?: string
}

export interface KnowledgeGraphData {
  nodes: KnowledgeNodeRecord[]
  edges: KnowledgeEdgeRecord[]
  counts: Record<number, KnowledgeCounts>
}

export interface AiKnowledgeGraphDraftNode {
  name: string
  code: string
  description: string
  difficulty: '入门' | '基础' | '进阶' | '综合'
  level: number
  parentCode?: string | null
}

export interface AiKnowledgeGraphDraftEdge {
  sourceCode: string
  targetCode: string
  relationType: 'CONTAINS' | 'PREREQUISITE' | 'RELATED'
  weight?: number
}

export interface AiKnowledgeGraphDraft {
  nodes: AiKnowledgeGraphDraftNode[]
  edges: AiKnowledgeGraphDraftEdge[]
}

export function saveKnowledgeDraft(courseId: number, catalogNodeId: number, draft: AiKnowledgeGraphDraft) {
  return request.post<unknown, { data: Record<string, number> }>('/api/knowledge/drafts', { courseId, catalogNodeId, draft })
}

export function initializeKnowledge() {
  return request.post<unknown, { data: { addedNodes: number; addedEdges: number; version: number } }>('/api/knowledge/initialize')
}

export function getKnowledgeGraph(courseId?: number) {
  return request.get<any, { code: number; data: KnowledgeGraphData }>('/api/knowledge/graph', {
    params: courseId ? { courseId } : undefined,
  })
}

export function getKnowledgeNodes(params?: KnowledgeFilter) {
  return request.get<unknown, { data: KnowledgeNodeRecord[] }>('/api/knowledge/nodes', { params })
}

export function getKnowledgeNode(nodeId: number) {
  return request.get<unknown, { data: KnowledgeNodeRecord }>(`/api/knowledge/nodes/${nodeId}`)
}

export function getKnowledgeAssociations(nodeId: number) {
  return request.get<unknown, { code: number; data: KnowledgeAssociations }>(`/api/knowledge/nodes/${nodeId}/associations`)
}

export interface KnowledgeInput {
  status?: KnowledgeStatus
  prerequisiteIds?: number[]
  relatedIds?: number[]
  courseId: number
  catalogNodeId: number
  nodeName: string
  nodeCode?: string
  description?: string
  difficulty: string
  level?: number
  parentId?: number | null
}

export function createKnowledgeNode(data: KnowledgeInput) {
  return request.post<any, { code: number; data: KnowledgeNodeRecord }>('/api/knowledge/nodes', data)
}

export function updateKnowledgeNode(nodeId: number, data: Partial<KnowledgeInput>) {
  return request.put<any, { code: number; data: KnowledgeNodeRecord }>(`/api/knowledge/nodes/${nodeId}`, data)
}

export function deleteKnowledgeNode(nodeId: number) {
  return request.delete<any, { code: number }>(`/api/knowledge/nodes/${nodeId}`)
}

export function createKnowledgeEdge(data: {
  sourceNodeId: number
  targetNodeId: number
  relationType: string
  weight?: number
}) {
  return request.post<any, { code: number; data: KnowledgeEdgeRecord }>('/api/knowledge/edges', data)
}

export function updateKnowledgeEdge(edgeId: number, data: {
  relationType?: string
  weight?: number
}) {
  return request.put<any, { code: number; data: KnowledgeEdgeRecord }>(`/api/knowledge/edges/${edgeId}`, data)
}

export function deleteKnowledgeEdge(edgeId: number) {
  return request.delete<any, { code: number }>(`/api/knowledge/edges/${edgeId}`)
}

export interface TeacherCourse {
  id: number
  courseName: string
  className: string
  semester: string
}

export function getTeacherCourses() {
  return request.get<any, { code: number; data: TeacherCourse[] }>('/api/knowledge/courses')
}

export function generateKnowledgeGraphDraft(courseId: number) {
  return request.post<any, { code: number; data: AiKnowledgeGraphDraft }>(
    '/api/ai/knowledge-graph-draft',
    { courseId },
    { timeout: 195000, skipGlobalErrorMessage: true },
  )
}

export function linkKnowledgeChapter(nodeId: number, catalogNodeId: number | null, previousId?: number | null) {
  return request.put<unknown, { data: KnowledgeNodeRecord }>('/api/knowledge/nodes/' + nodeId + '/chapter',
    { catalogNodeId, previousId: previousId ?? null })
}
