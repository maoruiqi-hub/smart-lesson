import { afterEach, it, expect } from 'vitest'
import { draftFor } from './turnDraft'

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
