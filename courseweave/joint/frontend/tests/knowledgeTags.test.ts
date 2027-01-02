import { afterEach, expect, it } from 'vitest'
import { enableAutoUnmount, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import KnowledgeTags from '../src/components/KnowledgeTags.vue'

enableAutoUnmount(afterEach)
const global = { plugins: [ElementPlus] }

it('uses Element Plus tags for visible topics and keeps the original names when collapsed', async () => {
  const items = ['列表切片', '函数调用', '关键字参数', '位置参数']
  const view = mount(KnowledgeTags, { global, props: { items } })
  expect(view.findAll('.el-tag [title]').map(tag => tag.attributes('title'))).toEqual(items.slice(0, 2))
  expect(view.get('button.knowledge-more').attributes('aria-label')).toBe('另有 2 个知识点')
  await view.setProps({ limit: 4 })
  expect(view.findAll('.el-tag').map(tag => tag.text())).toEqual(items)
  expect(view.find('.knowledge-more').exists()).toBe(false)
})

it('shows a placeholder when all names are blank', () => {
  const view = mount(KnowledgeTags, { global, props: { items: ['', '  '] } })
  expect(view.text()).toBe('—')
  expect(view.find('.el-tag').exists()).toBe(false)
})
