<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowUpRight } from 'lucide-vue-next'
import ChannelPicker from './ChannelPicker.vue'
import { useSessionStore } from '@/features/auth/session.store'
import { useMessages } from './message.store'

const store = useMessages(), session = useSessionStore(), router = useRouter()
const order = computed(() => store.topic?.orderId)
function go() {
  const route = { name: session.account.role === 'CUSTOMER' ? 'customer-order' : 'institution-order', params: { id: order.value } }
  store.close()
  router.push(route)
}
</script>
<template>
  <header class="mc-head">
    <div class="mc-subject">
      <h2>{{ store.contact?.name || '预约聊天' }}</h2>
      <ChannelPicker />
    </div>
    <button v-if="order" type="button" class="mc-order" @click="go">查看订单<ArrowUpRight :size="15" /></button>
  </header>
</template>
