import { beforeEach, expect, it, vi } from 'vitest'
import { confirmCourseChange } from './courseAccess'
import { rememberCourse } from '../../utils/authContext'

const { searchCourse, confirm } = vi.hoisted(() => ({ searchCourse: vi.fn(), confirm: vi.fn() }))
vi.mock('../../api', () => ({ searchCourse }))
vi.mock('element-plus', () => ({ ElMessageBox: { confirm } }))
const first = {courseCode: '1', courseName: '数学'}
const second = {courseCode: '2', courseName: '程序设计'}
const reply = { data: { code: 200, data: [first, second] } }
const meta = { requiresAuth: true }
const from = { name: 'DataCenter', params: {}, query: { courseId: '1' }, meta }
const to = { name: 'CourseDetail', params: {code: '2'}, query: {courseId: '2'}, meta }
function login(studentNo) {
  localStorage.setItem('user', JSON.stringify({role:'student',studentNo}))
}
beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  vi.resetAllMocks()
  login('7701')
  rememberCourse(first)
  searchCourse.mockResolvedValue(reply)
  confirm.mockResolvedValue('confirm')
})

it('同课程和无课程选择的页面不触发切换', async () => {
  for (const page of [from, {...to,name:'CourseList'}, {...to,params:{},query:{}}, {...to,meta:{}}]) {
    expect(await confirmCourseChange(page,from)).toBe(true)
  }
  expect(searchCourse).not.toHaveBeenCalled()
  expect(confirm).not.toHaveBeenCalled()
})
it('课程编号冲突或重复时退回选课，保留原先课程', async () => {
  for (const query of [{courseId:'1'}, {course_id:'1'}, {courseId:['2','2']}]) {
    expect(await confirmCourseChange({...to,query},from)).toEqual({ name:'CourseList',query:{unavailable:'1'} })
  }
  expect(searchCourse).not.toHaveBeenCalled()
  expect(localStorage.getItem('courseId')).toBe('1')
})
it('取消切课后保留当前页面，站外直达取消时返回原课程营地', async () => {
  confirm.mockRejectedValue('cancel')
  expect(await confirmCourseChange(to,from)).toBe(false)
  expect(await confirmCourseChange(to,{meta:{}})).toEqual(fromWithoutMeta())
  expect(localStorage.getItem('courseId')).toBe('1')
})
function fromWithoutMeta() { return { name:'DataCenter',query:{courseId:'1'} } }
it('确认前课程不会改变，确认后更新课程名和归属', async () => {
  confirm.mockImplementation(async () => { expect(localStorage.getItem('courseId')).toBe('1') })
  expect(await confirmCourseChange(to,from)).toBe(true)
  expect(confirm).toHaveBeenCalledOnce()
  expect(localStorage.getItem('courseId')).toBe('2')
  expect(localStorage.getItem('courseName')).toBe('程序设计')
  expect(localStorage.getItem('courseStudentNo')).toBe('7701')
})
it('无权或查询失败时不把目标课写入选课记录', async () => {
  searchCourse.mockResolvedValueOnce({data:{code:200,data:[first]}}).mockRejectedValueOnce(new Error('断线'))
  for (let i=0; i<2; i++) expect(await confirmCourseChange(to,from)).toEqual({ name:'CourseList',query:{unavailable:'1'} })
  expect(confirm).not.toHaveBeenCalled()
  expect(localStorage.getItem('courseId')).toBe('1')
})
it('查询或弹窗期间账号发生变化时，旧请求不能写入新学生的课程', async () => {
  searchCourse.mockImplementationOnce(async () => { login('7702'); return reply })
  expect(await confirmCourseChange(to,from)).toEqual({name:'Login'})
  expect(confirm).not.toHaveBeenCalled()
  login('7701')
  confirm.mockImplementationOnce(async () => { login('7702') })
  expect(await confirmCourseChange(to,from)).toEqual({name:'Login'})
  expect(localStorage.getItem('courseId')).toBe('1')
})
