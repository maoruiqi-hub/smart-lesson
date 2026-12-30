import request from './request'

export interface LearningTask {
  videoThreshold?: number
  id: number
  classId: number
  catalogNodeId?: number | null
  paperId?: number | null
  creatorId: number
  taskTitle: string
  taskType: string
  description: string
  resourceIdsJson: string
  knowledgeNodeIdsJson: string
  startAt: string
  deadlineAt: string
  submitMethod: string
  totalScore: number
  scoreComponent?: string
  allowLateSubmit: boolean
  status: string
  createdAt: string
  updatedAt: string
}

export interface TaskSubmission {
  id: number
  taskId: number
  studentId: number
  submitText: string
  submitFileUrl: string
  submitFileName: string
  submitAt: string
  status: string
  score: number
  teacherComment: string
  gradedAt: string
  deleted?: boolean
}

export interface PageResult<T> {
  records: T[]
  page: number
  pageSize: number
  total: number
}

export function getTasks(params?: { page?: number; pageSize?: number; knowledgeNodeIds?: string; classId?: number; taskType?: string; status?: string }) {
  return request.get<any, { code: number; data: PageResult<LearningTask> }>('/api/tasks', { params })
}

export function getTaskDetail(taskId: number) {
  return request.get<any, { code: number; data: LearningTask }>(`/api/tasks/${taskId}`)
}

export function createTask(data: {
  gradingRubric?: import('./grading').Rubric
  videoThreshold?: number
  classId: number
  catalogNodeId?: number | null
  creatorId: number
  taskTitle: string
  taskType: string
  description?: string
  resourceIds?: number[]
  knowledgeNodeIds?: number[]
  paperId?: number | null
  startAt?: string
  deadlineAt?: string
  submitMethod?: string
  totalScore?: number
  scoreComponent?: string
  allowLateSubmit?: boolean
  status?: string
}) {
  return request.post<any, { code: number; data: LearningTask }>('/api/tasks', data, { skipGlobalErrorMessage: true })
}

export function updateTask(taskId: number, data: {
  gradingRubric?: import('./grading').Rubric
  catalogNodeId?: number | null
  taskTitle?: string
  taskType?: string
  description?: string
  resourceIds?: number[]
  knowledgeNodeIds?: number[]
  paperId?: number | null
  startAt?: string
  deadlineAt?: string
  submitMethod?: string
  totalScore?: number
  scoreComponent?: string
  allowLateSubmit?: boolean
  status?: string
}) {
  return request.put<any, { code: number; data: LearningTask }>(`/api/tasks/${taskId}`, data, { skipGlobalErrorMessage: true })
}

export function deleteTask(taskId: number) {
  return request.delete<any, { code: number }>(`/api/tasks/${taskId}`, { skipGlobalErrorMessage: true })
}

export function listTaskSubmissions(taskId: number) {
  return request.get<any, { code: number; data: TaskSubmission[] }>(`/api/tasks/${taskId}/submissions`, { skipGlobalErrorMessage: true })
}

export function submitTask(taskId: number, data: { studentId: number; submitText?: string; submitFileUrl?: string; submitFileName?: string }) {
  return request.post<any, { code: number; data: TaskSubmission }>(`/api/tasks/${taskId}/submissions`, data)
}

export function gradeSubmission(submissionId: number, data: { score: number; teacherComment?: string; gradedBy: number }) {
  return request.put<any, { code: number; data: TaskSubmission }>(`/api/submissions/${submissionId}/grade`, data, { skipGlobalErrorMessage: true })
}

export interface AiHomeworkGradingResult {
  analysisScope?: string
  score: number
  maxScore?: number
  comment?: string
  analysis?: string
  improvements?: string[]
}

export function aiGradeHomeworkSubmission(submissionId: number, regenerate = false, signal?: AbortSignal) {
  return request.post<any, { code: number; data: AiHomeworkGradingResult }>(`/api/submissions/${submissionId}/ai-grade`, {}, {
    timeout: 195000, params: { regenerate }, signal, skipGlobalErrorMessage: true,
  })
}

export function savedAiHomeworkGradingResult(submissionId: number) {
  return request.get<any, { code: number; data: Partial<AiHomeworkGradingResult> }>(`/api/submissions/${submissionId}/ai-grade`, { skipGlobalErrorMessage: true })
}

export function gradeMissingSubmission(taskId: number, data: { studentId: number; score: number; gradedBy?: number }) {
  return request.post<any, { code: number; data: TaskSubmission }>(`/api/tasks/${taskId}/missing-grade`, data, { skipGlobalErrorMessage: true })
}

export function publishTaskGrades(taskId: number) {
  return request.post<any, { code: number; data: LearningTask }>(`/api/tasks/${taskId}/publish-grades`, undefined, { skipGlobalErrorMessage: true })
}
