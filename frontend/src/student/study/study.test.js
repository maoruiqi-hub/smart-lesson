import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { routeLocationKey, routerKey } from 'vue-router'
import router from '../../router'
import { snapshot, backToRun, context, materialLink, pointLink, sendWork, reason } from './api'
import TowerStudyEntry from './TowerStudyEntry.vue'
import StudyMap from './StudyMap.vue'
import { positions, nearestRoom, roomFor, trailOptions } from './trailMap'
import { dateLabel, dueSoon, progress, segmentText } from './presentation'
import StudyShell from './StudyShell.vue'
import StudyMaterials from './StudyMaterials.vue'
import TaskBoard from './TaskBoard.vue'
import StudyPlayer from './StudyPlayer.vue'
import DrillPanel from './DrillPanel.vue'
import api, { getCourseResourcePreview, recordCourseResourceView, submitTask } from '../../api'

vi.mock('../../data/gameAssetManifest', () => ({
  gameBackgrounds: {},
  referenceTokenIcons: {},
  mapLegendIcons: {},
  characterSprites: {},
  enemySprites: {},
}))
vi.mock('../../api', () => ({
  default: { get: vi.fn(), post: vi.fn() },
  getStudentWrongQuestions: vi.fn(async () => ({ data: { code: 200, data: { wrongList: [] } } })),
  getCourseByCode: vi.fn(async () => ({ data: { code: 200, data: { courseName: '示例课' } } })),
  submitTask: vi.fn(),
  getCourseResourcePreview: vi.fn(async () => ({
    data: { code: 200, data: { previewType: 'video', previewUrl: '/api/resources/701/stream' } },
  })),
  getLessonDetail: vi.fn(async () => ({
    data: { code: 200, data: { courseCode: '1', resourceType: 'video', resourceUrl: 'resource/lesson.mp4' } },
  })),
  recordCourseResourceView: vi.fn(async () => ({ data: { code: 200 } })),
}))
const course = {
  params: { code: '1' },
  query: { kpId: '102', runId: 'R7', nodeId: 'N4', recId: 'rec-9', from: 'map' },
}
const ok = (data) => ({ data: { code: 200, data } })
const render = (component, route, props = {}) =>
  mount(component, {
    props,
    global: {
      provide: { [routeLocationKey]: route, [routerKey]: router },
      stubs: {
        RouterLink: {
          props: ['to'],
          template: '<a :href="to.name" :data-kp="to.query?.kpId" :data-run="to.query?.runId"><slot /></a>',
        },
      },
    },
  })
beforeEach(() => {
  vi.clearAllMocks()
  for (const key of ['localStorage', 'sessionStorage']) {
    const mem = new Map()
    vi.stubGlobal(key, {
      getItem: (k) => mem.get(k) || null,
      setItem: (k, v) => mem.set(k, v),
      removeItem: (k) => mem.delete(k),
    })
  }
  localStorage.setItem('user', JSON.stringify({ studentNo: '7701', role: 'student' }))
  api.get.mockResolvedValue(ok({ resources: [], tasks: [], nodes: [] }))
  api.post.mockResolvedValue(ok({ added: 1, uniqueSec: 30 }))
})

describe('B learning flow', () => {
  it('opens study from its own tower link and keeps only the matching course and run', async () => {
    const node = { runId: 'R7', nodeId: 'N4', kpId: '102', status: 'available' }
    const w = render(TowerStudyEntry, course, {
      course: '1',
      node,
      run: { courseCode: '1', runId: 'R7', nodes: [node] },
    })
    expect(w.get('.gate-main').attributes()).toMatchObject({
      href: 'KnowledgeGraph',
      'data-run': 'R7',
      'data-kp': '102',
    })
    expect(w.get('.gate-shortcuts').text()).toContain('资源中心')
    expect(w.get('.gate-shortcuts').text()).toContain('错题本')
    expect(w.text()).not.toContain('活动挑战')
    await w.setProps({ course: '2' })
    expect(w.get('.gate-main').attributes('data-run')).toBeUndefined()
    w.unmount()
  })
  it('renders partial snapshots without array errors or requests to a missing tower API', async () => {
    api.get.mockResolvedValueOnce(ok({ nodes: [{ kpId: 102, name: '切片' }], towerLookupAvailable: false }))
    const w = render(StudyMap, course)
    await flushPromises()
    expect(w.get('.point-detail').text()).toContain('未评估')
    expect(w.text()).toContain('资源服务暂不可用')
    expect(w.text()).toContain('任务服务暂不可用')
    expect(api.get.mock.calls.some(([path]) => path.includes('tower-run'))).toBe(false)
    w.unmount()
  })
  it('displays a retry action when the server omits the required graph or a resource id', async () => {
    for (const data of [null, {}, { nodes: [{ kpId: '102' }], resources: [{ title: 'bad' }] }]) {
      api.get.mockResolvedValueOnce(ok(data))
      const w = render(StudyMap, course)
      await flushPromises()
      expect(w.get('[role="alert"]').text()).toContain('学习数据格式不完整')
      expect(w.get('[role="alert"] button').text()).toContain('重新加载')
      w.unmount()
    }
  })
  it('normalises missing resource associations and missing task submission histories', async () => {
    api.get.mockResolvedValueOnce(
      ok({ nodes: [], resources: [{ id: 701 }], tasks: [{ taskNo: '502', state: 'returned' }] })
    )
    const record = await snapshot('1')
    expect(record.resources[0]).toMatchObject({ id: '701', kpIds: [], segments: [] })
    expect(record.tasks[0]).toMatchObject({ taskNo: '502', kpIds: [], records: [] })
  })
  it('validates the drill packet before rendering questions', async () => {
    api.get.mockResolvedValueOnce(ok(null))
    api.post.mockResolvedValueOnce(ok({ drillId: 'D1' }))
    const w = render(DrillPanel, course, {
      course: '1',
      point: { kpId: '102', name: '切片', canDrill: true },
    })
    await flushPromises()
    await w.get('button').trigger('click')
    await flushPromises()
    expect(w.get('[role="alert"]').text()).toContain('专项题目不完整')
    w.unmount()
  })
  it('resolves the actual resource, drill and return routes without arbitrary redirect targets', () => {
    const link = materialLink(
      course,
      { id: '701', kind: 'upload', segments: [{ kpId: '102', startSec: 120, endSec: 150 }] },
      '102'
    )
    expect(router.resolve(link).path).toBe('/course-resource/701/preview')
    expect(link.query).toMatchObject({
      startSec: '120',
      endSec: '150',
      runId: 'R7',
      nodeId: 'N4',
      recId: 'rec-9',
    })
    const training = pointLink(link, '102', true)
    expect(router.resolve(training).path).toBe('/knowledge-point/102')
    expect(training.query.mode).toBe('drill')
    const receipt = { ...course.query, courseCode: '1', attemptId: 'D9' }
    const returned = router.resolve(backToRun(training, receipt))
    expect(returned.path).toBe('/tower-map')
    expect(returned.query).toMatchObject({
      courseId: '1',
      kpId: '102',
      runId: 'R7',
      nodeId: 'N4',
      attemptId: 'D9',
    })
    expect(context({ params: { code: '1' }, query: { from: 'https://invalid.test', runId: 'R7' } })).toEqual({
      courseId: '1',
      from: 'graph',
    })
  })
  it('counts submitted and graded only once and preserves the actual point value', async () => {
    api.get.mockResolvedValueOnce(
      ok(
        ['submitted', 'graded', 'returned'].map((state, i) => ({
          taskNo: String(i),
          state,
          score: 20,
          taskType: 'quiz',
          records: [],
        }))
      )
    )
    const w = render(TaskBoard, { params: { courseCode: '1' }, query: {} })
    await flushPromises()
    expect(w.text()).toContain('2 / 3')
    expect(w.text()).toContain('满分 20 分')
    expect(w.text()).not.toContain('XP')
    expect(w.text()).toContain('已退回')
    w.unmount()
  })
  it('explains closed, overdue and exhausted attempts', () => {
    expect(reason({ status: 'closed', state: 'pending' })).toBe('已错过')
    expect(reason({ overdue: true, allowLate: 0 })).toContain('不允许')
    expect(reason({ attempts: 2, maxAttempts: 2 })).toContain('上限')
  })
  it.each(['upload', 'lesson'])('seeks %s after metadata and isolates log failures', async (kind) => {
    const upload = kind === 'upload'
    if (upload) recordCourseResourceView.mockRejectedValueOnce(new Error('offline'))
    const w = render(StudyPlayer, {
      params: upload ? { resourceId: '701' } : { lessonNo: '8' },
      query: { courseId: '1', startSec: '120', endSec: '150' },
    })
    await flushPromises()
    const v = w.get('video')
    Object.defineProperty(v.element, 'duration', { value: 180 })
    await v.trigger('loadedmetadata')
    expect(v.element.currentTime).toBe(120)
    await v.trigger('seeking')
    v.element.currentTime = 170
    await v.trigger('seeked')
    expect(api.post).not.toHaveBeenCalled()
    w.unmount()
  })
  it.each([1, 2])('displays the real receipt for %i correct', async (count) => {
    api.get.mockResolvedValueOnce(ok([]))
    const receipt = {
      studentNo: '7701',
      courseCode: '1',
      kpId: '102',
      runId: 'R7',
      nodeId: 'N4',
      attemptId: 'D9',
      correctCount: count,
      total: 3,
      results: [],
    }
    api.post
      .mockResolvedValueOnce(
        ok({
          drillId: 'd',
          questions: [1, 2, 3].map((id) => ({ questionId: String(id), stem: '试题', type: 'fill' })),
        })
      )
      .mockResolvedValueOnce(ok(receipt))
    const w = render(DrillPanel, course, { point: { kpId: '102' }, course: '1' })
    await w.find('button').trigger('click')
    await flushPromises()
    for (const field of w.findAll('input')) await field.setValue('2')
    await w.get('form').trigger('submit')
    await flushPromises()
    expect(w.text()).toContain(count === 2 ? '带凭证回到原关' : '回去重试')
    expect(w.text()).toContain('D9')
    expect(w.emitted('finished')).toHaveLength(1)
    w.unmount()
  })
  it('does not count time in a hidden tab and resumes at the visible position', async () => {
    let now = 0
    const clock = vi.spyOn(performance, 'now').mockImplementation(() => now)
    const hidden = vi.spyOn(document, 'hidden', 'get').mockReturnValue(false)
    const w = render(StudyPlayer, { params: { resourceId: '701' }, query: { courseId: '1' } })
    try {
      await flushPromises()
      const v = w.get('video')
      Object.defineProperties(v.element, { paused: { value: false }, readyState: { value: 4 } })
      v.element.currentTime = 120
      await v.trigger('playing')
      now = 5000
      v.element.currentTime = 125
      hidden.mockReturnValue(true)
      document.dispatchEvent(new Event('visibilitychange'))
      now = 25000
      v.element.currentTime = 145
      hidden.mockReturnValue(false)
      document.dispatchEvent(new Event('visibilitychange'))
      v.element.currentTime = 150
      now = 30000
      await v.trigger('pause')
      await flushPromises()
      const events = api.post.mock.calls.map(([, batch]) => batch.events[0])
      expect(events.map((e) => [e.fromSec, e.toSec, e.activeMs])).toEqual([
        [120, 125, 5000],
        [145, 150, 5000],
      ])
    } finally {
      w.unmount()
      hidden.mockRestore()
      clock.mockRestore()
    }
  })
  it('replays an offline batch with the same event id and stops after acknowledgement', async () => {
    api.post.mockRejectedValueOnce(new Error('offline'))
    const w = render(StudyPlayer, { params: { resourceId: '701' }, query: { courseId: '1' } })
    await flushPromises()
    w.get('a[target="_blank"]').element.addEventListener('click', (e) => e.preventDefault())
    await w.get('a[target="_blank"]').trigger('click')
    await flushPromises()
    expect(w.text()).toContain('进度暂未同步')
    window.dispatchEvent(new Event('online'))
    await flushPromises()
    window.dispatchEvent(new Event('online'))
    await flushPromises()
    expect(api.post).toHaveBeenCalledTimes(2)
    expect(api.post.mock.calls[1][1]).toEqual(api.post.mock.calls[0][1])
    expect(w.text()).not.toContain('进度暂未同步')
    w.unmount()
  })
  it('shows read-only cached points during an outage but keeps task access independent', async () => {
    sessionStorage.setItem(
      JSON.stringify(['map', '7701', '1']),
      JSON.stringify({ time: '10:32', nodes: [{ kpId: '102', name: '切片', state: 'weak' }], edges: [] })
    )
    api.get.mockRejectedValueOnce(new Error('offline'))
    const w = render(
      StudyMap,
      { params: { knowledgePointId: '102' }, query: { courseId: '1' } },
      { detail: true }
    )
    await flushPromises()
    expect(w.text()).toContain('10:32')
    expect(w.text()).toContain('切片')
    expect(w.text()).not.toContain('三题练习')
    expect(w.get('a[href="TaskList"]').text()).toBe('课程任务')
    w.unmount()
    api.get.mockResolvedValueOnce(ok([{ taskNo: '502', taskName: '报告', state: 'pending' }]))
    const board = render(TaskBoard, { params: { courseCode: '1' }, query: {} })
    await flushPromises()
    expect(api.get).toHaveBeenLastCalledWith('/api/student/study/tasks', { params: { courseCode: '1' } })
    expect(board.text()).toContain('报告')
    board.unmount()
  })
  it('keeps course navigation when the preview service is unavailable', async () => {
    getCourseResourcePreview.mockRejectedValueOnce(new Error('材料已下架'))
    const w = render(StudyPlayer, { params: { resourceId: '701' }, query: { courseId: '1' } })
    await flushPromises()
    expect(w.text()).toContain('材料已下架')
    expect(w.get('a[href="TaskList"]').text()).toBe('课程任务')
    expect(w.find('video').exists()).toBe(false)
    w.unmount()
  })
  it('recovers a timed out submission by key without posting twice', async () => {
    const form = new FormData()
    form.set('taskNo', '502')
    form.set('content', 'test')
    submitTask.mockRejectedValueOnce(new Error('timeout'))
    api.get.mockResolvedValueOnce(ok('saved-1'))
    await sendWork(form)
    expect(submitTask).toHaveBeenCalledTimes(1)
    expect(api.get).toHaveBeenCalledWith('/api/student/study/tasks/502/receipt', {
      params: { submissionKey: form.get('submissionKey') },
    })
  })
})

describe('B study navigation and feedback', () => {
  it('uses the selected point in navigation and forgets a cleared filter without losing the run', async () => {
    const w = render(StudyShell, course, { title: '地图', point: '104' })
    await flushPromises()
    const link = w.get('a[href="CourseResources"]')
    expect(link.attributes('data-kp')).toBe('104')
    expect(w.get('a[href="CourseDetail"]').text()).toBe('示例课')
    await w.setProps({ point: '' })
    expect(link.attributes('data-kp')).toBeUndefined()
    expect(link.attributes('data-run')).toBe('R7')
    w.unmount()
  })
  it('orders prerequisites, including in portrait layout, ignoring unrelated links', () => {
    const points = ['C', 'B', 'A'].map((kpId) => ({ kpId, name: kpId, state: 'unknown' }))
    const edges = [
      { from: 'A', to: 'B', type: 'prerequisite' },
      { from: 'B', to: 'C', type: 'prerequisite' },
      { from: 'C', to: 'A', type: 'related' },
    ]
    for (const portrait of [true, false]) {
      const rows = positions(points, edges, portrait)
      expect(rows.map((r) => r.p.kpId)).toEqual(['A', 'B', 'C'])
      expect(rows.map((r) => (portrait ? r.y : r.x))).toEqual([0, 0.5, 1])
    }
    const options = trailOptions(points.slice(0, 2), edges, 'C', [], 340, 450)
    expect(options.series[0].links).toHaveLength(1)
    const [start, end] = options.series[0].data
    expect(start.y).toBeGreaterThan(end.y)
    expect(options.series[0].links[0].source).toBe(start.id)
    expect(positions([], [], false)).toEqual([])
  })
  it('finds a reachable prerequisite, stops at cycles and prefers a battle over a shop', () => {
    const rooms = [
      { nodeId: '1', kpId: '101', status: 'available', type: 'shop' },
      { nodeId: '2', kpId: '101', status: 'available', roomType: 'elite' },
      { nodeId: '3', kpId: '102', status: 'locked', requires: ['4', '2'] },
      { nodeId: '4', kpId: '103', status: 'locked', requires: ['3'] },
    ]
    expect(roomFor(rooms, '101').nodeId).toBe('2')
    expect(nearestRoom(rooms, '103').nodeId).toBe('2')
    expect(nearestRoom(rooms.slice(2), '102')).toBeNull()
    expect(nearestRoom(rooms, '999')).toBeNull()
  })
  it('does not urge students to submit closed, exhausted, completed or past-due tasks', () => {
    const now = Date.parse('2026-05-02T08:00:00Z')
    const task = { status: 'published', state: 'returned', canSubmit: true, deadline: '2026-05-04T08:00:00Z' }
    expect(dueSoon(task, now)).toBe(true)
    expect(dueSoon(task, now - 1)).toBe(false)
    for (const changes of [
      { status: 'closed' },
      { state: 'submitted' },
      { state: 'completed' },
      { canSubmit: false },
      { deadline: '2026-04-01', allowLate: true },
    ])
      expect(dueSoon({ ...task, ...changes }, now)).toBeFalsy()
    expect(dueSoon({ ...task, state: 'pending', automatic: true, canSubmit: false, material: {} }, now)).toBe(
      true
    )
    expect(dateLabel('invalid')).toBe('时间待确认')
    expect(progress(190, 180)).toBe(100)
    expect(progress(10, 0)).toBe(0)
    expect(segmentText({ startSec: 120, endSec: 150 })).toBe('02:00 – 02:30')
  })
  it('keeps unavailable material out of player links and shows only resumable videos on request', async () => {
    const video = {
      kind: 'upload',
      id: '701',
      kpIds: ['102'],
      media: 'video',
      durationSec: 180,
      lastSec: 123,
      lastAt: 100,
      title: '示例视频',
      canOpen: true,
    }
    api.get.mockResolvedValueOnce(
      ok({
        nodes: [{ kpId: '102', name: '切片' }],
        resources: [video, { ...video, id: '702', title: '已下架', canOpen: false, lastSec: 0 }],
      })
    )
    const w = render(StudyMaterials, course)
    await flushPromises()
    expect(w.findAll('.supply')).toHaveLength(2)
    expect(w.findAll('a.cover')).toHaveLength(1)
    await w.get('[aria-label="学习记录"]').setValue('resume')
    expect(w.findAll('.supply')).toHaveLength(1)
    expect(w.text()).toContain('从 02:03 继续')
    w.unmount()
  })
  it('updates replay windows from an acknowledged event and seeks without counting the jump', async () => {
    const interval = { startSec: 120, endSec: 150, replays: 1 }
    api.get.mockResolvedValueOnce(
      ok({
        nodes: [],
        resources: [{ kind: 'upload', id: '701', kpIds: [], durationSec: 180 }],
        tasks: [],
        behavior: [
          { ...interval, kind: 'upload', id: '701' },
          { ...interval, kind: 'lesson', id: '701' },
        ],
      })
    )
    api.post.mockResolvedValueOnce(ok({ uniqueSec: 30, replayWindows: [{ ...interval, replays: 2 }] }))
    const w = render(StudyPlayer, {
      params: { resourceId: '701' },
      query: { courseId: '1', startSec: '20', endSec: '80' },
    })
    await flushPromises()
    const v = w.get('video')
    Object.defineProperty(v.element, 'duration', { value: 180 })
    await v.trigger('loadedmetadata')
    expect(w.findAll('.review-window')).toHaveLength(1)
    await w.get('.review-window').trigger('click')
    expect(v.element.currentTime).toBe(120)
    await w.get('.interval').trigger('click')
    expect(v.element.currentTime).toBe(20)
    expect(api.post).not.toHaveBeenCalled()
    w.get('a[target="_blank"]').element.addEventListener('click', (e) => e.preventDefault())
    await w.get('a[target="_blank"]').trigger('click')
    await flushPromises()
    expect(w.get('.review-window').text()).toContain('回看 2 次')
    w.unmount()
  })
})
