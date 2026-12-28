import { explicitCourse, destination } from '../tower/navigation'
import { cacheCourseNames, getCurrentUser, rememberCourse, getStudentId } from '../../utils/authContext'

const labels = {
  TowerMap: '塔图', KnowledgeGraph: '知识图谱', KnowledgePointDetail: '知识点',
  Bounties: '限时悬赏', CourseDetail: '课程内容', CourseResources: '资源中心', CourseResourcePreview: '课程资料',
  LessonDetail: '课程视频', TaskList: '课程任务', TaskDetail: '任务详情', TaskSubmit: '提交作业',
  QuizTake: '正式测验', DataCenter: '营地', FloorView: '战报',
}

// 同课程的页面不再查课程列表。只有显式切到其他课时，才验证并说明存档去向。
export async function confirmCourseChange(to, from) {
  const user = getCurrentUser()
  if (user.role !== 'student' || !to.meta.requiresAuth || to.name === 'CourseList') return true
  const raw = explicitCourse(to)
  if (!raw) return true
  const chosen = localStorage.getItem('courseId')
  const sameUser = () => getCurrentUser().role === 'student' && getStudentId() === getStudentId(user)
  if (typeof raw !== 'string' || [to.query.courseId, to.query.course_id].some(id => id && id !== raw)) {
    return { name: 'CourseList', query: { unavailable: '1' } }
  }
  if (chosen === raw) return true
  const { searchCourse } = await import('../../api')
  const response = await searchCourse('').catch(() => null)
  if (!sameUser()) return { name: 'Login' }
  const list = response?.data?.code === 200 ? response.data.data : []
  const course = Array.isArray(list) && list.find(c => String(c.courseCode) === raw)
  if (!course) return { name: 'CourseList', query: { unavailable: '1' } }
  cacheCourseNames(list)
  if (chosen && list.some(c => String(c.courseCode) === chosen)) {
    const { ElMessageBox } = await import('element-plus')
    const label = to.name === 'DataCenter' && to.query.tab ? '成长档案' : labels[to.name] || '课程页面'
    try {
      await ElMessageBox.confirm(`即将打开「${course.courseName}」的${label}。当前课程的登塔进度会保留，未交的文字草稿留在本标签页，附件需重新选择。`,
        '切换课程', { confirmButtonText: '切换课程', cancelButtonText: '留在这里', customClass: 'study-confirm',
          appendTo: document.querySelector('dialog.profile-dialog[open]') || document.body })
    } catch {
      if (!sameUser()) return { name: 'Login' }
      return from.meta.requiresAuth ? false : destination('home', { courseId: chosen })
    }
  }
  if (!sameUser()) return { name: 'Login' }
  rememberCourse(course, user)
  return true
}
