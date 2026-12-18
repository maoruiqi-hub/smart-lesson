import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus from 'element-plus'

vi.mock('../../api/profile', () => ({
  getProfileSummary: vi.fn(),
  getCompetency: vi.fn(),
  getRecommendations: vi.fn(),
  generateRecommendations: vi.fn(),
  feedbackRecommendation: vi.fn(),
  getAchievements: vi.fn(),
  getTitle: vi.fn(),
  getLeaderboard: vi.fn(),
  getGrowthHistory: vi.fn(),
  getCompetencyHistory: vi.fn()
}))

import {
  getProfileSummary,
  getRecommendations,
  generateRecommendations,
  feedbackRecommendation,
  getAchievements,
  getTitle
} from '../../api/profile'
import StudentProfile from '../StudentProfile.vue'

describe('StudentProfile 旧画像页', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    localStorage.setItem('user', JSON.stringify({ role: 'student', studentNo: '7701' }))
    localStorage.setItem('courseId', '1')
    getProfileSummary.mockResolvedValue({
      data: { code: 200, data: { profile: { hp: 80, atk: 70, def: 60, exp: 100, level: 2, coins: 10 }, competencyScores: [] } }
    })
    getAchievements.mockResolvedValue({ data: { code: 200, data: [{ id: 'a1', name: '连击王', description: '连续答对' }] } })
    getTitle.mockResolvedValue({ data: { code: 200, data: '见习勇者' } })
  })

  it('保留称号/成就/成长，挂载时不再请求或生成旧推荐', async () => {
    const wrapper = mount(StudentProfile, {
      global: {
        plugins: [ElementPlus],
        stubs: { StudentAbilityMapPanel: true }
      }
    })
    await flushPromises()
    expect(getProfileSummary).toHaveBeenCalledWith('7701', '1')
    expect(getAchievements).toHaveBeenCalledWith('7701', '1')
    expect(getTitle).toHaveBeenCalledWith('7701', '1')
    expect(getRecommendations).not.toHaveBeenCalled()
    expect(generateRecommendations).not.toHaveBeenCalled()
    expect(feedbackRecommendation).not.toHaveBeenCalled()
    expect(wrapper.text()).not.toContain('个性化推荐')
    expect(wrapper.text()).toContain('见习勇者')
    expect(wrapper.text()).toContain('我的成就')
  })
})
