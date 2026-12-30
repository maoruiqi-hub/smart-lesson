import request from './request'

export interface QuestionDto {
  id: number
  classId?: number | null
  knowledgeNodeIds?: number[]
  knowledgeNodeNames?: string[]
  validKnowledgeNodeIds?: number[]
  invalidKnowledgeNodeIds?: number[]
  catalogNodeId?: number | null
  questionType: string
  stem: string
  optionsJson: string
  answerJson: string
  analysis: string
  difficulty: string
  score: number
  codingLanguage: string
  status: string
  createdBy: number
  createdAt: string
  updatedAt: string
  bankCode?: string | null
  paperCount?: number
  judgeConfigJson?: string
  usageCount?: number
  answeredCount?: number
  successRate?: number
}

export interface PageResult<T> {
  records: T[]
  page: number
  pageSize: number
  total: number
}

export function getQuestions(params?: {
  classId?: number
  catalogNodeId?: number
  keyword?: string
  knowledgeNodeIds?: string
  match?: 'any' | 'all'
  unlinked?: boolean
  questionType?: string
  difficulty?: string
  page?: number
  pageSize?: number
}) {
  return request.get<any, { code: number; data: PageResult<QuestionDto> }>('/api/questions', { params })
}

export function getQuestion(id: number) {
  return request.get<any, { code: number; data: QuestionDto }>(`/api/questions/${id}`)
}

export function createQuestion(data: {
  classId?: number
  catalogNodeId?: number | null
  questionType: string
  stem: string
  options?: string[]
  answer?: string
  analysis?: string
  difficulty: string
  score: number
  codingLanguage?: string
  testCases?: string
  knowledgeNodeIds?: number[]
  createdBy: number
}) {
  return request.post<any, { code: number; data: QuestionDto }>('/api/questions', data)
}

export function updateQuestion(id: number, data: {
  catalogNodeId?: number | null
  questionType?: string
  stem?: string
  options?: string[]
  answer?: string
  analysis?: string
  difficulty?: string
  score?: number
  codingLanguage?: string
  testCases?: string
  knowledgeNodeIds?: number[]
}) {
  return request.put<any, { code: number; data: QuestionDto }>(`/api/questions/${id}`, data)
}

export function deleteQuestion(id: number) {
  return request.delete<any, { code: number }>(`/api/questions/${id}`)
}

export async function getQuestionBank() {
  const questions: QuestionDto[] = []
  for (let page = 1; ; page++) {
    const { data } = await getQuestions({ page, pageSize: 250 })
    questions.push(...data.records)
    if (!data.records.length || questions.length >= data.total) return questions
  }
}

export function appendQuestionKnowledge(questionIds: number[], knowledgeNodeIds: number[]) {
  return request.put<unknown, { data: { updatedCount: number } }>('/api/questions/knowledge/batch',
    { questionIds, knowledgeNodeIds })
}

export function initializeQuestions() {
  return request.post<unknown, { data: { added: number; skipped: number } }>('/api/questions/initialize')
}

export function copyQuestion(id: number) {
  return request.post<unknown, { data: QuestionDto }>(`/api/questions/${id}/copy`)
}

export function batchQuestions(questionIds: number[], changes: { status?: 'DISABLED' | 'PUBLISHED'; difficulty?: string }) {
  return request.put('/api/questions/batch', { questionIds, ...changes })
}

export interface ImportReport {
  rows: { row: number; stem: string; questionType: string; errors: string[] }[]
  valid: number
  imported: number
}

export function importQuestions(file: File, confirm = false) {
  const form = new FormData()
  form.append('file', file)
  return request.post<unknown, { data: ImportReport }>('/api/questions/import', form, { params: { confirm } })
}

export async function questionWorkbook(questionIds?: number[]) {
  const { data } = questionIds !== undefined
    ? await request.post<Blob>('/api/questions/export', { questionIds }, { responseType: 'blob' })
    : await request.get<Blob>('/api/questions/template', { responseType: 'blob' })
  if (data.type.includes('json')) {
    const result = JSON.parse(await data.text())
    throw new Error(result.message || '工作簿下载失败')
  }
  if (!data.size) throw new Error('服务器返回的工作簿为空')
  const anchor = document.createElement('a')
  anchor.href = URL.createObjectURL(data)
  anchor.download = questionIds === undefined ? 'Python题库导入模板.xlsx' : 'Python课程题库.xlsx'
  anchor.click()
  setTimeout(() => URL.revokeObjectURL(anchor.href), 30000)
}
