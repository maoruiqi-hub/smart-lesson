import { describe, it, expect, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import GuideFocusCard from '../components/GuideFocusCard.vue'

const mountCard = (focus, extra = {}) => mount(GuideFocusCard, {
  props: {
    focus,
    context: { courseId: '1', studentNo: '7701', runId: 'R7', nodeId: 'N4' },
    ...extra
  },
  global: { plugins: [ElementPlus] }
})

const baseFocus = () => ({
  recId: 'rec-1',
  kpId: '102',
  kpName: '列表切片',
  source: 'rule',
  modelStatus: 'mock',
  priority: 57.5,
  reason: '《列表切片》最近得分率为 40%，同段视频已回看 2 次。先看对应片段，再练 3 题。',
  evidenceIds: ['grade:82', 'task:503', 'video:701:120'],
  steps: [
    { stepId: 's0', type: 'resource', id: '701', startSec: 120, endSec: 150, kpId: '102', title: '切片右边界' },
    { stepId: 's1', type: 'drill', id: '102', kpId: '102', title: '专项练习：练 3 题' }
  ],
  alternative: { actionId: 'alt', type: 'task', id: '503', taskNo: '503', kpId: '102' },
  check: '练完后回到原关确认掌握度',
  sourceLabel: '规则建议'
})

describe('GuideFocusCard', () => {
  it('点击步骤才发送 open 并导航到资源片段，备选可点击', async () => {
    const wrapper = mountCard(baseFocus())
    await wrapper.find('[data-testid="step-s0"]').trigger('click')
    const nav = wrapper.emitted('navigate')
    expect(nav).toHaveLength(1)
    expect(nav[0][0]).toMatchObject({
      name: 'CourseResourcePreview',
      params: { resourceId: '701' }
    })
    expect(nav[0][0].query.startSec).toBe('120')
    expect(wrapper.emitted('feedback')[0][0]).toEqual({
      recId: 'rec-1', actionId: 's0', event: 'open', stepId: 's0'
    })

    const altButton = wrapper.find('.alternative-row button')
    await altButton.trigger('click')
    expect(wrapper.emitted('navigate')).toHaveLength(2)
    expect(wrapper.emitted('navigate')[1][0].params.taskNo).toBe('503')
    expect(wrapper.emitted('feedback')[1][0]).toMatchObject({ actionId: 'alt', event: 'open' })
  })

  it('mock/fallback 不标记 AI 分析，llm 才标记', () => {
    const mock = mountCard(baseFocus())
    expect(mock.text()).toContain('规则建议')
    expect(mock.text()).toContain('本次按学习记录推荐，未使用 AI。')
    expect(mock.find('.focus-tags').text()).not.toContain('AI 分析')

    const fallback = mountCard({ ...baseFocus(), source: 'fallback', modelStatus: 'failed', failureCategory: 'invalid_json', sourceLabel: '规则建议（非 AI）' })
    expect(fallback.text()).toContain('AI 暂时不可用')
    expect(fallback.find('.focus-tags').text()).not.toContain('AI 分析')
    expect(fallback.text()).not.toContain('AI 分析已完成')

    const llm = mountCard({ ...baseFocus(), source: 'llm', modelStatus: 'succeeded', hypothesis: '模型假设', sourceLabel: 'AI 分析' })
    expect(llm.find('.focus-tags').text()).toContain('AI 分析')
    expect(llm.text()).toContain('模型假设')
  })

  it('刷新、有用、跳过发送反馈；空推荐显示空态', async () => {
    const wrapper = mountCard(baseFocus(), { refreshing: false })
    const buttons = wrapper.findAll('button')
    await buttons.find(b => b.text() === '刷新建议').trigger('click')
    expect(wrapper.emitted('refresh')).toBeTruthy()
    await buttons.find(b => b.text() === '有用').trigger('click')
    expect(wrapper.emitted('feedback').some(e => e[0].event === 'helpful')).toBe(true)
    await buttons.find(b => b.text().includes('跳过')).trigger('click')
    expect(wrapper.emitted('feedback').some(e => e[0].event === 'skip')).toBe(true)

    const empty = mountCard(null)
    expect(empty.text()).toContain('暂无推荐')
  })

  it('步骤序号、首步高亮与可读依据', () => {
    const wrapper = mountCard(baseFocus(), {
      trend: [{ submissionId: 82, taskName: '切片测验', score: 8, maxScore: 20, scorePct: 40 }],
      urgentTasks: [{ taskNo: '503', taskName: '切片变式' }]
    })
    expect(wrapper.findAll('.step-index').map(node => node.text())).toEqual(['1', '2'])

    const steps = wrapper.findAll('.step-button')
    expect(steps[0].classes()).toContain('primary')
    expect(steps[0].text()).toContain('开始 · 看资源')
    expect(steps[0].text()).toContain('切片右边界')
    expect(steps[1].text()).not.toContain('开始 ·')
    expect(steps[1].text()).toContain('做练习')
    expect(steps[1].text()).toContain('专项练习：练 3 题')

    const evidence = wrapper.find('.evidence-row')
    const evidenceText = evidence.text()
    expect(evidenceText).toContain('成绩 · 切片测验（8/20，得分率 40%）')
    expect(evidenceText).toContain('待交任务 · 切片变式')
    expect(evidenceText).toContain('切片右边界 · 120 秒处')
    expect(evidenceText).not.toContain('grade:82')
    expect(evidenceText).not.toContain('task:503')
    expect(evidenceText).not.toContain('video:701:120')
    const tags = evidence.findAll('.el-tag')
    expect(tags).toHaveLength(3)
    expect(tags[0].text()).toBe('成绩 · 切片测验（8/20，得分率 40%）')

    expect(wrapper.find('.alternative-row').text()).toContain('交任务')
  })
})
