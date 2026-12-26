import { afterEach, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ExplorationHall from './ExplorationHall.vue'
import { loadImages } from './assets'
import { paint } from './render'

vi.mock('./assets', () => ({loadImages:vi.fn()}))
vi.mock('./render', () => ({paint:vi.fn(() => true)}))

const manifest = {
  schemaVersion:'1.2.0',timeOfDay:{dayStartHour:6,nightStartHour:19},
  layers:{themes:{day:{},night:{}}},
  world:{width:300,height:180,spawn:{x:50,y:50,dir:'down'},walkBounds:{x:0,y:0,w:300,h:180}},
  hero:{spriteSheet:'sprite',directions:{right:2},footHitbox:{offsetX:-1,offsetY:-1,w:2,h:2}},
  entities:[{id:'board-graph',target:{action:'graph'},sprite:{type:'baked'},name:'地图',labelPoint:{x:65,y:20},prompt:'打开地图',x:65,y:50,anchor:{y:1},
    renderHeight:10,zBaselineY:50,interactZone:{x:60,y:40,w:20,h:20}}]
}
let wrapper
async function start(courseId='1') {
  vi.useFakeTimers({toFake:['requestAnimationFrame','cancelAnimationFrame','setInterval','clearInterval','Date']})
  vi.setSystemTime(new Date(2026,0,1,18,59,59))
  vi.spyOn(HTMLCanvasElement.prototype,'getContext').mockReturnValue({})
  loadImages.mockResolvedValue(new Map([['sprite',{}]]))
  wrapper = mount(ExplorationHall,{props:{manifest,student:'7',courseId}})
  await flushPromises()
  await vi.advanceTimersByTimeAsync(20)
}
const key = (code,type='keydown',repeat=false) => window.dispatchEvent(new KeyboardEvent(type,{code,repeat}))
afterEach(() => {
  wrapper?.unmount()
  sessionStorage.clear()
  vi.restoreAllMocks()
  vi.useRealTimers()
})
it('靠近提示、F 防连发、弹窗冻结、松键与失焦停止、离开取消提示',async()=>{
  await start()
  expect(wrapper.find('.sign').exists()).toBe(false)
  key('KeyF')
  expect(wrapper.emitted('action')).toBeUndefined()
  key('ArrowRight')
  await vi.advanceTimersByTimeAsync(260)
  key('ArrowRight','keyup')
  expect(wrapper.get('.sign').text()).toContain('地图')
  expect(wrapper.find('.hint').exists()).toBe(false)
  key('KeyF')
  key('KeyF','keydown',true)
  await wrapper.setProps({paused:true})
  key('KeyF')
  key('KeyA')
  await vi.advanceTimersByTimeAsync(600)
  expect(wrapper.emitted('action')).toEqual([['graph']])
  await wrapper.setProps({paused:false})
  key('KeyD')
  window.dispatchEvent(new Event('blur'))
  await vi.advanceTimersByTimeAsync(500)
  expect(wrapper.find('.sign.near').exists()).toBe(true)
  expect(wrapper.attributes('data-theme')).toBe('night')
  key('KeyA')
  await vi.advanceTimersByTimeAsync(300)
  expect(wrapper.find('.sign.near').exists()).toBe(false)
  expect(paint).toHaveBeenCalled()
})
it('离开时停止绘制，返回原课恢复位置，其他课独立出生',async()=>{
  await start()
  key('KeyD')
  await vi.advanceTimersByTimeAsync(260)
  wrapper.unmount()
  paint.mockClear()
  await vi.advanceTimersByTimeAsync(500)
  expect(paint).not.toHaveBeenCalled()
  await start()
  expect(wrapper.find('.sign.near').exists()).toBe(true)
  wrapper.unmount()
  await start('2')
  expect(wrapper.find('.sign.near').exists()).toBe(false)
  expect(wrapper.find('.sign').exists()).toBe(false)
  key('KeyD')
  await vi.advanceTimersByTimeAsync(260)
  await wrapper.get('.sign').trigger('click')
  expect(wrapper.emitted('action')).toEqual([['graph']])
})
