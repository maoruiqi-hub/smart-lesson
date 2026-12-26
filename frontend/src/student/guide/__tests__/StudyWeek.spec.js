import { describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { growth } from '../../study/api'
import StudyWeek from '../components/StudyWeek.vue'

vi.mock('../../study/api', () => ({ growth: vi.fn() }))

const props = { studentNo: '7701', courseCode: '1' }
const week = (courseCode, answers = 0, firstAttempts = 0, firstCorrect = 0) => ({
  courseCode, answers, firstAttempts, firstCorrect,
  days: Array.from({ length: 7 }, (_, i) => ({ date: `2026-12-${20 + i}`, active: i === 0 || i === 6 }))
})

describe('成长档案近七天', () => {
  it('自律天数、练习量和新题首答分开统计', async () => {
    growth.mockResolvedValueOnce(week('1', 12, 3, 2))
    const w = mount(StudyWeek, { props })
    await flushPromises()
    expect(w.findAll('ol li')).toHaveLength(7)
    expect(w.findAll('li.active')).toHaveLength(2)
    expect(w.get('li:last-child').text()).toContain('今天')
    expect(w.text()).toContain('2 / 7 天')
    expect(w.text()).toContain('12 次作答')
    expect(w.text()).toContain('67%')
  })

  it('换课后忽略旧请求，重复作答无新题时不显示零分', async () => {
    let finish
    growth.mockReturnValueOnce(new Promise(resolve => { finish = resolve }))
    growth.mockResolvedValueOnce(week('2', 3))
    const w = mount(StudyWeek, { props })
    await w.setProps({ courseCode: '2' })
    finish(week('1', 7, 2, 2))
    await flushPromises()
    expect(w.text()).toContain('3 次作答')
    expect(w.text()).toContain('暂无首次作答')
    expect(w.text()).not.toContain('%')
  })

  it('课程不匹配时提示重试，保留真实零正确率', async () => {
    growth.mockResolvedValueOnce(week('other', 7, 5, 4)).mockResolvedValueOnce(week('1', 4, 1, 0))
    const w = mount(StudyWeek, { props })
    await flushPromises()
    await w.get('[role="alert"] button').trigger('click')
    await flushPromises()
    expect(w.find('[role="alert"]').exists()).toBe(false)
    expect(w.text()).toContain('0%')
  })
})
