import {it,expect} from 'vitest'
import type {MasteryMetric} from '../src/api/mastery'
import {attention} from '../src/components/grades/attention'

it('keeps class review flags separate from persistent weakness and personal results',()=>{
  const metric={stats:{valid:5,total:10,rate:45,taskCount:2,weak:false},distinctQuestions:1} as MasteryMetric
  expect(attention(metric)).toBe('同题失分待复核')
  expect(attention(metric,true)).toBe('')
  expect(attention({...metric,stats:{...metric.stats,valid:4}})).toBe('')
  expect(attention({...metric,stats:{...metric.stats,rate:60}})).toBe('')
  expect(attention({...metric,stats:{...metric.stats,taskCount:1},singleTaskAlert:true})).toBe('单次失分')
  expect(attention({...metric,stats:{...metric.stats,weak:true},distinctQuestions:2})).toBe('建议补讲')
})
