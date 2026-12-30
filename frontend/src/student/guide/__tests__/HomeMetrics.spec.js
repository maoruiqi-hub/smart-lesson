import { describe, it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import HomeMetrics from '../components/HomeMetrics.vue'

const mountMetrics = props => mount(HomeMetrics, { props })

describe('HomeMetrics', () => {
  it('三指标展示、状态胶囊与导航事件', async () => {
    const wrapper = mountMetrics({
      progress: {
        total: 3,
        mastered: 1,
        evidenced: 2,
        unknown: 1,
        statusCounts: { weak: 1, learning: 0, mastered: 1, unknown: 1 }
      },
      taskCounts: { total: 3, done: 2, pending: 1, awaitingReview: 0, returned: 0, overdue: 0 },
      trend: [
        { taskNo: '501', taskName: '索引练习', score: 16, maxScore: 20, scorePct: 80 },
        { taskNo: '502', taskName: '切片测验', score: 8, maxScore: 20, scorePct: 40 }
      ],
      recentChange: { correctCount: 2, total: 3, masteryBefore: 55, masteryAfter: 58 }
    })

    const text = wrapper.text()
    expect(text).toContain('已完成 2/3')
    expect(text).toContain('新答了三题，正确两题，掌握度从 55 变为 58')

    const chips = wrapper.findAll('.status-chip')
    expect(chips).toHaveLength(4)
    expect(chips[0].text()).toContain('薄弱')
    expect(chips[1].text()).toContain('学习中')
    expect(chips[2].text()).toContain('已掌握')
    expect(chips[3].text()).toContain('未评估')
    expect(wrapper.find('.status-weak').text()).toContain('1')

    await wrapper.find('.status-chip.status-learning').trigger('click')
    let nav = wrapper.emitted('navigate')
    expect(nav).toHaveLength(1)
    expect(nav[0]).toEqual([{ kind: 'knowledge', status: 'learning' }])

    const cards = wrapper.findAll('.metric-card')
    await cards[0].trigger('click')
    nav = wrapper.emitted('navigate')
    expect(nav).toHaveLength(2)
    expect(nav[1]).toEqual([{ kind: 'knowledge', status: 'weak' }])

    await cards[1].trigger('click')
    nav = wrapper.emitted('navigate')
    expect(nav).toHaveLength(3)
    expect(nav[2]).toEqual([{ kind: 'grades' }])

    await cards[2].trigger('click')
    nav = wrapper.emitted('navigate')
    expect(nav).toHaveLength(4)
    expect(nav[3]).toEqual([{ kind: 'tasks', state: 'pending' }])

    await cards[2].trigger('keydown.enter')
    nav = wrapper.emitted('navigate')
    expect(nav).toHaveLength(5)
    expect(nav[4]).toEqual([{ kind: 'tasks', state: 'pending' }])
  })

  it('空数据不伪造零值', async () => {
    const wrapper = mountMetrics({
      progress: { total: 0, mastered: 0, evidenced: 0, unknown: 0, statusCounts: {} },
      taskCounts: null,
      trend: [],
      recentChange: null
    })

    const cards = wrapper.findAll('.metric-card')
    expect(cards[0].text()).toContain('老师还没有发布知识点')
    expect(cards[0].findAll('.status-chip')).toHaveLength(0)
    expect(cards[1].text()).toContain('暂无成绩')
    expect(cards[2].text()).toContain('暂未获取')
    expect(wrapper.text()).not.toContain('0%')
    expect(wrapper.find('.recent-change').exists()).toBe(false)

    await cards[0].trigger('click')
    let nav = wrapper.emitted('navigate')
    expect(nav).toHaveLength(1)
    expect(nav[0]).toEqual([{ kind: 'knowledge', status: '' }])

    await cards[2].trigger('click')
    nav = wrapper.emitted('navigate')
    expect(nav).toHaveLength(2)
    expect(nav[1]).toEqual([{ kind: 'tasks', state: 'pending' }])
  })

  it('页面级空态与主状态优先级', async () => {
    const empty = mountMetrics({
      progress: null,
      taskCounts: null,
      trend: []
    })
    const emptyCards = empty.findAll('.metric-card')
    expect(emptyCards[0].text()).toContain('暂未获取')
    expect(emptyCards.filter(card => card.text().includes('暂未获取'))).toHaveLength(2)
    expect(empty.find('.recent-change').exists()).toBe(false)

    const returned = mountMetrics({
      progress: null,
      taskCounts: { total: 2, done: 0, pending: 0, awaitingReview: 1, returned: 1, overdue: 0 },
      trend: []
    })
    await returned.findAll('.metric-card')[2].trigger('click')
    let nav = returned.emitted('navigate')
    expect(nav).toHaveLength(1)
    expect(nav[0]).toEqual([{ kind: 'tasks', state: 'returned' }])

    const submitted = mountMetrics({
      progress: null,
      taskCounts: { total: 2, done: 0, pending: 0, awaitingReview: 2, returned: 0, overdue: 0 },
      trend: []
    })
    await submitted.findAll('.metric-card')[2].trigger('click')
    nav = submitted.emitted('navigate')
    expect(nav).toHaveLength(1)
    expect(nav[0]).toEqual([{ kind: 'tasks', state: 'submitted' }])

    const unknown = mountMetrics({
      progress: { statusCounts: { weak: 0, learning: 0, unknown: 2, mastered: 3 } },
      taskCounts: null,
      trend: []
    })
    await unknown.findAll('.metric-card')[0].trigger('click')
    nav = unknown.emitted('navigate')
    expect(nav).toHaveLength(1)
    expect(nav[0]).toEqual([{ kind: 'knowledge', status: 'unknown' }])
  })
})
