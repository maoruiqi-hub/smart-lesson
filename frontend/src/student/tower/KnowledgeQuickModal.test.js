import { expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import KnowledgeQuickModal from './KnowledgeQuickModal.vue'
import { snapshot } from '../study/api'

vi.mock('../study/api', () => ({snapshot:vi.fn()}))

it('速览进入原生顶层，展示先修并隔离战斗按键', async () => {
  snapshot.mockResolvedValueOnce({
    nodes:[{kpId:'1',name:'索引'},{kpId:'2',name:'切片',mastery:55}],
    edges:[{type:'prerequisite',from:'1',to:'2'}],resources:[]
  })
  const proto = HTMLDialogElement.prototype
  const show = vi.fn(), key = vi.fn()
  const original = {showModal:proto.showModal,close:proto.close}
  Object.assign(proto,{showModal:show,close:vi.fn()})
  window.addEventListener('keydown',key)
  const w = mount(KnowledgeQuickModal,{attachTo:document.body,props:{course:'1',kpId:'2'}})
  try {
    await flushPromises()
    expect(show).toHaveBeenCalledOnce()
    expect(w.text()).toMatch(/切片.*55%.*索引/)
    for (const k of ['Enter','Escape','a','b','c','d']) await w.trigger('keydown',{key:k})
    expect(key).not.toHaveBeenCalled()
    await w.trigger('cancel')
    expect(w.emitted('close')).toHaveLength(1)
  } finally {
    w.unmount()
    window.removeEventListener('keydown',key)
    Object.assign(proto,original)
  }
})
