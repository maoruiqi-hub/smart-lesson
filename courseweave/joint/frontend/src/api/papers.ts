import request from './request'
import type { GenerationResult, PaperRules } from './paperRules'

export type PaperStatus = 'DRAFT' | 'READY' | 'ARCHIVED'

export interface PaperItem {
  status: PaperStatus
  revision: number
  instructions?: string
  publicationCount: number
  hasContentSnapshot: boolean
  ruleJson?: string
  summaryJson?: string
  id: number
  hasSnapshot: boolean
  knowledgeNodeIds: number[]
  validKnowledgeNodeIds: number[]
  classId?: number
  paperTitle: string
  generateType: string
  totalScore: number
  durationMinutes: number
  createdBy: number
  createdAt: string
  updatedAt: string
  questions: PaperQuestionDto[]
}

export interface PaperQuestionDto {
  updatedAt?: string
  catalogNodeId?: number | null
  knowledgeNodeNames?: string[]
  status?: string
  deleted?: boolean
  id: number
  hasSnapshot: boolean
  knowledgeNodeIds: number[]
  validKnowledgeNodeIds: number[]
  stem: string
  questionType: string
  difficulty: string
  score: number
  questionScore: number
  sortOrder: number
  optionsJson: string
  answerJson: string
  analysis: string
}

export function getPapers(params?: { classId?: number; knowledgeNodeIds?: string }) {
  return request.get<any, { code: number; data: PaperItem[] }>('/api/papers', { params })
}

export interface PaperPayload {
  status?: PaperStatus
  instructions?: string
  revision?: number
  rule?: PaperRules
  classId?: number
  paperTitle: string
  totalScore: number
  durationMinutes?: number
  generateType?: string
  questions: { id: number; questionScore?: number; sortOrder?: number; updatedAt?: string }[]
  createdBy: number
}

export function createPaper(data: PaperPayload) {
  return request.post<unknown, { code: number; data: PaperItem }>('/api/papers', data)
}

export function updatePaper(id: number, data: PaperPayload) {
  return request.put<unknown, { data: PaperItem }>(`/api/papers/${id}`, data)
}

export function copyPaper(id: number) {
  return request.post<unknown, { data: PaperItem }>(`/api/papers/${id}/copy`)
}

export function runGeneration(data: PaperRules) {
  return request.post<unknown, { data: GenerationResult }>('/api/papers/generation', data)
}

export function generateAiPaper(data: {
  includePublic?: boolean
  classId?: number
  paperTitle: string
  totalScore: number
  durationMinutes: number
  questionTypeCounts: Record<string, number>
  difficultyRatios: Record<string, number>
  knowledgeNodeIds: number[]
  createdBy: number
}) {
  return request.post<any, { code: number; data: { id: number } }>(
    '/api/papers/ai-generate',
    data,
    { timeout: 195000, skipGlobalErrorMessage: true },
  )
}

export function deletePaper(id: number) {
  return request.delete<any, { code: number }>(`/api/papers/${id}`)
}

export interface PaperCoverage {
  paperId: number
  questionCount: number
  totalScore: number
  knowledgeCount: number
  chapterIds: number[]
  unlinkedQuestionCount: number
  hasSnapshot: boolean
  nodes: { id: number; nodeName: string; catalogNodeId: number; questionCount: number; status: string }[]
  questions: { questionId: number; questionScore: number; sortOrder: number; knowledgeNodeIds: number[];
    validKnowledgeNodeIds: number[]; hasSnapshot: boolean }[]
}

export function getPaperCoverage(paperId: number) {
  return request.get<unknown, { data: PaperCoverage }>(`/api/papers/${paperId}/coverage`)
}
