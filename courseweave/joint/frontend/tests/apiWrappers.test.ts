import { beforeEach, describe, expect, it, vi } from 'vitest'

const requestMock = vi.hoisted(() => ({
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
  delete: vi.fn(),
}))

vi.mock('../src/api/request', () => ({
  default: requestMock,
}))

import * as authApi from '../src/api/auth'
import * as qaApi from '../src/api/qa'
import * as resourceApi from '../src/api/resources'

describe('auth api wrappers', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('maps auth operations to backend endpoints', () => {
    const loginPayload = { username: 'alice', password: 'pw' }
    authApi.login(loginPayload)
    expect(requestMock.post).toHaveBeenCalledWith('/api/auth/login', loginPayload)

    const registerPayload = {
      userType: 'STUDENT' as const,
      school: 'NEU',
      studentNo: 's001',
      email: 'alice@example.com',
      code: '482910',
      password: 'pw',
      confirmPassword: 'pw',
    }
    authApi.register(registerPayload)
    expect(requestMock.post).toHaveBeenCalledWith('/api/auth/register', registerPayload)

    authApi.sendVerificationCode({ email: 'alice@example.com', purpose: 'REGISTER' })
    expect(requestMock.post).toHaveBeenCalledWith(
      '/api/auth/verification-code',
      { email: 'alice@example.com', purpose: 'REGISTER' },
    )

    authApi.resetPassword({
      email: 'alice@example.com',
      code: '482910',
      password: 'new',
      confirmPassword: 'new',
    })
    expect(requestMock.post).toHaveBeenCalledWith('/api/auth/reset-password', {
      email: 'alice@example.com',
      code: '482910',
      password: 'new',
      confirmPassword: 'new',
    })

    authApi.getMe()
    expect(requestMock.get).toHaveBeenCalledWith('/api/auth/me')

    const passwordPayload = { oldPassword: 'old', newPassword: 'new', confirmPassword: 'new' }
    authApi.changePassword(passwordPayload)
    expect(requestMock.put).toHaveBeenCalledWith('/api/auth/users/me/password', passwordPayload)

    const profilePayload = { realName: 'Alice', email: 'alice@example.com' }
    authApi.updateProfile(profilePayload)
    expect(requestMock.put).toHaveBeenCalledWith('/api/auth/users/me', profilePayload)
  })
})

describe('qa api wrappers', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('maps question and meeting operations to backend endpoints', () => {
    qaApi.createQaQuestion({ classId: 10, title: 'Question', content: 'Content' })
    expect(requestMock.post).toHaveBeenCalledWith(
      '/api/qa/questions',
      { classId: 10, title: 'Question', content: 'Content' },
    )

    qaApi.getStudentQaQuestions()
    expect(requestMock.get).toHaveBeenCalledWith('/api/qa/questions/student')

    qaApi.getTeacherQaQuestions({ status: 'OPEN' })
    expect(requestMock.get).toHaveBeenCalledWith('/api/qa/questions/teacher', { params: { status: 'OPEN' } })

    qaApi.getQaQuestionDetail(20)
    expect(requestMock.get).toHaveBeenCalledWith('/api/qa/questions/20')

    qaApi.sendQaMessage(20, 'answer')
    expect(requestMock.post).toHaveBeenCalledWith('/api/qa/questions/20/messages', { content: 'answer' })

    qaApi.updateQaQuestionStatus(20, 'COMPLETED')
    expect(requestMock.put).toHaveBeenCalledWith('/api/qa/questions/20/status', { status: 'COMPLETED' })

    const meetingPayload = { topic: 'Topic', description: 'Desc', scheduledAt: '2026-07-02T10:00:00' }
    qaApi.createQaMeeting(20, meetingPayload)
    expect(requestMock.post).toHaveBeenCalledWith('/api/qa/questions/20/meetings', meetingPayload)

    qaApi.getStudentQaMeetings()
    expect(requestMock.get).toHaveBeenCalledWith('/api/qa/meetings/student')

    qaApi.getTeacherQaMeetings()
    expect(requestMock.get).toHaveBeenCalledWith('/api/qa/meetings/teacher')

    qaApi.getQaMeetingDetail(30)
    expect(requestMock.get).toHaveBeenCalledWith('/api/qa/meetings/30')

    qaApi.startQaMeeting(30)
    expect(requestMock.put).toHaveBeenCalledWith('/api/qa/meetings/30/start')

    qaApi.endQaMeeting(30)
    expect(requestMock.put).toHaveBeenCalledWith('/api/qa/meetings/30/end')

    qaApi.deleteQaMeeting(30)
    expect(requestMock.delete).toHaveBeenCalledWith('/api/qa/meetings/30')
  })
})

describe('resource api wrappers', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('maps resource query and mutation operations', () => {
    resourceApi.getResources({ page: 2, pageSize: 20, classId: 10 })
    expect(requestMock.get).toHaveBeenCalledWith('/api/resources', {
      params: { page: 2, pageSize: 20, classId: 10 },
    })

    resourceApi.getResourceDetail(99)
    expect(requestMock.get).toHaveBeenCalledWith('/api/resources/99')

    resourceApi.createVideoLog({
      resourceId: 99,
      studentId: 1,
      playStartSecond: 0,
      playEndSecond: 60,
      watchedSeconds: 60,
      actionType: 'PLAY',
    })
    expect(requestMock.post).toHaveBeenCalledWith('/api/video-logs', {
      resourceId: 99,
      studentId: 1,
      playStartSecond: 0,
      playEndSecond: 60,
      watchedSeconds: 60,
      actionType: 'PLAY',
    }, { skipGlobalErrorMessage: true })

    const updatePayload = { resourceTitle: 'Updated', downloadEnabled: false }
    resourceApi.updateResource(99, updatePayload)
    expect(requestMock.put).toHaveBeenCalledWith('/api/resources/99', updatePayload, {
      skipGlobalErrorMessage: true,
    })

    resourceApi.deleteResource(99)
    expect(requestMock.delete).toHaveBeenCalledWith('/api/resources/99', {
      skipGlobalErrorMessage: true,
    })
  })

  it('builds multipart payloads for file operations', () => {
    const file = new File(['content'], 'lesson.pdf', { type: 'application/pdf' })

    resourceApi.createResource({
      classId: 10,
      uploaderId: 2,
      resourceTitle: 'Lesson',
      resourceType: 'PDF',
      file,
      durationSeconds: 120,
      knowledgeNodeIds: [1, 2],
      downloadEnabled: false,
    })
    let [url, body] = requestMock.post.mock.calls.at(-1)!
    expect(url).toBe('/api/resources')
    expect(body).toBeInstanceOf(FormData)
    expect((body as FormData).get('classId')).toBe('10')
    expect((body as FormData).get('uploaderId')).toBe('2')
    expect((body as FormData).get('resourceTitle')).toBe('Lesson')
    expect((body as FormData).get('resourceType')).toBe('PDF')
    expect((body as FormData).get('file')).toBe(file)
    expect((body as FormData).get('durationSeconds')).toBe('120')
    expect((body as FormData).getAll('knowledgeNodeIds')).toEqual(['1', '2'])
    expect((body as FormData).get('downloadEnabled')).toBe('false')

    resourceApi.createResource({
      classId: 10,
      uploaderId: 2,
      resourceTitle: 'Required only',
      resourceType: 'PDF',
      file,
    })
    ;[url, body] = requestMock.post.mock.calls.at(-1)!
    expect(url).toBe('/api/resources')
    expect((body as FormData).get('durationSeconds')).toBeNull()
    expect((body as FormData).getAll('knowledgeNodeIds')).toEqual([])
    expect((body as FormData).get('downloadEnabled')).toBeNull()

    resourceApi.uploadFile(file)
    ;[url, body] = requestMock.post.mock.calls.at(-1)!
    expect(url).toBe('/api/files/upload')
    expect((body as FormData).get('file')).toBe(file)

    resourceApi.uploadAndCreateResource({
      file,
      classId: 10,
      uploaderId: 2,
      resourceTitle: 'Lesson',
      resourceType: 'PDF',
      durationSeconds: 120,
      downloadEnabled: true,
    })
    const [uploadUrl, uploadBody, config] = requestMock.post.mock.calls.at(-1)!
    expect(uploadUrl).toBe('/api/resources/upload')
    expect((uploadBody as FormData).get('file')).toBe(file)
    expect((uploadBody as FormData).get('durationSeconds')).toBe('120')
    expect((uploadBody as FormData).get('downloadEnabled')).toBe('true')
    expect(config).toEqual({ skipGlobalErrorMessage: true })

    resourceApi.uploadAndCreateResource({
      file,
      classId: 10,
      uploaderId: 2,
      resourceTitle: 'Required only',
      resourceType: 'PDF',
    })
    const [requiredOnlyUrl, requiredOnlyBody, requiredOnlyConfig] = requestMock.post.mock.calls.at(-1)!
    expect(requiredOnlyUrl).toBe('/api/resources/upload')
    expect((requiredOnlyBody as FormData).get('durationSeconds')).toBeNull()
    expect((requiredOnlyBody as FormData).get('downloadEnabled')).toBeNull()
    expect(requiredOnlyConfig).toEqual({ skipGlobalErrorMessage: true })
  })
})
