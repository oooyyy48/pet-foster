<script setup>
import { nextTick, onUnmounted, ref, watch } from 'vue'
import { gsap } from 'gsap'
import { paintWipe } from './illustration-wipe'
import owner from './illustrations/pet-owner.webp'
import boarding from './illustrations/boarding-provider.webp'
import admin from './illustrations/administrator.webp'
import registration from './illustrations/registration.webp'

const props = defineProps({
  scene: { type: String, required: true },
})

// Action strips overlay a crop of the full illustration at these percentage bounds.
const scenes = {
  CUSTOMER: {
    image: owner,
    action: new URL('./illustrations/pet-owner-action.webp', import.meta.url).href,
    area: [71.047, 63.28, 13.586, 16.221],
  },
  INSTITUTION: {
    image: boarding,
    action: new URL('./illustrations/boarding-provider-action.webp', import.meta.url).href,
    area: [30.735, 45.187, 13.697, 12.656],
  },
  ADMIN: {
    image: admin,
    action: new URL('./illustrations/administrator-action.webp', import.meta.url).href,
    area: [27.951, 52.228, 27.394, 19.073],
  },
  register: {
    image: registration,
    action: new URL('./illustrations/registration-action.webp', import.meta.url).href,
    area: [29.287, 62.389, 49.22, 20.856],
  },
}
const picture = ref()
const canvas = ref()
const tool = ref()
const visible = ref(props.scene)
const actionReady = ref(null)
const wiping = ref(false)
const motionAllowed = window.matchMedia('(min-width: 821px) and (prefers-reduced-motion: no-preference)')
let motion

function prepareImage(src) {
  const image = new Image()
  image.src = src
  return image.decode().then(() => image, () => null)
}

function actionStyle(scene) {
  const { action, area: [left, top, width, height] } = scenes[scene]
  return { left: left + '%', top: top + '%', width: width + '%', height: height + '%',
    backgroundImage: 'url("' + action + '")' }
}

function stopMotion() {
  motion?.kill()
  motion = undefined
  wiping.value = false
  actionReady.value = null
}

motionAllowed.addEventListener('change', stopMotion)
onUnmounted(() => {
  stopMotion()
  motionAllowed.removeEventListener('change', stopMotion)
})

watch(() => props.scene, async (scene, _, onCleanup) => {
  let stale = false
  onCleanup(() => { stale = true })
  const media = scenes[scene]
  const action = motionAllowed.matches ? prepareImage(media.action) : Promise.resolve(null)
  const incoming = await prepareImage(media.image)
  if (!incoming || stale || (scene === visible.value && !wiping.value)) return

  const surface = canvas.value
  if (!motionAllowed.matches || !picture.value?.naturalWidth || !surface.getContext('2d')) {
    stopMotion()
    visible.value = scene
    return
  }
  // Capture the displayed pixels before Vue updates the image source.
  const previous = document.createElement('canvas')
  previous.width = surface.width
  previous.height = surface.height
  previous.getContext('2d').drawImage(wiping.value ? surface : picture.value, 0, 0, surface.width, surface.height)
  stopMotion()
  visible.value = scene

  const draw = (image, progress, erasing) => {
    const { x, y, direction } = paintWipe(surface, image, progress, erasing)
    const marker = tool.value
    marker.dataset.tool = erasing ? 'eraser' : 'pencil'
    marker.style.left = (x / surface.width * 100) + '%'
    marker.style.top = (y / surface.height * 100) + '%'
    marker.style.setProperty('--direction', direction)
  }
  draw(previous, 0, true)
  wiping.value = true
  const erase = { progress: 0 }
  const redraw = { progress: 0 }
  const transition = gsap.timeline({
    onComplete: () => {
      wiping.value = false
      actionReady.value = null
      motion = undefined
    },
  })
  motion = transition
  transition
    .to(erase, { progress: 1, duration: .28, ease: 'none', onUpdate: () => draw(previous, erase.progress, true) })
    .to(redraw, { progress: 1, duration: .38, ease: 'power1.out', onUpdate: () => draw(incoming, redraw.progress, false) }, '+=0.035')
    .call(() => { wiping.value = false })

  if (!await action || stale || motion !== transition) return
  actionReady.value = scene
  await nextTick()
  if (stale || motion !== transition) return

  const detail = surface.parentElement.querySelector('.auth-illustration-action')
  if (!detail) return
  const frame = { index: 0 }
  const lastFrame = 6
  transition.to(frame, {
    index: lastFrame, snap: 'index', duration: .16, ease: 'power1.inOut', repeat: 1, yoyo: true,
    onUpdate: () => { detail.style.backgroundPositionX = (frame.index / lastFrame * 100) + '%' },
  })
}, { flush: 'post' })
</script>

<template>
  <div class="auth-illustration" aria-hidden="true">
    <div class="auth-illustration-stage" :data-scene="visible">
      <div class="auth-illustration-layer" :class="{ 'is-wiping': wiping }">
        <img ref="picture" :src="scenes[visible].image" alt="" width="898" height="1122" draggable="false" />
        <span v-if="actionReady === visible" class="auth-illustration-action" :style="actionStyle(visible)"></span>
      </div>
      <canvas v-show="wiping" ref="canvas" class="auth-illustration-canvas" width="560" height="700"></canvas>
      <span v-show="wiping" ref="tool" class="auth-illustration-tool"></span>
    </div>
  </div>
</template>
