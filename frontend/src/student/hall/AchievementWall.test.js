import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { getAchievements, getTitle } from '../../api/profile'
import { loadBadges } from '../achievements/badges'
import { bounties } from '../study/api'
import AchievementWall from './AchievementWall.vue'

vi.mock('../../api/profile', () => ({ getAchievements: vi.fn(), getTitle: vi.fn() }))
vi.mock('../achievements/badges', () => ({ loadBadges: vi.fn(), stamps: { first: 7 } }))
vi.mock('../study/api', () => ({ bounties: vi.fn() }))

const props = { student: '7701', courseId: '1', courseName: 'Python' }
const world = { stubs: { RouterLink: RouterLinkStub } }
const wall = (extra = {}) => mount(AchievementWall, { props: { ...props, ...extra }, global: world })
const ok = data => ({ data: { code: 200, data } })
const board = (name, points) => ({ badges: [{ day: '2026-12-26', name, medal: 'flame' }], points })

describe('营地和个人资料共用的勋章墙', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    getAchievements.mockResolvedValue(ok([]))
    getTitle.mockResolvedValue(ok('学徒'))
    loadBadges.mockResolvedValue([])
  })
  it('所有成就一起展示，悬赏入口能带回原战报', async () => {
    vi.clearAllMocks()
    loadBadges.mockResolvedValueOnce([{ id:'first', name:'踏上石阶', earnedAt:1 }])
    bounties.mockResolvedValueOnce(board('切片悬赏', 30))
    const report = { courseId:'1', runId:'R7', reportId:'E4' }
    const w = wall({ report })
    await flushPromises()
    expect(loadBadges).toHaveBeenCalledWith('7701', '1')
    expect(w.text()).toContain('踏上石阶')
    expect(bounties).toHaveBeenCalledWith('1')
    expect(getAchievements).toHaveBeenCalledWith('7701','1')
    expect(w.find('.categories').exists()).toBe(false)
    expect(w.findAll('li.earned')).toHaveLength(2)
    await flushPromises()
    expect(w.text()).toContain('切片悬赏')
    expect(w.text()).toContain('累计 30 星火')
    expect(w.getComponent(RouterLinkStub).props('to')).toEqual({ name:'Bounties', params:{ code:'1' }, query:{ ...report, from:'report' } })
  })

  it('切换课程时忽略先前返回的勋章', async () => {
    let finish
    loadBadges.mockResolvedValueOnce([])
    bounties.mockReturnValueOnce(new Promise(resolve => { finish = resolve }))
    bounties.mockResolvedValueOnce(board('新课', 5))
    const w = wall()
    await w.setProps({ courseId:'2' })
    finish(board('旧课', 30))
    await flushPromises()
    expect(bounties).toHaveBeenLastCalledWith('2')
    expect(w.text()).toContain('新课')
    expect(w.text()).not.toContain('旧课')
  })

  it('悬赏离线时仍能查阅自己的历史徽章', async () => {
    loadBadges.mockResolvedValueOnce([])
    bounties.mockRejectedValueOnce(new Error('offline'))
    getTitle.mockResolvedValueOnce(ok('学徒'))
    getAchievements.mockResolvedValueOnce(ok([
      { badgeCode:'combo_10', studentNo:'7701', courseCode:'1' },
      { badgeCode:'perfect_score', studentNo:'7702', courseCode:'1' }
    ]))
    const w = wall()
    await flushPromises()
    expect(w.get('[role="alert"]').text()).toContain('重新加载')
    await flushPromises()
    expect(w.text()).toContain('学徒')
    expect(w.findAll('li.earned')).toHaveLength(1)
    expect(w.get('li.earned').text()).toContain('连击王')
  })
})
