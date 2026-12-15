<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { X, ChevronLeft, LoaderCircle } from 'lucide-vue-next'
import { roleHome } from '@/app/router/access'
import { useSessionStore } from '@/features/auth/session.store'
import { useMessages } from './message.store'
import ConversationSidebar from './ConversationSidebar.vue'
import ChatHeader from './ChatHeader.vue'
import ChatWindow from './ChatWindow.vue'
import NotificationPanel from './NotificationPanel.vue'
import './messages.css'

const store = useMessages()
const route = useRoute(), router = useRouter(), session = useSessionStore()
const dialog = ref(null), leaving = ref(false)
const previous = document.activeElement
const overflow = document.documentElement.style.overflow
let timer
onMounted(() => {
  dialog.value.showModal()
  dialog.value.focus({ preventScroll: true })
  document.documentElement.style.overflow = 'hidden'
})
onBeforeUnmount(() => {
  clearTimeout(timer)
  dialog.value.close()
  document.documentElement.style.overflow = overflow
  previous?.focus({ preventScroll: true })
})
function close() {
  if (leaving.value) return
  leaving.value = true
  timer = setTimeout(() => {
    store.close()
    if (String(route.name).endsWith('-notifications')) router.replace(roleHome[session.account.role])
    else if (route.hash === '#order-conversation') router.replace({ path: route.path, query: route.query })
  }, matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 180)
}
</script>

<template>
  <dialog ref="dialog" class="mc" aria-label="消息中心" data-lenis-prevent :class="{ 'mc-leave': leaving, 'mc-detail': store.detail, 'mc-admin': !store.canChat }"
    @cancel.prevent="close" @click.self="close">
    <div class="mc-frame">
      <ConversationSidebar v-if="store.canChat" />
      <section class="mc-main">
        <button v-if="store.canChat" type="button" aria-label="返回消息列表" class="mc-icon mc-back" @click="store.detail = false"><ChevronLeft /></button>
        <div v-if="store.loading" class="mc-empty" role="status"><LoaderCircle :size="22" />正在打开…</div>
        <template v-else-if="store.channel && store.topic">
          <ChatHeader />
          <ChatWindow :key="store.channel" />
        </template>
        <NotificationPanel v-else />
        <div v-if="store.error" class="mc-error" role="alert">{{ store.error }} <button type="button" @click="store.error = ''">知道了</button></div>
      </section>
      <button type="button" aria-label="关闭消息中心" class="mc-icon mc-close" @click="close"><X /></button>
    </div>
  </dialog>
</template>
