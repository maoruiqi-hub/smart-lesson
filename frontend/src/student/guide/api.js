import api from '../../api'

// C 模块只复用基线 Axios 实例（baseURL=/practical-training、超时与拦截器一致）
export const getGuideHome = (courseCode) =>
  api.get('/api/student/guide/home', { params: { courseCode } })

export const getGuideGrades = (courseCode, taskNo) =>
  api.get('/api/student/guide/grades', {
    params: taskNo ? { courseCode, taskNo } : { courseCode }
  })

export const refreshGuide = (courseCode, version, actionId) =>
  api.post('/api/student/guide/refresh', { courseCode, version, actionId })

export const getGuideRecommendation = (recId) =>
  api.get(`/api/student/guide/recommendations/${encodeURIComponent(recId)}`)

export const postGuideFeedback = (recId, payload) =>
  api.post(`/api/student/guide/recommendations/${encodeURIComponent(recId)}/feedback`, payload)

export const getGuideArchive = (courseCode) =>
  api.get('/api/student/guide/archive', { params: { courseCode } })

export const getLatestTowerRun = (studentNo, courseCode) =>
  api.get(`/api/students/${encodeURIComponent(studentNo)}/tower-run/latest`, {
    params: { course_id: courseCode }
  })
