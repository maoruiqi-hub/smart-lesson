import { describe, expect, it } from 'vitest'
import { routeBoard } from './routeBoard'
import { battleNumber, readRun, campGame } from './model'

function journey(cleared=false) {
  const nodes = [
    {nodeId:'a',enemyHp:30,status:'cleared',roomType:'battle',col:1},
    {nodeId:'shop',optional:true,status:'available',roomType:'shop',requires:['a'],col:2},
    {nodeId:'prep',boundEliteId:'e',status:cleared?'cleared':'available',roomType:'event',requires:['a'],col:1},
    {nodeId:'e',enemyHp:42,status:cleared?'cleared':'locked',roomType:'elite',requires:['prep'],col:1},
    {nodeId:'b',enemyHp:54,status:cleared?'available':'locked',roomType:'boss',requires:['e'],col:1},
  ]
  return {runId:'R',courseCode:'1',currentNodeId:cleared?'b':'prep',journey:{difficulty:'medium'},rulesVersion:'journey-1',
    battle:{phase:'map'},nodes,edges:nodes.slice(1).map(n=>({fromNodeId:n.requires[0],toNodeId:n.nodeId}))}
}

describe('登塔卷轴',()=>{
  it('精英备战与精英战合为一关，补给与主线分开',()=>{
    const run=journey(), board=routeBoard(run)
    expect(battleNumber(run)).toBe(2)
    expect(board.markers.map(n=>n.level)).toEqual([1,undefined,2,3])
    expect(board.markers.filter(n=>['a','b'].includes(n.nodeId)).map(n=>n.x)).toEqual([50,50])
    expect(board.markers.filter(n=>['prep','shop'].includes(n.nodeId)).map(n=>n.x).sort()).toEqual([25,75])
    expect(board.edges.map(e=>[e.from,e.to])).toEqual([['a','shop'],['a','prep'],['prep','b']])
    expect(readRun(run,'1',{nodeId:'e'}).selected.nodeId).toBe('prep')
  })
  it('过关后点击精英节点可以复习，继续挑战指向首领',()=>{
    const run=journey(true), board=routeBoard(run)
    expect(readRun(run,'1',{nodeId:'prep'}).selected.nodeId).toBe('e')
    expect(board.resolve('prep')).toBe('e')
    expect(battleNumber(run)).toBe(3)
    expect(board.markers.find(n=>n.level===2).status).toBe('cleared')
  })
})

it('旧背包映射到小药，新背包按两种药合计容量',()=>{
  expect(campGame({battle:{potions:2}}).inventory).toEqual({small_potion:2,large_potion:0})
  expect(campGame({battle:{smallPotions:1,largePotions:2}})).toMatchObject({
    inventory:{small_potion:1,large_potion:2},potionCount:3,maxPotions:3
  })
})
