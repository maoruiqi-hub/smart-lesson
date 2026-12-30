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
import * as classApi from '../src/api/classes'
import * as courseApi from '../src/api/courses'
import * as examApi from '../src/api/exams'
import * as gradeApi from '../src/api/grades'
import * as knowledgeApi from '../src/api/knowledge'
import * as messageApi from '../src/api/messages'
import * as notificationApi from '../src/api/notifications'
import * as paperApi from '../src/api/papers'
import * as questionApi from '../src/api/questions'
import * as studentApi from '../src/api/student'
import * as taskApi from '../src/api/tasks'
import * as dashboardApi from '../src/api/teacherDashboard'
import * as teacherGradeApi from '../src/api/teacherGrades'
import * as teacherStudentApi from '../src/api/teacherStudents'
import * as videoApi from '../src/api/videos'

describe('remaining api wrappers', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    sessionStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('keeps roster pages and file operations scoped to the selected semester and class', async () => {
    const scope = { classId: 35, semester: '2026 秋季' }
    const student = { ...scope, id: 20, className: '实验班' }
    const other = { ...student, classId: 21, semester: '2026 春季' }
    const second = { ...student, id: 23 }
    requestMock.get.mockResolvedValueOnce({ data: { total: 3, records: [student, other] } })
      .mockResolvedValueOnce({ data: { total: 3, records: [second] } })
    await expect(teacherStudentApi.getTeachingRoster(scope)).resolves.toEqual([student, second])
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students', { params: { ...scope, page: 2, pageSize: 500 } })
    teacherStudentApi.exportTeacherStudents(scope)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students/export', { params: scope, responseType: 'blob' })
    const file = new File(['姓名,学号'], 'students.csv')
    teacherStudentApi.importTeacherStudents(file, scope.classId)
    const [url, body] = requestMock.post.mock.calls.at(-1)!
    expect(url).toBe('/api/teacher/students/import')
    expect(body.get('file')).toBe(file)
    expect(body.get('classId')).toBe('35')
  })

  it('maps class and course endpoints', () => {
    classApi.getClasses({ page: 2, pageSize: 20, semester: '2026', status: 'OPEN' })
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/classes', {
      params: { page: 2, pageSize: 20, semester: '2026', status: 'OPEN' },
    })

    classApi.getClassDetail(10)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/classes/10')

    classApi.getClassStudents(10, { keyword: 'alice' })
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/classes/10/students', {
      params: { keyword: 'alice' },
    })

    classApi.joinClass(10, 5)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/classes/10/students', { studentId: 5 })

    classApi.removeClassStudent(10, 5)
    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/classes/10/students/5')

    classApi.joinByInviteCode('ABC123')
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/classes/join', { inviteCode: 'ABC123' })

    classApi.getStudentClasses()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/classes/student')

    const createPayload = { className: 'Class A', semester: '2026' }
    classApi.createClass(createPayload)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/classes', createPayload, { skipGlobalErrorMessage: true })

    const updatePayload = { className: 'Class B' }
    classApi.updateClass(10, updatePayload)
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/classes/10', updatePayload, { skipGlobalErrorMessage: true })

    classApi.deleteClass(10)
    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/classes/10', { skipGlobalErrorMessage: true })

    classApi.getImportedClasses()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/classes/imported')

    classApi.archiveClass(10)
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/classes/10/archive')
    classApi.joinFoundationClassStudents(10, 301)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/classes/10/foundation-classes/301/students')
    classApi.joinFoundationStudent(10, 22)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/classes/10/students', { foundationStudentId: 22 })

    courseApi.getCourse()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/course')
    courseApi.saveCatalog(2, [])
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/course/chapters', { revision: 2, nodes: [] })

    classApi.searchAllStudents()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students/search-all', {
      params: { keyword: '' },
    })

    classApi.searchAllStudents('alice')
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students/search-all', {
      params: { keyword: 'alice' },
    })

    const file = new File(['outline'], 'outline.xlsx')
    courseApi.generateCourseCatalogDraft(700, file)
    const [url, body, config] = requestMock.post.mock.calls.at(-1)!
    expect(url).toBe('/api/ai/course-catalog-draft')
    expect((body as FormData).get('file')).toBe(file)
    expect((body as FormData).get('courseId')).toBe('700')
    expect(config).toMatchObject({ headers: { 'Content-Type': 'multipart/form-data' }, timeout: 195000, skipGlobalErrorMessage: true })
  })

  it('maps learning task, exam, paper and question endpoints', () => {
    examApi.getExamPaperByTask(1)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/tasks/1/exam-paper')

    const examPayload = { taskId: 1, studentId: 2, answers: [{ questionId: 3, answer: 'A' }] }
    examApi.submitExamPaper(9, examPayload)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/exam-papers/9/attempts', examPayload)

    taskApi.getTasks({ classId: 10, taskType: 'HOMEWORK', status: 'PUBLISHED' })
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/tasks', {
      params: { classId: 10, taskType: 'HOMEWORK', status: 'PUBLISHED' },
    })

    taskApi.getTaskDetail(7)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/tasks/7')

    const createTaskPayload = { classId: 10, creatorId: 2, taskTitle: 'Task', taskType: 'HOMEWORK' }
    taskApi.createTask(createTaskPayload)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/tasks', createTaskPayload, { skipGlobalErrorMessage: true })

    const updateTaskPayload = { taskTitle: 'Updated' }
    taskApi.updateTask(7, updateTaskPayload)
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/tasks/7', updateTaskPayload, { skipGlobalErrorMessage: true })

    taskApi.deleteTask(7)
    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/tasks/7', { skipGlobalErrorMessage: true })

    const submitPayload = { studentId: 5, submitText: 'answer' }
    taskApi.submitTask(7, submitPayload)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/tasks/7/submissions', submitPayload)

    const gradePayload = { score: 90, teacherComment: 'good', gradedBy: 2 }
    taskApi.gradeSubmission(8, gradePayload)
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/submissions/8/grade', gradePayload, { skipGlobalErrorMessage: true })

    paperApi.getPapers({ classId: 10 })
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/papers', { params: { classId: 10 } })

    const paperPayload = {
      classId: 10,
      paperTitle: 'Paper',
      totalScore: 100,
      questions: [{ id: 1 }],
      createdBy: 2,
    }
    paperApi.createPaper(paperPayload)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/papers', paperPayload)

    paperApi.deletePaper(9)
    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/papers/9')

    questionApi.getQuestions({ classId: 10, difficulty: 'EASY' })
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/questions', {
      params: { classId: 10, difficulty: 'EASY' },
    })

    questionApi.getQuestion(3)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/questions/3')

    const questionPayload = {
      classId: 10,
      questionType: 'SINGLE',
      stem: '1+1',
      difficulty: 'EASY',
      score: 5,
      createdBy: 2,
    }
    questionApi.createQuestion(questionPayload)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/questions', questionPayload)

    const updateQuestionPayload = { stem: '2+2' }
    questionApi.updateQuestion(3, updateQuestionPayload)
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/questions/3', updateQuestionPayload)

    questionApi.deleteQuestion(3)
    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/questions/3')
  })

  it('maps knowledge graph, grade, message and notification endpoints', () => {
    knowledgeApi.getKnowledgeGraph()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/knowledge/graph', { params: undefined })

    knowledgeApi.getKnowledgeGraph(10)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/knowledge/graph', { params: { courseId: 10 } })

    const nodePayload = { courseId: 10, nodeName: 'Node', difficulty: 'EASY', level: 1 }
    knowledgeApi.createKnowledgeNode(nodePayload)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/knowledge/nodes', nodePayload)

    knowledgeApi.updateKnowledgeNode(1, { nodeName: 'Updated' })
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/knowledge/nodes/1', { nodeName: 'Updated' })

    knowledgeApi.deleteKnowledgeNode(1)
    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/knowledge/nodes/1')

    const edgePayload = { sourceNodeId: 1, targetNodeId: 2, relationType: 'RELATED' }
    knowledgeApi.createKnowledgeEdge(edgePayload)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/knowledge/edges', edgePayload)

    knowledgeApi.updateKnowledgeEdge(9, { weight: 2 })
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/knowledge/edges/9', { weight: 2 })

    knowledgeApi.deleteKnowledgeEdge(9)
    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/knowledge/edges/9')

    knowledgeApi.getTeacherCourses()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/knowledge/courses')

    knowledgeApi.generateKnowledgeGraphDraft(10)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/ai/knowledge-graph-draft', { courseId: 10 }, { timeout: 195000, skipGlobalErrorMessage: true })

    gradeApi.getGrades({ classId: 1, studentId: 2 })
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/grades', { params: { classId: 1, studentId: 2 } })

    gradeApi.getGradeSummary(1)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/grades/summary', { params: { classId: 1 } })

    messageApi.sendMessage({ receiverId: 2, content: 'hi' })
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/messages', { receiverId: 2, content: 'hi' })

    messageApi.getConversations()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/messages')

    messageApi.getConversation(2)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/messages/conversation/2')

    messageApi.markMessageAsRead(3)
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/messages/3/read')

    messageApi.markConversationAsRead(2)
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/messages/conversation/2/read-all')

    notificationApi.getNotifications()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/notifications')

    notificationApi.getUnreadCount()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/notifications/unread-count')

    const notificationPayload = { userId: 1, title: 'Notice', content: 'body' }
    notificationApi.createNotification(notificationPayload)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/notifications', notificationPayload)

    notificationApi.markNotificationAsRead(4)
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/notifications/4/read')

    notificationApi.markAllNotificationsAsRead()
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/notifications/read-all')
  })

  it('maps student, teacher and video endpoints', () => {
    studentApi.getMyCourses()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/courses')

    studentApi.getCourseOutline(10)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/courses/10/outline')

    studentApi.getResourceDetail(10, 20)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/courses/10/resources/20')

    studentApi.getStudentReport()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/report')

    studentApi.getContinueLearning()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/continue-learning')

    studentApi.getStudentReminders()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/reminders')

    studentApi.getStudentContacts()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/contacts')

    studentApi.getWeeklyOverview()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/student/weekly-overview')

    dashboardApi.getDashboardOverview()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/dashboard/overview')

    teacherGradeApi.getTeacherClassStats()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/grades/class-stats')

    teacherGradeApi.getTeacherStudentStats()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/grades/student-stats', { params: undefined })

    teacherGradeApi.getTeacherStudentStats(10)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/grades/student-stats', { params: { classId: 10 } })

    teacherGradeApi.getTeacherCourseStats()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/grades/course-stats')

    const createStudentPayload = { name: 'Alice', studentNo: 's001' }
    teacherStudentApi.createTeacherStudent(createStudentPayload)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/teacher/students', createStudentPayload)

    teacherStudentApi.getTeacherStudents({ keyword: 'alice' })
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students', { params: { keyword: 'alice' } })

    teacherStudentApi.getTeacherStudent(5)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students/5')

    const updateStudentPayload = { name: 'Alice Updated' }
    teacherStudentApi.updateTeacherStudent(5, updateStudentPayload)
    expect(requestMock.put).toHaveBeenLastCalledWith('/api/teacher/students/5', updateStudentPayload)

    teacherStudentApi.deleteTeacherStudent(5)
    expect(requestMock.delete).toHaveBeenLastCalledWith('/api/teacher/students/5')

    teacherStudentApi.searchAllStudents()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students/search-all', { params: { keyword: '' } })

    teacherStudentApi.searchAllStudents('alice')
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/teacher/students/search-all', { params: { keyword: 'alice' } })

    videoApi.getVideos()
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/videos', { params: undefined })

    videoApi.getVideos(10)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/videos', { params: { classId: 10 } })

    videoApi.getVideoDetail(3)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/videos/3')

    videoApi.getVideoProgress(3)
    expect(requestMock.get).toHaveBeenLastCalledWith('/api/videos/3/progress')

    const logPayload = {
      studentId: 1,
      playStartSecond: 0,
      playEndSecond: 30,
      watchedSeconds: 30,
      actionType: 'PLAY',
    }
    videoApi.createVideoLog(3, logPayload)
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/videos/3/logs', logPayload)
  })

  it('streams ai responses and maps chat endpoint', async () => {
    aiApi.aiChat('hello', 'ctx')
    expect(requestMock.post).toHaveBeenLastCalledWith('/api/ai/chat', { message: 'hello', context: 'ctx' }, {timeout: 195000})

    const encoder = new TextEncoder()
    const stream = new ReadableStream<Uint8Array>({
      start(controller) {
        controller.enqueue(encoder.encode('data: first\n\n'))
        controller.enqueue(encoder.encode('data: second\n\n'))
        controller.enqueue(encoder.encode('data: tail\n\nevent:done\ndata:[DONE]'))
        controller.close()
      },
    })
    const fetchMock = vi.fn().mockResolvedValue({ ok: true, body: stream, headers: new Headers({'content-type':'text/event-stream'}) })
    vi.stubGlobal('fetch', fetchMock)
    const { authState }=await import('../src/stores/authStorage')
    localStorage.setItem('token', 'token-1')
    authState.token='token-1'
    const chunks: string[] = []

    await aiApi.aiChatStream('hello', (chunk) => chunks.push(chunk), 'ctx')

    expect(chunks).toEqual(['first', 'second', 'tail'])
    expect(fetchMock).toHaveBeenCalledWith('/api/ai/chat/stream', expect.objectContaining({
      method: 'POST',
      headers: expect.objectContaining({ Authorization: 'Bearer token-1' }),
      body: JSON.stringify({ message: 'hello', context: 'ctx' }),
    }))
  })

  it('rejects failed ai stream responses', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, body: null }))

    await expect(aiApi.aiChatStream('hello', vi.fn())).rejects.toThrow()
  })
})
