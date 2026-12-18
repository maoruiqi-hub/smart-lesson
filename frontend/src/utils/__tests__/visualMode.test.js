import { describe, expect, it } from 'vitest'
import { resolveVisualMode, VISUAL_MODE } from '../visualMode'

describe('学生页面视觉模式', () => {
  it('保留显式游戏模式', () => {
    expect(resolveVisualMode(VISUAL_MODE.GAME)).toBe(VISUAL_MODE.GAME)
  })

  it('保留显式学习模式', () => {
    expect(resolveVisualMode(VISUAL_MODE.LEARNING)).toBe(VISUAL_MODE.LEARNING)
  })

  it.each([undefined, null, '', 'dark', 'unknown'])('未知模式 %s 安全回退到学习模式', mode => {
    expect(resolveVisualMode(mode)).toBe(VISUAL_MODE.LEARNING)
  })
})
