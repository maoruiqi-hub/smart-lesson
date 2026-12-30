import request from './request'

export interface AiCourseCatalogDraftNode {
  title: string
  nodeType: '章' | '节'
  code: string
  parentCode?: string | null
  knowledgePoints: string[]
}

export interface AiCourseCatalogDraft {
  nodes: AiCourseCatalogDraftNode[]
}

export function generateCourseCatalogDraft(courseId: number, file: File, signal?: AbortSignal) {
  const formData = new FormData()
  formData.append('courseId', String(courseId))
  formData.append('file', file)

  return request.post<any, { code: number; data: AiCourseCatalogDraft }>(
    '/api/ai/course-catalog-draft',
    formData,
    {
      headers: {
        'Content-Type': 'multipart/form-data',
      },
      signal, timeout: 195000, skipGlobalErrorMessage: true,
    },
  )
}

export interface CourseChapter {
  id: number
  courseId: number
  title: string
  parentId: number | null
  nodeType: '章' | '节'
  code: string
  published: boolean
  sortOrder: number
}
export interface CourseInfo {
  id: number
  courseName: string
  courseCode: string
  revision: number
  courseDescription?: string
  objectives?: string
  credit?: number
  hours?: number
  department?: string
  examType?: string
  textbook?: string
  prerequisite?: string
  coverUrl?: string
  knowledgeVersion?: number | null
  canEdit: boolean
  catalogNodes: CourseChapter[]
}
type CourseResponse = {code:number;data:CourseInfo}
export const getCourse = () => request.get<unknown, CourseResponse>('/api/course')
export const updateCourse = (form: Partial<CourseInfo>) => request.put<unknown, CourseResponse>('/api/course', form)
export const saveCatalog = (revision: number, nodes: CourseChapter[]) =>
  request.put<unknown, CourseResponse>('/api/course/chapters', { revision, nodes })
