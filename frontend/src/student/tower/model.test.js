import { readFileSync } from 'node:fs'
import { it, expect } from 'vitest'
import { battleReviewHint, battleProgress, battleNumber, resumeRoom, readRun, studyGraph, masteryState } from './model'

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

it('撤退后返回可重试的事件房，显式定位仍优先', () => {
  const run = { ...base.latestRun, currentNodeId:'elite', nodes:[
    {nodeId:'other',roomType:'battle',status:'available'},
    {nodeId:'event',roomType:'event',boundEliteId:'elite',status:'failed',kpId:'102'},
    {nodeId:'elite',roomType:'elite',status:'locked',kpId:'102'}
  ] }
  expect(readRun(run,'1').selected.nodeId).toBe('event')
  expect(readRun(run,'1',{nodeId:'other'}).selected.nodeId).toBe('other')
  run.nodes[1].status = 'cleared'
  expect(readRun(run,'1').selected.nodeId).toBe('elite')
})

it('地图和整局进度只计算必经战，跳过的精英算通关', () => {
  const nodes = [
    { roomType:'event', enemyHp:0, status:'cleared' },
    { roomType:'elite', enemyHp:42, status:'cleared' },
    { roomType:'shop', optional:true, status:'available' },
    { roomType:'rest', optional:true, status:'available' },
    { roomType:'boss', enemyHp:54, status:'failed' }
  ]
  expect(battleProgress(nodes).required).toHaveLength(2)
  expect(battleProgress(nodes).cleared).toBe(1)
  nodes[4].status = 'cleared'
  expect(battleProgress(nodes).cleared).toBe(2)
})

it('营地和档案继续登塔会跳过刚通过的关卡与已开启的商店，未关闭的战报仍指向本场', () => {
  const run = {rulesVersion:'v2',currentNodeId:'n1',battle:{phase:'map',nodeId:'n1'},nodes:[
    {nodeId:'n1',enemyHp:30,status:'cleared'},
    {nodeId:'s',optional:true,status:'available'},
    {nodeId:'n2',enemyHp:30,status:'available'}
  ]}
  expect(resumeRoom(run).nodeId).toBe('n2')
  expect(battleNumber(run)).toBe(2)
  run.battle.phase='settled'
  expect(resumeRoom(run).nodeId).toBe('n1')
  expect(battleNumber(run)).toBe(1)
  expect(resumeRoom(null)).toBeUndefined()
})

it('精英战的备战错题不会被正式挑战全对覆盖', () => {
  const right = {turnIndex:1,correct:true}
  const wrong = {turnIndex:1,correct:false,correctOptionIds:['B'],options:{B:'正确内容'}}
  expect(battleReviewHint({turns:[right],practiceTurns:[wrong]})).toContain('备战第 1 题的正确答案是「正确内容」')
  expect(battleReviewHint({turns:[wrong],practiceTurns:[right]})).toContain('挑战第 1 题')
  expect(battleReviewHint({turns:[right]})).toContain('全部答对')
  expect(battleReviewHint({turns:[]})).toBe('')
})
