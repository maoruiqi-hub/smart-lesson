import request from './request'

export interface GradeItem {
  id: number
  classId: number
  studentId: number
  taskId: number
  sourceType: string
  sourceId: number
  score: number
  totalScore: number
  weight: number
  gradedAt: string
  taskTitle?: string
}

export interface GradeSummary {
  count: number
  averageScore: number
  maxScore: number
  minScore: number
  passRate: number
  taskCompletionRate: number
  trend: Array<Record<string, unknown>>
  distribution: Array<Record<string, unknown>>
}

export interface LearningRecommendationResource {
  resourceId?: number
  title: string
  type?: string
  reason: string
}

export interface LearningRecommendationTask {
  taskId?: number
  title: string
  reason: string
}

export interface LearningRecommendation {
  summary: string
  priority: string
  weakPoints: string[]
  resources: LearningRecommendationResource[]
  tasks: LearningRecommendationTask[]
  actions: string[]
}

export interface PageResult<T> {
  records: T[]
  page: number
  pageSize: number
  total: number
}

export function getGrades(params: { classId: number; studentId: number; page?: number; pageSize?: number }) {
  return request.get<any, { code: number; data: PageResult<GradeItem> }>('/api/grades', { params })
}

export function getGradeSummary(classId: number) {
  return request.get<any, { code: number; data: GradeSummary }>('/api/grades/summary', { params: { classId } })
}

export function generateStudentLearningRecommendation(data: { classId: number; studentId: number }, regenerate = false, signal?: AbortSignal) {
  return request.post<any, { code: number; data: LearningRecommendation }>('/api/grades/student-recommendations', data, {
    timeout: 195000, params: { regenerate }, signal, skipGlobalErrorMessage: true,
  })
}

export function savedLearningRecommendation(data: { classId: number; studentId: number }) {
  return request.get<any, { code: number; data: Partial<LearningRecommendation> }>('/api/grades/student-recommendations', { params: data, skipGlobalErrorMessage: true })
}
export function exportStudentGradeReport(params: { classId: number; studentId: number }) {
  return request.get('/api/grades/export', {
    params,
    responseType: 'blob',
  }) as Promise<any>
}
