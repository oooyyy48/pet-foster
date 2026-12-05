export const homeScroll = { lenis: null, refresh: null, resetFlow: null }

export function headerOffset() {
  return document.querySelector('.site-header')?.offsetHeight || 0
}

function homeAnchorTop(target) {
  // A pinned section's spacer keeps its original position in the document.
  const anchor = target.parentElement?.classList.contains('pin-spacer') ? target.parentElement : target
  return window.scrollY + anchor.getBoundingClientRect().top - headerOffset() - 14
}

export function scrollHome(target, smooth = false) {
  const animate = smooth && !window.matchMedia('(prefers-reduced-motion: reduce)').matches
  const top = target ? homeAnchorTop(target) : 0
  if (homeScroll.lenis) {
    homeScroll.lenis.resize()
    homeScroll.lenis.scrollTo(top, {
      immediate: !animate,
      force: true,
      duration: Math.min(1.1, .55 + Math.abs(top - window.scrollY) / 12000),
      easing: progress => 1 - (1 - progress) ** 3,
    })
  } else {
    window.scrollTo({ top, behavior: animate ? 'smooth' : 'instant' })
  }
}

export function captureHomeAnchor(hash) {
  const anchor = hash && document.getElementById(hash.slice(1))
  if (!anchor) return

  const maxScroll = document.documentElement.scrollHeight - window.innerHeight
  const expectedPosition = Math.max(0, Math.min(maxScroll, homeAnchorTop(anchor)))
  const positionedByRouter = document.activeElement === anchor
    || document.activeElement === anchor.querySelector('h2[tabindex]')
  if (!positionedByRouter && Math.abs(window.scrollY - expectedPosition) > 24) return

  return () => scrollHome(anchor)
}
