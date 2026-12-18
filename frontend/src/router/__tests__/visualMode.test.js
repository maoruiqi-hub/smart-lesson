import { describe, expect, it } from 'vitest'
import router from '../index'
import { VISUAL_MODE } from '../../utils/visualMode'

const gameRouteNames = new Set([
  'TowerMap',
  'DataCenter',
  'FloorView',
  'TaskDetail',
  'TaskSubmit',
  'TaskList',
  'CourseList'
])

describe('路由视觉模式映射', () => {
  const authenticatedRoutes = router.getRoutes().filter(route => route.meta.requiresAuth)

  it('所有受保护页面均显式声明视觉模式', () => {
    authenticatedRoutes.forEach(route => {
      expect([VISUAL_MODE.LEARNING, VISUAL_MODE.GAME], route.path).toContain(route.meta.visualMode)
    })
  })

  it('沉浸式学生页面使用游戏模式', () => {
    authenticatedRoutes
      .filter(route => gameRouteNames.has(route.name))
      .forEach(route => expect(route.meta.visualMode, route.path).toBe(VISUAL_MODE.GAME))
  })

  it('其他受保护页面使用学习模式', () => {
    authenticatedRoutes
      .filter(route => !gameRouteNames.has(route.name))
      .forEach(route => expect(route.meta.visualMode, route.path).toBe(VISUAL_MODE.LEARNING))
  })
})
