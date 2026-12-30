import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus from 'element-plus'

vi.mock('../api', () => ({ getGuideGrades: vi.fn() }))
vi.mock('../../study/api', () => ({ snapshot: vi.fn(() => Promise.resolve(null)) }))

import { getGuideGrades } from '../api'
import { dateLabel } from '../../study/presentation'
import GuideGrades from '../components/GuideGrades.vue'

const mountGrades = async (props = {}) => {
  const wrapper = mount(GuideGrades, {
    props: { studentNo: '7701', courseCode: '1', ...props },
    global: {
      plugins: [ElementPlus],
      stubs: { RouterLink: { template: '<a><slot /></a>' } }
    }
  })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
  getGuideGrades.mockResolvedValue({
    data: {
      code: 200,
      data: {
        results: [
          { taskNo: '502', taskName: '切片测验', score: 8, maxScore: 20, scorePct: 40, feedback: '右边界要再看', kpIds: ['102', '103'], gradedAt: '2026-12-18T10:00:00+08:00', timeBasis: 'external_formal', attemptNo: 1, revision: 1 },
          { taskNo: '501', taskName: '索引练习', score: 16, maxScore: 20, scorePct: 80, feedback: '索引不错', kpIds: [], gradedAt: '2026-12-17T10:00:00+08:00', timeBasis: 'legacy', attemptNo: 1, revision: 1 }
        ],
        pending: [{ taskNo: '503', submissionId: 'sub-1', status: 'submitted', submittedAt: '2026-12-19T08:30:00+08:00' }],
        kpScores: [],
        sourceStatus: [{ source: 'external', status: 'ok', updatedAt: '2026-12-18T12:00:00+08:00' }]
      }
    }
  })
})

describe('GuideGrades', () => {
  it('按 taskNo 自动展开对应评语并展示知识点与待批改时间', async () => {
    const wrapper = await mountGrades({ taskNo: '502' })

    expect(getGuideGrades).toHaveBeenCalledWith('1', '502')

    const cards = wrapper.findAll('.result-card')
    const highlighted = cards.find(card => card.classes().includes('highlighted'))
    expect(highlighted).toBeTruthy()
    expect(highlighted.text()).toContain('切片测验')
    expect(highlighted.text()).toContain('关联知识点：102、103')

    const plain = cards.find(card => !card.classes().includes('highlighted'))
    expect(plain).toBeTruthy()
    expect(plain.find('.kp-line').exists()).toBe(false)

    expect(wrapper.find('.pending-time').text()).toBe(dateLabel('2026-12-19T08:30:00+08:00'))
    expect(wrapper.find('.pending-panel').text()).toContain('待批改')

    const collapseItem = highlighted.find('.el-collapse-item')
    expect(collapseItem.classes()).toContain('is-active')
    expect(highlighted.find('.feedback-text').text()).toBe('右边界要再看')
  })

  it('taskNo 变化后切换展开项', async () => {
    const wrapper = await mountGrades({ taskNo: '' })

    expect(getGuideGrades).toHaveBeenCalledWith('1', undefined)
    expect(wrapper.find('.result-card.highlighted').exists()).toBe(false)

    await wrapper.setProps({ taskNo: '501' })
    await flushPromises()

    expect(getGuideGrades).toHaveBeenLastCalledWith('1', '501')
    const highlighted = wrapper.find('.result-card.highlighted')
    expect(highlighted.exists()).toBe(true)
    expect(highlighted.text()).toContain('索引练习')
    expect(highlighted.find('.el-collapse-item').classes()).toContain('is-active')
  })

  it('刷新按钮重新加载，失败展示错误', async () => {
    const wrapper = await mountGrades({ courseCode: '1' })
    const refresh = wrapper.findAll('button').find(button => button.text().includes('刷新成绩'))
    expect(refresh).toBeTruthy()
    await refresh.trigger('click')
    await flushPromises()
    expect(getGuideGrades).toHaveBeenCalledTimes(2)

    getGuideGrades.mockRejectedValueOnce(new Error('成绩服务不可用'))
    const failed = await mountGrades({ courseCode: '1' })
    expect(failed.text()).toContain('成绩服务不可用')
    expect(failed.emitted('error')).toBeTruthy()
  })
})
