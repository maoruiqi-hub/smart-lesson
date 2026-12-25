import { describe, expect, it } from 'vitest'
import { clipFor, recommendations } from './personal'
import { materialLink } from './api'
import { mount } from '@vue/test-utils'
import KnowledgeSpace from './KnowledgeSpace.vue'
import { learningNetwork, networkLayout } from './learningNetwork'

const a = { kpId: '101', name: '索引', state: 'unknown' }
const b = { kpId: '102', name: '切片', state: 'unknown' }
const video = {
  media: 'video',
  kind: 'lesson',
  id: '8',
  canOpen: true,
  kpIds: ['101', '102'],
  durationSec: 180,
  segments: [
    { kpId: '101', startSec: 0, endSec: 30 },
    { kpId: '102', startSec: 120, endSec: 150 },
  ],
}
const edges = [{ from: '101', to: '102', type: 'prerequisite' }]
const course = { nodes: [b, a], edges, resources: [video] }
const errors = [{ knowledgePointId: 102, stem: '切片右边界' }]

describe('个人学习建议', () => {
  it('同一课程根据错题或先修关系确定不同起点，不向已掌握的学生重复推荐', () => {
    expect(recommendations(course)[0].point).toEqual(a)
    const first = recommendations(course, errors)[0]
    expect(first.point).toEqual(b)
    expect(first.count).toBe(1)
    expect(first.mistake.stem).toBe('切片右边界')
    expect(
      recommendations({ ...course, nodes: [a, { ...b, state: 'mastered' }] }, errors).map((r) => r.point)
    ).toEqual([a])
    expect(
      recommendations({ ...course, nodes: course.nodes.map((n) => ({ ...n, state: 'mastered' })) }, errors)
    ).toEqual([])
  })
  it('满分后暂停七天，有新错题则立即重新推荐', () => {
    const now = Date.parse('2026-12-25T12:00:00Z')
    const data = {
      ...course,
      recentDrills: [{ kpId: '102', correctCount: 3, finishedAt: '2026-12-25T10:00:00Z' }],
    }
    const prior = [{ ...errors[0], createTime: '2026-12-24T10:00:00Z' }]
    expect(recommendations(data, prior, now).map((x) => x.point.kpId)).toEqual(['101'])
    expect(
      recommendations(data, [{ ...errors[0], createTime: '2026-12-25T11:00:00Z' }], now)[0].point
    ).toEqual(b)
    expect(recommendations(data, prior, now + 7 * 86400000)[0].point).toEqual(b)
  })
  it('只绑定本知识点可访问的有效切片，不回退到其他知识点或越界片段', () => {
    const invalid = {
      ...video,
      segments: [
        { kpId: '102', startSec: 150, endSec: 210 },
        { kpId: '102', startSec: 4, endSec: 4 },
      ],
    }
    expect(clipFor([invalid, { ...video, canOpen: false }], 102)).toBeUndefined()
    expect(clipFor([video], 103)).toBeUndefined()
    const clip = clipFor([{ ...video, segments: [...invalid.segments, ...video.segments] }], 102)
    expect(materialLink({ params: { code: '1' }, query: {} }, clip.video, '102').query).toMatchObject({
      kpId: '102',
      startSec: '120',
      endSec: '150',
    })
  })
  it('图谱只连接课程实际关联的资料、任务、错题和能力', () => {
    const data = {
      ...course,
      abilities: [{ abilityId: 'A', kpIds: ['101', '102'], name: '定位' }],
      tasks: [
        {
          taskNo: '4',
          kpIds: ['102'],
          state: 'pending',
          taskName: '视频学习',
          material: { kind: 'lesson', id: '8' },
        },
      ],
    }
    const graph = learningNetwork(data, course.nodes, errors)
    expect(graph.links.filter((e) => e.type === 'skill')).toHaveLength(2)
    expect(graph.links.filter((e) => e.type === 'material')).toHaveLength(1)
    expect(graph.index.get('error:102').evidence[0].stem).toBe('切片右边界')
    const other = learningNetwork(data, [a], [])
    expect(other.nodes.some((n) => ['task', 'error'].includes(n.type))).toBe(false)
    const net = networkLayout(graph, '102', 'error:102', ['error'], 700, 450)
    expect(net.particles).toHaveLength(3)
    expect(net.edges.every((e) => ['prerequisite', 'error'].includes(e.type))).toBe(true)
    const offline = learningNetwork(data, course.nodes, errors, true)
    expect(offline.nodes).toHaveLength(2)
    expect(offline.links).toHaveLength(1)
  })
  it('图谱支持旋转、复位、节点详情、连线说明和图层切换', async () => {
    const graph = learningNetwork(course, course.nodes, errors)
    const w = mount(KnowledgeSpace, { props: { graph, focus: '102', active: 'kp:102' } })
    const node = w.get('.vertex[aria-label^="索引 "]')
    const before = node.attributes('transform')
    await w.get('.interaction').trigger('keydown', { key: 'ArrowRight' })
    expect(node.attributes('transform')).not.toBe(before)
    w.vm.reset()
    await w.vm.$nextTick()
    expect(node.attributes('transform')).toBe(before)
    await node.trigger('click')
    expect(w.emitted('choose')[0]).toEqual(['101'])
    await w.get('.vertex[aria-label^="错题"]').trigger('click')
    expect(w.emitted('inspect')[0]).toEqual(['error:102'])
    await w.get('.hit-edge[aria-label*="先修关系"]').trigger('click')
    expect(w.emitted('inspect')[1]).toEqual([graph.links[0].id])
    await w.findAll('.layers button')[1].trigger('click')
    expect(w.emitted('layer')[0][0].key).toBe('path')
    expect(w.findAll('.vertex')).toHaveLength(2)
    w.unmount()
  })
})
