import request from './request'

export interface CourseVideo {
  knowledgeNodeIdsJson?: string
  id: number
  classId: number
  uploaderId: number
  title: string
  description: string
  chapterTitle: string
  fileUrl: string
  fileName: string
  fileSize: number
  mimeType: string
  durationSeconds: number
  sortOrder: number
  createdAt: string
}

export interface VideoProgress {
  videoId: number
  studentId: number
  watchedSeconds: number
}

export function getVideos(classId?: number) {
  return request.get<any, { code: number; data: CourseVideo[] }>('/api/videos', {
    params: classId ? { classId } : undefined,
  })
}

export function getVideoDetail(videoId: number) {
  return request.get<any, { code: number; data: CourseVideo }>(`/api/videos/${videoId}`)
}

export function getVideoProgress(videoId: number) {
  return request.get<any, { code: number; data: VideoProgress }>(`/api/videos/${videoId}/progress`)
}

export function createVideoLog(videoId: number, data: {
  studentId: number
  playStartSecond: number
  playEndSecond: number
  watchedSeconds: number
  actionType: string
  clientSessionId?: string
}) {
  return request.post<any, { code: number }>(`/api/videos/${videoId}/logs`, data)
}

export function updateVideoKnowledge(id: number, knowledgeNodeIds: number[]) {
  return request.put<unknown, { data: CourseVideo }>(`/api/videos/${id}`, { knowledgeNodeIds })
}
