import request from './request'

export interface CourseResource {
  id: number
  classId: number
  catalogNodeId?: number | null
  uploaderId: number
  resourceTitle: string
  resourceType: string
  fileUrl: string
  fileName: string
  fileSize: number
  mimeType: string
  durationSeconds: number
  knowledgeNodeIdsJson: string
  previewStatus: string
  downloadEnabled: boolean
  sortOrder: number
  createdAt: string
  updatedAt: string
  className?: string
  uploaderName?: string
}


export interface ResourceTrackingSegment {
  label: string
  startSecond?: number
  endSecond?: number
  intensity?: number
  watchIntensity?: number
  replayIntensity?: number
  skipIntensity?: number
}

export interface ResourceTracking {
  resourceId: number
  durationSeconds: number
  learnerCount: number
  totalWatchedSeconds: number
  averageWatchedSeconds: number
  averageCompletionRate: number
  skippedSegments: ResourceTrackingSegment[]
  repeatedSegments: ResourceTrackingSegment[]
  heatmap: ResourceTrackingSegment[]
}

export interface OfficePreviewSlide {
  number: number
  title: string
  lines: string[]
}

export interface ResourcePreview {
  resourceId: number
  title: string
  fileName: string
  resourceType: string
  previewType: 'DOCX' | 'PPTX' | 'LEGACY_OFFICE' | 'UNAVAILABLE' | 'UNSUPPORTED' | 'FAILED'
  paragraphs?: string[]
  slides?: OfficePreviewSlide[]
  message?: string
}
export interface PageResult<T> {
  records: T[]
  page: number
  pageSize: number
  total: number
}

export function getResources(params?: { page?: number; pageSize?: number; knowledgeNodeIds?: string; classId?: number; resourceType?: string; keyword?: string }) {
  return request.get<any, { code: number; data: PageResult<CourseResource> }>('/api/resources', { params })
}



export function getResourcePreview(resourceId: number) {
  return request.get<any, { code: number; data: ResourcePreview }>(`/api/resources/${resourceId}/preview`, {
    skipGlobalErrorMessage: true,
  })
}
export function getResourceTracking(resourceId: number) {
  return request.get<any, { code: number; data: ResourceTracking }>(`/api/resources/${resourceId}/tracking`)
}
export function getResourceDetail(resourceId: number) {
  return request.get<any, { code: number; data: CourseResource }>(`/api/resources/${resourceId}`)
}


export function createResource(data: {
  classId: number
  catalogNodeId?: number | null
  uploaderId: number
  resourceTitle: string
  resourceType: string
  file: File
  durationSeconds?: number
  knowledgeNodeIds?: number[]
  downloadEnabled?: boolean
}) {
  const formData = new FormData()
  formData.append('classId', String(data.classId))
  if (data.catalogNodeId != null) formData.append('catalogNodeId', String(data.catalogNodeId))
  formData.append('uploaderId', String(data.uploaderId))
  formData.append('resourceTitle', data.resourceTitle)
  formData.append('resourceType', data.resourceType)
  formData.append('file', data.file)
  if (data.durationSeconds !== undefined) {
    formData.append('durationSeconds', String(data.durationSeconds))
  }
  data.knowledgeNodeIds?.forEach((id) => formData.append('knowledgeNodeIds', String(id)))
  if (data.downloadEnabled !== undefined) {
    formData.append('downloadEnabled', String(data.downloadEnabled))
  }
  return request.post<any, { code: number; data: CourseResource }>('/api/resources', formData)
}
export function createVideoLog(data: {
  resourceId: number
  studentId: number
  playStartSecond: number
  playEndSecond: number
  watchedSeconds: number
  actionType: string
  clientSessionId?: string
}) {
  return request.post<any, { code: number }>('/api/video-logs', data, {
    skipGlobalErrorMessage: true,
  })
}

export function uploadFile(file: File) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post<any, { code: number; data: { fileUrl: string; fileName: string; fileSize: number; mimeType: string } }>('/api/files/upload', formData)
}

export function updateResource(resourceId: number, data: {
  resourceTitle?: string
  resourceType?: string
  catalogNodeId?: number | null
  fileUrl?: string
  fileName?: string
  fileSize?: number
  mimeType?: string
  durationSeconds?: number
  knowledgeNodeIds?: number[]
  downloadEnabled?: boolean
}) {
  return request.put<any, { code: number; data: CourseResource }>(`/api/resources/${resourceId}`, data, {
    skipGlobalErrorMessage: true,
  })
}

export function deleteResource(resourceId: number) {
  return request.delete<any, { code: number }>(`/api/resources/${resourceId}`, {
    skipGlobalErrorMessage: true,
  })
}

export function uploadAndCreateResource(data: {
  file: File
  classId: number
  catalogNodeId?: number | null
  uploaderId: number
  resourceTitle: string
  resourceType: string
  durationSeconds?: number
  downloadEnabled?: boolean
}) {
  const formData = new FormData()
  formData.append('file', data.file)
  formData.append('classId', String(data.classId))
  if (data.catalogNodeId != null) formData.append('catalogNodeId', String(data.catalogNodeId))
  formData.append('uploaderId', String(data.uploaderId))
  formData.append('resourceTitle', data.resourceTitle)
  formData.append('resourceType', data.resourceType)
  if (data.durationSeconds != null) formData.append('durationSeconds', String(data.durationSeconds))
  if (data.downloadEnabled != null) formData.append('downloadEnabled', String(data.downloadEnabled))
  return request.post<any, { code: number; data: CourseResource }>('/api/resources/upload', formData, {
    skipGlobalErrorMessage: true,
  })
}
