import { onBeforeUnmount, onMounted, shallowRef, watch } from 'vue'
import { START_LOCATION, useRouter } from 'vue-router'

const routeSignals = new WeakMap()
const claimed = new WeakSet()
const reducedMotion = '(prefers-reduced-motion: reduce)'
const targetSelector = '[data-page-enter]'
// One status source reserves the second wave until the primary content settles.
// "shell" is visible at navigation; "body" / "row" are the first result only.
const stateSelector = '[data-page-enter-state]'
const interruptEvents = ['pointerdown', 'keydown', 'focusin', 'input']

function identity(route) {
  return JSON.stringify([route.name ?? route.path, Object.entries(route.params).sort()])
}

function queryKey(route) {
  return JSON.stringify(Object.entries(route.query).sort())
}

export function installPageEntrance(router) {
  const signal = shallowRef(null)
  routeSignals.set(router, signal)
  router.afterEach((to, from, failure) => {
    if (failure) return
    if (identity(to) === identity(from)) {
      // A filter/history change can replace the initial result while it is still pending.
      if (signal.value && !signal.value.skipBody && queryKey(to) !== queryKey(from)) {
        signal.value = { ...signal.value, skipBody: true }
      }
      return
    }
    signal.value = from !== START_LOCATION && to.meta.requiresAuth
      ? { visit: {}, skipBody: false }
      : null
  })
}

function playWave(main, groups, animations) {
  const rowCounts = new Map()
  let index = 0
  for (const target of main.querySelectorAll(targetSelector)) {
    const kind = target.dataset.pageEnter
    if (!groups.includes(kind)
      || target.parentElement.closest(targetSelector)
      || target.closest('dialog, [role="dialog"], [inert], [hidden]')
      || !target.getClientRects().length
      || getComputedStyle(target).visibility !== 'visible') continue

    if (kind === 'row') {
      const count = rowCounts.get(target.parentElement) ?? 0
      if (count >= 6) continue
      rowCounts.set(target.parentElement, count + 1)
    }

    const animation = target.animate([
      { opacity: 0.78, translate: '0 8px' },
      { opacity: 1, translate: '0 0' },
    ], {
      duration: 220,
      delay: Math.min(index++ * 24, 120),
      easing: 'cubic-bezier(0.16, 1, 0.3, 1)',
      fill: 'backwards',
    })
    animation.id = 'route-page-enter'
    animations.add(animation)
    const release = () => animations.delete(animation)
    animation.finished.then(release, release)
  }
}

function enter(main, skipBody) {
  const media = window.matchMedia(reducedMotion)
  if (media.matches || document.hidden || typeof main.animate !== 'function'
    || !window.CSS?.supports('translate', '0 8px')
    || (main !== document.activeElement && main.contains(document.activeElement))) return

  const animations = new Set()
  let observer
  let stopped = false
  const state = () => main.querySelector(stateSelector)?.dataset.pageEnterState
  const stopWaiting = () => {
    observer?.disconnect()
    observer = undefined
  }
  const stop = () => {
    if (stopped) return
    stopped = true
    stopWaiting()
    for (const animation of animations) animation.cancel()
    animations.clear()
    for (const event of interruptEvents) main.removeEventListener(event, stop, true)
    media.removeEventListener('change', stop)
    document.removeEventListener('visibilitychange', stop)
  }

  for (const event of interruptEvents) main.addEventListener(event, stop, true)
  media.addEventListener('change', stop)
  document.addEventListener('visibilitychange', stop)

  const initial = state()
  playWave(main, skipBody || initial === 'pending' || initial === 'settled'
    ? ['shell']
    : ['shell', 'body', 'row'], animations)

  if (!skipBody && initial === 'pending') {
    observer = new MutationObserver(() => {
      if (stopped) return
      const next = state()
      if (next === 'pending') return
      stopWaiting()
      if (next === 'ready') playWave(main, ['body', 'row'], animations)
    })
    observer.observe(main, { childList: true, subtree: true, attributes: true, attributeFilter: ['data-page-enter-state'] })
  }

  return { stop, stopWaiting }
}

export function usePageEntrance(main) {
  const signal = routeSignals.get(useRouter())
  let current
  onMounted(() => {
    if (!signal) return
    watch(signal, (next, previous) => {
      if (next && next.visit === previous?.visit) {
        if (next.skipBody) current?.stopWaiting()
        return
      }
      current?.stop()
      current = undefined
      if (!next || !main.value || claimed.has(next.visit)) return
      claimed.add(next.visit)
      current = enter(main.value, next.skipBody)
    }, { immediate: true, flush: 'post' })
  })
  onBeforeUnmount(() => current?.stop())
}
