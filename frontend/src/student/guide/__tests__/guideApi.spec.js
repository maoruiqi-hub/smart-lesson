import { describe, it, expect, vi, beforeEach } from 'vitest'

const mockAxiosInstance = vi.hoisted(() => ({
  get: vi.fn(() => Promise.resolve({ data: {} })),
  post: vi.fn(() => Promise.resolve({ data: {} }))
}))

vi.mock('axios', () => ({
  default: { create: vi.fn(() => mockAxiosInstance) }
}))

import {
  getGuideHome,
  getGuideGrades,
  refreshGuide,
  getGuideRecommendation,
  postGuideFeedback,
  getLatestTowerRun,
  getGuideArchive
} from '../api'

describe('guide api', () => {
  beforeEach(() => { vi.clearAllMocks() })

  it('home/grades 查询参数与路径正确', async () => {
    await getGuideHome('1')
    expect(mockAxiosInstance.get).toHaveBeenCalledWith('/api/student/guide/home', { params: { courseCode: '1' } })
    await getGuideGrades('1')
    expect(mockAxiosInstance.get).toHaveBeenLastCalledWith('/api/student/guide/grades', { params: { courseCode: '1' } })
    await getGuideGrades('1', '502')
    expect(mockAxiosInstance.get).toHaveBeenLastCalledWith('/api/student/guide/grades', { params: { courseCode: '1', taskNo: '502' } })
  })

  it('refresh/feedback/recommendation/latestRun 路径正确', async () => {
    await refreshGuide('1', 'e12|v9|g1|f0', 's0')
    expect(mockAxiosInstance.post).toHaveBeenCalledWith('/api/student/guide/refresh', {
      courseCode: '1', version: 'e12|v9|g1|f0', actionId: 's0'
    })
    await getGuideRecommendation('rec/1')
    expect(mockAxiosInstance.get).toHaveBeenCalledWith('/api/student/guide/recommendations/rec%2F1')
    await postGuideFeedback('rec-1', { actionId: 's0', event: 'open', stepId: 's0' })
    expect(mockAxiosInstance.post).toHaveBeenCalledWith('/api/student/guide/recommendations/rec-1/feedback', {
      actionId: 's0', event: 'open', stepId: 's0'
    })
    await getGuideArchive('1')
    expect(mockAxiosInstance.get).toHaveBeenLastCalledWith('/api/student/guide/archive', { params: { courseCode: '1' } })
    await getLatestTowerRun('7701', '1')
    expect(mockAxiosInstance.get).toHaveBeenCalledWith('/api/students/7701/tower-run/latest', {
      params: { course_id: '1' }
    })
  })
})
