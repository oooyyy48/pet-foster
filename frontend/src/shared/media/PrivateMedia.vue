<script setup>
import { shallowRef, watch } from 'vue'
import { isCanceled } from '@/shared/api/http'
import { downloadMedia, privateObjectUrl, releasePrivateObjectUrl } from './download'

const props = defineProps({ id: { type: String, required: true }, label: { type: String, required: true }, eager: Boolean, expandable: Boolean })
const preview = shallowRef(null)
const loading = shallowRef(false)
const error = shallowRef(null)
const attempt = shallowRef(0)

watch(() => [props.id, attempt.value], async ([id, count], _, cleanup) => {
  preview.value = null
  error.value = null
  loading.value = false
  if (!id || (!props.eager && !count)) return
  const controller = new AbortController()
  let url
  cleanup(() => {
    controller.abort()
    if (url) releasePrivateObjectUrl(url)
  })
  loading.value = true
  try {
    const { blob } = await downloadMedia(id, { signal: controller.signal })
    if (controller.signal.aborted) return
    url = privateObjectUrl(blob)
    preview.value = { url, type: blob.type }
  } catch (cause) {
    if (!isCanceled(cause) && !controller.signal.aborted) error.value = cause
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })
</script>

<template>
  <div class="private-media">
    <a v-if="expandable && preview?.type.startsWith('image/')" :href="preview.url" target="_blank" rel="noopener" :aria-label="'查看大图 ' + label">
      <img :src="preview.url" :alt="label" />
    </a>
    <img v-else-if="preview?.type.startsWith('image/')" :src="preview.url" :alt="label" />
    <video v-else-if="preview?.type.startsWith('video/')" :src="preview.url" :aria-label="label" controls playsinline preload="metadata" />
    <a v-else-if="preview" class="button button-quiet" :href="preview.url" target="_blank" rel="noopener">打开{{ label }}</a>
    <button v-else-if="!eager || error" class="button button-quiet" type="button" :disabled="loading" @click="attempt++">
      {{ loading ? '正在读取…' : error ? '重试读取' : '读取' }}{{ label }}
    </button>
    <p v-if="error" role="alert">{{ error.message }}</p>
  </div>
</template>
