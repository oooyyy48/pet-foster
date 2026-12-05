<script setup>
import { computed, shallowRef, watch } from 'vue'
import { downloadMedia, privateObjectUrl, releasePrivateObjectUrl } from './download'

const props = defineProps({ id: String, name: String })
const initial = computed(() => [...(props.name?.trim() || '我')][0])
const imageUrl = shallowRef('')

watch(() => props.id, async (id, _, cleanup) => {
  imageUrl.value = ''
  if (!id) return
  const controller = new AbortController()
  let url
  cleanup(() => {
    controller.abort()
    if (url) releasePrivateObjectUrl(url)
  })
  try {
    const { blob } = await downloadMedia(id, { signal: controller.signal })
    if (!controller.signal.aborted && blob.type.startsWith('image/')) {
      url = privateObjectUrl(blob)
      imageUrl.value = url
    }
  } catch {
    // Keep the name initial visible when a private image is unavailable.
  }
}, { immediate: true })
</script>

<template>
  <span class="account-avatar">
    <span>{{ initial }}</span>
    <img v-if="imageUrl" :src="imageUrl" alt="" @error="imageUrl = ''" />
  </span>
</template>

<style scoped>
.account-avatar {
  position: relative;
  display: inline-grid;
  flex: none;
  place-items: center;
  width: var(--avatar-size, 7rem);
  height: var(--avatar-size, 7rem);
  border-radius: 50%;
  overflow: hidden;
  background: var(--accent);
  color: white;
  font-weight: 750;
}
img { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover; }
</style>
