import { expect, it } from 'vitest'
import { changesProgress } from './badges'

const post=(url,data,code=200)=>changesProgress({config:{method:'post',url},data:{data,code}})
it('只在成功过关时检查新增的登塔成就',()=>{
  const base='/api/students/1/tower-run/v2/run/nodes/id/'
  expect(post(base+'turns',{phase:'answering'})).toBe(false)
  expect(post(base+'turns',{phase:'settled',review:true})).toBe(false)
  expect(post(base+'turns',{phase:'settled',outcome:'failed'})).toBe(false)
  expect(post(base+'event',{phase:'settled',outcome:'skipped'})).toBe(true)
  expect(post(base+'turns',{phase:'settled',outcome:'survived'})).toBe(true)
  expect(post(base+'difficulty',{phase:'map'})).toBe(false)
})
it('学习任务实际完成后检查成就',()=>{
  expect(post('/api/student/study/events/batch',{completed:[]})).toBe(false)
  expect(post('/api/student/study/events/batch',{completed:['read']})).toBe(true)
  expect(post('/api/student/drills/d/submit',{})).toBe(true)
  expect(post('/api/tasks/t/submit',null,409)).toBe(false)
  expect(post('/api/tasks/t/submit',{})).toBe(true)
})
