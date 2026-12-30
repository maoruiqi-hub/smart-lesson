import request from './request'

export interface PublicationTarget {
  classId: number
  startAt: string
  deadlineAt: string
}
export interface Publication {
  revision: number
  requestId: string
  taskTitle: string
  description: string
  durationMinutes: number
  counted: boolean
  scoreComponent: string
  catalogNodeId?: number | null
  knowledgeNodeIds?: number[]
  targets: PublicationTarget[]
}
export interface PublishRecord extends PublicationTarget {
  taskId: number
  taskTitle: string
  durationMinutes?: number
  revision?: number
  submitted: number
  pending: number
  state: string
}

export interface ExamPrompt {
  id: number
  questionType: string
  stem: string
  optionsJson: string
  questionScore: number
  sortOrder: number
  blankCount: number
}
export interface StudentAnswer { questionId: number; answer: string; marked: boolean }
export interface SaveAnswers { attemptId: number; revision: number; answers: StudentAnswer[] }
export interface ExamSession extends SaveAnswers {
  taskId: number
  paperId: number
  title: string
  instructions?: string
  totalScore: number
  durationMinutes: number
  status: 'IN_PROGRESS' | 'SUBMITTED' | 'GRADED'
  startedAt: string
  expiresAt: string
  remainingSeconds: number
  questions: ExamPrompt[]
}

type Payload<T> = { data: T }
const quiet = { skipGlobalErrorMessage: true }
export function publishExam(paperId: number, body: Publication) {
  return request.post<unknown, Payload<number[]>>('/api/papers/' + paperId + '/publish', body, quiet)
}
export function publicationHistory(paperId: number) {
  return request.get<unknown, Payload<PublishRecord[]>>('/api/papers/' + paperId + '/publications')
}
export function beginExam(taskId: number) {
  return request.post<unknown, Payload<ExamSession>>('/api/student/exams/' + taskId + '/start', {}, quiet)
}
export function storeAnswers(taskId: number, body: SaveAnswers) {
  return request.put<unknown, Payload<ExamSession>>('/api/student/exams/' + taskId + '/answers', body, quiet)
}
export function finishExam(taskId: number, body: SaveAnswers) {
  return request.post<unknown, Payload<ExamSession>>('/api/student/exams/' + taskId + '/submit', body, quiet)
}
