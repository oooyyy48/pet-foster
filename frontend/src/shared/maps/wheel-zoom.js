import { zoomBy } from './zoom-animation'

const STEP_PIXELS = 100
const MAX_STEPS_PER_EVENT = 3
const IDLE_MS = 500

export function wheelPixels(deltaY, deltaMode = 0) {
  const value = Number(deltaY)
  if (!Number.isFinite(value)) return 0
  if (deltaMode === 1) return value * 16
  if (deltaMode === 2) return value * 100
  return value
}

export function wheelSteps(accumulated) {
  const steps = Math.trunc(accumulated / STEP_PIXELS)
  if (!steps) return 0
  return Math.max(-MAX_STEPS_PER_EVENT, Math.min(MAX_STEPS_PER_EVENT, steps))
}

// AMap 2.0's built-in wheel controller ignores the discrete deltas a mouse
// sends (±120) while still swallowing page scroll. This module owns wheel zoom
// instead: one level per 100px of accumulated scroll, and the page keeps its
// scroll everywhere outside a hovered map.
export function createWheelZoom(map) {
  let accumulated = 0
  let idle

  function onWheel(event) {
    const delta = wheelPixels(event.deltaY, event.deltaMode)
    if (!delta) return
    event.preventDefault()
    if ((accumulated > 0 && delta < 0) || (accumulated < 0 && delta > 0)) accumulated = 0
    accumulated += delta
    const steps = wheelSteps(accumulated)
    if (steps) {
      // A single huge delta must not leave a remainder that jumps again later.
      accumulated = Math.abs(accumulated) > STEP_PIXELS * MAX_STEPS_PER_EVENT
        ? 0
        : accumulated - steps * STEP_PIXELS
      zoomBy(map, -steps)
    }
    clearTimeout(idle)
    idle = setTimeout(() => { accumulated = 0 }, IDLE_MS)
  }

  return function attach(host) {
    host.addEventListener('wheel', onWheel, { passive: false })
    return () => {
      clearTimeout(idle)
      host.removeEventListener('wheel', onWheel)
    }
  }
}
