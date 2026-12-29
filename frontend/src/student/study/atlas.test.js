import { it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import { corePoint, learningNetwork, networkLayout } from './learningNetwork'
import PointLesson from './PointLesson.vue'

const nodes = [{kpId:'a',name:'索引',mastery:90,state:'mastered'}, {kpId:'b',name:'切片',mastery:55},
  {kpId:'c',name:'循环',mastery:null}, {kpId:'d',name:'查找',mastery:null,importance:5}]
const edges = [{from:'c',to:'d',type:'prerequisite'}]
it('薄弱项优先，其次是先修已满足的未练习项，有效的显式定位优先于目标', () => {
  expect(corePoint({nodes,edges})).toBe('b')
  expect(learningNetwork({nodes,edges}).index.get('kp:b').category).toBe('recommended')
  expect(corePoint({nodes:nodes.slice(2),edges})).toBe('c')
  const data = {nodes,edges,goal:{recommended:['removed','a']}}
  expect(corePoint(data)).toBe('a')
  expect(corePoint(data,'c')).toBe('c')
  const graph = learningNetwork(data)
  expect(graph.nodes[0].category).toBe('recommended')
  expect(graph.nodes.map(x => x.meta).join('')).not.toMatch(/%|％/)
  expect(networkLayout(graph,corePoint(data),600,500).particles[0]).toMatchObject({kpId:'a',x:0,y:0})
})
it('保留课程说明，分开示例和易错点', () => {
  const point = {description:'从零开始。想一想：最后一项呢？\r\n示例：\r\na[-1]\r\n易错点：空列表会越界\r\n自测：怎样读取倒数第二项？'}
  const w = mount(PointLesson,{props:{point}})
  expect(w.get('p').text()).toContain('想一想')
  expect(w.get('code').text()).toBe('a[-1]')
  expect(w.get('.caution').text()).toBe('易错点空列表会越界')
  expect(w.get('.challenge').text()).toBe('试一试怎样读取倒数第二项？')
})
