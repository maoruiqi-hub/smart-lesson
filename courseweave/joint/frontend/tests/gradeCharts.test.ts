import { expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { allocation, axisTitle, submissionRate } from '../src/components/grades/gradeCharts'
import TaskCharts from '../src/components/grades/TaskCharts.vue'
import ScoreDistribution from '../src/components/grades/ScoreDistribution.vue'
import GradePlot from '../src/components/grades/GradePlot.vue'
import type { BookTask, ScoreStats } from '../src/api/gradebook'

it('keeps partially assigned and zero weights distinct without normalising entered values',()=>{
  const items=allocation([{label:'作业',value:50},{label:'测验',value:0},{label:'考试',value:49.99}])
  expect(items.map(r=>r.value)).toEqual([50,0,49.99,0.01])
  expect(items[3]?.label).toBe('未分配')
  expect(allocation([{label:'作业',value:33.33},{label:'考试',value:66.67}])).toHaveLength(2)
  expect(allocation([{label:'作业',value:60},{label:'考试',value:50}]).map(r=>r.value)).toEqual([60,50])
})

it('keeps 0% submissions distinct from missing enrolment',()=>{
  expect(submissionRate({submitted:0,expected:0})).toBeNull()
  expect(submissionRate({submitted:0,expected:30})).toBe(0)
  expect(submissionRate({submitted:1,expected:30})).toBe(3.33)
  expect(axisTitle('Python 数据清洗实验 · DOCX')).toContain('DOCX')
  expect(axisTitle('Python 数据清洗实验 · PDF',true)).toContain('PDF')
  expect(axisTitle('期末考试',true)).toBe('期末\n考试')
  expect(axisTitle('数据清洗')).toBe('数据清洗')
})

it('links both charts to the table order and page',async()=>{
  const tasks=Array.from({length:8},(_,i)=>({
    taskId:8-i,taskTitle:'作业'+(8-i),average:i===0?null:0,expected:3,submitted:i?1:0,
  })) as BookTask[]
  const page=mount(TaskCharts,{props:{tasks:tasks.slice(0,6)},global:{stubs:{GradePlot:true}}})
  const charts=page.findAllComponents(GradePlot)
  expect(charts[0]!.props('items').map(r=>r.label)).toEqual(['作业8','作业7','作业6','作业5','作业4','作业3'])
  expect(charts[1]!.props('items').map(r=>r.value)).toEqual([null,0,0,0,0,0])
  await page.setProps({tasks:tasks.slice(6)})
  charts[1]!.vm.$emit('pick',1)
  expect(page.emitted('task')).toEqual([[1]])
  await page.setProps({tasks:tasks.slice(0,1)})
  expect(charts[0]!.props('items')[0]!.label).toBe('作业8')
  page.unmount()
})

it('drills into a nonempty score bin and ignores empty bins',()=>{
  const stats={count:2,distribution:[
    {label:'不足 60',min:0,max:60,count:0,rate:0},
    {label:'90–100',min:90,max:100,count:2,rate:100},
  ]} as ScoreStats
  const page=mount(ScoreDistribution,{props:{stats,task:false},global:{stubs:{GradePie:true,ElEmpty:true}}})
  const pie=page.findComponent({name:'GradePie'})
  pie.vm.$emit('pick',0)
  pie.vm.$emit('pick',1)
  expect(page.emitted('range')).toEqual([[90,100]])
  page.unmount()
})
