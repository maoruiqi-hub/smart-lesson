import { afterEach, describe, expect, it, vi } from 'vitest'
import { askTutor } from './api'
import { flushPromises, mount } from '@vue/test-utils'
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
  it('局内不显示整局生命，展示单场体力、横排卡牌，无护盾槽', async () => {
    const w = mount(BattleRoom, {
      props: { run: makeRun(), node, busy: false, choosing: false, feed: null, notice: '' },
    })
    expect(w.text()).toContain('体力 30 / 30')
    expect(w.text()).not.toContain('75 / 100')
    expect(w.findAll('.optionCard')).toHaveLength(4)
    expect(w.find('.witch-actor').classes()).toContain('idle')

    expect(w.find('.shieldBtn').exists()).toBe(false)
    w.unmount()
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

  it('动态体力与速览快捷键隔离', async () => {
    const w = mount(BattleRoom, { props: { run:makeRun({maxStamina:40}), node, modal:'knowledge' } })
    expect(w.text()).toContain('体力 30 / 40')
    for (const key of ['A','Enter','Escape']) window.dispatchEvent(new KeyboardEvent('keydown',{key}))
    expect(w.emitted('turn')).toBeUndefined()
    expect(w.emitted('pause')).toBeUndefined()
    w.unmount()
  })

  it('答对展示固定伤害并播 casting 动画，约 0.86s 自动切下一题', async () => {
    vi.useFakeTimers()
    const feed = {
      turnIndex: 2,
      stem: '哪个表达式可以反转列表 a？',
      answer: ['B'],
      correctOptionIds: ['B'],
      options: { A: 'a[1:]', B: 'a[::-1]' },
      correct: true,
      damageDealt: 10,
      damageTaken: 0,
      shieldAbsorbed: 0,
      lifeRecovered: 0,
    }
    const w = mount(BattleRoom, {
      props: { run: makeRun({ combo: 3, enemyHp: 16 }), node, busy: false, choosing: false, feed, notice: '' },
    })
    expect(w.find('.witch-actor').classes()).toContain('casting')
    expect(w.get('.signalBanner').text()).toContain('伤害 10')
    expect(w.get('.signalBanner').text()).not.toContain('连击')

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
      damageTaken: 10,
      shieldAbsorbed: 0,
      lifeRecovered: 0,
    }
    const w = mount(BattleRoom, {
      props: { run: makeRun({ combo: 0, stamina: 20 }), node, busy: false, choosing: false, feed, notice: '' },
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

vi.mock('./api',()=>({askTutor:vi.fn(),newActionId:()=> 't1'}))

describe('当前题 AI 导师',()=>{
  const reply={source:'local',reply:'<b>先看边界</b>',rewardDelta:5,coins:35,revision:3,
    nodeId:'N1',evaluationId:'E1',turnIndex:2,questionId:'Q2',tutorRewarded:true}
  async function openTutor(){
    const w=mount(BattleRoom,{props:{run:makeRun(),node}})
    const dialog=w.get('dialog.tutor').element
    dialog.showModal=()=>{dialog.open=true}
    dialog.close=()=>{dialog.open=false}
    await w.get('.optionCard').trigger('click')
    await w.get('.tutor-button').trigger('click')
    expect(dialog.open).toBe(true)
    await w.get('textarea').setValue('如何分析？')
    return w
  }

  it('首问仅提交题目标识和提问，保留草稿，屏蔽底层快捷键，按纯文本显示',async()=>{
    askTutor.mockResolvedValueOnce({data:{code:200,data:reply}})
    const w=await openTutor()
    for(const key of ['B','Enter','Escape'])window.dispatchEvent(new KeyboardEvent('keydown',{key}))
    expect(w.emitted('pause')).toBeUndefined()
    expect(w.emitted('turn')).toBeUndefined()
    expect(w.get('dialog').text()).toContain('列表切片')
    await w.get('form').trigger('submit')
    await flushPromises()
    expect(askTutor.mock.calls.at(-1)[2]).toEqual({actionId:'t1',revision:2,evaluationId:'E1',turnIndex:2,
      questionId:'Q2',message:'如何分析？'})
    expect(w.get('dialog').text()).toContain('本地思路提示')
    expect(w.get('dialog').text()).toContain('<b>先看边界</b>')
    expect(w.emitted('tutor')[0][0]).toMatchObject({coins:35,revision:3})
    const run=makeRun({coins:35,revision:3,tutorRewarded:true})
    await w.setProps({run})
    await w.get('dialog').trigger('cancel')
    expect(w.get('.tutor-button').text()).toContain('已领取')
    expect(w.get('.optionCard').classes()).toContain('selected')
    w.unmount()
    const resumed=mount(BattleRoom,{props:{run,node}})
    expect(resumed.get('.optionCard').classes()).toContain('selected')
    resumed.unmount()
  })

  it('未收到有效回复时可重试，切题丢弃旧请求结果',async()=>{
    askTutor.mockRejectedValueOnce({response:{status:502}})
    const w=await openTutor()
    await w.get('form').trigger('submit')
    await flushPromises()
    expect(w.get('[role=alert]').text()).toContain('重试')
    expect(w.emitted('tutor')).toBeUndefined()
    let finish
    askTutor.mockReturnValueOnce(new Promise(resolve=>{finish=resolve}))
    await w.get('form').trigger('submit')
    await w.get('dialog').trigger('cancel')
    await w.setProps({run:makeRun({turnIndex:3})})
    finish({data:{code:200,data:reply}})
    await flushPromises()
    expect(w.emitted('tutor')).toBeUndefined()
    w.unmount()
  })

  it('关闭后同题迟到的成功回复同步余额，不重开面板或重复发送',async()=>{
    let finish
    askTutor.mockClear()
    askTutor.mockReturnValueOnce(new Promise(resolve=>{finish=resolve}))
    const w=await openTutor()
    await w.get('form').trigger('submit')
    await w.get('form').trigger('submit')
    expect(askTutor).toHaveBeenCalledOnce()
    await w.get('dialog').trigger('cancel')
    finish({data:{code:200,data:reply}})
    await flushPromises()
    expect(w.get('dialog').element.open).toBe(false)
    expect(w.emitted('tutor')).toHaveLength(1)
    expect(w.emitted('tutor')[0][0].coins).toBe(35)
    w.unmount()
  })

  it('追击可领奖，复习和备战仅提示，反馈与策略页无入口',async()=>{
    const w=mount(BattleRoom,{props:{run:makeRun({phase:'bonus'}),node}})
    expect(w.get('.tutor-button').text()).toContain('首问 +5 金')
    for(const change of [{review:true},{phase:'drill'}]){
      await w.setProps({run:makeRun(change)})
      expect(w.get('.tutor-button').text()).toContain('仅提示')
    }
    await w.setProps({feed:{turnIndex:1,answer:['B'],correctOptionIds:['A']}})
    expect(w.find('.tutor-button').exists()).toBe(false)
    await w.setProps({feed:null,choosing:true})
    expect(w.find('.tutor-button').exists()).toBe(false)
    w.unmount()
  })
})
