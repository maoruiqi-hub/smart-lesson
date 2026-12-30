import {it,expect} from 'vitest'
import {attention} from '../src/components/grades/attention'
import {removalTrace} from '../src/views/student/listTrace'
import type {MasteryMetric} from '../src/api/mastery'

it('does not promote repeated questions or one assessment to lasting weakness',()=>{
  const n={stats:{valid:3,total:6,taskCount:2,rate:59,weak:false},distinctQuestions:1} as MasteryMetric
  expect(attention(n)).toBe('同题失分待复核')
  expect(attention(n,true)).toBe('')
  n.stats.total=7
  expect(attention(n)).toBe('')
  n.singleTaskAlert=true
  n.stats.taskCount=1
  expect(attention(n)).toBe('单次失分')
  n.stats.valid=0
  expect(attention(n)).toBe('')
})

it('traces live list.remove including duplicate values without running arbitrary input',()=>{
  expect(removalTrace('遍历 [2,4,5] 原地删偶')).toContain('最终为 [4, 5]')
  expect(removalTrace('遍历 [2,4,4,5] 删除偶数')).toContain('最终为 [4, 5]')
  expect(removalTrace('原地删偶 [-2,0,1,2]')).toContain('最终为 [0, 1]')
  expect(removalTrace('原地删偶 [a(), 2]')).toBeUndefined()
  expect(removalTrace('原地删偶 [2,4] 和 [2,6]')).toBeUndefined()
})
