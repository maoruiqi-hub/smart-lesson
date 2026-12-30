import { beforeEach, expect, it, vi } from 'vitest'
import router, { entryGuard } from '../index'
import { destination, returnToOrigin, resolveLink } from '../../student/tower/navigation'
import { clearIdentity, rememberCourse } from '../../utils/authContext'

const as = role => localStorage.setItem('user', JSON.stringify({ role, studentNo:'7701' }))
const guard = url => entryGuard(router.resolve(url))
beforeEach(() => {
  const store = new Map()
  vi.stubGlobal('localStorage', {
    getItem: key => store.get(key) ?? null,
    setItem: (key, value) => store.set(key, String(value)),
    removeItem: key => store.delete(key)
  })
  vi.stubGlobal('sessionStorage', {})
  as('student')
  rememberCourse({ courseCode:'1' })
})

it.each([
  ['/dashboard','/data-center',undefined], ['/tower-map?room=start','/data-center',undefined],
  ['/profile','/data-center','ability'], ['/tower-map?room=rest','/data-center','ability'],
  ['/stats','/data-center','grades'], ['/learning-analysis','/data-center','grades'],
  ['/tower-map?room=event','/data-center','grades'], ['/progress','/data-center','progress'],
  ['/tower-map?room=progress','/data-center','progress'], ['/wrong-book','/task/1','mistakes'],
  ['/tower-map?room=shop','/task/1','mistakes']
])('旧入口 %s', (url, path, tab) => {
  const next = router.resolve(guard(url))
  expect(next.path).toBe(path)
  expect(next.query.courseId).toBe('1')
  expect(next.query.tab).toBe(tab)
  expect(entryGuard(next)).toBe(true)
})

it('未登录保留原目标，未选课先选课', () => {
  clearIdentity()
  expect(guard('/tower-map?kpId=102')).toEqual({path:'/login',query:{redirect:'/tower-map?kpId=102'}})
  as('student')
  expect(guard('/profile').name).toBe('CourseList')
  expect(guard('/floor/102?courseId=1').name).toBe('TowerMap')
})
it.each(['teacher','admin'])('不改写 %s 首页', role => {
  as(role)
  expect(guard('/dashboard')).toBe(true)
  expect(guard('/data-center')).toBe('/dashboard')
  expect(guard('/teacher/student-profiles')).toBe(true)
})
it('分离学生与管理入口', () => {
  expect(guard('/teacher/student-profiles')).toBe('/dashboard')
  expect(guard('/admin/teachers')).toBe('/dashboard')
  as('teacher')
  expect(guard('/admin/teachers')).toBe('/dashboard')
  as('admin')
  expect(guard('/admin/teachers')).toBe(true)
})
it.each([['graph','/course/1/knowledge-graph'], ['tasks','/task/1'], ['resources','/course/1/resources'],
  ['map','/tower-map'],['drill','/knowledge-point/102'],['resource','/lesson/8'],['task','/task/detail/503']])('命名路由 %s', (action,path) => {
  const target = destination(action,{courseId:'1',kpId:'102',lessonNo:'8',taskNo:'503'})
  expect(router.resolve(target).path).toBe(path)
})
it('拒绝外部链接、无权限链接及过期上下文', () => {
  for (const url of ['//example.org','https://example.org','/admin/teachers','/login']) expect(resolveLink(router,url,'student')).toBeUndefined()
  expect(returnToOrigin({studentNo:'7702',courseId:'1',from:'map'}).name).toBe('DataCenter')
  expect(returnToOrigin({studentNo:'7701',courseId:'1',from:'map'}).name).toBe('TowerMap')
  localStorage.setItem('courseStudentNo','other')
  expect(guard('/tower-map').name).toBe('CourseList')
  expect(localStorage.getItem('courseId')).toBeNull()
})

it('旧成就链接替换为大厅勋章墙，保留原战报', () => {
  expect(guard('/data-center?tab=achievements&courseId=1&from=report&reportId=E4&runId=R7')).toEqual({
    name: 'DataCenter', replace: true,
    query: { courseId:'1', panel:'achievements', from:'report', reportId:'E4', runId:'R7' }
  })
})

it('课程路径优先，切换任务课程时保留错题标签', () => {
  const next = router.resolve(guard('/task/2?courseId=1&course_id=3&tab=mistakes'))
  expect(next.query).toEqual({ courseId:'2', tab:'mistakes' })
  expect(entryGuard(next)).toBe(true)
})
it.each(['teacher','admin'])('保留 %s 课程路径', role => {
  as(role)
  expect(guard('/task/2')).toBe(true)
})
it.each([['quiz','/quiz/take/7'], ['submit','/task/2/submit/7']])('任务入口 %s 保持同一课程', (action,path) => {
  const next = router.resolve(destination(action, { courseId:'2', taskNo:'7' }))
  expect(next.path).toBe(path)
  expect(next.query.courseId).toBe('2')
  expect(entryGuard(next)).toBe(true)
})
it('从课程资源进入预览保留路径中的课程', () => {
  const next = entryGuard(router.resolve('/course-resource/42/preview'), router.resolve('/course/2/resources'))
  expect(router.resolve(next).query.courseId).toBe('2')
})
