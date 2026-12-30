import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const requestMock = vi.hoisted(() => ({
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
  delete: vi.fn(),
}))

vi.mock('../src/api/request', () => ({
  default: requestMock,
}))

import * as aiApi from '../src/api/ai'
import * as authApi from '../src/api/auth'
import * as classApi from '../src/api/classes'
import * as courseApi from '../src/api/courses'
import * as examApi from '../src/api/exams'
import * as gradeApi from '../src/api/grades'
import * as knowledgeApi from '../src/api/knowledge'
import * as messageApi from '../src/api/messages'
import * as notificationApi from '../src/api/notifications'
import * as paperApi from '../src/api/papers'
import * as questionApi from '../src/api/questions'
import * as qaApi from '../src/api/qa'
import * as resourceApi from '../src/api/resources'
import * as studentApi from '../src/api/student'
import * as taskApi from '../src/api/tasks'
import * as dashboardApi from '../src/api/teacherDashboard'
import * as teacherGradeApi from '../src/api/teacherGrades'
import * as teacherStudentApi from '../src/api/teacherStudents'
import * as videoApi from '../src/api/videos'

describe('explicit frontend api normal exception boundary cases', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    sessionStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('[normal] maps login endpoint', () => {
    authApi.login({ username: 'alice', password: 'pw' })

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/auth/login', { username: 'alice', password: 'pw' })
  })

  it('[normal] maps student register endpoint', () => {
    const payload = { userType: 'STUDENT' as const, school: 'NEU', studentNo: 's001', email: 's@example.com', code: '482910', password: 'pw', confirmPassword: 'pw' }

    authApi.register(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/auth/register', payload)
  })

  it('[normal] maps teacher register endpoint', () => {
    const payload = { userType: 'TEACHER' as const, school: 'NEU', teacherNo: 't001', email: 't@example.com', code: '482910', password: 'pw', confirmPassword: 'pw', realName: 'Teacher' }

    authApi.register(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/auth/register', payload)
  })

  it('[normal] maps send verification code endpoint', () => {
    authApi.sendVerificationCode({ email: 'a@example.com', purpose: 'REGISTER' })

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/auth/verification-code', { email: 'a@example.com', purpose: 'REGISTER' })
  })

  it('[normal] maps reset password endpoint', () => {
    const payload = { email: 'a@example.com', code: '482910', password: 'new', confirmPassword: 'new' }

    authApi.resetPassword(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/auth/reset-password', payload)
  })

  it('[normal] maps get current user endpoint', () => {
    authApi.getMe()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/auth/me')
  })

  it('[normal] maps change password endpoint', () => {
    const payload = { oldPassword: 'old', newPassword: 'new', confirmPassword: 'new' }

    authApi.changePassword(payload)

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/auth/users/me/password', payload)
  })

  it('[boundary] maps profile update with partial payload', () => {
    authApi.updateProfile({ avatarUrl: '/avatar.png' })

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/auth/users/me', { avatarUrl: '/avatar.png' })
  })

  it('[boundary] maps profile update with empty payload', () => {
    authApi.updateProfile({})

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/auth/users/me', {})
  })

  it('[normal] maps class list endpoint with filters', () => {
    classApi.getClasses({ page: 2, pageSize: 20, semester: '2026', status: 'OPEN' })

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/classes', { params: { page: 2, pageSize: 20, semester: '2026', status: 'OPEN' } })
  })

  it('[boundary] maps class list endpoint without filters', () => {
    classApi.getClasses()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/classes', { params: undefined })
  })

  it('[normal] maps class detail endpoint', () => {
    classApi.getClassDetail(10)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/classes/10')
  })

  it('[normal] maps class students endpoint with keyword', () => {
    classApi.getClassStudents(10, { keyword: 'alice' })

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/classes/10/students', { params: { keyword: 'alice' } })
  })

  it('[normal] maps join class endpoint', () => {
    classApi.joinClass(10, 5)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/classes/10/students', { studentId: 5 })
  })

  it('[normal] maps remove class student endpoint', () => {
    classApi.removeClassStudent(10, 5)

    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/classes/10/students/5')
  })

  it('[normal] maps invite code join endpoint', () => {
    classApi.joinByInviteCode('ABC123')

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/classes/join', { inviteCode: 'ABC123' })
  })

  it('[normal] maps student classes endpoint', () => {
    classApi.getStudentClasses()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/classes/student')
  })

  it('[normal] maps create class endpoint', () => {
    const payload = { className: 'Class A', semester: '2026', courseName: 'Python' }

    classApi.createClass(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/classes', payload, { skipGlobalErrorMessage: true })
  })

  it('[normal] maps update class endpoint', () => {
    classApi.updateClass(10, { className: 'Class B' })

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/classes/10', { className: 'Class B' }, { skipGlobalErrorMessage: true })
  })

  it('[normal] maps delete class endpoint', () => {
    classApi.deleteClass(10)

    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/classes/10', { skipGlobalErrorMessage: true })
  })

  it('[normal] maps imported classes endpoint', () => {
    classApi.getImportedClasses()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/classes/imported')
  })

  it('[boundary] maps student search with default keyword', () => {
    classApi.searchAllStudents()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students/search-all', { params: { keyword: '' } })
  })

  it('[normal] maps student search with keyword', () => {
    classApi.searchAllStudents('alice')

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students/search-all', { params: { keyword: 'alice' } })
  })

  it('[normal] builds course outline import form data', () => {
    const file = new File(['outline'], 'outline.xlsx')

    courseApi.generateCourseCatalogDraft(700, file)

    const [url, body, config] = requestMock.post.mock.calls.at(-1)!
    expect(url).toBe('/api/ai/course-catalog-draft')
    expect((body as FormData).get('file')).toBe(file)
    expect((body as FormData).get('courseId')).toBe('700')
    expect(config).toMatchObject({ headers: { 'Content-Type': 'multipart/form-data' }, timeout: 195000, skipGlobalErrorMessage: true })
  })

  it('[normal] maps resource list endpoint with filters', () => {
    resourceApi.getResources({ page: 1, pageSize: 10, classId: 10, resourceType: 'PDF', keyword: 'guide' })

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/resources', { params: { page: 1, pageSize: 10, classId: 10, resourceType: 'PDF', keyword: 'guide' } })
  })

  it('[boundary] maps resource list endpoint without filters', () => {
    resourceApi.getResources()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/resources', { params: undefined })
  })

  it('[normal] maps resource detail endpoint', () => {
    resourceApi.getResourceDetail(99)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/resources/99')
  })

  it('[normal] builds create resource multipart payload', () => {
    const file = new File(['content'], 'lesson.pdf')

    resourceApi.createResource({ classId: 10, uploaderId: 2, resourceTitle: 'Lesson', resourceType: 'PDF', file, durationSeconds: 120, knowledgeNodeIds: [1, 2], downloadEnabled: false })

    const [url, body] = requestMock.post.mock.calls.at(-1)!
    expect(url).toBe('/api/resources')
    expect((body as FormData).get('durationSeconds')).toBe('120')
    expect((body as FormData).getAll('knowledgeNodeIds')).toEqual(['1', '2'])
    expect((body as FormData).get('downloadEnabled')).toBe('false')
  })

  it('[boundary] builds create resource multipart payload with required fields only', () => {
    const file = new File(['content'], 'lesson.pdf')

    resourceApi.createResource({ classId: 10, uploaderId: 2, resourceTitle: 'Lesson', resourceType: 'PDF', file })

    const [, body] = requestMock.post.mock.calls.at(-1)!
    expect((body as FormData).get('durationSeconds')).toBeNull()
    expect((body as FormData).getAll('knowledgeNodeIds')).toEqual([])
    expect((body as FormData).get('downloadEnabled')).toBeNull()
  })

  it('[normal] maps video log endpoint', () => {
    const payload = { resourceId: 1, studentId: 2, playStartSecond: 0, playEndSecond: 30, watchedSeconds: 30, actionType: 'PLAY' }

    resourceApi.createVideoLog(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/video-logs', payload, { skipGlobalErrorMessage: true })
  })

  it('[normal] builds file upload form data', () => {
    const file = new File(['content'], 'lesson.pdf')

    resourceApi.uploadFile(file)

    const [url, body] = requestMock.post.mock.calls.at(-1)!
    expect(url).toBe('/api/files/upload')
    expect((body as FormData).get('file')).toBe(file)
  })

  it('[normal] maps update resource endpoint with skipped global error', () => {
    resourceApi.updateResource(99, { resourceTitle: 'Updated' })

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/resources/99', { resourceTitle: 'Updated' }, { skipGlobalErrorMessage: true })
  })

  it('[normal] maps delete resource endpoint with skipped global error', () => {
    resourceApi.deleteResource(99)

    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/resources/99', { skipGlobalErrorMessage: true })
  })

  it('[normal] builds upload and create resource form data', () => {
    const file = new File(['content'], 'lesson.mp4')

    resourceApi.uploadAndCreateResource({ file, classId: 10, uploaderId: 2, resourceTitle: 'Video', resourceType: 'VIDEO', durationSeconds: 60, downloadEnabled: true })

    const [url, body, config] = requestMock.post.mock.calls.at(-1)!
    expect(url).toBe('/api/resources/upload')
    expect((body as FormData).get('durationSeconds')).toBe('60')
    expect((body as FormData).get('downloadEnabled')).toBe('true')
    expect(config).toEqual({ skipGlobalErrorMessage: true })
  })

  it('[boundary] builds upload and create resource form data without optional fields', () => {
    const file = new File(['content'], 'lesson.mp4')

    resourceApi.uploadAndCreateResource({ file, classId: 10, uploaderId: 2, resourceTitle: 'Video', resourceType: 'VIDEO' })

    const [, body] = requestMock.post.mock.calls.at(-1)!
    expect((body as FormData).get('durationSeconds')).toBeNull()
    expect((body as FormData).get('downloadEnabled')).toBeNull()
  })

  it('[normal] maps create qa question endpoint', () => {
    const payload = { classId: 10, title: 'Question', content: 'Content' }

    qaApi.createQaQuestion(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/qa/questions', payload)
  })

  it('[normal] maps student qa questions endpoint', () => {
    qaApi.getStudentQaQuestions()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/qa/questions/student')
  })

  it('[normal] maps teacher qa questions endpoint with status', () => {
    qaApi.getTeacherQaQuestions({ status: 'OPEN' })

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/qa/questions/teacher', { params: { status: 'OPEN' } })
  })

  it('[boundary] maps teacher qa questions endpoint without status', () => {
    qaApi.getTeacherQaQuestions()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/qa/questions/teacher', { params: undefined })
  })

  it('[normal] maps qa question detail endpoint', () => {
    qaApi.getQaQuestionDetail(20)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/qa/questions/20')
  })

  it('[normal] maps qa message endpoint', () => {
    qaApi.sendQaMessage(20, 'answer')

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/qa/questions/20/messages', { content: 'answer' })
  })

  it('[normal] maps qa status update endpoint', () => {
    qaApi.updateQaQuestionStatus(20, 'COMPLETED')

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/qa/questions/20/status', { status: 'COMPLETED' })
  })

  it('[normal] maps qa meeting creation endpoint', () => {
    const payload = { topic: 'Topic', description: 'Desc', scheduledAt: '2026-07-02T10:00:00' }

    qaApi.createQaMeeting(20, payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/qa/questions/20/meetings', payload)
  })

  it('[normal] maps student qa meetings endpoint', () => {
    qaApi.getStudentQaMeetings()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/qa/meetings/student')
  })

  it('[normal] maps teacher qa meetings endpoint', () => {
    qaApi.getTeacherQaMeetings()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/qa/meetings/teacher')
  })

  it('[normal] maps qa meeting detail endpoint', () => {
    qaApi.getQaMeetingDetail(30)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/qa/meetings/30')
  })

  it('[normal] maps start qa meeting endpoint', () => {
    qaApi.startQaMeeting(30)

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/qa/meetings/30/start')
  })

  it('[normal] maps end qa meeting endpoint', () => {
    qaApi.endQaMeeting(30)

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/qa/meetings/30/end')
  })

  it('[normal] maps delete qa meeting endpoint', () => {
    qaApi.deleteQaMeeting(30)

    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/qa/meetings/30')
  })

  it('[normal] maps task list endpoint with filters', () => {
    taskApi.getTasks({ classId: 10, taskType: 'HOMEWORK', status: 'PUBLISHED' })

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/tasks', { params: { classId: 10, taskType: 'HOMEWORK', status: 'PUBLISHED' } })
  })

  it('[boundary] maps task list endpoint without filters', () => {
    taskApi.getTasks()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/tasks', { params: undefined })
  })

  it('[normal] maps task detail endpoint', () => {
    taskApi.getTaskDetail(7)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/tasks/7')
  })

  it('[normal] maps create task endpoint', () => {
    const payload = { classId: 10, creatorId: 2, taskTitle: 'Task', taskType: 'HOMEWORK' }

    taskApi.createTask(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/tasks', payload, { skipGlobalErrorMessage: true })
  })

  it('[normal] maps update task endpoint', () => {
    taskApi.updateTask(7, { taskTitle: 'Updated' })

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/tasks/7', { taskTitle: 'Updated' }, { skipGlobalErrorMessage: true })
  })

  it('[normal] maps delete task endpoint', () => {
    taskApi.deleteTask(7)

    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/tasks/7', { skipGlobalErrorMessage: true })
  })

  it('[normal] maps submit task endpoint', () => {
    const payload = { studentId: 5, submitText: 'answer' }

    taskApi.submitTask(7, payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/tasks/7/submissions', payload)
  })

  it('[normal] maps grade submission endpoint', () => {
    const payload = { score: 90, teacherComment: 'good', gradedBy: 2 }

    taskApi.gradeSubmission(8, payload)

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/submissions/8/grade', payload, { skipGlobalErrorMessage: true })
  })

  it('[normal] maps question list endpoint with filters', () => {
    questionApi.getQuestions({ classId: 10, questionType: 'SINGLE', difficulty: 'EASY', page: 1, pageSize: 10 })

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/questions', { params: { classId: 10, questionType: 'SINGLE', difficulty: 'EASY', page: 1, pageSize: 10 } })
  })

  it('[boundary] maps question list endpoint without filters', () => {
    questionApi.getQuestions()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/questions', { params: undefined })
  })

  it('[normal] maps question detail endpoint', () => {
    questionApi.getQuestion(3)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/questions/3')
  })

  it('[normal] maps create question endpoint', () => {
    const payload = { classId: 10, questionType: 'SINGLE', stem: '1+1', difficulty: 'EASY', score: 5, createdBy: 2 }

    questionApi.createQuestion(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/questions', payload)
  })

  it('[normal] maps update question endpoint', () => {
    questionApi.updateQuestion(3, { stem: '2+2' })

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/questions/3', { stem: '2+2' })
  })

  it('[normal] maps delete question endpoint', () => {
    questionApi.deleteQuestion(3)

    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/questions/3')
  })

  it('[normal] maps exam paper by task endpoint', () => {
    examApi.getExamPaperByTask(1)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/tasks/1/exam-paper')
  })

  it('[normal] maps exam submit endpoint', () => {
    const payload = { taskId: 1, studentId: 2, answers: [{ questionId: 3, answer: 'A' }] }

    examApi.submitExamPaper(9, payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/exam-papers/9/attempts', payload)
  })

  it('[normal] maps paper list endpoint', () => {
    paperApi.getPapers({ classId: 10 })

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/papers', { params: { classId: 10 } })
  })

  it('[boundary] maps paper list endpoint without filters', () => {
    paperApi.getPapers()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/papers', { params: undefined })
  })

  it('[normal] maps create paper endpoint', () => {
    const payload = { classId: 10, paperTitle: 'Paper', totalScore: 100, questions: [{ id: 1 }], createdBy: 2 }

    paperApi.createPaper(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/papers', payload)
  })

  it('[normal] maps delete paper endpoint', () => {
    paperApi.deletePaper(9)

    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/papers/9')
  })

  it('[normal] maps knowledge graph endpoint with course id', () => {
    knowledgeApi.getKnowledgeGraph(10)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/knowledge/graph', { params: { courseId: 10 } })
  })

  it('[boundary] maps knowledge graph endpoint without course id', () => {
    knowledgeApi.getKnowledgeGraph()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/knowledge/graph', { params: undefined })
  })

  it('[normal] maps create knowledge node endpoint', () => {
    const payload = { courseId: 10, nodeName: 'Node', difficulty: 'EASY', level: 1 }

    knowledgeApi.createKnowledgeNode(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/knowledge/nodes', payload)
  })

  it('[normal] maps update knowledge node endpoint', () => {
    knowledgeApi.updateKnowledgeNode(1, { nodeName: 'Updated' })

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/knowledge/nodes/1', { nodeName: 'Updated' })
  })

  it('[normal] maps delete knowledge node endpoint', () => {
    knowledgeApi.deleteKnowledgeNode(1)

    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/knowledge/nodes/1')
  })

  it('[normal] maps create knowledge edge endpoint', () => {
    const payload = { sourceNodeId: 1, targetNodeId: 2, relationType: 'RELATED', weight: 1 }

    knowledgeApi.createKnowledgeEdge(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/knowledge/edges', payload)
  })

  it('[normal] maps update knowledge edge endpoint', () => {
    knowledgeApi.updateKnowledgeEdge(9, { weight: 2 })

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/knowledge/edges/9', { weight: 2 })
  })

  it('[normal] maps delete knowledge edge endpoint', () => {
    knowledgeApi.deleteKnowledgeEdge(9)

    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/knowledge/edges/9')
  })

  it('[normal] maps teacher courses endpoint', () => {
    knowledgeApi.getTeacherCourses()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/knowledge/courses')
  })

  it('[normal] maps ai knowledge graph draft endpoint', () => {
    knowledgeApi.generateKnowledgeGraphDraft(10)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/ai/knowledge-graph-draft', { courseId: 10 }, { timeout: 195000, skipGlobalErrorMessage: true })
  })

  it('[normal] maps grade list endpoint', () => {
    gradeApi.getGrades({ classId: 1, studentId: 2, page: 1, pageSize: 10 })

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/grades', { params: { classId: 1, studentId: 2, page: 1, pageSize: 10 } })
  })

  it('[normal] maps grade summary endpoint', () => {
    gradeApi.getGradeSummary(1)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/grades/summary', { params: { classId: 1 } })
  })

  it('[normal] maps send message endpoint', () => {
    messageApi.sendMessage({ receiverId: 2, content: 'hi' })

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/messages', { receiverId: 2, content: 'hi' })
  })

  it('[normal] maps conversations endpoint', () => {
    messageApi.getConversations()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/messages')
  })

  it('[normal] maps conversation detail endpoint', () => {
    messageApi.getConversation(2)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/messages/conversation/2')
  })

  it('[normal] maps message read endpoint', () => {
    messageApi.markMessageAsRead(3)

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/messages/3/read')
  })

  it('[normal] maps conversation read-all endpoint', () => {
    messageApi.markConversationAsRead(2)

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/messages/conversation/2/read-all')
  })

  it('[normal] maps notifications endpoint', () => {
    notificationApi.getNotifications()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/notifications')
  })

  it('[normal] maps unread count endpoint', () => {
    notificationApi.getUnreadCount()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/notifications/unread-count')
  })

  it('[normal] maps create notification endpoint', () => {
    const payload = { userId: 1, title: 'Notice', content: 'body' }

    notificationApi.createNotification(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/notifications', payload)
  })

  it('[normal] maps notification read endpoint', () => {
    notificationApi.markNotificationAsRead(4)

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/notifications/4/read')
  })

  it('[normal] maps notification read-all endpoint', () => {
    notificationApi.markAllNotificationsAsRead()

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/notifications/read-all')
  })

  it('[normal] maps student courses endpoint', () => {
    studentApi.getMyCourses()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/courses')
  })

  it('[normal] maps student course outline endpoint', () => {
    studentApi.getCourseOutline(10)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/courses/10/outline')
  })

  it('[normal] maps student resource detail endpoint', () => {
    studentApi.getResourceDetail(10, 20)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/courses/10/resources/20')
  })

  it('[normal] maps student report endpoint', () => {
    studentApi.getStudentReport()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/report')
  })

  it('[normal] maps continue learning endpoint', () => {
    studentApi.getContinueLearning()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/continue-learning')
  })

  it('[normal] maps student reminders endpoint', () => {
    studentApi.getStudentReminders()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/reminders')
  })

  it('[normal] maps student contacts endpoint', () => {
    studentApi.getStudentContacts()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/contacts')
  })

  it('[normal] maps weekly overview endpoint', () => {
    studentApi.getWeeklyOverview()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/weekly-overview')
  })

  it('[normal] maps teacher dashboard overview endpoint', () => {
    dashboardApi.getDashboardOverview()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/dashboard/overview')
  })

  it('[normal] maps teacher class stats endpoint', () => {
    teacherGradeApi.getTeacherClassStats()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/grades/class-stats')
  })

  it('[normal] maps teacher student stats endpoint without class id', () => {
    teacherGradeApi.getTeacherStudentStats()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/grades/student-stats', { params: undefined })
  })

  it('[normal] maps teacher student stats endpoint with class id', () => {
    teacherGradeApi.getTeacherStudentStats(10)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/grades/student-stats', { params: { classId: 10 } })
  })

  it('[normal] maps teacher course stats endpoint', () => {
    teacherGradeApi.getTeacherCourseStats()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/grades/course-stats')
  })

  it('[normal] maps create teacher student endpoint', () => {
    const payload = { name: 'Alice', studentNo: 's001' }

    teacherStudentApi.createTeacherStudent(payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/teacher/students', payload)
  })

  it('[normal] maps teacher students endpoint with keyword', () => {
    teacherStudentApi.getTeacherStudents({ keyword: 'alice' })

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students', { params: { keyword: 'alice' } })
  })

  it('[normal] maps teacher student detail endpoint', () => {
    teacherStudentApi.getTeacherStudent(5)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students/5')
  })

  it('[normal] maps update teacher student endpoint', () => {
    teacherStudentApi.updateTeacherStudent(5, { name: 'Alice Updated' })

    expect(requestMock.put).toHaveBeenLastCalledWith('/api/teacher/students/5', { name: 'Alice Updated' })
  })

  it('[normal] maps delete teacher student endpoint', () => {
    teacherStudentApi.deleteTeacherStudent(5)

    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/teacher/students/5')
  })

  it('[boundary] maps teacher student search with default keyword', () => {
    teacherStudentApi.searchAllStudents()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students/search-all', { params: { keyword: '' } })
  })

  it('[normal] maps videos endpoint without class id', () => {
    videoApi.getVideos()

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/videos', { params: undefined })
  })

  it('[normal] maps videos endpoint with class id', () => {
    videoApi.getVideos(10)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/videos', { params: { classId: 10 } })
  })

  it('[normal] maps video detail endpoint', () => {
    videoApi.getVideoDetail(3)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/videos/3')
  })

  it('[normal] maps video progress endpoint', () => {
    videoApi.getVideoProgress(3)

    expect(requestMock.get).toHaveBeenLastCalledWith('/api/videos/3/progress')
  })

  it('[normal] maps video log endpoint', () => {
    const payload = { studentId: 1, playStartSecond: 0, playEndSecond: 30, watchedSeconds: 30, actionType: 'PLAY' }

    videoApi.createVideoLog(3, payload)

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/videos/3/logs', payload)
  })

  it('[normal] maps ai chat endpoint', () => {
    aiApi.aiChat('hello', 'ctx')

    expect(requestMock.post).toHaveBeenLastCalledWith('/api/ai/chat', { message: 'hello', context: 'ctx' }, {timeout: 195000})
  })

  it('[exception] rejects failed ai stream response', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, body: null }))

    await expect(aiApi.aiChatStream('hello', vi.fn())).rejects.toThrow()
  })
})
