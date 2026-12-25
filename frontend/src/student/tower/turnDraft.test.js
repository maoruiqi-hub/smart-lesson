import { afterEach, it, expect, vi } from 'vitest'
import { draftFor, feedbackFor, loadoutFor } from './turnDraft'

const run = { courseCode:'1', runId:'R7' }
const battle = { nodeId:'N4', evaluationId:'E', packId:'P', revision:3, turnIndex:3,
  phase:'answering', question:{ questionId:'Q', type:'multi', options:{A:'a',B:'b'} }, shields:{S:12} }
const draft = draftFor('7701', run, battle)
afterEach(()=>sessionStorage.clear())

it('只在相同身份和回合恢复选择，不跨题包或存档', ()=>{
  draft.save(['B','A'],'S')
  expect(draftFor('7701',run,battle).read()).toEqual({selected:['B','A'],shield:'S'})
  for (const field of ['nodeId','evaluationId','packId','revision','turnIndex']) {
    expect(draftFor('7701',run,{...battle,[field]:'changed'}).read().selected).toEqual([])
  }
  expect(draftFor('other',run,battle).read().shield).toBeNull()
  expect(draftFor('7701',{...run,courseCode:'2'},battle).read().selected).toEqual([])
  expect(draftFor('7701',run,{...battle,shields:{}}).read().shield).toBeNull()
  draft.save([],null)
  expect(draft.read().selected).toEqual([])
})
it('丢弃无效选项和重复卡牌', ()=>{
  for(const value of [['Z'],['A','A']]) {
    draft.save(value,null)
    expect(draft.read().selected).toEqual([])
  }
})

it('反馈仅恢复本学生已批改的回合，备战转换后仍可重读', () => {
  const pointer=feedbackFor('7701',run)
  const grading={revision:4,practiceId:'E',practiceTurns:[{}, {}, {turnIndex:3, correct:true}],evaluationId:'F',answers:[]}
  pointer.mark(battle)
  expect(pointer.read(grading)).toEqual({turnIndex:3,correct:true})
  expect(feedbackFor('7702',run).read(grading)).toBeNull()
  expect(pointer.read({...grading,revision:5})).toBeNull()
  pointer.clear()
  expect(pointer.read(grading)).toBeNull()
})
it('存储被禁用时仍停留在本题结果，点击下一题后清除', () => {
  const mock = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {throw Error('disabled')})
  try {
    const pointer=feedbackFor('7701',run)
    const result={revision:4,evaluationId:'E',answers:[{}, {}, {turnIndex:3,correct:false}]}
    pointer.mark(battle)
    expect(feedbackFor('7701',run).read(result)).toEqual({turnIndex:3,correct:false})
    pointer.clear()
    expect(pointer.read(result)).toBeNull()
  } finally {mock.mockRestore()}
})

it('预选盾按账号、课程和塔局隔离，在可消耗的第一题只带入一次', ()=>{
  const first={...battle,turnIndex:1,shields:{practice:12,strong:12,weak:8},practiceShield:'practice'}
  const choice=loadoutFor('7701',run)
  choice.set('strong')
  expect(loadoutFor('7702',run).take(first)).toBeNull()
  expect(loadoutFor('7701',{...run,courseCode:'2'}).take(first)).toBeNull()
  expect(loadoutFor('7701',{...run,runId:'R8'}).take(first)).toBeNull()
  expect(choice.take({...first,review:true})).toBeNull()
  expect(choice.take({...first,phase:'drill'})).toBeNull()
  expect(choice.take({...first,turnIndex:2})).toBeNull()
  expect(choice.read()).toBe('strong')
  expect(choice.take(first)).toBe('strong')
  expect(choice.take(first)).toBeNull()
  choice.set('light')
  expect(choice.take(first)).toBe('weak')
})
