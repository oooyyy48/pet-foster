<script setup>
import { computed, ref, shallowRef, watch } from 'vue'
import { downloadMedia, privateObjectUrl, releasePrivateObjectUrl } from '@/shared/media/download'
import catExample from '@/shared/assets/pet-cat-example.webp'
import dogExample from '@/shared/assets/pet-dog-example.webp'

const props = defineProps({ pet: { type: Object, required: true }, preview: String })
const actual = shallowRef('')
const loading = ref(false)
// Species examples come from Unsplash. See DESIGN.md for the source URLs.
const examples = { CAT: catExample, DOG: dogExample }
const illustration = computed(() => examples[props.pet.species])
const source = computed(() => props.preview || actual.value || (!loading.value && illustration.value))
const isExample = computed(() => Boolean(source.value && !actual.value && !props.preview))

watch(() => props.preview ? null : props.pet.photoFileId, async (id, _, cleanup) => {
  actual.value = ''
  loading.value = Boolean(id)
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
      actual.value = url
    }
  } catch {
    // A failed private image read falls back to the labeled species example.
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })
</script>

<template>
  <span class="pet-photo">
    <img v-if="source" :src="source" alt="" decoding="async" @error="actual = ''" />
    <span v-if="isExample" class="pet-photo-label">示意图</span>
    <span v-else-if="!source" class="pet-photo-empty">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true">
        <rect x="3.5" y="4.5" width="17" height="15" rx="2" />
        <path d="m4 16 4.5-4.5 3.5 3.5 2.5-2.5 5.5 5.5" />
        <circle cx="15.5" cy="9" r="1.2" />
      </svg>
      {{ loading ? '照片加载中' : '暂无照片' }}
    </span>
  </span>
</template>

<style scoped>
.pet-photo { position: relative; display: block; overflow: hidden; background: var(--tint); }
img { display: block; width: 100%; height: 100%; object-fit: cover; }
.pet-photo-label {
  position: absolute;
  inset: auto auto .6rem .6rem;
  padding: .12rem .48rem;
  border-radius: 5px;
  background: var(--surface);
  color: var(--ink);
  font-size: .75rem;
}
.pet-photo-empty {
  position: absolute;
  inset: 0;
  display: grid;
  place-content: center;
  justify-items: center;
  gap: .4rem;
  color: var(--muted);
  font-size: .85rem;
}
.pet-photo-empty svg { width: 1.8rem; }
</style>
