import { clampZoom } from './amap'

const states = new WeakMap()

export function zoomDuration(from, to) {
  return Math.min(560, 310 + 45 * Math.abs(to - from))
}

export function easeOutCubic(t) {
  return 1 - (1 - t) ** 3
}

function reducedMotion() {
  return typeof window !== 'undefined'
    && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
}

function stateOf(map) {
  let state = states.get(map)
  if (!state) {
    state = { frame: 0, target: null }
    states.set(map, state)
  }
  return state
}

export function cancelZoom(map) {
  const state = map && states.get(map)
  if (!state) return
  if (state.frame) cancelAnimationFrame(state.frame)
  state.frame = 0
  state.target = null
}

// Eased zoom keeps the wheel and the +/- buttons on one continuous motion: a
// new step lands on the pending target instead of restarting from the frame the
// map happens to be showing.
export function zoomBy(map, delta) {
  const current = Number(map?.getZoom?.())
  if (!Number.isFinite(current) || !delta) return
  const state = stateOf(map)
  const animating = Boolean(state.frame)
  const base = animating && Number.isFinite(state.target) ? state.target : current
  const target = clampZoom(base + delta)
  if (animating) cancelAnimationFrame(state.frame)
  state.frame = 0
  state.target = target
  if (target === current) {
    state.target = null
    return
  }
  if (reducedMotion()) {
    map.setZoom?.(target, true)
    state.target = null
    return
  }
  const startedAt = performance.now()
  const duration = zoomDuration(current, target)
  const step = (now) => {
    const progress = Math.min(1, (now - startedAt) / duration)
    const zoom = progress === 1 ? target : current + (target - current) * easeOutCubic(progress)
    map.setZoom?.(zoom, true)
    if (progress < 1) {
      state.frame = requestAnimationFrame(step)
    } else {
      state.frame = 0
      state.target = null
    }
  }
  state.frame = requestAnimationFrame(step)
}
