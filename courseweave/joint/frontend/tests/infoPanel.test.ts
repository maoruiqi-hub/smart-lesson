import { expect,it } from 'vitest'
import { mount } from '@vue/test-utils'
import InfoPanel from '../src/components/shared/InfoPanel.vue'

it('shows a keyboard-accessible action and connects the button to its detail region',async()=>{
  const panel=mount(InfoPanel,{slots:{title:'评分依据',default:'作答原文'},attachTo:document.body})
  const button=panel.get('button')
  const content=panel.get('.info-content')
  expect(button.attributes('aria-controls')).toEqual(content.attributes('id'))
  expect(button.text()).toContain('查看')
  expect(content.isVisible()).toBe(false)
  await button.trigger('click')
  expect(button.text()).toContain('收起')
  expect(button.attributes('aria-expanded')).toBe('true')
  expect(content.isVisible()).toBe(true)
  await button.trigger('click')
  expect(content.isVisible()).toBe(false)
  panel.unmount()
})
