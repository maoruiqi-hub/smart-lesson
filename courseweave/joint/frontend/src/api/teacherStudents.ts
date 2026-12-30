import request from './request'
import type { PageResult } from './classes'

export interface TeacherStudent {
  id: number
  foundationStudentId?: number
  boundUserId?: number | null
  name: string
  studentNo: string
  email: string
  school: string
  college: string
  classId?: number
  semester?: string
  className: string
  major: string
  joinedAt?: string
  status?: string
  lastLogin: string
}

export interface TeacherStudentQuery {
  page?: number
  pageSize?: number
  keyword?: string
  classId?: number
  semester?: string
  major?: string
}

export interface UpdateTeacherStudentRequest {
  name?: string
  email?: string
  school?: string
  college?: string
  major?: string
}

export interface CreateTeacherStudentRequest {
  name: string
  studentNo: string
  email?: string
  school?: string
  college?: string
  major?: string
  classId?: number
  password?: string
}

export function createTeacherStudent(data: CreateTeacherStudentRequest) {
  return request.post<any, { code: number; data: TeacherStudent & { initialPassword?: string } }>('/api/teacher/students', data)
}

export function getTeacherStudents(params?: TeacherStudentQuery) {
  return request.get<any, { code: number; data: PageResult<TeacherStudent> }>('/api/teacher/students', { params })
}
/** 名单与批改页共用相同的分页和教学班参数，避免只显示首批学生。 */
export async function getTeachingRoster(scope: Pick<TeacherStudentQuery, 'classId' | 'semester'>) {
  const records: TeacherStudent[] = []
  for (let page = 1; ; page++) {
    const { data } = await getTeacherStudents({ ...scope, page, pageSize: 500 })
    records.push(...data.records)
    if (!data.records.length || records.length >= data.total) break
  }
  return records.filter(student => (!scope.classId || scope.classId === student.classId)
    && (!scope.semester || scope.semester === student.semester))
}

export function getTeacherStudent(studentId: number) {
  return request.get<any, { code: number; data: TeacherStudent }>(`/api/teacher/students/${studentId}`)
}

export function updateTeacherStudent(studentId: number, data: UpdateTeacherStudentRequest) {
  return request.put<any, { code: number; data: TeacherStudent }>(`/api/teacher/students/${studentId}`, data)
}

export function deleteTeacherStudent(studentId: number) {
  return request.delete<any, { code: number }>(`/api/teacher/students/${studentId}`)
}

export function searchAllStudents(keyword?: string) {
  return request.get<any, { code: number; data: TeacherStudent[] }>('/api/teacher/students/search-all', {
    params: { keyword: keyword || '' },
  })
}
export interface ImportTeacherStudentsResult {
  initialPasswords?: Array<{ studentNo: string; initialPassword: string }>
  successCount: number
  skippedCount: number
  errors: string[]
}

export function exportTeacherStudents(params?: TeacherStudentQuery) {
  return request.get('/api/teacher/students/export', {
    params,
    responseType: 'blob',
  }) as Promise<any>
}

export function downloadTeacherStudentImportTemplate() {
  return request.get('/api/teacher/students/import-template', {
    responseType: 'blob',
  }) as Promise<any>
}

export function importTeacherStudents(file: File, classId?: number) {
  const formData = new FormData()
  formData.append('file', file)
  if (classId) formData.append('classId', String(classId))
  return request.post<any, { code: number; data: ImportTeacherStudentsResult }>('/api/teacher/students/import', formData)
}
