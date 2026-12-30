import request from './request'

export interface TeachingClass {
  courseId?: number
  id: number
  teacherId: number
  className: string
  semester: string
  courseInfoJson: string
  courseInfo?: Record<string, unknown>
  startDate: string
  endDate: string
  status: string
  inviteCode: string
  createdAt: string
  studentCount?: number
  teacherName?: string
}

export interface ClassStudent {
  id: number
  classId: number
  studentId: number
  joinedAt: string
  status: string
}

export interface PageResult<T> {
  records: T[]
  page: number
  pageSize: number
  total: number
}

export function getClasses(params?: { page?: number; pageSize?: number; semester?: string; status?: string }) {
  return request.get<any, { code: number; data: PageResult<TeachingClass> }>('/api/classes', { params })
}

export function getClassDetail(classId: number) {
  return request.get<any, { code: number; data: TeachingClass }>(`/api/classes/${classId}`)
}

export function getClassStudents(classId: number, params?: { page?: number; pageSize?: number; keyword?: string }) {
  return request.get<any, { code: number; data: PageResult<ClassStudent> }>(`/api/classes/${classId}/students`, { params })
}

export function joinClass(classId: number, studentId: number) {
  return request.post<any, { code: number; data: ClassStudent }>(`/api/classes/${classId}/students`, { studentId })
}


export function joinFoundationStudent(classId: number, foundationStudentId: number) {
  return request.post<any, { code: number; data: ClassStudent }>(`/api/classes/${classId}/students`, { foundationStudentId })
}

export interface JoinFoundationClassResult {
  addedCount: number
  skippedCount: number
  totalCount: number
}

export function joinFoundationClassStudents(classId: number, foundationClassId: number) {
  return request.post<any, { code: number; data: JoinFoundationClassResult }>(`/api/classes/${classId}/foundation-classes/${foundationClassId}/students`)
}
export function removeClassStudent(classId: number, studentId: number) {
  return request.delete<any, { code: number; data: null }>(`/api/classes/${classId}/students/${studentId}`)
}

export function joinByInviteCode(inviteCode: string) {
  return request.post<any, { code: number; data: TeachingClass }>('/api/classes/join', { inviteCode })
}

export interface CreateClassRequest {
  teacherId?: number
  className: string
  semester: string
  courseName?: string
  courseCode?: string
  department?: string
  credit?: number
  hours?: number
  examType?: string
  teacher?: string
  prerequisite?: string
  textbook?: string
  courseDescription?: string
  coverUrl?: string
  startDate?: string
  endDate?: string
}

export interface UpdateClassRequest {
  className?: string
  semester?: string
  courseName?: string
  courseCode?: string
  department?: string
  credit?: number
  hours?: number
  examType?: string
  teacher?: string
  prerequisite?: string
  textbook?: string
  courseDescription?: string
  coverUrl?: string
  catalogNodes?: Record<string, unknown>[]
  startDate?: string
  endDate?: string
}

export function getStudentClasses() {
  return request.get<any, { code: number; data: TeachingClass[] }>('/api/classes/student')
}

export function createClass(data: CreateClassRequest) {
  return request.post<any, { code: number; data: TeachingClass }>('/api/classes', data, { skipGlobalErrorMessage: true })
}

export function updateClass(classId: number, data: UpdateClassRequest) {
  return request.put<any, { code: number; data: TeachingClass }>(`/api/classes/${classId}`, data, { skipGlobalErrorMessage: true })
}

export function deleteClass(classId: number) {
  return request.delete<any, { code: number; data: null }>(`/api/classes/${classId}`, { skipGlobalErrorMessage: true })
}

export interface FoundationClass {
  id: number
  foundationClassId: number
  className: string
  school: string
  college: string
  major: string
  grade: string
  studentCount: number
}

export function getImportedClasses() {
  return request.get<any, { code: number; data: FoundationClass[] }>('/api/classes/imported')
}

export interface StudentSearchResult {
  id: number
  foundationStudentId: number
  className: string
  boundUserId?: number | null
  name: string
  studentNo: string
  email: string
  school: string
  college: string
  major: string
  adminClassName?: string
}

export function searchAllStudents(keyword?: string) {
  return request.get<any, { code: number; data: StudentSearchResult[] }>('/api/teacher/students/search-all', { params: { keyword: keyword || '' } })
}

export function archiveClass(classId: number) {
  return request.put('/api/classes/' + classId + '/archive')
}
