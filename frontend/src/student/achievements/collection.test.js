import { expect, it } from 'vitest'
import { newAwards, bountyBadges } from './collection'
import { changesProgress } from './badges'

it('每个来源首次成功时静默，断线后补发增量，多枚一起解锁只发一次', () => {
  const check = newAwards()
  const item = id => ({id,earned:true})
  expect(check([[item('old')], undefined, []])).toEqual([])
  expect(check([undefined, [item('bounty:old')], []])).toEqual([])
  const groups = [[item('old'),item('one'),item('two'),{id:'locked'}], [], [item('profile:one')]]
  expect(check(groups).map(i => i.id)).toEqual(['one','two','profile:one'])
  expect(check(groups)).toEqual([])
})
it('同款悬赏与竞赛使用不同编号，报名完成后刷新', () => {
  const board = {contests:[{contestId:'A',medal:'flame',medalTitle:'先锋'}],
    badges:[{contestId:'A',medal:'flame',name:'春季赛',earnedAt:1}]}
  expect(bountyBadges(board).filter(b => b.earned).map(b => b.id)).toEqual(['bounty:contest:A'])
  expect(changesProgress({config:{method:'post',url:'/api/student/bounties/contests/A/register'},data:{code:200}})).toBe(true)
})
