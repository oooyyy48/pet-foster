<script setup>
import { ref } from 'vue'
import { Bell, Search, ListFilter, MessageCircle } from 'lucide-vue-next'
import { useUnreadStore } from '@/features/notifications/unread.store'
import { useMessages } from './message.store'
import MessageSearch from './MessageSearch.vue'
const store = useMessages(), unread = useUnreadStore()
const query = ref(''), only = ref(false)
function choose(options) {
  query.value = ''
  store.show(options)
}
function time(at) {
  if (!at) return ''
  const date = new Date(at)
  return date.toDateString() === new Date().toDateString() ? date.toTimeString().slice(0,5) : (date.getMonth()+1) + '/' + date.getDate()
}
</script>

<template>
  <aside class="mc-side">
    <header><h2>消息中心</h2>
      <span v-if="unread.count" :key="unread.count" class="mc-total">{{ unread.count }} 条未读</span>
      <span class="mc-connection" :class="{ offline: !store.connected }">{{ store.connected ? '已连接' : '重新连接中' }}</span>
    </header>
    <label class="mc-search"><Search :size="17" /><input v-model="query" type="search" maxlength="100" aria-label="搜索联系人或消息" placeholder="搜索联系人、宠物或消息" /></label>
    <button class="mc-row" type="button" :aria-current="!store.channel" @click="choose({ notifications: true })">
      <span class="mc-avatar mc-bell"><Bell :size="20" /></span><strong>站内通知</strong>
      <span v-if="unread.notifications" :key="unread.notifications" class="mc-badge">{{ unread.notifications }}</span>
    </button>
    <div class="mc-caption">{{ query.trim() ? '搜索结果' : '预约聊天' }}
      <button v-if="!query.trim()" type="button" :aria-pressed="only" @click="only = !only"><ListFilter :size="15" />{{ only ? '显示全部' : '仅未读' }}</button>
    </div>
    <div class="mc-scroll">
      <MessageSearch v-if="query.trim()" :query="query.trim()" @choose="choose" />
      <template v-else>
        <button v-for="person in store.peers.filter(p => !only || p.unread)" :key="person.id"
          class="mc-row" type="button" :aria-current="store.peer === person.id" @click="choose({ conversationId: person.id })">
          <span class="mc-avatar" :class="'mc-tone-' + (Number(person.id.slice(-1)) % 3)" aria-hidden="true">{{ person.name.slice(0,1) }}</span>
          <span class="mc-row-copy"><span><strong>{{ person.name }}</strong><time>{{ time(person.lastAt) }}</time></span>
            <span><span>{{ person.preview || '开始沟通' }}</span><span v-if="person.unread" :key="person.unread" class="mc-badge">{{ person.unread }}</span></span>
          </span>
        </button>
        <p v-if="!store.peers.some(p => !only || p.unread)" class="mc-empty"><MessageCircle :size="26" />{{ only ? '没有未读会话' : '暂无聊天记录' }}</p>
      </template>
    </div>
  </aside>
</template>
