import { afterEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import BattleRoom from './BattleRoom.vue'

function makeRun(overrides = {}) {
  return {
    runId: 'R1',
    courseCode: '10',
    battle: {
      revision: 2,
      phase: 'answering',
      life: 75,
      coins: 30,
      stamina: 30,
      shieldUsed: false,
      enemyHp: 30,
      maxEnemyHp: 30,
      combo: 2,
      total: 5,
      turnIndex: 2,
      roomType: 'battle',
      title: '列表切片',
      nodeId: 'N1',
      evaluationId: 'E1',
      packId: 'P1',
      review: false,
      rush: false,
      drillScore: -1,
      shields: { s1: 12, s2: 8 },
      question: {
        questionId: 'Q2',
        type: 'single',
        stem: '哪个表达式可以反转列表 a？',
        options: { A: 'a[1:]', B: 'a[::-1]', C: 'a[:-1]', D: 'a[::2]' },
        intentDamage: 12,
      },
      ...overrides,
    },
  }
}

const node = { nodeId: 'N1', kpName: '列表切片', roomType: 'battle', total: 5 }

afterEach(() => {
  vi.useRealTimers()
  sessionStorage.clear()
})

describe('BattleRoom 卡牌对战与 5 态白毛小魔女', () => {
  it('局内不显示整局生命，展示单场体力、横排卡牌，点击护盾切入 guard 姿态', async () => {
    const w = mount(BattleRoom, {
      props: { run: makeRun(), node, busy: false, choosing: false, feed: null, notice: '' },
    })
    expect(w.text()).toContain('体力 30 / 30')
    expect(w.text()).not.toContain('75 / 100')
    expect(w.findAll('.optionCard')).toHaveLength(4)
    expect(w.find('.witch-actor').classes()).toContain('idle')

    await w.get('.shieldBtn').trigger('click')
    expect(w.find('.witch-actor').classes()).toContain('guard')
    expect(w.get('.shieldBtn').text()).toContain('已装强盾')
  })

  it('统一首关不消耗背包护盾，暂停时不会自动跳题', async () => {
    vi.useFakeTimers()
    const w = mount(BattleRoom, {
      props: { run: makeRun({ placement: true }), node, busy: false, choosing: false, feed: null, notice: '' },
    })
    expect(w.find('.shieldBtn').exists()).toBe(false)
    await w.setProps({ feed: { correct:true, turnIndex:2, damageDealt:12, answer:['B'], correctOptionIds:['B'] } })
    await vi.advanceTimersByTimeAsync(400)
    await w.setProps({ modal:'pause' })
    await vi.advanceTimersByTimeAsync(2000)
    expect(w.emitted('next')).toBeUndefined()
    await w.setProps({ modal:'' })
    await vi.advanceTimersByTimeAsync(900)
    expect(w.emitted('next')).toHaveLength(1)
    w.unmount()
  })

  it('每场限用 1 张护盾：shieldUsed=true 时禁用护盾槽', () => {
    const w = mount(BattleRoom, {
      props: { run: makeRun({ shieldUsed: true }), node, busy: false, choosing: false, feed: null, notice: '' },
    })
    const btn = w.get('.shieldBtn')
    expect(btn.attributes('disabled')).toBeDefined()
    expect(btn.text()).toContain('本场已用盾')
  })

  it('答对展示连击增伤拆解并播 casting 动画，约 0.86s 自动切下一题', async () => {
    vi.useFakeTimers()
    const feed = {
      turnIndex: 2,
      stem: '哪个表达式可以反转列表 a？',
      answer: ['B'],
      correctOptionIds: ['B'],
      options: { A: 'a[1:]', B: 'a[::-1]' },
      correct: true,
      damageDealt: 14,
      damageTaken: 0,
      shieldAbsorbed: 0,
      lifeRecovered: 0,
    }
    const w = mount(BattleRoom, {
      props: { run: makeRun({ combo: 3, enemyHp: 16 }), node, busy: false, choosing: false, feed, notice: '' },
    })
    expect(w.find('.witch-actor').classes()).toContain('casting')
    expect(w.get('.signalBanner').text()).toContain('伤害 14')
    expect(w.get('.signalBanner').text()).toContain('连击 +4')

    await vi.advanceTimersByTimeAsync(900)
    expect(w.emitted('next')).toHaveLength(1)
  })

  it('答错播 hurt 动画并停留在正确答案面板，不自动跳过', async () => {
    vi.useFakeTimers()
    const feed = {
      turnIndex: 2,
      stem: '哪个表达式可以反转列表 a？',
      answer: ['A'],
      correctOptionIds: ['B'],
      options: { A: 'a[1:]', B: 'a[::-1]' },
      correct: false,
      damageDealt: 0,
      damageTaken: 12,
      shieldAbsorbed: 0,
      lifeRecovered: 0,
    }
    const w = mount(BattleRoom, {
      props: { run: makeRun({ combo: 0, stamina: 18 }), node, busy: false, choosing: false, feed, notice: '' },
    })
    expect(w.find('.witch-actor').classes()).toContain('hurt')
    expect(w.get('.reviewDock').text()).toContain('正确答案')
    expect(w.get('.reviewDock').text()).toContain('a[::-1]')

    await vi.advanceTimersByTimeAsync(3000)
    expect(w.emitted('next')).toBeUndefined()

    await w.get('.reviewDock .playBtn').trigger('click')
    expect(w.emitted('next')).toHaveLength(1)
  })
})
