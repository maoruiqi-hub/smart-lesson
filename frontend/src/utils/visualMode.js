export const VISUAL_MODE = Object.freeze({
  LEARNING: 'learning',
  GAME: 'game'
})

export const resolveVisualMode = mode =>
  mode === VISUAL_MODE.GAME ? VISUAL_MODE.GAME : VISUAL_MODE.LEARNING
