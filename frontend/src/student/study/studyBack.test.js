import { it, expect, vi } from 'vitest'
import router from '../../router'
import { studyBack, studyParent } from './studyBack'
import { taskLink } from './api'

const detail = router.resolve('/task/detail/501?courseId=1')
function navigation() {
  return { resolve: path => router.resolve(path), back: vi.fn(), replace: vi.fn() }
}

it.each(['/task/1?state=graded', '/task/1?tab=mistakes', '/course/1/knowledge-graph?filter=weak',
  '/data-center?courseId=1&tab=grades', '/tower-map?courseId=1&reportId=E4&runId=R7', '/course/1/bounties'
])('同课程真实来源 %s 走历史回退', path => {
  const nav = navigation()
  studyBack(nav, detail, '1', path)
  expect(nav.back).toHaveBeenCalledOnce()
  expect(nav.replace).not.toHaveBeenCalled()
})

it.each([null, '//outside.invalid', '/login?courseId=1', '/courses?courseId=1', '/task/2',
  '/task/1?courseId=2', '/task/detail/501?courseId=1&receipt=1', '/admin/courses?courseId=1'
])('无效来源 %s 替换为逻辑父页', path => {
  const nav = navigation()
  studyBack(nav, detail, '1', path)
  expect(nav.back).not.toHaveBeenCalled()
  expect(nav.replace).toHaveBeenCalledWith(expect.objectContaining({ name:'TaskList', params:{courseCode:'1'} }))
})

it.each([
  ['/task/1/submit/501','TaskDetail'], ['/quiz/take/501','TaskDetail'],
  ['/knowledge-point/102','KnowledgeGraph'], ['/course-resource/701/preview','CourseResources'],
  ['/lesson/8?taskNo=501','TaskDetail'], ['/course/1/bounties','DataCenter'],
  ['/task/1?tab=mistakes','DataCenter'], ['/course/1/resources','DataCenter']
])('直达 %s 回父页 %s', (path, name) => {
  expect(studyParent(router.resolve(path), '1').name).toBe(name)
})

it('任务链接保留白名单来源与筛选，任务列表无来源时才默认 tasks', () => {
  expect(taskLink(router.resolve('/task/1?from=mistakes&state=graded'), '501').query)
    .toMatchObject({ from:'mistakes', state:'graded', courseId:'1' })
  expect(taskLink(router.resolve('/task/1'), '501').query.from).toBe('tasks')
  expect(taskLink(router.resolve('/course/1/knowledge-graph'), '501').query.from).toBe('graph')
})
