import {it,expect,vi,beforeEach} from 'vitest'
const getMock=vi.hoisted(()=>vi.fn())
const getMasteryMock=vi.hoisted(()=>vi.fn())
vi.mock('../src/api/teaching',()=>({get:getMock,studio:'/api/teacher/teaching'}))
vi.mock('../src/api/mastery',()=>({getMastery:getMasteryMock}))
import {authState} from '../src/stores/authStorage'
import {classChecks,classEvidence,classMasteryNodes,coverage,invalidateClassEvidence,targetFor,unseen,type ClassEvidence} from '../src/components/teaching/classEvidence'
import {timing,type CheckSummary} from '../src/components/teaching/checkEvidence'
const history:ClassEvidence={usedIds:[77],usedStems:['写出  运行结果'],unavailable:0,homework:[
  {taskId:3,title:'第一份',nodes:{5:{CORRECT:1,ERROR:1,R:150.5,RCount:2},6:{MISSING:3}}},
  {taskId:4,title:'第二份',nodes:{5:{MISSING:1,UNCERTAIN:1,R:80.5,RCount:1}}}
]}
beforeEach(()=>{
  getMock.mockReset()
  getMasteryMock.mockReset()
  invalidateClassEvidence()
  authState.user={id:41001,username:'demoTeacher',realName:'演示教师',userType:'TEACHER'}
})
it('counts reviewed submissions by node, keeping unknowns separate and averaging dimensions by report',()=>{
  expect(coverage(history,5)).toMatchObject({total:4,weak:2,unknown:1,correct:1,manual:0,classManual:0,dimensions:['内容相关性 77.0（3 份）']})
  expect(coverage(history,8).total).toBe(0)
  const withManual:ClassEvidence={...history,manualConfirmed:3,manualByNode:{5:2,9:1}}
  expect(coverage(withManual,5)).toMatchObject({total:4,manual:2,classManual:0})
  expect(coverage(withManual,8)).toMatchObject({total:0,manual:0,classManual:0})
  const untagged:ClassEvidence={...history,manualConfirmed:2,manualByNode:{}}
  expect(coverage(untagged,8)).toMatchObject({total:0,manual:0,classManual:2})
})
it('blocks both matching question ids and duplicate normalized stems',()=>{
  const accept=unseen(history)
  expect(accept({id:77,stem:'新题干'})).toBe(false)
  expect(accept({id:78,stem:' 写出\n运行结果 '})).toBe(false)
  expect(accept({id:78,stem:'改变参数'})).toBe(true)
})
it('maps only fixed teaching actions and distinguishes an early exercise from a completed lesson',()=>{
  const row:CheckSummary={opened:'2026-01-01T12:00',plannedStart:'2026-01-02T12:00',sourceCheck:'origin',enrolled:1,
    first:{submitted:1,correct:0},retest:{submitted:1,correct:0},
    preview:{nodeId:5,node:'连接',stamp:'s',title:'订单',draft:{type:'PAIR'}},
    learners:[{studentId:45,name:'姓名',retest:{value:9,correct:false,confidence:'SURE',example:false,evidence:'忽略门店，原文'}}]}
  expect(timing(row)).toContain('尚未开始')
  expect(targetFor(5,history,[row])).toContain('跨门店')
  expect(targetFor(5,history,[row])).not.toMatch(/姓名|原文|45/)
})
it('deduplicates concurrent and repeated class evidence reads, isolates accounts, and skips caching errors',async()=>{
  getMock.mockResolvedValueOnce(history)
  const [a,b]=await Promise.all([classEvidence(700),classEvidence(700)])
  const c=await classEvidence(700)
  expect(a).toBe(history);expect(b).toBe(history);expect(c).toBe(history)
  expect(getMock).toHaveBeenCalledTimes(1)

  authState.user={id:41002,username:'otherTeacher',realName:'其他教师',userType:'TEACHER'}
  getMock.mockResolvedValueOnce({...history,unavailable:1})
  expect((await classEvidence(700)).unavailable).toBe(1)
  expect(getMock).toHaveBeenCalledTimes(2)

  invalidateClassEvidence(700)
  getMock.mockRejectedValueOnce(new Error('network'))
  await expect(classChecks(700)).rejects.toThrow('network')
  getMock.mockResolvedValueOnce([])
  expect(await classChecks(700)).toEqual([])

  getMasteryMock.mockResolvedValueOnce({data:{nodes:[{id:5}]}})
  expect(await classMasteryNodes(700)).toEqual([{id:5}])
  expect(await classMasteryNodes(700)).toEqual([{id:5}])
  expect(getMasteryMock).toHaveBeenCalledTimes(1)
})
