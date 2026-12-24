import api from '../../api'
import { clearIdentity } from '../../utils/authContext'
export { chooseTowerNodeOption, getTowerNodeOptions, generateTowerRun } from '../../api'

export function latestRun(studentNo, courseId) {
  return api.get('/api/students/' + encodeURIComponent(studentNo) + '/tower-run/latest',
    { params: { course_id: courseId } })
}

export async function logout(router) {
  const { data } = await api.post('/api/session/logout')
  if (data.code !== 200) throw new Error('退出失败')
  clearIdentity()
  await router.replace('/login')
}

const base = student => '/api/students/' + encodeURIComponent(student) + '/tower-run/v2'
export const startRoute = (student, courseCode, focusKpId) =>
  api.post(base(student) + '/runs', { courseCode, focusKpId })
export const visitRoom = (student, course, run, node) =>
  api.post(base(student) + '/' + encodeURIComponent(run) + '/nodes/' + encodeURIComponent(node) + '/visit',
    null, { params: { course_id: course } })
export const sendAction = (student, course, run, body) =>
  api.post(base(student) + '/' + encodeURIComponent(run) + '/actions',body,{params:{course_id:course}})
export const reportList = (student,course) => api.get(base(student)+'/reports',{params:{course_id:course}})

export const previewRoute = (student,course,focusKpId) => api.get(base(student)+'/preview',{params:{course_id:course,focusKpId}})
