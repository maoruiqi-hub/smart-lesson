import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { routeLocationKey, routerKey } from 'vue-router'
import router from '../../router'
import { backToRun, context, materialLink, pointLink, practiceErrors, recent, sendWork, reason } from './api'
import StudyMap from './StudyMap.vue'
import { positions, nearestRoom, roomFor, trailOptions } from './trailMap'
import { dateLabel, dueSoon, progress, segmentText, coverageHint, materialGroups, resourceDirectory } from './presentation'
import StudyShell from './StudyShell.vue'
import StudyMaterials from './StudyMaterials.vue'
import TaskBoard from './TaskBoard.vue'
import StudyPlayer from './StudyPlayer.vue'
import DrillPanel from './DrillPanel.vue'
import BountyBoard from './BountyBoard.vue'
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
  getCourseByCode: vi.fn(async () => ({ data: { code: 200, data: { courseName: '示例课' } } })),
  submitTask: vi.fn(),
  getCourseResourcePreview: vi.fn(async () => ({
    data: { code: 200, data: { previewType: 'video', previewUrl: '/api/resources/701/stream', downloadUrl: '/api/resources/701/download' } },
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
      provide: { [routeLocationKey]: route, [routerKey]: component === StudyMaterials ? { replace: vi.fn() } : router },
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
  it('rejects non-array mistake and recent responses and drops null rows', async () => {
    for (const value of [null, undefined, { rows: [] }, 'oops']) {
      api.get.mockResolvedValueOnce(ok(value))
      await expect(practiceErrors('1')).rejects.toThrow('课程资料暂时不完整')
      api.get.mockResolvedValueOnce(ok(value))
      await expect(recent({ courseCode: '1' })).rejects.toThrow('课程资料暂时不完整')
    }
    api.get.mockResolvedValueOnce(ok([null, { questionId: '901' }]))
    await expect(practiceErrors('1')).resolves.toEqual([{ questionId: '901' }])
    api.get.mockResolvedValueOnce(ok([null, { kpId: '102' }]))
    await expect(recent({ courseCode: '1' })).resolves.toEqual([{ kpId: '102' }])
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
  it('keeps the exact report when visiting bounties from the medal wall without a node', () => {
    const query = { courseId:'1', from:'report', runId:'R7', reportId:'E4' }
    expect(context({ params:{ code:'1' }, query })).toEqual(query)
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
  it('stops once at a clip boundary and lets the student continue or replay', async () => {
    const w = render(StudyPlayer, {params:{resourceId:'701'}, query:{courseId:'1',startSec:'120',endSec:'150'}})
    await flushPromises()
    const v = w.get('video')
    const pause = vi.fn()
    Object.defineProperties(v.element, {duration:{value:180}, paused:{value:false}, pause:{value:pause}})
    await v.trigger('loadedmetadata')
    v.element.currentTime = 150.1
    await v.trigger('timeupdate')
    expect(pause).toHaveBeenCalledTimes(1)
    expect(w.text()).toContain('继续整课')
    await v.trigger('playing')
    await v.trigger('timeupdate')
    expect(pause).toHaveBeenCalledTimes(1)
    expect(w.text()).not.toContain('继续整课')
    v.element.currentTime = 120
    await v.trigger('seeked')
    v.element.currentTime = 150
    await v.trigger('timeupdate')
    expect(pause).toHaveBeenCalledTimes(2)
    w.unmount()
  })
  it('opens from the beginning if a stale recommendation runs outside the video', async () => {
    const w = render(StudyPlayer, {params:{resourceId:'701'}, query:{courseId:'1',startSec:'120',endSec:'220'}})
    await flushPromises()
    const v=w.get('video')
    Object.defineProperty(v.element,'duration',{value:180})
    await v.trigger('loadedmetadata')
    expect(v.element.currentTime).toBe(0)
    expect(w.text()).toContain('已从头打开整课')
    w.unmount()
  })
  it.each([
    { drillId: 'D1' },
    { drillId: 'D1', questions: [{ questionId: '901', type: 'fill' }, { questionId: '902', type: 'fill' }] },
    {
      drillId: 'D1',
      questions: [{ questionId: '901', type: 'fill' }, { questionId: '902', type: 'fill' }, { questionId: null, type: 'fill' }],
    },
  ])('rejects an incomplete three-question drill packet before rendering %j', async (packet) => {
    api.post.mockResolvedValueOnce(ok(packet))
    const w = render(DrillPanel, course, {
      course: '1',
      point: { kpId: '102', name: '切片', canDrill: true },
    })
    await w.get('button').trigger('click')
    await flushPromises()
    expect(w.get('[role="alert"]').text()).toContain('专项题目不完整')
    expect(w.find('form').exists()).toBe(false)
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
    expect(api.post.mock.calls[0][1]).not.toHaveProperty('runId')
    expect(api.post.mock.calls[0][1]).not.toHaveProperty('nodeId')
    expect(w.text()).toContain(count === 2 ? '训练达标' : '继续巩固')
    expect(w.get('a[href="TowerMap"]').attributes('data-run')).toBe('R7')
    expect(w.text()).not.toContain('带凭证')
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
    expect(w.get('button.trail-brand').text()).toBe('返回')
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
    expect(w.get('button.trail-brand').text()).toBe('返回')
    expect(w.find('video').exists()).toBe(false)
    w.unmount()
  })
  it('recovers a timed out submission by key without posting twice', async () => {
    const form = new FormData()
    form.set('taskNo', '502')
    form.set('content', 'test')
    submitTask.mockRejectedValueOnce(new Error('timeout'))
    api.get.mockResolvedValueOnce(ok('saved-1'))
    expect(await sendWork(form)).toBe('saved-1')
    expect(submitTask).toHaveBeenCalledTimes(1)
    expect(api.get).toHaveBeenCalledWith('/api/student/study/tasks/502/receipt', {
      params: { submissionKey: form.get('submissionKey') },
    })
  })
})

describe('B study navigation and feedback', () => {
  it('keeps a single back action and a plain course label', async () => {
    const w = render(StudyShell, course, { title: '地图', point: '104' })
    await flushPromises()
    expect(w.find('.dock').exists()).toBe(false)
    expect(w.get('button.trail-brand').text()).toBe('返回')
    expect(w.get('.trail-course').text()).toBe('示例课')
    expect(w.find('.trail-course[href], .trail-bar a, .trail-nav').exists()).toBe(false)
    w.unmount()
  })
  it('分类按推荐优先计数并展开全名，掌握度和全图不随分类改变',async()=>{
    api.get.mockResolvedValueOnce(ok({
      courseCode:'1',goal:{recommended:['101'],preset:'custom',text:'索引',source:'rule'},
      nodes:[{kpId:'101',name:'索引',state:'mastered',mastery:96},
        {kpId:'102',name:'切片',state:'mastered',mastery:85},
        {kpId:'103',name:'遍历',state:'unknown'}],
      edges:[],tasks:[],resources:[]
    }))
    const w=render(StudyMap,course)
    await flushPromises()
    expect(w.get('.st-stat').text()).toContain('回到学习重点')
    expect(w.get('.st-stat').text()).toContain('查看登塔路线')
    expect(w.text()).not.toMatch(/\d[%％]/)
    expect(w.findAll('.map-legend strong').map(el=>el.text())).toEqual(['1','1','1'])
    for(const [i,label] of ['索引','切片','遍历'].entries()){
      await w.findAll('.map-legend button')[i].trigger('click')
      expect(w.get('.matches button').text()).toContain(label)
      expect(w.findAll('.vertex')).toHaveLength(3)
    }
    expect(w.get('.inspector').text()).not.toContain('相关任务')
    w.unmount()
  })
  it('雷达推荐按课程映射点亮，保留原目标，切换节点不会把新节点误标为推荐', async () => {
    const data = { courseCode:'1', goal:{recommended:['103']}, abilities:[{abilityId:'A',name:'程序阅读',kpIds:['101']}],
      nodes:[{kpId:'101',name:'索引',state:'mastered',mastery:95}, {kpId:'102',name:'遍历',state:'unknown'},
        {kpId:'103',name:'切片',state:'weak',mastery:40}], edges:[],tasks:[],resources:[] }
    const query = {courseId:'1',from:'ability-radar',abilityId:'A',kpId:'101',radarKpId:'101'}
    for (const [kpId, radarKpId, counts] of [['101','101',['2','0','1']],['102','101',['2','0','1']],['102','102',['1','1','1']]]) {
      api.get.mockResolvedValueOnce(ok(data))
      const w = render(StudyMap, {params:course.params,query:{...query,kpId,radarKpId}})
      await flushPromises()
      expect(w.findAll('.map-legend strong').map(el=>el.text())).toEqual(counts)
      expect(w.get('.inspector').text().includes('能力雷达推荐 · 程序阅读')).toBe(kpId==='101')
      w.unmount()
    }
    expect(pointLink({params:course.params,query},'102',true).query.radarKpId).toBe('101')
    expect(data.goal.recommended).toEqual(['103'])
  })
  it('keeps all 17 real nodes distinct from graph extents', () => {
    const nodes = Array.from({ length: 17 }, (_, i) => ({ kpId: String(i + 1), name: `课时${i+1}`, state: 'unknown' }))
    const data = trailOptions(nodes, [], '1', [], 980, 500).series[0].data
    expect(new Set(data.map(n => n.id)).size).toBe(19)
    expect(data.slice(-2).every(n => n.silent)).toBe(true)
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
    expect(progress(179.99, 180)).toBe(100)
    expect(progress(179, 180)).toBe(99)
    expect(progress(161.95, 180)).toBe(89)
    expect(progress(10, 0)).toBe(0)
    expect(segmentText({ startSec: 120, endSec: 150 })).toBe('02:00 – 02:30')
  })
  it('资源类型用原始标识筛选，中文名称仅作为选项文案', async () => {
    const base = {kind:'upload',kpIds:['102'],canOpen:true}
    api.get.mockResolvedValueOnce(ok({ nodes:[{kpId:'102',name:'切片'}],resources:[
      {...base,id:'701',media:'video',title:'切片视频'},
      {...base,id:'702',media:'text',title:'切片笔记'},
    ] }))
    const w = render(StudyMaterials, course)
    await flushPromises()
    const field = w.get('[aria-label="选择资源类型"]')
    await field.setValue('video')
    expect(w.findAll('.supply')).toHaveLength(1)
    expect(w.get('.supply h2').text()).toBe('切片视频')
    await field.setValue('text')
    expect(w.get('.supply h2').text()).toBe('切片笔记')
    await field.setValue('')
    expect(w.findAll('.supply')).toHaveLength(2)
    w.unmount()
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
    expect(w.findAll('.supply a.secondary')).toHaveLength(1)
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

it('同一份材料的不同入口合并，优先展示能完成任务的入口，不按标题合并', () => {
  const lesson = {kind:'lesson', id:'8', title:'切片', contentKey:'A', media:'video', canOpen:true,lastAt:'2026-12-23'}
  const upload = {...lesson,kind:'upload',id:'701',lastAt:null}
  const other = {...lesson,id:'9',contentKey:undefined}
  const tasks = [{material:{kind:'upload',id:'701'},state:'pending'}]
  const groups = materialGroups([lesson,upload,other],tasks)
  expect(groups.map(g=>g.id)).toEqual(['701','9'])
  expect(groups[0].sources).toEqual([lesson,upload])
  expect(materialGroups([lesson,{...upload,canOpen:false}],tasks)[0].id).toBe('8')
  expect(materialGroups([lesson,{...upload,media:'pdf'}],tasks)).toHaveLength(2)
})
it('按有效观看秒数说明还需看多久，到达门槛后以服务端任务确认为准', () => {
  expect(coverageHint(.9,180,30)).toContain('还差 132 秒')
  expect(coverageHint(.9,180,161.9)).toContain('还差 1 秒')
  expect(coverageHint(.9,180,162)).toContain('等待确认')
  expect(coverageHint(.9,0,30)).toContain('时长待确认')
})

it('知识地图合并同源同片段视频，保留不同时间的讲解和整课入口', () => {
  const first = { kind:'lesson', id:'11', media:'video', contentKey:'B', canOpen:true,
    segments:[{kpId:'1',startSec:0,endSec:30}] }
  const duplicate = { ...first, kind:'upload', id:'32' }
  const next = { ...first, id:'13', segments:[{kpId:'1',startSec:31,endSec:50}] }
  const full = { ...first, id:'14', segments:[] }
  const rows = [first, duplicate, next, full]
  const tasks = [{material:{kind:'upload',id:'32'},state:'pending'}]
  expect(materialGroups(rows,tasks,'1').map(r=>r.id)).toEqual(['32','13','14'])
  expect(materialGroups(rows,tasks)).toHaveLength(1)
})

describe('限时悬赏', () => {
  it('竞赛报名立即点亮本场奖章，无需答题，报名后按钮不可重复使用',async()=>{
    const now=Date.now()
    const contest={contestId:'sprint',name:'星火杯',medal:'cup',medalTitle:'星火杯先锋',opensAt:now-60000,closesAt:now+30000,startsAt:now+60000}
    const board={items:[],badges:[],points:0,contests:[contest],now,closesAt:now+100000}
    api.get.mockResolvedValueOnce(ok(board))
    api.post.mockResolvedValueOnce(ok({...board,contests:[{...contest,registeredAt:now}],badges:[{...contest,day:'2026-12-25'}]}))
    const w=render(BountyBoard,{params:{code:'1'},query:{}})
    await flushPromises()
    await w.get('.ticket button').trigger('click')
    await flushPromises()
    expect(api.post).toHaveBeenCalledWith('/api/student/bounties/contests/sprint/register',null,{params:{courseCode:'1'}})
    expect(w.get('.award').text()).toContain('星火杯先锋')
    expect(w.find('.ticket button').exists()).toBe(false)
    expect(w.find('.drill-session').exists()).toBe(false)
    expect(w.get('.collection').text()).toContain('已点亮 1 / 4')
    expect(api.post).toHaveBeenCalledTimes(1)
    w.unmount()
  })
  it('接取后读取同一份服务端试题，刷新战果时不重复发奖', async () => {
    const item = { kpId: '102', name: '列表切片', status: 'open', medal: 'flame', mastery: 55 }
    const now = Date.now()
    const board = {
      day: '2026-12-25', now, closesAt: now + 4000000, acceptPoints: 5, clearPoints: 25,
      items: [item], points: 0, badges: [],
    }
    const active = { ...item, status: 'active', expiresAt: now + 1800000, drillId: 'b-1', points: 5 }
    api.get.mockResolvedValueOnce(ok(board))
    api.post.mockResolvedValueOnce(ok({ ...board, points: 5, items: [active] }))
    const w = render(BountyBoard, { params: { code: '1' }, query: {} })
    await flushPromises()
    await w.get('.contract button').trigger('click')
    await flushPromises()
    expect(api.post).toHaveBeenCalledWith('/api/student/bounties', {
      courseCode: '1', kpId: '102', day: board.day,
    })
    expect(w.get('.wallet').text()).toContain('5')
    api.get.mockResolvedValueOnce(ok({
      attemptId: 'finished', correctCount: 3, total: 3, results: [],
      bounty: { medal: 'flame', bonus: 25, points: 30 },
    }))
    api.get.mockResolvedValueOnce(ok({ ...board, points: 30, items: [{ ...active, status: 'won', correct: 3 }] }))
    await w.get('.contract button').trigger('click')
    await flushPromises()
    expect(w.get('.wallet').text()).toContain('30')
    expect(api.get).toHaveBeenCalledWith('/api/student/bounties/b-1', { params: { courseCode: '1' } })
    expect(w.get('.drill-session').text()).toContain('满分勋章 · 余烬之心')
    expect(api.post).toHaveBeenCalledTimes(1)
    w.unmount()
  })
})

describe('R02 纯课程资源', () => {
  const file = { kind:'upload', id:'701', media:'video', title:'切片', kpIds:['a'], canOpen:true }
  const nodes = [{ kpId:'a', lessonNo:'8', chapter:'序列' }, { kpId:'b', lessonNo:'9', chapter:'序列' }]
  const lesson = { ...file, kind:'lesson', id:'8', title:'索引', contentKey:'video' }
  it('遵循课时顺序，跨课时同内容不合并，多义和无归属资源不丢失', () => {
    const result = resourceDirectory([
      file, { ...file, id:'702', kpIds:['a','b'] }, { ...file, id:'703', kpIds:[] },
      lesson, { ...lesson, id:'9', kpIds:['b'] }, { ...file, id:'704', kpIds:['a','missing'], chapter:'序列' }
    ], nodes)
    expect(result.map(c => c.title)).toEqual(['序列','未分章'])
    expect(result[0].units.map(u => u.rows.map(r => r.id))).toEqual([['8','701'],['9'],['702','704']])
    expect(result[1].units[0].rows[0].id).toBe('703')
  })

  it('折叠后组合搜索自动展开，清空恢复，打开完整资料不带任务或切片', async () => {
    api.get.mockResolvedValueOnce(ok({nodes, resources:[
      lesson, { ...file, segments:[{kpId:'a',startSec:12,endSec:25}] },
      { ...file, id:'702', media:'pdf', title:'切片讲义' }
    ]}))
    const w = render(StudyMaterials, {params:{code:'1'},query:{kpId:'a',taskNo:'503'}})
    try {
      await flushPromises()
      expect(api.get).toHaveBeenCalledTimes(1)
      expect(getCourseResourcePreview).not.toHaveBeenCalled()
      expect(w.text()).not.toMatch(/任务|错题|推荐/)
      await w.get('.unit').trigger('click')
      expect(w.get('.unit').attributes('aria-expanded')).toBe('false')
      await w.get('input').setValue('切片')
      await w.get('[aria-label="选择资源类型"]').setValue('video')
      expect(w.get('.unit').attributes('aria-expanded')).toBe('true')
      expect(w.findAll('.supply')).toHaveLength(1)
      expect(w.vm.router.replace).toHaveBeenLastCalledWith({query:expect.objectContaining({media:'video',search:'切片',closed:'c0u0'})})
      const target = w.getComponent('.supply a').props('to')
      expect(target.query).toEqual({courseId:'1', from:'resources', kpId:'a'})
      await w.get('input').setValue('不存在')
      expect(w.text()).toContain('没有符合筛选条件')
      await w.get('.tools button').trigger('click')
      expect(w.get('.unit').attributes('aria-expanded')).toBe('false')
      expect(api.get).toHaveBeenCalledTimes(1)
    } finally { w.unmount() }
  })

  it('同课时同一视频去重后按有进度的来源续播，不带任务和片段终点', async () => {
    api.get.mockResolvedValueOnce(ok({ nodes, resources:[
      { ...lesson, lastAt:100, lastSec:180, durationSec:180 },
      { ...file, contentKey:'video', lastAt:200, lastSec:45, durationSec:180 }
    ] }))
    const w = render(StudyMaterials, {params:{code:'1'},query:{record:'resume'}})
    await flushPromises()
    expect(w.findAll('.supply')).toHaveLength(1)
    const target = w.getComponent('.resume').props('to')
    expect(target.name).toBe('CourseResourcePreview')
    expect(target.params).toEqual({resourceId:'701'})
    expect(target.query).toEqual({courseId:'1', kpId:'a', from:'resources', startSec:'45'})
    w.unmount()
  })

  it('空目录不引导跳转图谱', async () => {
    const w = render(StudyMaterials, course)
    await flushPromises()
    expect(w.text()).toContain('本课程暂无资料')
    expect(w.find('.library a').exists()).toBe(false)
    w.unmount()
  })

  it.each([undefined,'999','504','505','503'])('阅读入口 taskNo=%s 只允许精确绑定触发完成事件', async taskNo => {
    getCourseResourcePreview.mockResolvedValueOnce(ok({ previewType:'text', previewUrl:'/view' }))
    api.get.mockResolvedValueOnce(ok({nodes,resources:[file],tasks:[
      {taskNo:'503', taskName:'指定阅读',material:file},
      {taskNo:'504', taskName:'其他课时',material:{...file,kind:'lesson'}},
      {taskNo:'505', taskName:'其他材料',material:{...file,id:'702'}},
      {taskNo:'506', taskName:'另一项阅读',material:file}
    ]}))
    const w = render(StudyPlayer,{params:{resourceId:'701'},query:{courseId:'1',taskNo}})
    await flushPromises()
    await w.get('iframe').trigger('load')
    await flushPromises()
    expect(w.text()).not.toMatch(/其他课时|其他材料|另一项阅读|下载原文件/)
    expect(w.text().includes('完成阅读')).toBe(taskNo==='503')
    expect(w.find('a[href="TaskDetail"]').exists()).toBe(taskNo==='503')
    if (taskNo==='503') await w.get('aside button.primary').trigger('click')
    await flushPromises()
    const types = api.post.mock.calls.flatMap(([,batch]) => batch.events.map(e => e.type))
    expect(types).toContain('open')
    expect(types.includes('finish_reading')).toBe(taskNo==='503')
    w.unmount()
  })

  it.each([undefined,'503'])('视频学习 taskNo=%s 仅任务模式显示达标比例', async taskNo => {
    api.get.mockResolvedValueOnce(ok({nodes,resources:[{...file,durationSec:180}],
      tasks:[{taskNo:'503',material:file,videoRatio:0.8}]}))
    const w = render(StudyPlayer,{params:{resourceId:'701'},query:{courseId:'1',taskNo}})
    await flushPromises()
    expect(w.text().includes('80% 自动完成')).toBe(taskNo==='503')
    expect(w.get('a[download]').attributes('href')).toBe('/practical-training/api/resources/701/download')
    w.unmount()
  })
})
