import { expect, it, vi } from 'vitest'
import { flushPromises, shallowMount } from '@vue/test-utils'
import TowerEntry from './TowerEntry.vue'
import RouteMap from './RouteMap.vue'
import { latestRun } from './api'

vi.mock('vue-router',()=>({useRoute:()=>({query:{nodeId:'fire'}}),useRouter:()=>({})}))
vi.mock('../../utils/authContext',()=>({getStudentId:()=>1,getCourseId:()=> '1',courseLabel:()=> '课程'}))
vi.mock('./api',()=>({latestRun:vi.fn()}))
vi.mock('../study/api',()=>({unwrap:x=>x}))
vi.mock('../../data/gameAssetManifest',()=>({mapLegendIcons:{},referenceTokenIcons:{}}))

const battle = {nodeId:'a',roomType:'battle',status:'cleared',kpName:'切片',total:5,requires:[],missing:[],col:1}
it('篝火弹窗只列出已通关的普通和精英关卡及对应题量', async ()=>{
  latestRun.mockResolvedValueOnce({
    runId:'R',courseCode:'1',status:'active',battle:{phase:'map',life:75},edges:[],
    nodes:[battle,{...battle,nodeId:'b',roomType:'elite',kpName:'循环',total:8},
      {...battle,nodeId:'c',status:'locked'},
      {...battle,nodeId:'fire',roomType:'rest',optional:true,status:'available'}]
  })
  const w=shallowMount(TowerEntry,{global:{stubs:{RouteMap:false}}})
  await flushPromises()
  const dialog=w.get('dialog.node-panel').element
  dialog.showModal=()=>{dialog.open=true}
  dialog.close=()=>{dialog.open=false}
  await w.get('[data-node="fire"]').trigger('click')
  expect(dialog.open).toBe(true)
  expect(w.findAll('.review-list .entry').map(r=>r.get('span').text())).toEqual(['切片普通复习 · 5 题','循环精英复习 · 8 题'])
  w.unmount()
})

it('首关选难度前关闭节点弹窗，卸载时清理弹窗', async ()=>{
  const close=vi.fn()
  const run={journey:{difficulty:''},battle:{phase:'settled',outcome:'won'},nodes:[battle],edges:[]}
  const w=shallowMount(RouteMap,{props:{run,node:battle,onDifficulty:()=>expect(close).toHaveBeenCalledOnce()}})
  w.get('dialog').element.close=close
  await w.get('.spire-button').trigger('click')
  expect(w.emitted('difficulty')).toHaveLength(1)
  w.unmount()
  expect(close).toHaveBeenCalledTimes(2)
})
