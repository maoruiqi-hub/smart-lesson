import {describe,expect,it} from 'vitest'
import {weighted,defaults} from '../src/api/grading'

describe('教师复核试算',()=>{
  const weights=defaults().weights
  const scores={R:90,L:80,K:85,I:70}
  it.each([[100,83],[50,41.5],[20,16.6]])('按任务满分 %i 换算',(max,expected)=>{
    expect(weighted(scores,weights,max)).toBe(expected)
  })
  it('输入不完整时保留未评分状态',()=>{
    expect(weighted({K:90},weights,50)).toBeUndefined()
  })
  it('仅在最后对结果取两位小数',()=>{
    expect(weighted(scores,{R:40,L:25,K:35,I:0},50)).toBe(42.88)
  })
  it('调整维度后立即更新建议总分',()=>{
    expect(weighted({...scores,R:95},weights,50)).toBe(42.25)
  })
})
