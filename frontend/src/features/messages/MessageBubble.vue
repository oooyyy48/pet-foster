<script setup>
import { onScopeDispose, ref, watch } from 'vue'
import { downloadMedia, privateObjectUrl, releasePrivateObjectUrl } from '@/shared/media/download'
import { http } from '@/shared/api/http'
import { useMessages } from './message.store'

const props = defineProps({ row: { type: Object, required: true } })
const store = useMessages()
const image = ref(null), preview = ref(null), failed = ref(false), attempt = ref(0), allowed = ref(false)
let expiry
watch([() => props.row.fileId, () => props.row.recalled, attempt], async ([id, recalled], _, cleanup) => {
  if (!id || recalled) return
  const controller = new AbortController()
  cleanup(() => {
    controller.abort()
    preview.value?.close()
    releasePrivateObjectUrl(image.value)
    image.value = null
  })
  failed.value = false
  try {
    const { blob } = await downloadMedia(id, { signal: controller.signal })
    if (!controller.signal.aborted) image.value = privateObjectUrl(blob)
  } catch { if (!controller.signal.aborted) failed.value = true }
}, { immediate: true })
watch(() => props.row.createdAt, at => {
  clearTimeout(expiry)
  const delay = Date.parse(at) + 120000 - Date.now()
  allowed.value = props.row.mine && delay > 0
  if (allowed.value) expiry = setTimeout(() => { allowed.value = false }, delay)
}, { immediate: true })
onScopeDispose(() => clearTimeout(expiry))
async function recall() {
  try {
    await http.post('/chat/messages/' + props.row.id + '/recall')
    store.refresh()
  } catch (e) { store.report(e) }
}
</script>
<template>
  <div v-if="row.recalled" class="mc-time">{{ row.mine ? '你' : row.own ? '同事' : '对方' }}撤回了一条消息</div>
  <div v-else class="mc-line" :class="{ own: row.own }">
    <small v-if="row.senderName && !row.mine">{{ row.senderName }}</small>
    <template v-if="row.kind === 'IMAGE'">
      <button v-if="failed" type="button" @click="attempt++">图片加载失败，重试</button>
      <button v-else-if="image" type="button" class="mc-photo" aria-label="查看大图" @click="preview.showModal()"><img :src="image" alt="聊天图片" /></button>
      <span v-else class="mc-image-loading">加载图片…</span>
      <dialog ref="preview" class="mc-preview" aria-label="图片预览" @click="preview.close()">
        <button type="button" @click="preview.close()">关闭预览</button>
        <img v-if="image" :src="image" alt="聊天图片原图" />
      </dialog>
    </template>
    <div v-else class="mc-bubble">{{ row.content }}</div>
    <div v-if="row.own" class="mc-meta">
      <button v-if="allowed" type="button" @click="recall">撤回</button>
      <small>{{ row.read ? '已读' : '已发送' }}</small>
    </div>
  </div>
</template>
