<script setup>
import { computed, ref } from 'vue'
import { ImagePlus, Smile, Send } from 'lucide-vue-next'
import { useMessages } from './message.store'
const store = useMessages()
const input = ref(), files = ref(), emoji = ref(false)
const emit = defineEmits(['sent'])
const text = computed({
  get: () => store.drafts[store.channel] || '',
  set: value => { store.drafts[store.channel] = value },
})
function send() {
  if (!text.value.trim()) return
  store.send(text.value.trim())
  text.value = ''
  emoji.value = false
  emit('sent')
  input.value.focus()
}
function enter(event) {
  if (event.isComposing || event.keyCode === 229 || event.shiftKey) return
  event.preventDefault()
  send()
}
function attach() {
  for (const file of files.value.files) {
    if (['image/jpeg','image/png','image/webp'].includes(file.type)) store.send('', file)
    else store.error = '仅支持 PNG、JPEG 或 WebP 图片。'
  }
  files.value.value = ''
  emit('sent')
}
function insert(symbol) {
  const box = input.value
  if (text.value.length + symbol.length > 1000) return
  box.setRangeText(symbol, box.selectionStart, box.selectionEnd, 'end')
  text.value = box.value
  box.focus()
  emoji.value = false
}
</script>
<template>
  <form class="mc-compose" @submit.prevent="send">
    <div class="mc-tools">
      <input ref="files" type="file" hidden multiple accept="image/jpeg,image/webp,image/png" aria-label="选择图片" @change="attach" />
      <button type="button" aria-label="发送图片" class="mc-icon" @click="files.click()"><ImagePlus :size="20" /></button>
      <button type="button" aria-label="表情" class="mc-icon" :aria-expanded="emoji" @click="emoji = !emoji"><Smile :size="20" /></button>
      <small v-if="store.typing === store.channel" role="status">对方正在输入…</small>
      <small v-else-if="!store.connected">正在恢复实时连接</small>
      <small v-else>{{ text.length }} / 1000</small>
      <div v-if="emoji" class="mc-emoji"><button v-for="symbol in ['😊','🐱','🐶','🐾','❤️','👍','🙏','🥰','😄','🤝','🌷','👌']" :key="symbol" type="button" @click="insert(symbol)">{{ symbol }}</button></div>
    </div>
    <div class="mc-input">
      <textarea ref="input" v-model="text" maxlength="1000" aria-label="消息内容" rows="1" placeholder="输入消息…" @input="store.sendTyping" @keydown.enter="enter" />
      <button type="submit" class="mc-send" :disabled="!text.trim()"><Send :size="16" />发送</button>
    </div>
  </form>
</template>
