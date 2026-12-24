import { readFileSync } from 'node:fs'
import { it, expect } from 'vitest'
import { readRun, studyGraph, masteryState } from './model'

const {base, graphCase} = JSON.parse(readFileSync('../docs/02-需求与规划/T6-2三人分工/联调样例与预期结果.json','utf8'))
it('实际读档与图谱区分进度和掌握度', () => {
  const run = readRun(base.latestRun,'1')
  expect(run.runId).toBe('R7')
  expect(run.selected.nodeId).toBe('N4')
  const graph = studyGraph(base.study,['101'])
  expect(graph.find(n => n.kpId === run.selected.kpId)).toMatchObject({status:'available',masteryState:'weak'})
  expect(graph.find(n => n.kpId === '103')).toMatchObject({status:'locked',masteryState:'unknown'})
  expect([null,0,59,60,84,85].map(masteryState)).toEqual(['unknown','weak','weak','learning','learning','mastered'])
  expect(readRun(null,'1')).toBeNull()
  expect(() => readRun(base.latestRun,'01')).toThrow()
})
it('105 的两个必需前置', () => {
  const study = {nodes:graphCase.nodes.map(kpId=>({kpId})),edges:graphCase.edges.map(([from,to])=>({from,to,type:'prerequisite'}))}
  const open = done => studyGraph(study,done).filter(n=>n.status==='available').map(n=>n.kpId)
  expect(open(graphCase.cleared)).toEqual(graphCase.expectedOpen)
  expect(open([...graphCase.cleared,'102'])).toEqual(['105'])
})

it('同知识点优先可打战斗，旧局地址不覆盖当前进度', () => {
  const run = { ...base.latestRun, nodes: [
    {nodeId:'S',roomType:'shop',kpId:'102',status:'available',optional:true},
    ...base.latestRun.nodes
  ] }
  expect(readRun(run,'1',{kpId:'102'}).selected.nodeId).toBe('N4')
  expect(readRun(run,'1',{runId:'R6',nodeId:'S'}).selected.nodeId).toBe('N4')
})
