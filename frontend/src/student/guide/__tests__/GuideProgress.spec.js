import { describe, it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import GuideProgress from '../components/GuideProgress.vue'

const mountProgress = (props = {}) => mount(GuideProgress, {
  props: {
    courseId: '1',
    progress: null,
    taskCounts: null,
    latestRun: null,
    latestRunError: '',
    ...props
  },
  global: { plugins: [ElementPlus] }
})

describe('GuideProgress 本局主线进度', () => {
  it('优先使用 progress 的权威 mainline 字段', () => {
    const wrapper = mountProgress({
      progress: {
        mastered: 1, total: 3, evidenced: 2,
        mainlineCleared: 2, mainlineTotal: 5,
        statusCounts: { mastered: 1, learning: 0, weak: 1, unknown: 1 }
      },
      latestRun: { runId: 'R7', nodes: [{ nodeId: 'N1', status: 'cleared' }] }
    })
    expect(wrapper.find('.mainline').text()).toContain('2/5')
  })

  it('节点没有 optional/mainline 标记时不把全部房间算作主线', () => {
    const wrapper = mountProgress({
      latestRun: {
        runId: 'R7', status: 'active', currentNodeId: 'N2',
        nodes: [
          { nodeId: 'N1', kpId: '101', kpName: '索引', status: 'cleared' },
          { nodeId: 'N2', kpId: '102', kpName: '列表切片', status: 'available' },
          { nodeId: 'N3', kpId: '103', kpName: '列表推导式', status: 'locked' }
        ]
      }
    })
    expect(wrapper.find('.mainline').exists()).toBe(false)
  })

  it('有显式 optional 标记时只统计主线房间，清支线不推进主线', () => {
    const wrapper = mountProgress({
      latestRun: {
        runId: 'R7', status: 'active', currentNodeId: 'N3',
        nodes: [
          { nodeId: 'N1', kpId: '101', status: 'cleared', optional: false },
          { nodeId: 'N2', kpId: '101', roomType: 'rest', status: 'cleared', optional: true },
          { nodeId: 'N3', kpId: '102', status: 'available', optional: false }
        ]
      }
    })
    expect(wrapper.find('.mainline').text()).toContain('1/2')
  })

  it('服务端只给 mainlineTotal/mainlineCleared 时直接使用', () => {
    const wrapper = mountProgress({
      latestRun: {
        runId: 'R7', status: 'active', currentNodeId: 'N2',
        mainlineCleared: 3, mainlineTotal: 4,
        nodes: [
          { nodeId: 'N1', status: 'cleared' },
          { nodeId: 'N2', status: 'available' }
        ]
      }
    })
    expect(wrapper.find('.mainline').text()).toContain('3/4')
  })
})
