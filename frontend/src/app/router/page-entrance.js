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

// Three workspaces share the same choreography, with different weight:
// customer is softer and more generous, institution is compact, admin is quick and precise.
const profiles = {
  customer: {
    ease: 'cubic-bezier(.16, 1, .3, 1)',
    shell: { duration: 280, rise: 10, scale: 0.997, from: 0.35, stagger: 26, steps: 4 },
    body: { duration: 436, rise: 24, scale: 0.972, from: 0, stagger: 48, steps: 4, overshoot: 1.6, overshootScale: 0.0018 },
    row: { duration: 330, rise: 14, from: 0, stagger: 38, steps: 6, maxRows: 8 },
    bodyLead: 70,
    rowLead: 130,
  },
  institution: {
    ease: 'cubic-bezier(.2, 1, .32, 1)',
    shell: { duration: 260, rise: 8, scale: 0.998, from: 0.4, stagger: 22, steps: 4 },
    body: { duration: 380, rise: 16, scale: 0.984, from: 0.15, stagger: 42, steps: 4, overshoot: 0.8, overshootScale: 0.0008 },
    row: { duration: 280, rise: 10, from: 0.15, stagger: 30, steps: 6, maxRows: 8 },
    bodyLead: 55,
    rowLead: 105,
  },
  admin: {
    ease: 'cubic-bezier(.22, 1, .36, 1)',
    shell: { duration: 220, rise: 7, scale: 0.999, from: 0.45, stagger: 18, steps: 4 },
    body: { duration: 320, rise: 12, scale: 0.99, from: 0.55, stagger: 34, steps: 5, overshoot: 0, overshootScale: 0 },
    row: { duration: 250, rise: 8, from: 0.55, stagger: 24, steps: 6, maxRows: 10 },
    bodyLead: 45,
    rowLead: 90,
  },
}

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

function lift(y, scale = 1) {
  // Keep a target's own transform untouched; only the individual transform
  // properties are animated. Older engines fall back to a composed transform.
  return typeof CSS !== 'undefined' && CSS.supports?.('translate', '0 1px')
    ? { translate: `0 ${y}px`, scale }
    : { transform: `translate3d(0, ${y}px, 0) scale(${scale})` }
}

function framesFor(kind, profile) {
  const rise = profile.rise
  if (kind === 'body') {
    return [
      { opacity: profile.from, ...lift(rise, profile.scale) },
      { opacity: 1, offset: 0.78, ...lift(-profile.overshoot, 1 + profile.overshootScale) },
      { opacity: 1, ...lift(0, 1) },
    ]
  }
  if (kind === 'shell') {
    return [
      { opacity: profile.from, ...lift(rise, profile.scale) },
      { opacity: 1, ...lift(0, 1) },
    ]
  }
  return [
    { opacity: profile.from, ...lift(rise) },
    { opacity: 1, ...lift(0) },
  ]
}

function playGroup(main, group, profile, animations, startAt) {
  const rowsByParent = new Map()
  let index = 0
  for (const target of main.querySelectorAll(targetSelector)) {
    const kind = target.dataset.pageEnter === 'header' ? 'shell' : target.dataset.pageEnter
    if (kind !== group
      || target.parentElement.closest(targetSelector)
      || target.closest('dialog, [role="dialog"], [inert], [hidden]')
      || !target.getClientRects().length
      || getComputedStyle(target).visibility !== 'visible') continue

    let step = index++
    if (group === 'row') {
      const count = rowsByParent.get(target.parentElement) ?? 0
      if (count >= profile.maxRows) continue
      rowsByParent.set(target.parentElement, count + 1)
      step = count
    }

    const isTableRow = target.tagName === 'TR'
    const animation = target.animate(isTableRow ? [
      { opacity: profile.from },
      { opacity: 1 },
    ] : framesFor(group, profile), {
      duration: profile.duration,
      delay: startAt + Math.min(step, profile.steps - 1) * profile.stagger,
      easing: profile.ease,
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
    || (main !== document.activeElement && main.contains(document.activeElement))) return

  const hostProfile = main.closest('[data-enter-profile]')?.dataset.enterProfile
  const profile = profiles[hostProfile] || profiles.customer
  const animations = new Set()
  let observer
  let stopped = false
  let contentStarted = false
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
  const playContent = (lead) => {
    if (stopped || contentStarted) return
    contentStarted = true
    playGroup(main, 'body', profile.body, animations, lead)
    if (lead > 0) playGroup(main, 'row', profile.row, animations, lead + 60)
    else playGroup(main, 'row', profile.row, animations, profile.rowLead)
  }

  for (const event of interruptEvents) main.addEventListener(event, stop, true)
  media.addEventListener('change', stop)
  document.addEventListener('visibilitychange', stop)

  const initial = state()
  const waitingForData = initial === 'pending' || initial === 'settled'
  if (!waitingForData) playGroup(main, 'shell', profile.shell, animations, 0)
  if (!skipBody && initial !== 'pending' && initial !== 'settled') {
    playContent(profile.bodyLead)
  }

  if (!skipBody && initial === 'pending') {
    const flushWhenReady = () => {
      if (stopped || !observer) return
      const next = state()
      if (next === 'pending') return
      stopWaiting()
      if (next === 'ready') playContent(0)
    }
    observer = new MutationObserver(flushWhenReady)
    observer.observe(main, { childList: true, subtree: true, attributes: true, attributeFilter: ['data-page-enter-state'] })
    // A fast response can switch to ready before the observer starts watching.
    flushWhenReady()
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
