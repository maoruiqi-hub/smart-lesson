import request from './request'

export type QaQuestionStatus = 'OPEN' | 'ANSWERED' | 'SCHEDULED' | 'COMPLETED'
export type QaMeetingStatus = 'SCHEDULED' | 'IN_PROGRESS' | 'ENDED'
export type QaSenderType = 'STUDENT' | 'TEACHER'

export interface QaQuestion {
  id: number
  classId: number
  studentId: number
  teacherId: number
  title: string
  content: string
  status: QaQuestionStatus
  className?: string
  studentName?: string
  teacherName?: string
  createdAt?: string
  updatedAt?: string
}

export interface QaMessage {
  id: number
  questionId: number
  senderId: number
  senderType: QaSenderType
  content: string
  createdAt?: string
}

export interface QaMeeting {
  id: number
  questionId: number
  classId: number
  studentId: number
  teacherId: number
  topic: string
  description?: string
  scheduledAt: string
  status: QaMeetingStatus
  className?: string
  studentName?: string
  teacherName?: string
  createdAt?: string
  updatedAt?: string
}

export interface QaDetail {
  question: QaQuestion
  messages: QaMessage[]
  meeting: QaMeeting | null
}

export interface QaMeetingDetail {
  question: QaQuestion
  meeting: QaMeeting
  messages: QaMessage[]
}

export function createQaQuestion(payload: { classId: number; title: string; content: string }) {
  return request.post<any, { code: number; data: QaDetail }>('/api/qa/questions', payload)
}

export function getStudentQaQuestions() {
  return request.get<any, { code: number; data: QaQuestion[] }>('/api/qa/questions/student')
}

export function getTeacherQaQuestions(params?: { status?: QaQuestionStatus | '' }) {
  return request.get<any, { code: number; data: QaQuestion[] }>('/api/qa/questions/teacher', { params })
}

export function getQaQuestionDetail(questionId: number) {
  return request.get<any, { code: number; data: QaDetail }>(`/api/qa/questions/${questionId}`)
}

export function sendQaMessage(questionId: number, content: string) {
  return request.post<any, { code: number; data: QaDetail & { message: QaMessage } }>(
    `/api/qa/questions/${questionId}/messages`,
    { content },
  )
}

export function updateQaQuestionStatus(questionId: number, status: QaQuestionStatus) {
  return request.put<any, { code: number; data: QaQuestion }>(`/api/qa/questions/${questionId}/status`, { status })
}

export function createQaMeeting(
  questionId: number,
  payload: { topic: string; description?: string; scheduledAt: string },
) {
  return request.post<any, { code: number; data: { question: QaQuestion; meeting: QaMeeting } }>(
    `/api/qa/questions/${questionId}/meetings`,
    payload,
  )
}

export function getStudentQaMeetings() {
  return request.get<any, { code: number; data: QaMeeting[] }>('/api/qa/meetings/student')
}

export function getTeacherQaMeetings() {
  return request.get<any, { code: number; data: QaMeeting[] }>('/api/qa/meetings/teacher')
}

export function getQaMeetingDetail(meetingId: number) {
  return request.get<any, { code: number; data: QaMeetingDetail }>(`/api/qa/meetings/${meetingId}`)
}

export function startQaMeeting(meetingId: number) {
  return request.put<any, { code: number; data: QaMeetingDetail }>(`/api/qa/meetings/${meetingId}/start`)
}

export function endQaMeeting(meetingId: number) {
  return request.put<any, { code: number; data: QaMeetingDetail }>(`/api/qa/meetings/${meetingId}/end`)
}

export function deleteQaMeeting(meetingId: number) {
  return request.delete<any, { code: number }>(`/api/qa/meetings/${meetingId}`)
}
