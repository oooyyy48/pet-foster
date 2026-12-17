<script setup>
import { onUnmounted, ref, watch } from 'vue'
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
const desktop = window.matchMedia('(min-width: 821px)')
const showArt = ref(desktop.matches)
const visible = ref(props.scene)

function updateLayout() {
  showArt.value = desktop.matches
}
desktop.addEventListener('change', updateLayout)
onUnmounted(() => desktop.removeEventListener('change', updateLayout))

// Keep the previous drawing visible while decoding. Ignore superseded role changes.
watch([showArt, () => props.scene], async ([show, scene], _, onCleanup) => {
  if (!show || scene === visible.value) return
  let stale = false
  onCleanup(() => { stale = true })
  const image = new Image()
  image.src = scenes[scene].image
  try {
    await image.decode()
    if (!stale) visible.value = scene
  } catch {
    // Leave the previous illustration in place if the next image is unavailable.
  }
})

function actionStyle(scene) {
  const { action, area: [left, top, width, height] } = scenes[scene]
  return { left: left + '%', top: top + '%', width: width + '%', height: height + '%',
    backgroundImage: 'url("' + action + '")' }
}

</script>

<template>
  <div v-if="showArt" class="auth-illustration" aria-hidden="true">
    <div class="auth-illustration-stage" :data-scene="visible">
      <Transition name="auth-scene">
        <div :key="visible" class="auth-illustration-layer">
          <img :src="scenes[visible].image" alt="" width="898" height="1122" draggable="false" />
          <span class="auth-illustration-action" :style="actionStyle(visible)"></span>
        </div>
      </Transition>
    </div>
  </div>
</template>
