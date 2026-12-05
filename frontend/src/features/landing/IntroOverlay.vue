<script setup>
import { nextTick, onMounted, onUnmounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import cat from '@/shared/assets/intro-cat.png'
import dog from '@/shared/assets/intro-dog.png'
import { homeScroll } from './home-scroll'

const route = useRoute()
const visible = ref(false)
const overlay = ref()
const letters = [...'你去远方毛孩有伴']
const angles = [36, 72, 108, 144, 216, 252, 288, 324]
const preference = window.matchMedia('(prefers-reduced-motion: reduce)')
let previousOverflow
let deadline
let startDeadline
let animation
let navigationId = 0

function finish(focus = false) {
  navigationId++
  clearTimeout(deadline)
  clearTimeout(startDeadline)
  animation?.kill()
  animation = undefined
  if (!visible.value) return
  visible.value = false
  document.body.style.overflow = previousOverflow
  homeScroll.refresh?.()
  for (const element of document.querySelectorAll('[data-intro-inert]')) {
    element.inert = false
    element.removeAttribute('data-intro-inert')
  }
  if (focus) nextTick(() => document.getElementById('home-heading')?.focus({ preventScroll: true }))
}

async function begin() {
  const navigation = performance.getEntriesByType('navigation')[0]
  if (route.hash || navigation?.type === 'back_forward' || preference.matches || window.scrollY > 0) return
  try {
    if (sessionStorage.getItem('paw-neighbors.intro')) return
    sessionStorage.setItem('paw-neighbors.intro', '1')
  } catch {
    return
  }
  const attempt = ++navigationId
  startDeadline = setTimeout(() => { navigationId++ }, 250)
  try {
    const loadImage = async (src) => {
      const image = new Image()
      image.src = src
      await image.decode()
    }
    const [{ gsap }] = await Promise.all([import('gsap'), loadImage(cat), loadImage(dog)])
    if (attempt !== navigationId || preference.matches || route.path !== '/' || route.hash || window.scrollY > 0) return
    clearTimeout(startDeadline)
    previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    document.querySelectorAll('#app > *, #main-content').forEach((element) => {
      if (!element.inert) {
        element.inert = true
        element.setAttribute('data-intro-inert', '')
      }
    })
    visible.value = true
    deadline = setTimeout(() => finish(true), 2200)
    await nextTick()
    if (!visible.value) return
    overlay.value.focus({ preventScroll: true })
    const timeline = gsap.timeline({ onComplete: () => finish(true) })
    animation = timeline
    overlay.value.querySelectorAll('.intro-letter').forEach((letter, index) => {
      timeline.to(letter, { y: -17, rotation: index % 2 ? 8 : -8, scale: 1.12, duration: .115, ease: 'power2.out' }, index * .235)
      timeline.to(letter, { y: 0, rotation: 0, scale: 1, duration: .12, ease: 'power2.in' }, index * .235 + .115)
    })
    timeline.to(overlay.value, { opacity: 0, duration: .22, ease: 'power2.inOut' }, 1.88)
  } catch {
    finish()
  }
}

function motionChange(event) {
  if (event.matches) finish(true)
}

onMounted(() => {
  preference.addEventListener('change', motionChange)
  begin()
})
onUnmounted(() => {
  finish()
  preference.removeEventListener('change', motionChange)
})
</script>

<template>
  <Teleport to="body">
    <div v-if="visible" ref="overlay" class="landing-intro" role="dialog" aria-modal="true" aria-label="爪爪邻居开场动画" tabindex="-1" @keydown.tab.prevent>
      <div class="intro-ring" aria-hidden="true">
        <img class="intro-pet intro-cat" :src="cat" alt="" width="94" height="94" />
        <span v-for="(letter, index) in letters" :key="index" class="intro-slot" :style="{ '--angle': angles[index] + 'deg' }">
          <span class="intro-letter">{{ letter }}</span>
        </span>
        <span class="intro-brand">爪爪邻居</span>
        <img class="intro-pet intro-dog" :src="dog" alt="" width="94" height="94" />
      </div>
    </div>
  </Teleport>
</template>
