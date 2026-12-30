import { beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive, computed } from 'vue'

const camp = vi.hoisted(() => ({ enabled: false, post: vi.fn(), logout: vi.fn() }))
const auth = vi.hoisted(() => ({ token: 'token-1', expire: vi.fn() }))

vi.mock('../src/api/camp', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/api/camp')>()
  return {
    ...actual,
    isCampEnabled: () => camp.enabled,
    postCampSession: camp.post,
    logoutCampSession: camp.logout,
  }
})

vi.mock('../src/stores/authStorage', () => ({
  storedToken: () => auth.token,
  expireSession: auth.expire,
}))

vi.mock('../src/stores/studentClass', async () => {
  const scope = reactive({
    classes: [] as { id: number; status: string }[],
    classId: undefined as number | undefined,
    ready: true,
    failed: false,
  })
  return {
    studentScope: scope,
    currentClass: computed(() => scope.classes.find(c => c.id === scope.classId)),
    selectStudentClass: vi.fn((id: number) => { scope.classId = id }),
    refreshStudentClasses: vi.fn(),
  }
})

import { CampIntegrationError } from '../src/api/camp'
import { consumeLoginNotice } from '../src/stores/loginNotice'
import { studentScope, selectStudentClass, refreshStudentClasses, currentClass } from '../src/stores/studentClass'
import {
  campBridge,
  connectCamp,
  logoutCampBestEffort,
  resetCampBridge,
  returnToCamp,
  retryCampEntry,
  setCampReason,
  switchCampClass,
  syncCampReturn,
} from '../src/stores/campBridge'

const session = {
  userId: 700001,
  studentNo: '7701',
  name: '演示同学',
  role: 'student',
  courseCode: '1',
  courseName: 'Python 序列基础',
  classId: 700,
  courseId: 700,
}

const classA = { id: 700, status: 'OPEN' }
const classB = { id: 701, status: 'OPEN' }

function errorFor(status: number, kind: any) {
  return new CampIntegrationError(status, status, kind)
}

describe('camp bridge store', () => {
  beforeEach(() => {
    camp.enabled = true
    camp.post.mockReset()
    camp.logout.mockReset()
    auth.token = 'token-1'
    auth.expire.mockReset()
    sessionStorage.clear()
    vi.mocked(selectStudentClass).mockClear()
    vi.mocked(refreshStudentClasses).mockReset()
    Object.assign(studentScope, { classes: [], classId: undefined, ready: true, failed: false })
    resetCampBridge()
  })

  it('stays disabled when the camp URL is not configured', async () => {
    camp.enabled = false
    resetCampBridge()
    expect(campBridge.enabled).toBe(false)
    await expect(connectCamp(700)).resolves.toEqual({ ok: false, reason: 'disabled', message: '' })
    await expect(returnToCamp()).resolves.toEqual({ ok: false, reason: 'disabled', message: '' })
    await expect(logoutCampBestEffort()).resolves.toBe(true)
    expect(setCampReason('no-class')).toEqual({ ok: false, reason: 'disabled', message: '' })
    expect(camp.post).not.toHaveBeenCalled()
    expect(camp.logout).not.toHaveBeenCalled()
  })

  it('connects with the current token and class and records the returned session', async () => {
    camp.post.mockResolvedValue(session)
    campBridge.autoEnter = true

    await expect(connectCamp(700)).resolves.toEqual({ ok: true, session })

    expect(camp.post).toHaveBeenCalledWith('token-1', 700)
    expect(campBridge).toMatchObject({
      enabled: true, status: 'connected', reason: '', message: '', session, autoEnter: false,
    })
  })

  it('keeps WenShu logged in for binding and service errors', async () => {
    camp.post.mockRejectedValueOnce(errorFor(404, 'not_found'))
    const unbound = await connectCamp(700)
    expect(unbound).toMatchObject({ ok: false, reason: 'unbound' })
    expect((unbound as any).message).toContain('尚未绑定')
    expect(auth.expire).not.toHaveBeenCalled()

    camp.post.mockRejectedValueOnce(errorFor(403, 'forbidden'))
    await expect(connectCamp(700)).resolves.toMatchObject({ ok: false, reason: 'forbidden' })
    expect(auth.expire).not.toHaveBeenCalled()

    camp.post.mockRejectedValueOnce(errorFor(503, 'unavailable'))
    const offline = await connectCamp(700)
    expect(offline).toMatchObject({ ok: false, reason: 'unavailable' })
    expect((offline as any).message).toContain('暂时不可用')
    expect(auth.expire).not.toHaveBeenCalled()

    camp.post.mockRejectedValueOnce(new Error('socket closed'))
    await expect(connectCamp(700)).resolves.toMatchObject({ ok: false, reason: 'unavailable' })
    expect(auth.expire).not.toHaveBeenCalled()
    expect(campBridge.status).toBe('failed')
    expect(consumeLoginNotice()).toBe('')
  })

  it('clears WenShu auth only when the upstream explicitly reports an expired login', async () => {
    camp.post.mockRejectedValue(errorFor(401, 'unauthorized'))

    const result = await connectCamp(700, 'token-1')

    expect(result).toMatchObject({ ok: false, reason: 'unauthorized' })
    expect(auth.expire).toHaveBeenCalledWith('Bearer token-1')
    expect(consumeLoginNotice()).toContain('登录已失效')
    expect(campBridge.status).toBe('failed')
  })

  it('discards a late response after logout or account/class change', async () => {
    let finish!: (value: unknown) => void
    camp.post.mockReturnValueOnce(new Promise(resolve => { finish = resolve }))
    const pending = connectCamp(700)
    resetCampBridge()
    finish(session)
    await expect(pending).resolves.toEqual({ ok: false, reason: 'cancelled', message: '' })
    expect(campBridge.status).toBe('idle')
    expect(campBridge.session).toBeNull()
  })

  it('retries by refreshing classes and reports missing classes with readable reasons', async () => {
    Object.assign(studentScope, { ready: false, failed: true, classes: [], classId: undefined })
    vi.mocked(refreshStudentClasses).mockImplementation(async () => {
      Object.assign(studentScope, { ready: true, failed: false, classes: [classA], classId: 700 })
    })
    camp.post.mockResolvedValueOnce(session)
    await expect(retryCampEntry()).resolves.toEqual({ ok: true, session })
    expect(camp.post).toHaveBeenCalledWith('token-1', 700)

    Object.assign(studentScope, { ready: true, failed: false, classes: [], classId: undefined })
    const empty = await retryCampEntry()
    expect(empty).toMatchObject({ ok: false, reason: 'no-classes' })
    expect((empty as any).message).toContain('尚未加入教学班')

    Object.assign(studentScope, { classes: [classA, classB], classId: undefined })
    const unselected = await retryCampEntry()
    expect(unselected).toMatchObject({ ok: false, reason: 'no-class' })
    expect((unselected as any).message).toContain('请先选择教学班')

    Object.assign(studentScope, { ready: true, failed: true })
    vi.mocked(refreshStudentClasses).mockResolvedValueOnce(undefined)
    const failed = await retryCampEntry()
    expect(failed).toMatchObject({ ok: false, reason: 'classes-failed' })
    expect(camp.post).toHaveBeenCalledTimes(1)
  })

  it('re-exchanges the current class when returning to camp', async () => {
    Object.assign(studentScope, { classes: [classA, classB], classId: 701, ready: true, failed: false })
    expect(currentClass.value).toEqual(classB)
    camp.post.mockResolvedValueOnce({ ...session, classId: 701 })

    await expect(returnToCamp()).resolves.toMatchObject({ ok: true })
    expect(camp.post).toHaveBeenCalledWith('token-1', 701)
  })

  it('logs out the camp cookie best-effort and reports failure without throwing', async () => {
    camp.logout.mockResolvedValueOnce(undefined)
    campBridge.session = session
    campBridge.status = 'connected'
    await expect(logoutCampBestEffort()).resolves.toBe(true)
    expect(camp.logout).toHaveBeenCalledOnce()
    expect(campBridge.session).toBeNull()
    expect(campBridge.status).toBe('idle')

    camp.logout.mockRejectedValueOnce(new Error('offline'))
    await expect(logoutCampBestEffort()).resolves.toBe(false)
    expect(campBridge.session).toBeNull()
  })

  it('treats a camp return without classId as a plain workspace visit', async () => {
    Object.assign(studentScope, { classes: [classA, classB], classId: 700, ready: true, failed: false })

    await expect(syncCampReturn(undefined, 700)).resolves.toBeNull()
    expect(campBridge.reason).not.toBe('bad-request')
    expect(selectStudentClass).not.toHaveBeenCalled()
    expect(camp.logout).not.toHaveBeenCalled()
    expect(camp.post).not.toHaveBeenCalled()
  })

  it('applies camp return classes only when the class is selectable and rebinds on a real switch', async () => {
    Object.assign(studentScope, { classes: [classA, classB], classId: 700, ready: true, failed: false })

    await expect(syncCampReturn(999, 700)).resolves.toMatchObject({ ok: false, reason: 'bad-request' })
    expect(selectStudentClass).not.toHaveBeenCalled()
    expect(camp.logout).not.toHaveBeenCalled()

    await expect(syncCampReturn(700, 700)).resolves.toBeNull()
    expect(camp.logout).not.toHaveBeenCalled()
    expect(camp.post).not.toHaveBeenCalled()

    const order: string[] = []
    camp.logout.mockImplementationOnce(async () => { order.push('logout') })
    camp.post.mockImplementationOnce(async () => { order.push('connect'); return { ...session, classId: 701 } })
    vi.mocked(selectStudentClass).mockImplementationOnce((id: number) => {
      order.push('select')
      studentScope.classId = id
    })

    await expect(syncCampReturn(701, 700)).resolves.toMatchObject({ ok: true })
    expect(order).toEqual(['logout', 'select', 'connect'])
    expect(camp.post).toHaveBeenCalledWith('token-1', 701)
  })

  it('logs out the old camp session on class switch and clears auto entry on failure', async () => {
    Object.assign(studentScope, { classes: [classA, classB], classId: 700, ready: true, failed: false })

    await expect(switchCampClass(999, 700)).resolves.toMatchObject({ ok: false, reason: 'bad-request' })
    expect(camp.logout).not.toHaveBeenCalled()

    campBridge.autoEnter = true
    camp.post.mockRejectedValueOnce(errorFor(404, 'not_found'))
    await expect(switchCampClass(701, 700)).resolves.toMatchObject({ ok: false, reason: 'unbound' })
    expect(camp.logout).toHaveBeenCalledOnce()
    expect(studentScope.classId).toBe(701)
    expect(campBridge.autoEnter).toBe(false)

    camp.enabled = false
    await expect(switchCampClass(700, 701)).resolves.toBeNull()
    expect(studentScope.classId).toBe(700)
  })
})
